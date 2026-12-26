package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.api.machine.BlockFace;
import gregtech.api.platform.machine.Change;
import gregtech.bridge.platform.Mc;
import gregtech.content.block.machine.BoilerTankBlock;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.content.cover.CoverDrops;
import gregtech.content.data.GregTechTags;
import gregtech.content.registry.GTFluids;
import gregtech.engine.energy.BoilerRules;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.machine.BoilerSpec;
import gregtech.engine.machine.HeatBuffer;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * GT6 single-block Steam Boiler Tank ({@code MultiTileEntityBoilerTank}).
 *
 * <p>The missing middle of the early steam chain: a burning box below feeds it
 * HU, it boils water ({@code 1 L water + 80 HU -> 160 L steam}) and pushes steam
 * up into a pipe/engine. Running dry overheats it and a full steam tank bursts it
 * — both explode (GT6 hazard). Non-distilled water causes calcification (efficiency
 * loss); chisel it off at low pressure. Magnifying glass inspects calcification.</p>
 */
public class BoilerTankBlockEntity extends MachineBlockEntity
        implements WithMachineEnergy,
                CoverDrops.Machine,
                gregtech.api.sensor.CompressionSensorSource,
                gregtech.api.machine.HeatHandler {

    private final gregtech.bridge.capability.AdjacentCapabilityCache<GTFluidHandler> steamOutput =
            gregtech.bridge.capability.AdjacentCapabilityCache.fluids(this);

    private final BoilerSpec spec;
    private final HeatBuffer heat = parts.add(HeatBuffer.KEY, HeatBuffer::new);
    private int cooldown = 128;
    private short efficiency = 10000;
    private int sentBarometer = -1, clientBarometer = -1;
    private final ProcessTanks tanks;
    private final FluidTankGT waterTank, steamTank;

    public BoilerTankBlockEntity(BlockPos pos, BlockState state) {
        this(gregtech.content.registry.GTBlockEntities.STEAM_BOILER.get(), pos, state);
    }

    public BoilerTankBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, StateFormat.FLAT);
        spec = ((BoilerTankBlock) state.getBlock()).spec();
        tanks = parts.add(ProcessTanks.KEY, c -> new ProcessTanks(c, 4_000, spec.steamCapacity()));
        waterTank = tanks.input;
        steamTank = tanks.output;
        exposeFluids(side -> side == Direction.UP ? topFluids : fluids);
    }

    @Override
    public long gibblValue(BlockFace side) {
        return steamTank.getAmount();
    }

    @Override
    public long gibblMaximum(BlockFace side) {
        return steamTank.getCapacity();
    }

    public BoilerSpec spec() {
        return spec;
    }

    public long storedHeat() {
        return heat.stored();
    }

    // ── HeatHandler: direct HU access that keeps the boiler's own overheat rule ──────────────

    @Override
    public long heatStored() {
        return heat.stored();
    }

    @Override
    public long heatCapacity() {
        return spec.heatCapacity();
    }
    /** A boiler stores HU only; its tile temperature is the environment while heat is buffered. */
    @Override
    public long temperatureK() {
        return gregtech.content.data.GregTechConstants.DEF_ENV_TEMP;
    }

    @Override
    public long insertHeat(long signedHU, boolean simulate) {
        connect();
        long accepted = heat.insert(signedHU, simulate);
        if (!simulate && accepted > 0) cooldown = Math.max(cooldown, 32);
        return accepted;
    }

    @Override
    public long extractHeat(long signedHU, boolean simulate) {
        return signedHU == Long.MIN_VALUE ? 0 : -insertHeat(-signedHU, simulate);
    }

    @Nullable
    public FluidTankGT waterTank() {
        return waterTank;
    }

    @Nullable
    public FluidTankGT steamTank() {
        return steamTank;
    }

    public short efficiency() {
        return efficiency;
    }
    /** Client-side smoothed gauge frame (0–31). Used by {@code BoilerBarometerRenderer}
     *  to prevent needle oscillation near the 50 % output threshold. */
    transient float smoothBarometerFrame;

    public int barometerValue() {
        if (level != null && level.isClientSide && clientBarometer >= 0) return clientBarometer;
        return gregtech.content.energy.BoilerHazards.pressure(steamTank.getAmount(), steamTank.capacity());
    }

    /** Exponential-moving-average smoothed frame for the barometer needle.
     *  Call every render frame; returns a damped 0–31 value. */
    public int smoothBarometerFrame(float speed) {
        float target = barometerValue();
        smoothBarometerFrame += (target - smoothBarometerFrame) * speed;
        return Math.round(Math.min(31, smoothBarometerFrame));
    }

    // ── Tick ─────────────────────────────────────────────────────────────────

    @Override
    protected void tickServer(ServerLevel level) {
        boil();
        coolDown();
        pushSteamUp();
        if (!canMutate()) return;
        syncBarometer();
        if (heat.stored() > spec.heatCapacity() || steamTank.getAmount() >= steamTank.getCapacity()) explode();
    }

    private void syncBarometer() {
        int value = barometerValue();
        if (sentBarometer == value) return;
        sentBarometer = value;
        // The normal chunk tracker sends one packet only to players watching this chunk.
        changed(Change.TRACKING);
    }

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        tag.putByte("gt.boiler_visual", (byte) barometerValue());
    }

    @Override
    protected void readUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        if (tag.contains("gt.boiler_visual")) clientBarometer = tag.getByte("gt.boiler_visual") & 31;
        else super.readUpdateTag(tag, lookup);
    }

    private void boil() {
        if (heat.stored() < BoilerRules.HU_PER_WATER || waterTank.isEmpty()) return;
        var steamFluid = gregtech.content.registry.GTFluids.still("Steam");
        if (steamFluid == null || !GTFluids.isPresent(steamFluid)) return;

        long maxByRate = Math.max(1, steamTank.getCapacity() / 2560);
        long conversions =
                Math.min(maxByRate, Math.min(heat.stored() / BoilerRules.HU_PER_WATER, waterTank.getAmount()));
        if (conversions <= 0) return;

        waterTank.remove(conversions);
        if (efficiency > 5000 && !waterTank.isEmpty() && !isDistilledWater() && level.random.nextInt(10) == 0)
            efficiency = (short) Math.max(5000, efficiency - conversions);
        long steam = conversions * BoilerRules.STEAM_PER_WATER * efficiency / 10000;
        steamTank.setFluid(FluidAmount.of(steamFluid.get(), 1), steamTank.getAmount() + steam);
        heat.extract(conversions * BoilerRules.HU_PER_WATER, false);
        cooldown = 128;
        setChanged();
    }

    private void coolDown() {
        int oldCooldown = cooldown;
        if (cooldown-- <= 0) {
            cooldown = 0;
            heat.extract(spec.steamOutput() * 32, false);
            steamTank.remove(spec.steamOutput() * 64);
            if (heat.stored() == 0) cooldown = 128;
        }
        if (oldCooldown != cooldown) changed(Change.SAVE);
    }

    private boolean isDistilledWater() {
        FluidAmount water = waterTank.getFluid();
        if (water.isEmpty()) return false;
        var distilled = gregtech.content.registry.GTFluids.still("DistW");
        return distilled != null
                && GTFluids.isPresent(distilled)
                && water.fluid().isSame(distilled.get());
    }

    /** GT6 boilers emit steam upward; the output keeps the lower half of its pressure buffer. */
    private void pushSteamUp() {
        if (level == null || steamTank.getAmount() <= steamTank.getCapacity() / 2) return;
        if (!level.hasChunkAt(worldPosition.above())) return;
        var above = level.getBlockEntity(worldPosition.above());
        if (above == null) return;
        GTFluidHandler target = steamOutput.get(above, Direction.DOWN);
        if (target == null) return;
        long want = gregtech.engine.energy.BoilerSteamOutput.offered(
                steamTank.getAmount(), steamTank.capacity(), spec.steamOutput());
        tanks.pushUpTo(target, (int) Math.min(want, Integer.MAX_VALUE));
    }

    public float contactDamage() {
        return gregtech.content.energy.BoilerHazards.contactDamage(heat.stored(), steamTank.getAmount());
    }

    public float descalingDamage() {
        return gregtech.content.energy.BoilerHazards.descalingDamage(
                heat.stored(), steamTank.getAmount(), efficiency, barometerValue());
    }

    public float explosionPower() {
        return gregtech.content.energy.BoilerHazards.explosionPower(steamTank.getAmount());
    }

    public void explode() {
        if (level == null || level.isClientSide || isRemoved() || level.getBlockEntity(worldPosition) != this) return;
        float power = explosionPower();
        level.removeBlock(worldPosition, false);
        level.explode(
                null,
                worldPosition.getX() + .5,
                worldPosition.getY() + .5,
                worldPosition.getZ() + .5,
                power,
                Level.ExplosionInteraction.BLOCK);
    }

    // ── Tool interactions ────────────────────────────────────────────────────

    public InteractionResult onBlockActivated(
            BlockState state, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level == null || level.isClientSide) return InteractionResult.SUCCESS;

        ItemStack held = player.getItemInHand(hand);

        if (gregtech.engine.tool.ToolInteractions.use(state, level, worldPosition, player, hand, hit))
            return InteractionResult.CONSUME;

        // Source BoilerTank: a clean tank is inert; scale removal returns its actual amount.
        if (GTToolHelper.matchesTool(held, GTToolType.CHISEL)) {
            int removed = 10000 - efficiency;
            if (removed <= 0) return InteractionResult.PASS;
            if (barometerValue() > 15) {
                explode();
                return InteractionResult.CONSUME;
            }
            gregtech.util.GTEntityHelper.applyHeatDamage(player, descalingDamage());
            efficiency = 10000;
            steamTank.setEmpty();
            heat.extract(heat.stored(), false);
            setChanged();
            GTToolHelper.damageForToolClickReturn(
                    held,
                    removed,
                    player,
                    hand == InteractionHand.MAIN_HAND
                            ? net.minecraft.world.entity.EquipmentSlot.MAINHAND
                            : net.minecraft.world.entity.EquipmentSlot.OFFHAND);
            return InteractionResult.CONSUME;
        }

        // Magnifying glass: inspect calcification and water
        if (GTToolHelper.matchesTool(held, GTToolType.MAGNIFYING_GLASS)) {
            if (efficiency < 10000) {
                double calcPct = (10000.0 - efficiency) / 100.0;
                player.displayClientMessage(
                        Component.literal("Calcification: " + String.format("%.2f", calcPct) + "%")
                                .withStyle(ChatFormatting.YELLOW),
                        false);
            } else {
                player.displayClientMessage(
                        Component.literal("No Calcification in this Boiler").withStyle(ChatFormatting.GREEN), false);
            }
            if (!waterTank.isEmpty()) {
                String waterName = waterTank.getFluid().displayName().getString();
                player.displayClientMessage(
                        Component.literal("Water: " + waterTank.getAmount() + gregtech.engine.fluid.FluidUnits.unit()
                                        + " of " + waterName)
                                .withStyle(ChatFormatting.GRAY),
                        false);
            }
            return InteractionResult.CONSUME;
        }

        // Plunger: empty tanks
        if (GTToolHelper.matchesTool(held, GTToolType.PLUNGER)) {
            if (!steamTank.isEmpty()) {
                steamTank.setEmpty();
                player.displayClientMessage(
                        Component.literal("Steam tank emptied.").withStyle(ChatFormatting.RED), false);
            } else if (!waterTank.isEmpty()) {
                waterTank.setEmpty();
                player.displayClientMessage(
                        Component.literal("Water tank emptied.").withStyle(ChatFormatting.RED), false);
            }
            GTToolHelper.damageForToolClickReturn(held, 100L, player);
            setChanged();
            return InteractionResult.CONSUME;
        }

        return InteractionResult.PASS;
    }

    // ── HU acceptance (any face, from the burning box below) ──────────────────

    @Override
    public boolean isEnergyType(EnergyType energyType, @Nullable Direction side, boolean emitting) {
        return !emitting && energyType == GregTechTags.Energy.HU;
    }

    @Override
    public java.util.Collection<EnergyType> getEnergyTypes(@Nullable Direction side) {
        return List.of(GregTechTags.Energy.HU);
    }

    @Override
    public boolean isEnergyAcceptingFrom(EnergyType energyType, @Nullable Direction side, boolean theoretical) {
        return energyType == GregTechTags.Energy.HU;
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType energyType, @Nullable Direction side, boolean theoretical) {
        return false;
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType energyType, @Nullable Direction side) {
        return energyType == GregTechTags.Energy.HU ? spec.heatInputRecommended() : 0;
    }

    @Override
    public long getEnergySizeOutputRecommended(EnergyType energyType, @Nullable Direction side) {
        return 0;
    }

    @Override
    public long getEnergyOffered(EnergyType energyType, @Nullable Direction side, long size) {
        return 0;
    }

    @Override
    public long getEnergyDemanded(EnergyType energyType, @Nullable Direction side, long size) {
        if (energyType != GregTechTags.Energy.HU || size <= 0) return 0;
        return (Long.MAX_VALUE - heat.stored()) / size;
    }

    @Override
    public long doInject(EnergyType energyType, @Nullable Direction side, long size, long amount, boolean doInject) {
        if (energyType != GregTechTags.Energy.HU || amount <= 0 || size <= 0) return 0;
        connect();
        if (!canMutate()) return 0;
        long accepted = Math.min(amount, (Long.MAX_VALUE - heat.stored()) / size);
        if (doInject && accepted > 0) insertHeat(accepted * size, false);
        return accepted;
    }

    @Override
    public long getEnergyStored(EnergyType energyType, @Nullable Direction side) {
        return energyType == GregTechTags.Energy.HU ? heat.stored() : 0;
    }

    @Override
    public long getEnergyCapacity(EnergyType energyType, @Nullable Direction side) {
        return energyType == GregTechTags.Energy.HU ? spec.heatCapacity() : 0;
    }

    // ── Fluids: accept water from sides/bottom; steam is actively pushed ───────────────────────────────────

    private final GTFluidHandler fluids = new GTFluidHandler() {
        @Override
        public int getTanks() {
            return 2;
        }

        @Override
        public FluidAmount getFluidInTank(int tank) {
            return tank == 0 ? waterTank.getFluid() : steamTank.getFluid();
        }

        @Override
        public int getTankCapacity(int tank) {
            return (int) (tank == 0 ? waterTank.getCapacity() : steamTank.getCapacity());
        }

        @Override
        public boolean isFluidValid(int tank, FluidAmount stack) {
            return tank == 0 && isWater(stack.fluid());
        }

        @Override
        public int fill(FluidAmount resource, FluidAction action) {
            if (resource.isEmpty() || !isWater(resource.fluid())) return 0;
            return waterTank.fill(resource, action);
        }

        @Override
        public FluidAmount drain(FluidAmount resource, FluidAction action) {
            return FluidAmount.EMPTY;
        }

        @Override
        public FluidAmount drain(int maxDrain, FluidAction action) {
            return FluidAmount.EMPTY;
        }
    };

    private static boolean isWater(net.minecraft.world.level.material.Fluid fluid) {
        if (fluid == net.minecraft.world.level.material.Fluids.WATER) return true;
        var key = Mc.fluidId(fluid);
        return key != null
                && java.util.Set.of("ic2distilledwater", "watergeothermal", "ice")
                        .contains(key.getPath());
    }

    private final GTFluidHandler topFluids = new gregtech.engine.fluid.FluidPort(fluids, false, false);

    // ── NBT ──────────────────────────────────────────────────────────────────

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeMachine(tag, lookup);
        tag.putLong("gt.heat", heat.stored());
        tag.putInt("gt.cooldown", cooldown);
        tag.putShort("gt.efficiency", efficiency);
        tanks.write(tag, "gt.water", "gt.steam", lookup);
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readMachine(tag, lookup);
        heat.restore(tag.getLong("gt.heat"));
        cooldown = tag.contains("gt.cooldown") ? Math.max(0, Math.min(128, tag.getInt("gt.cooldown"))) : 128;
        if (tag.contains("gt.efficiency"))
            efficiency = (short) gregtech.content.machine.OriginalFunctionalTooltipData.boilerEfficiency(
                    tag.getShort("gt.efficiency"));
        else efficiency = 10000;
        tanks.read(tag, "gt.water", "gt.steam", lookup);
        efficiency = (short) Math.max(0, Math.min(10000, efficiency));
    }
}
