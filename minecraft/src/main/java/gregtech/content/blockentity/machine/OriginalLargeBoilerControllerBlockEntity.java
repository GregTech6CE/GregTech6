/* GregTech-6 Team / Gregorius Techneticies; LGPL-3.0-or-later. Source boiler tool and structure rules. */
package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.api.machine.BlockFace;
import gregtech.api.multiblock.StructurePorts;
import gregtech.bridge.platform.Mc;
import gregtech.content.block.machine.OriginalLargeBoilerControllerBlock;
import gregtech.content.blockentity.GTEnergyBlockEntity;
import gregtech.content.data.GregTechTags;
import gregtech.content.data.RegisteredFluids;
import gregtech.content.multiblock.AxialStructureTransform;
import gregtech.content.multiblock.LargeMachineLayouts;
import gregtech.content.multiblock.OriginalLargeBoilerParameters;
import gregtech.content.multiblock.OriginalLargeBoilerParameters.Variant;
import gregtech.content.multiblock.OriginalMultiblockOutputRules;
import gregtech.content.multiblock.OriginalMultiblockPortRules;
import gregtech.content.multiblock.SharedBoilerStructure;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTFluids;
import gregtech.content.transport.pipe.fluid.FluidNetworkSources;
import gregtech.engine.energy.BoilerRules;
import gregtech.engine.energy.BoilerSteamOutput;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.multiblock.MultiblockLayout;
import gregtech.engine.multiblock.MultiblockPortOwner;
import gregtech.engine.multiblock.PartBindings;
import gregtech.engine.multiblock.StructureOutput;
import gregtech.engine.multiblock.StructureOutputs;
import gregtech.engine.multiblock.tracking.CompiledPattern;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * GT6 MultiTileEntityLargeBoiler, for the five original numeric controller variants.
 * Their wall material and rated output are fixed by the placed controller item.
 */
public final class OriginalLargeBoilerControllerBlockEntity extends GTEnergyBlockEntity
        implements MultiblockPortOwner,
                gregtech.engine.multiblock.MultiblockToolTarget,
                gregtech.api.sensor.CompressionSensorSource,
                gregtech.api.machine.HeatHandler,
                gregtech.engine.multiblock.tracking.TrackedMultiblock {
    private final Variant variant;
    private final PartBindings<BlockPos, MultiblockLayout.Role> bindings = new PartBindings<>();
    private final gregtech.engine.multiblock.tracking.StructureDefinition.Declarative definition =
            gregtech.engine.multiblock.tracking.FixedStructures.declarative(this, this::structureCells, List.of());
    private final FluidTankGT water =
            new FluidTankGT(OriginalLargeBoilerParameters.WATER_CAPACITY).setOnChanged(this::setChanged);
    private final FluidTankGT steam;
    private long outputTick = Long.MIN_VALUE;
    private long steamFloor;
    private long heat;
    private int efficiency = 10_000;
    private int cooldown = 128;
    private int barometer;
    private boolean structureOkay;

    public OriginalLargeBoilerControllerBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.ORIGINAL_LARGE_BOILER.get(), pos, state);
        variant = ((OriginalLargeBoilerControllerBlock) state.getBlock()).variant();
        steam = new FluidTankGT(variant.steamCapacity()) {
            // Typed drains also reach this method after the tank has matched the fluid.
            @Override
            public FluidAmount drain(int amount, FluidAction action) {
                if (amount <= 0) return FluidAmount.EMPTY;
                return super.drain((int) Math.min(amount, steamAllowance(action.execute())), action);
            }
        }.setOnChanged(this::setChanged);
    }

    public Variant variant() {
        return variant;
    }

    public long storedHeat() {
        return heat;
    }

    // ── HeatHandler: input keeps the structure gate, output is a plain drain ────────────────

    @Override
    public long heatStored() {
        return heat;
    }

    @Override
    public long heatCapacity() {
        return variant.heatCapacity();
    }

    @Override
    public long temperatureK() {
        return gregtech.content.data.GregTechConstants.DEF_ENV_TEMP;
    }

    @Override
    public long insertHeat(long signedHU, boolean simulate) {
        if (signedHU == 0 || !isStructureOk()) return 0;
        if (signedHU > 0) {
            long accepted = heat < 0 ? signedHU : Math.min(signedHU, Long.MAX_VALUE - heat);
            if (!simulate && accepted > 0) {
                heat += accepted;
                cooldown = Math.max(cooldown, 32);
                setChanged();
            }
            return accepted;
        }
        if (signedHU == Long.MIN_VALUE) return 0;
        long removed = Math.min(Math.max(0, heat), -signedHU);
        if (!simulate && removed > 0) {
            heat -= removed;
            setChanged();
        }
        return -removed;
    }

    @Override
    public long extractHeat(long signedHU, boolean simulate) {
        if (signedHU == 0) return 0;
        if (signedHU > 0) {
            long removed = Math.min(Math.max(0, heat), signedHU);
            if (!simulate && removed > 0) {
                heat -= removed;
                setChanged();
            }
            return removed;
        }
        if (signedHU == Long.MIN_VALUE) return 0;
        return -insertHeat(-signedHU, simulate);
    }

    public long waterAmount() {
        return water.getAmount();
    }

    @Override
    public long gibblValue(BlockFace side) {
        return steam.getAmount();
    }

    @Override
    public long gibblMaximum(BlockFace side) {
        return steam.getCapacity();
    }

    public long steamAmount() {
        return steam.getAmount();
    }

    public int efficiency() {
        return efficiency;
    }

    public int barometerValue() {
        return barometer;
    }

    public GTFluidHandler directFluidHandler() {
        return controllerFluids;
    }

    /** Portable item payload: repair state only, never stored water, steam or heat. */
    public CompoundTag saveItemConfig() {
        var tag = new CompoundTag();
        tag.putInt("gt.efficiency", efficiency);
        return tag;
    }

    /** Legacy stacks can still carry live boiler state, so placement always rebuilds from empty tanks. */
    public void loadItemConfig(CompoundTag tag) {
        efficiency = tag.contains("gt.efficiency")
                ? gregtech.content.machine.OriginalFunctionalTooltipData.boilerEfficiency(tag.getInt("gt.efficiency"))
                : 10_000;
        heat = 0;
        cooldown = 128;
        barometer = 0;
        structureOkay = false;
        water.setEmpty();
        steam.setEmpty();
    }

    private Direction front() {
        return getBlockState().getValue(HorizontalDirectionalBlock.FACING);
    }

    private BlockPos bodyCentre() {
        return worldPosition.relative(front().getOpposite());
    }

    public gregtech.engine.multiblock.tracking.StructureDefinition.Declarative createStructureDefinition() {
        return definition;
    }

    private List<CompiledPattern.FixedCell> structureCells(Direction front) {
        var layout = SharedBoilerStructure.LAYOUT.cells();
        var cells = new ArrayList<CompiledPattern.FixedCell>(layout.size());
        for (var cell : layout) {
            // The controller occupies its own cell in the source layout and is skipped by the full scan.
            if (cell.right() == 0 && cell.up() == 0 && cell.back() == 0) continue;
            var role = MultiblockLayout.Role.valueOf(cell.role().name());
            int part = role == MultiblockLayout.Role.AIR
                    ? 0
                    : role == MultiblockLayout.Role.HEAT_INPUT ? 18101 : variant.denseWallId();
            boolean opening = (cell.up() == 2 && cell.right() == 0 && cell.back() == 1)
                    || (cell.up() == 1 && Math.abs(cell.right()) + Math.abs(cell.back() - 1) == 1);
            var ports = switch (role) {
                case FLUID_INPUT -> OriginalMultiblockPortRules.BOILER_WATER;
                case FLUID_OUTPUT -> OriginalMultiblockPortRules.BOILER_STEAM;
                default -> StructurePorts.DEFAULT;
            };
            var spec = new LargeMachineLayouts.Cell(
                    cell.right(), cell.up(), cell.back(), part, role, null, opening ? 1 : -1, List.of(), ports);
            var offset = AxialStructureTransform.at(BlockPos.ZERO, front, cell.right(), cell.up(), cell.back());
            cells.add(new CompiledPattern.FixedCell(offset.getX(), offset.getY(), offset.getZ(), spec));
        }
        return cells;
    }

    @Override
    public boolean applyStructure(gregtech.engine.multiblock.tracking.PatternMatch match) {
        return updateStructureBindings(match, true);
    }

    @Override
    public void applyIncompleteStructure(gregtech.engine.multiblock.tracking.PatternMatch match) {
        updateStructureBindings(match, false);
    }

    private boolean updateStructureBindings(gregtech.engine.multiblock.tracking.PatternMatch match, boolean complete) {
        if (level == null || isRemoved()) return false;
        var parts = new LinkedHashMap<BlockPos, MultiblockLayout.Role>();
        for (var fixed : match.fixedCells()) {
            var cell = fixed.cell();
            // A competing owner excludes this cell, as in the legacy scan; keep other valid tool ports.
            if (cell.role() != MultiblockLayout.Role.AIR
                    && level.getBlockEntity(fixed.pos()) instanceof MultiblockPortBlockEntity port
                    && port.canBind(worldPosition)) parts.put(fixed.pos(), cell.role());
            else if (cell.role() != MultiblockLayout.Role.AIR) complete = false;
        }
        var claimed = gregtech.engine.multiblock.tracking.StructureClaims.update(
                        this,
                        bindings,
                        parts,
                        position -> level.getBlockEntity(position) instanceof MultiblockPortBlockEntity port
                                && port.canBind(worldPosition),
                        (position, role) ->
                                ((MultiblockPortBlockEntity) level.getBlockEntity(position)).bind(worldPosition, role),
                        this::release)
                != gregtech.engine.multiblock.tracking.StructureClaims.Result.FAILED;
        return complete && claimed;
    }

    @Override
    public void releaseStructureClaims() {
        bindings.clear(this::release);
        gregtech.engine.multiblock.tracking.StructureClaims.cleared(this);
    }

    private boolean structureFormed;

    @Override
    public void structureFormedChanged(boolean formed) {
        structureFormed = formed;
    }

    @Override
    public void publishStructureState(boolean formed) {
        if (structureOkay != formed) {
            structureOkay = formed;
            syncToClient();
        }
    }

    private boolean structureOk() {
        return structureFormed;
    }

    @Override
    public boolean isStructureOk() {
        return gregtech.engine.multiblock.tracking.StructureTracking.query(this);
    }

    @Override
    public boolean containsToolPosition(BlockPos pos) {
        var centre = bodyCentre();
        return OriginalLargeBoilerParameters.contains(
                pos.getX() - centre.getX(), pos.getY() - centre.getY(), pos.getZ() - centre.getZ());
    }

    @Override
    public long useMultiblockTool(net.minecraft.world.item.context.UseOnContext context, List<Component> messages) {
        if (level == null || level.isClientSide || isRemoved() || !containsToolPosition(context.getClickedPos()))
            return 0;
        if (GTToolHelper.matchesTool(context.getItemInHand(), GTToolType.BUILDER_WAND)) {
            return gregtech.engine.multiblock.MultiblockTools.buildTracked(context, this);
        }
        if (GTToolHelper.matchesTool(context.getItemInHand(), GTToolType.MAGNIFYING_GLASS)) {
            messages.addAll(magnifyingGlassMessages());
            return gregtech.engine.multiblock.MultiblockToolRules.MAGNIFIER_COST;
        }
        return 0;
    }

    public List<Component> magnifyingGlassMessages() {
        boolean previous = structureOkay, formed = isStructureOk();
        if (!previous || !formed) {
            var messages = new java.util.ArrayList<Component>();
            messages.add(Component.literal(
                    gregtech.engine.multiblock.MultiblockToolRules.structureMessage(previous, formed)));
            if (!formed) gregtech.engine.multiblock.MultiblockTools.appendDiagnosis(this, messages);
            return List.copyOf(messages);
        }
        // This source override replaces the generic "formed already" line with boiler details.
        return List.of(
                Component.literal(OriginalLargeBoilerParameters.calcificationMessage(efficiency)),
                gregtech.engine.multiblock.MultiblockTools.tankContent(water, "WARNING: NO WATER!!!"));
    }

    private void release(BlockPos position) {
        if (level != null
                && level.hasChunkAt(position)
                && level.getBlockEntity(position) instanceof MultiblockPortBlockEntity port)
            port.release(worldPosition);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) gregtech.engine.multiblock.tracking.StructureTracking.attach(this);
    }

    @Override
    public void onChunkUnloaded() {
        gregtech.engine.multiblock.tracking.StructureTracking.onChunkUnloaded(this);
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        if (!gregtech.engine.multiblock.tracking.StructureTracking.unloading(this)) bindings.clear(this::release);
        gregtech.engine.multiblock.tracking.StructureTracking.onRemoved(this);
        super.setRemoved();
    }

    private boolean shellLoaded() {
        if (level == null) return false;
        var front = front();
        for (var cell : SharedBoilerStructure.LAYOUT.cells()) {
            var pos = AxialStructureTransform.at(worldPosition, front, cell.right(), cell.up(), cell.back());
            if (!level.hasChunkAt(pos)) return false;
        }
        return true;
    }

    public static void serverTick(
            Level level, BlockPos pos, BlockState state, OriginalLargeBoilerControllerBlockEntity boiler) {
        if (level.isClientSide || boiler.isRemoved() || level.getBlockEntity(pos) != boiler) return;
        boolean formed = boiler.structureOk();
        long before = boiler.steamAmount();
        boiler.boil();
        // GT6 cools its heat and steam buffers even after a wall is removed.
        boiler.coolDown();
        // A pump can run first. Production and cooldown change stock, not the allowance it left.
        if (boiler.outputTick == level.getGameTime())
            boiler.steamFloor =
                    Math.max(boiler.variant.steamCapacity() / 2, boiler.steamFloor + (boiler.steamAmount() - before));
        if (!formed || !boiler.pushSteam()) boiler.checkPressure(formed);
    }

    private void checkPressure(boolean formed) {
        // The source samples after boiling, cooling and output, even with an incomplete shell.
        int pressure = gregtech.content.energy.BoilerHazards.pressure(steam.getAmount(), variant.steamCapacity());
        if (pressure != barometer) {
            barometer = pressure;
            syncToClient();
        }
        if ((!formed && shellLoaded() && pressure > 4)
                || heat > variant.heatCapacity()
                || steam.getAmount() >= variant.steamCapacity()) explode();
    }

    private void boil() {
        if (heat < BoilerRules.HU_PER_WATER || water.isEmpty() || level == null) return;
        var steamFluid = GTFluids.still("Steam");
        if (steamFluid == null || !GTFluids.isPresent(steamFluid)) return;
        // Source GT6 caps conversions by total steam capacity / 2560, not output space.
        long conversions =
                Math.min(variant.steamCapacity() / 2560, Math.min(heat / BoilerRules.HU_PER_WATER, water.getAmount()));
        if (conversions <= 0) return;
        water.remove(conversions);
        if (efficiency > 5000 && !water.isEmpty() && !isDistilledWater() && level.random.nextInt(10) == 0)
            efficiency = (int) Math.max(5000, efficiency - conversions);
        long produced = conversions * BoilerRules.STEAM_PER_WATER * efficiency / 10_000L;
        steam.setFluid(FluidAmount.of(steamFluid.get(), 1), steam.getAmount() + produced);
        heat -= conversions * BoilerRules.HU_PER_WATER;
        cooldown = 128;
        setChanged();
    }

    private boolean isDistilledWater() {
        var distilled = GTFluids.still("DistW");
        return distilled != null
                && GTFluids.isPresent(distilled)
                && !water.isEmpty()
                && water.getFluid().fluid().isSame(distilled.get());
    }

    private void coolDown() {
        if (cooldown-- > 0) return;
        cooldown = 0;
        heat = Math.max(0, heat - variant.steamOutput() * 32);
        steam.remove(variant.steamOutput() * 64);
        if (heat == 0) cooldown = 128;
        setChanged();
    }

    /** One stock floor accounts for direct output, port drains and net network withdrawals after refunds. */
    private long steamAllowance(boolean commit) {
        long now = level.getGameTime();
        long stored = steam.getAmount();
        if (outputTick == now) return Math.max(0, stored - steamFloor);
        long offered = BoilerSteamOutput.offered(stored, variant.steamCapacity(), variant.steamOutput());
        if (commit && offered > 0) {
            outputTick = now;
            steamFloor = stored - offered;
        }
        return offered;
    }

    /** The source pushes to one top and four side openings only above half pressure. */
    private boolean pushSteam() {
        long budget = steamAllowance(true);
        if (budget <= 0) return false;
        var direct = new ArrayList<StructureOutput>();
        var pipes = new ArrayList<StructureOutputs.Outlet>();
        for (var output : OriginalMultiblockOutputRules.BOILER_STEAM) {
            var outlet = StructureOutputs.resolve(this, output);
            if (outlet == null) continue;
            if (FluidNetworkSources.isTarget(level.getBlockEntity(outlet.target()))) pipes.add(outlet);
            else if (gregtech.bridge.capability.BlockCapabilities.fluidHandler(
                            level, outlet.target(), outlet.receiver())
                    != null) direct.add(output);
        }
        // Reserve a share for every outlet. All pipes together may spend what is still available.
        int count = direct.size() + pipes.size();
        for (var target : direct) {
            int offer = FluidTankGT.bindInt(steamAllowance(false) / count);
            StructureOutputs.fluid(this, target, 0, steam, offer);
            count--;
        }
        boolean deferred = false;
        int remaining = FluidTankGT.bindInt(steamAllowance(false));
        for (var outlet : pipes) deferred |= StructureOutputs.offerNetwork(this, outlet, 0, steam, remaining);
        if (deferred) {
            FluidNetworkSources.afterRouting(this, () -> {
                useSpareAllowance(direct);
                checkPressure(true);
            });
        } else useSpareAllowance(direct);
        return deferred;
    }

    private void useSpareAllowance(List<StructureOutput> direct) {
        for (var target : direct) {
            long remaining = steamAllowance(false);
            if (remaining <= 0) break;
            StructureOutputs.fluid(this, target, 0, steam, FluidTankGT.bindInt(remaining));
        }
    }

    /** No heat survives destruction. The source's pressure-dependent blast scales with steam. */
    public void explode() {
        if (level == null || level.isClientSide || isRemoved()) return;
        float power = (float) (2 + Math.max(1, Math.sqrt(steam.getAmount()) / 1000.0));
        level.removeBlock(worldPosition, false);
        level.explode(
                null,
                worldPosition.getX() + .5,
                worldPosition.getY() + .5,
                worldPosition.getZ() + .5,
                power,
                Level.ExplosionInteraction.BLOCK);
    }

    public InteractionResult onToolUse(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (GTToolHelper.matchesTool(held, GTToolType.MAGNIFYING_GLASS)
                || GTToolHelper.matchesTool(held, GTToolType.BUILDER_WAND)) {
            if (level.isClientSide) return InteractionResult.SUCCESS;
            return gregtech.engine.multiblock.MultiblockTools.use(new net.minecraft.world.item.context.UseOnContext(
                    player,
                    hand,
                    new net.minecraft.world.phys.BlockHitResult(
                            net.minecraft.world.phys.Vec3.atCenterOf(worldPosition), front(), worldPosition, false)));
        }
        if (GTToolHelper.matchesTool(held, GTToolType.PLUNGER)) {
            if (!level.isClientSide) {
                if (!water.isEmpty()) water.setEmpty();
                else steam.setEmpty();
                GTToolHelper.damageForToolClickReturn(held, 100L, player);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (GTToolHelper.matchesTool(held, GTToolType.CHISEL) && efficiency < 10_000) {
            if (!level.isClientSide) {
                if (barometer > 15) explode();
                else {
                    long hot = heat + steam.getAmount() / 2;
                    int repaired = 10_000 - efficiency;
                    efficiency = 10_000;
                    steam.setEmpty();
                    heat = 0;
                    if (hot > 2000) player.hurt(player.damageSources().inFire(), hot / 2000f);
                    GTToolHelper.damageForToolClickReturn(held, repaired, player);
                    setChanged();
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        var heldId = Mc.itemId(held.getItem());
        if (heldId != null
                && heldId.getNamespace().equals(gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE)
                && heldId.getPath().equals("quicksilver_thermometer")) {
            if (!level.isClientSide)
                player.displayClientMessage(
                        Component.translatable("message.gt6ce.large_boiler.heat", heat, variant.heatCapacity()), false);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }

    @Override
    public boolean isEnergyType(EnergyType type, @Nullable Direction side, boolean emitting) {
        return !emitting && type == GregTechTags.Energy.HU;
    }

    @Override
    public Collection<EnergyType> getEnergyTypes(@Nullable Direction side) {
        return List.of(GregTechTags.Energy.HU);
    }

    @Override
    public boolean isEnergyAcceptingFrom(EnergyType type, @Nullable Direction side, boolean theoretical) {
        return type == GregTechTags.Energy.HU && (theoretical || isStructureOk());
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType type, @Nullable Direction side, boolean theoretical) {
        return false;
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType type, @Nullable Direction side) {
        return type == GregTechTags.Energy.HU ? variant.heatInputRecommended() : 0;
    }

    @Override
    public long getEnergySizeInputMin(EnergyType type, @Nullable Direction side) {
        return type == GregTechTags.Energy.HU ? 1 : 0;
    }

    @Override
    public long getEnergySizeInputMax(EnergyType type, @Nullable Direction side) {
        return type == GregTechTags.Energy.HU ? Long.MAX_VALUE : 0;
    }

    @Override
    public long getEnergySizeOutputRecommended(EnergyType type, @Nullable Direction side) {
        return 0;
    }

    @Override
    public long getEnergyOffered(EnergyType type, @Nullable Direction side, long size) {
        return 0;
    }

    @Override
    public long getEnergyDemanded(EnergyType type, @Nullable Direction side, long size) {
        return type == GregTechTags.Energy.HU && size > 0 ? variant.heatInputRecommended() : 0;
    }

    @Override
    public long getEnergyStored(EnergyType type, @Nullable Direction side) {
        return type == GregTechTags.Energy.HU ? heat : 0;
    }

    @Override
    public long getEnergyCapacity(EnergyType type, @Nullable Direction side) {
        return type == GregTechTags.Energy.HU ? variant.heatCapacity() : 0;
    }

    @Override
    public long doInject(EnergyType type, @Nullable Direction side, long size, long amount, boolean execute) {
        return injectHeat(type, size, amount, execute);
    }

    private long injectHeat(EnergyType type, long size, long amount, boolean execute) {
        if (type != GregTechTags.Energy.HU || size <= 0 || amount <= 0 || !isStructureOk()) return 0;
        long accepted = Math.min(amount, (Long.MAX_VALUE - heat) / size);
        if (accepted > 0 && execute) {
            heat += accepted * size;
            cooldown = Math.max(cooldown, 32);
            setChanged();
        }
        return accepted;
    }

    @Override
    public Collection<EnergyType> portEnergyTypes(MultiblockLayout.Role role) {
        return role == MultiblockLayout.Role.HEAT_INPUT ? List.of(GregTechTags.Energy.HU) : List.of();
    }

    @Override
    public long portEnergyInputRecommended(MultiblockLayout.Role role, EnergyType type) {
        return role == MultiblockLayout.Role.HEAT_INPUT && type == GregTechTags.Energy.HU
                ? variant.heatInputRecommended()
                : 0;
    }

    @Override
    public long portEnergyInputMin(MultiblockLayout.Role role, EnergyType type) {
        return portEnergyTypes(role).contains(type) ? 1 : 0;
    }

    @Override
    public long portEnergyInputMax(MultiblockLayout.Role role, EnergyType type) {
        return portEnergyTypes(role).contains(type) ? Long.MAX_VALUE : 0;
    }

    @Override
    public long portEnergyDemanded(MultiblockLayout.Role role, EnergyType type, long size) {
        return portEnergyTypes(role).contains(type) && size > 0 ? variant.heatInputRecommended() : 0;
    }

    @Override
    public long portEnergyStored(MultiblockLayout.Role role, EnergyType type) {
        return portEnergyTypes(role).contains(type) ? heat : 0;
    }

    @Override
    public long portEnergyCapacity(MultiblockLayout.Role role, EnergyType type) {
        return portEnergyTypes(role).contains(type) ? variant.heatCapacity() : 0;
    }

    @Override
    public long injectPortEnergy(MultiblockLayout.Role role, EnergyType type, long size, long amount, boolean execute) {
        return role == MultiblockLayout.Role.HEAT_INPUT ? injectHeat(type, size, amount, execute) : 0;
    }

    private static boolean boilerWater(FluidAmount stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (stack.fluid().is(FluidTags.WATER)) return true;
        var entry = GTFluids.entryForFluid(stack.fluid());
        if (entry != null) return entry.hasFlag(RegisteredFluids.FluidFlags.WATER);
        var id = Mc.fluidId(stack.fluid());
        return id != null && id.getPath().endsWith("water");
    }

    private final GTFluidHandler controllerFluids = new GTFluidHandler() {
        @Override
        public int getTanks() {
            return 2;
        }

        @Override
        public FluidAmount getFluidInTank(int tank) {
            return tank == 0 ? water.getFluid() : tank == 1 ? steam.getFluid() : FluidAmount.EMPTY;
        }

        @Override
        public int getTankCapacity(int tank) {
            return tank == 0 ? water.getCapacity() : tank == 1 ? steam.getCapacity() : 0;
        }

        @Override
        public boolean isFluidValid(int tank, FluidAmount stack) {
            return tank == 0 && boilerWater(stack);
        }

        @Override
        public int fill(FluidAmount stack, FluidAction action) {
            return isStructureOk() && boilerWater(stack) ? water.fill(stack, action) : 0;
        }

        @Override
        public FluidAmount drain(FluidAmount stack, FluidAction action) {
            return isStructureOk() ? steam.drain(stack, action) : FluidAmount.EMPTY;
        }

        @Override
        public FluidAmount drain(int amount, FluidAction action) {
            return isStructureOk() ? steam.drain(amount, action) : FluidAmount.EMPTY;
        }
    };

    private GTFluidHandler port(boolean input) {
        return new GTFluidHandler() {
            @Override
            public int getTanks() {
                return 1;
            }

            @Override
            public FluidAmount getFluidInTank(int tank) {
                return tank == 0 ? (input ? water : steam).getFluid() : FluidAmount.EMPTY;
            }

            @Override
            public int getTankCapacity(int tank) {
                return tank == 0 ? (input ? water : steam).getCapacity() : 0;
            }

            @Override
            public boolean isFluidValid(int tank, FluidAmount stack) {
                return input && tank == 0 && boilerWater(stack);
            }

            @Override
            public int fill(FluidAmount stack, FluidAction action) {
                return input && isStructureOk() && boilerWater(stack) ? water.fill(stack, action) : 0;
            }

            @Override
            public FluidAmount drain(FluidAmount stack, FluidAction action) {
                return !input && isStructureOk() ? steam.drain(stack, action) : FluidAmount.EMPTY;
            }

            @Override
            public FluidAmount drain(int amount, FluidAction action) {
                return !input && isStructureOk() ? steam.drain(amount, action) : FluidAmount.EMPTY;
            }
        };
    }

    private final GTFluidHandler waterPort = port(true);
    private final GTFluidHandler steamPort = port(false);

    @Override
    public GTFluidHandler portFluids(MultiblockLayout.Role role) {
        return role == MultiblockLayout.Role.FLUID_INPUT
                ? waterPort
                : role == MultiblockLayout.Role.FLUID_OUTPUT ? steamPort : null;
    }

    @Override
    protected @Nullable GTFluidHandler getFluidCapability(@Nullable Direction side) {
        return controllerFluids;
    }

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        tag.putLong("gt.heat", heat);
        tag.putInt("gt.cooldown", cooldown);
        tag.putInt("gt.efficiency", efficiency);
        tag.putInt("gt.barometer", barometer);
        tag.putBoolean("gt.state.str", structureOkay);
        CompoundTag waterTag = new CompoundTag();
        water.writeToNBT(waterTag, lookup);
        tag.put("gt.water", waterTag);
        CompoundTag steamTag = new CompoundTag();
        steam.writeToNBT(steamTag, lookup);
        tag.put("gt.steam", steamTag);
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        heat = Math.max(0, tag.getLong("gt.heat"));
        structureOkay = tag.getBoolean("gt.state.str");
        cooldown = tag.contains("gt.cooldown") ? Math.max(0, Math.min(128, tag.getInt("gt.cooldown"))) : 128;
        efficiency = tag.contains("gt.efficiency")
                ? gregtech.content.machine.OriginalFunctionalTooltipData.boilerEfficiency(tag.getInt("gt.efficiency"))
                : 10_000;
        if (tag.contains("gt.water")) water.readFromNBT(tag.getCompound("gt.water"), lookup);
        if (tag.contains("gt.steam")) steam.readFromNBT(tag.getCompound("gt.steam"), lookup);
        water.setCapacity(OriginalLargeBoilerParameters.WATER_CAPACITY);
        steam.setCapacity(variant.steamCapacity());
        barometer = gregtech.content.energy.BoilerHazards.pressure(steam.getAmount(), variant.steamCapacity());
    }
}
