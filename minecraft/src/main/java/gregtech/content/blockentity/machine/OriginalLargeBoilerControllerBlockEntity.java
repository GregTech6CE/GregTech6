/* GregTech-6 Team / Gregorius Techneticies; LGPL-3.0-or-later. Source boiler tool and structure rules. */
package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.api.machine.BlockFace;
import gregtech.api.multiblock.StructurePorts;
import gregtech.bridge.platform.Mc;
import gregtech.content.block.machine.OriginalLargeBoilerControllerBlock;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.content.cover.CoverDrops;
import gregtech.content.data.GregTechTags;
import gregtech.content.data.RegisteredFluids;
import gregtech.content.multiblock.AxialStructureTransform;
import gregtech.content.multiblock.LargeMachineLayouts;
import gregtech.content.multiblock.OriginalLargeBoilerParameters;
import gregtech.content.multiblock.OriginalLargeBoilerParameters.Variant;
import gregtech.content.multiblock.OriginalMultiblockPortRules;
import gregtech.content.multiblock.SharedBoilerStructure;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTFluids;
import gregtech.engine.energy.BoilerRules;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.machine.HeatBuffer;
import gregtech.engine.multiblock.MultiblockLayout;
import gregtech.engine.multiblock.MultiblockPortOwner;
import gregtech.engine.multiblock.tracking.CompiledPattern;
import gregtech.engine.multiblock.tracking.PatternMatch;
import gregtech.engine.multiblock.tracking.StructureDefinition.ClaimPolicy;
import gregtech.engine.multiblock.tracking.StructureLink;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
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
public final class OriginalLargeBoilerControllerBlockEntity extends MachineBlockEntity
        implements WithMachineEnergy,
                CoverDrops.Machine,
                MultiblockPortOwner,
                gregtech.engine.multiblock.MultiblockToolTarget,
                gregtech.api.sensor.CompressionSensorSource,
                gregtech.api.machine.HeatHandler,
                TrackedMultiblock {
    private final Variant variant;
    private final StructureLink structure = installStructure(this);
    private final gregtech.engine.multiblock.tracking.StructureDefinition.Declarative definition =
            gregtech.engine.multiblock.tracking.FixedStructures.declarative(this, this::structureCells, List.of());
    private final ProcessTanks tanks;
    private final FluidTankGT water, steam;
    private final HeatBuffer heat = new HeatBuffer(context);
    private int efficiency = 10_000;
    private int cooldown = 128;
    private int barometer;
    private boolean structureOkay;

    public OriginalLargeBoilerControllerBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.ORIGINAL_LARGE_BOILER.get(), pos, state, StateFormat.FLAT);
        variant = ((OriginalLargeBoilerControllerBlock) state.getBlock()).variant();
        tanks = new ProcessTanks(context, OriginalLargeBoilerParameters.WATER_CAPACITY, variant.steamCapacity());
        water = tanks.input;
        steam = tanks.output;
        exposeFluids(side -> controllerFluids);
    }

    public Variant variant() {
        return variant;
    }

    public long storedHeat() {
        return heat.stored();
    }

    // ── HeatHandler: input keeps the structure gate, output is a plain drain ────────────────

    @Override
    public long heatStored() {
        return heat.stored();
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
        connect();
        long accepted = heat.insert(signedHU, simulate);
        if (!simulate && accepted > 0) cooldown = Math.max(cooldown, 32);
        return accepted;
    }

    @Override
    public long extractHeat(long signedHU, boolean simulate) {
        if (signedHU == Long.MIN_VALUE) return 0;
        if (signedHU < 0) return -insertHeat(-signedHU, simulate);
        connect();
        return heat.extract(signedHU, simulate);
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
        heat.restore(0);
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
    public boolean applyStructure(PatternMatch match) {
        return structure.bind(match, ClaimPolicy.PER_CELL);
    }

    @Override
    public void applyIncompleteStructure(PatternMatch match) {
        structure.bindForTools(match);
    }

    @Override
    public void releaseStructureClaims() {
        structure.releaseClaims();
    }

    @Override
    public void structureFormedChanged(boolean formed) {
        if (structureOkay != formed) {
            structureOkay = formed;
            syncMachineToClient();
        }
    }

    @Override
    public boolean isStructureOk() {
        return structure.formed();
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

    private boolean shellLoaded() {
        if (level == null) return false;
        var front = front();
        for (var cell : SharedBoilerStructure.LAYOUT.cells()) {
            var pos = AxialStructureTransform.at(worldPosition, front, cell.right(), cell.up(), cell.back());
            if (!level.hasChunkAt(pos)) return false;
        }
        return true;
    }

    @Override
    protected void tickServer(ServerLevel level) {
        boolean formed = isStructureOk();
        boil();
        // GT6 cools its heat and steam buffers even after a wall is removed.
        coolDown();
        if (formed) {
            pushSteam();
            if (!canMutate()) return;
        }
        // The source samples after boiling, cooling and output, even with an incomplete shell.
        int pressure = gregtech.content.energy.BoilerHazards.pressure(steam.getAmount(), variant.steamCapacity());
        if (pressure != barometer) {
            barometer = pressure;
            syncMachineToClient();
        }
        if ((!formed && shellLoaded() && pressure > 4)
                || heat.stored() > variant.heatCapacity()
                || steam.getAmount() >= variant.steamCapacity()) explode();
    }

    private void boil() {
        if (heat.stored() < BoilerRules.HU_PER_WATER || water.isEmpty() || level == null) return;
        var steamFluid = GTFluids.still("Steam");
        if (steamFluid == null || !GTFluids.isPresent(steamFluid)) return;
        // Source GT6 caps conversions by total steam capacity / 2560, not output space.
        long conversions = Math.min(
                variant.steamCapacity() / 2560, Math.min(heat.stored() / BoilerRules.HU_PER_WATER, water.getAmount()));
        if (conversions <= 0) return;
        water.remove(conversions);
        if (efficiency > 5000 && !water.isEmpty() && !isDistilledWater() && level.random.nextInt(10) == 0)
            efficiency = (int) Math.max(5000, efficiency - conversions);
        long produced = conversions * BoilerRules.STEAM_PER_WATER * efficiency / 10_000L;
        steam.setFluid(FluidAmount.of(steamFluid.get(), 1), steam.getAmount() + produced);
        heat.extract(conversions * BoilerRules.HU_PER_WATER, false);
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
        heat.extract(variant.steamOutput() * 32, false);
        steam.remove(variant.steamOutput() * 64);
        if (heat.stored() == 0) cooldown = 128;
        setChanged();
    }

    /** The source pushes to one top and four side openings only above half pressure. */
    private void pushSteam() {
        if (level == null || steam.getAmount() <= variant.steamCapacity() / 2) return;
        long excess = steam.getAmount() - variant.steamCapacity() / 2;
        long rate = excess > variant.steamCapacity() / 4 ? variant.steamOutput() * 2 : variant.steamOutput();
        long budget = Math.min(rate, excess);
        var targets = gregtech.content.multiblock.OriginalMultiblockOutputRules.BOILER_STEAM.stream()
                .filter(output -> gregtech.engine.multiblock.StructureOutputs.fluidTarget(this, output) != null)
                .toList();
        if (targets.isEmpty()) return;
        // Divide evenly, then use spare allowance where a receiver fills less than its share.
        long remaining = budget;
        int count = targets.size();
        for (var target : targets) {
            int offer = (int) Math.min(Integer.MAX_VALUE, remaining / count);
            remaining -= moveSteam(target, offer);
            if (!canMutate()) return;
            count--;
        }
        if (remaining > 0)
            for (var target : targets) {
                int offer = (int) Math.min(Integer.MAX_VALUE, remaining);
                remaining -= moveSteam(target, offer);
                if (remaining <= 0 || !canMutate()) break;
            }
    }

    private int moveSteam(gregtech.engine.multiblock.StructureOutput output, int offered) {
        return tanks.pushStructure(this, output, 0, offered);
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
                if (!tanks.allowed(GTFluidHandler.FluidAction.EXECUTE)) return InteractionResult.PASS;
                if (!water.isEmpty()) water.setEmpty();
                else steam.setEmpty();
                GTToolHelper.damageForToolClickReturn(held, 100L, player);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (GTToolHelper.matchesTool(held, GTToolType.CHISEL) && efficiency < 10_000) {
            if (!level.isClientSide) {
                if (!tanks.allowed(GTFluidHandler.FluidAction.EXECUTE)) return InteractionResult.PASS;
                if (barometer > 15) explode();
                else {
                    long hot = heat.stored() + steam.getAmount() / 2;
                    int repaired = 10_000 - efficiency;
                    efficiency = 10_000;
                    steam.setEmpty();
                    heat.restore(0);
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
                        Component.translatable(
                                "message.gt6ce.large_boiler.heat", heat.stored(), variant.heatCapacity()),
                        false);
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
    public long getEnergyDemanded(EnergyType type, @Nullable Direction side, long size) {
        return type == GregTechTags.Energy.HU && size > 0 ? variant.heatInputRecommended() : 0;
    }

    @Override
    public long getEnergyStored(EnergyType type, @Nullable Direction side) {
        return type == GregTechTags.Energy.HU ? heat.stored() : 0;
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
        if (type != GregTechTags.Energy.HU || size <= 0 || amount <= 0) return 0;
        long packets = Math.min(amount, (Long.MAX_VALUE - heat.stored()) / size);
        return insertHeat(packets * size, !execute) / size;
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
        return portEnergyTypes(role).contains(type) ? heat.stored() : 0;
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
            return tanks.allowed(action) && isStructureOk() && boilerWater(stack) ? water.fill(stack, action) : 0;
        }

        @Override
        public FluidAmount drain(FluidAmount stack, FluidAction action) {
            return tanks.allowed(action) && isStructureOk() ? steam.drain(stack, action) : FluidAmount.EMPTY;
        }

        @Override
        public FluidAmount drain(int amount, FluidAction action) {
            return tanks.allowed(action) && isStructureOk() ? steam.drain(amount, action) : FluidAmount.EMPTY;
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
                return input ? controllerFluids.fill(stack, action) : 0;
            }

            @Override
            public FluidAmount drain(FluidAmount stack, FluidAction action) {
                return input ? FluidAmount.EMPTY : controllerFluids.drain(stack, action);
            }

            @Override
            public FluidAmount drain(int amount, FluidAction action) {
                return input ? FluidAmount.EMPTY : controllerFluids.drain(amount, action);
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
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeMachine(tag, lookup);
        tag.putLong("gt.heat", heat.stored());
        tag.putInt("gt.cooldown", cooldown);
        tag.putInt("gt.efficiency", efficiency);
        tag.putInt("gt.barometer", barometer);
        tag.putBoolean("gt.state.str", structureOkay);
        tanks.write(tag, "gt.water", "gt.steam", lookup);
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readMachine(tag, lookup);
        heat.restore(tag.getLong("gt.heat"));
        structureOkay = tag.getBoolean("gt.state.str");
        cooldown = tag.contains("gt.cooldown") ? Math.max(0, Math.min(128, tag.getInt("gt.cooldown"))) : 128;
        efficiency = tag.contains("gt.efficiency")
                ? gregtech.content.machine.OriginalFunctionalTooltipData.boilerEfficiency(tag.getInt("gt.efficiency"))
                : 10_000;
        tanks.read(tag, "gt.water", "gt.steam", lookup);
        barometer = gregtech.content.energy.BoilerHazards.pressure(steam.getAmount(), variant.steamCapacity());
    }
}
