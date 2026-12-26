/* GregTech-6 Team / Gregorius Techneticies; LGPL-3.0-or-later.
 * Source LargeHeatExchanger settings, fluid storage and eight-outlet cycle. */
package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.content.cover.CoverDrops;
import gregtech.content.data.*;
import gregtech.content.registry.*;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.fluid.HeatExchangerData;
import gregtech.engine.machine.HeatBuffer;
import gregtech.engine.multiblock.*;
import gregtech.engine.multiblock.HeatExchangerRules;
import gregtech.engine.multiblock.tracking.PatternMatch;
import gregtech.engine.multiblock.tracking.StructureDefinition.ClaimPolicy;
import gregtech.engine.multiblock.tracking.StructureLink;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** Original two-layer heat exchanger, hot-fluid recipes and eight upward heat outlets. */
public class LargeHeatExchangerControllerBlockEntity extends MachineBlockEntity
        implements WithMachineEnergy,
                CoverDrops.Machine,
                MultiblockPortOwner,
                MultiblockToolTarget,
                GTFluidHandler,
                gregtech.api.machine.HeatHandler,
                gregtech.engine.fluid.FluidToolTarget,
                gregtech.api.platform.machine.MachineControl.Provider,
                TrackedMultiblock {
    public static final int RATE = gregtech.content.multiblock.OriginalGeneratorParameters.HEAT_EXCHANGER_RATE;
    private final HeatBuffer heat = parts.add(HeatBuffer.KEY, HeatBuffer::new);
    private long activityHistory;
    private boolean active, structureOkay;
    private HeatExchangerRules.Settings settings = HeatExchangerRules.DEFAULTS;
    private Recipe lastRecipe;
    private final StructureLink structure = installStructure(this);
    private final gregtech.engine.multiblock.tracking.StructureDefinition.Declarative definition =
            gregtech.engine.multiblock.tracking.FixedStructures.declarative(this, this::structureCells, List.of());
    private final ProcessTanks tanks =
            parts.add(ProcessTanks.KEY, context -> new ProcessTanks(context, settings.inputCapacity(), Long.MAX_VALUE));
    private final FluidTankGT hot = tanks.input, cold = tanks.output;
    private final ProcessTanks.Ports ports =
            tanks.ports(stack -> recipes() != null && recipes().containsInput(stack));

    @Override
    public GTFluidHandler fluidToolHandler(Direction side, boolean filling) {
        connect();
        return canRead() ? ports.tool(filling) : null;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        // Older port saves had horizontal fronts. Original GT6 accepts only SIDE_BOTTOM.
        var facing = gregtech.content.block.machine.LargeHeatExchangerControllerBlock.FACING;
        if (level != null && !level.isClientSide && getBlockState().getValue(facing) != Direction.DOWN)
            level.setBlock(worldPosition, getBlockState().setValue(facing, Direction.DOWN), 3);
    }

    public HeatExchangerRules.Settings settings() {
        return settings;
    }

    // ── HeatHandler: buffered heat is not gated on the shell, matching the source tick ──────

    @Override
    public long heatStored() {
        return heat.stored();
    }

    @Override
    public long heatCapacity() {
        return settings.bufferTarget();
    }

    @Override
    public long temperatureK() {
        return gregtech.content.data.GregTechConstants.DEF_ENV_TEMP;
    }

    @Override
    public long insertHeat(long signedHU, boolean simulate) {
        connect();
        return heat.insert(signedHU, simulate);
    }

    @Override
    public long extractHeat(long signedHU, boolean simulate) {
        connect();
        return heat.extract(signedHU, simulate);
    }

    public long tankAmount(int index) {
        return index == 0 ? hot.getAmount() : index == 1 ? cold.getAmount() : 0;
    }

    public long tankCapacity(int index) {
        return index == 0 ? hot.capacity() : index == 1 ? cold.capacity() : 0;
    }

    public boolean isActive() {
        return active;
    }

    private RecipeMap recipes() {
        return RecipeMap.RECIPE_MAPS.get(settings.fuelMap());
    }

    private final gregtech.api.platform.machine.MachineControl control =
            new gregtech.api.platform.machine.MachineControl() {

                public boolean available() {
                    return !isRemoved() && (level == null || canRead());
                }

                public boolean supportsSwitch() {
                    return false;
                }

                public boolean supportsProgress() {
                    return false;
                }

                public boolean enabled() {
                    return true;
                }

                public boolean setEnabled(boolean value) {
                    return true;
                }

                public boolean running() {
                    return active;
                }

                public boolean active() {
                    return active;
                }

                public long progress() {
                    return 0;
                }

                public long progressMax() {
                    return 0;
                }
            };

    @Override
    public gregtech.api.platform.machine.MachineControl machineControl(Direction side) {
        connect();
        return control;
    }

    public LargeHeatExchangerControllerBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.LARGE_HEAT_EXCHANGER.get(), pos, state, StateFormat.FLAT);
        exposeFluids(side -> ports);
    }

    public gregtech.engine.multiblock.tracking.StructureDefinition.Declarative createStructureDefinition() {
        return definition;
    }

    private List<gregtech.engine.multiblock.tracking.CompiledPattern.FixedCell> structureCells(Direction front) {
        // The exchanger shell is world-axis aligned; its facing is fixed to DOWN.
        var defs = gregtech.content.multiblock.SharedHeatExchangerStructure.CELLS;
        var cells = new ArrayList<gregtech.engine.multiblock.tracking.CompiledPattern.FixedCell>(defs.size());
        for (var cell : defs) {
            var role = MultiblockLayout.Role.valueOf(cell.role().name());
            var spec = new gregtech.content.multiblock.LargeMachineLayouts.Cell(
                    cell.right(), cell.up(), cell.back(), cell.part(), role);
            cells.add(new gregtech.engine.multiblock.tracking.CompiledPattern.FixedCell(
                    cell.right(), cell.up(), cell.back(), spec));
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
        return gregtech.content.multiblock.SharedHeatExchangerStructure.contains(
                pos.getX() - worldPosition.getX(),
                pos.getY() - worldPosition.getY(),
                pos.getZ() - worldPosition.getZ());
    }

    @Override
    public long useMultiblockTool(
            net.minecraft.world.item.context.UseOnContext context,
            List<net.minecraft.network.chat.Component> messages) {
        if (level == null || level.isClientSide || isRemoved() || !containsToolPosition(context.getClickedPos()))
            return 0;
        if (gregtech.engine.tool.GTToolHelper.matchesTool(
                context.getItemInHand(), gregtech.engine.tool.GTToolType.BUILDER_WAND)) {
            return gregtech.engine.multiblock.MultiblockTools.buildTracked(context, this);
        }
        if (gregtech.engine.tool.GTToolHelper.matchesTool(
                context.getItemInHand(), gregtech.engine.tool.GTToolType.MAGNIFYING_GLASS)) {
            messages.addAll(magnifyingGlassMessages());
            return MultiblockToolRules.MAGNIFIER_COST;
        }
        return 0;
    }

    public List<net.minecraft.network.chat.Component> magnifyingGlassMessages() {
        boolean previous = structureOkay, formed = isStructureOk();
        var messages = new ArrayList<net.minecraft.network.chat.Component>();
        messages.add(
                net.minecraft.network.chat.Component.literal(MultiblockToolRules.structureMessage(previous, formed)));
        if (!formed) MultiblockTools.appendDiagnosis(this, messages);
        if (previous && formed) TankInspection.append(hot, cold, messages::add);
        return List.copyOf(messages);
    }

    @Override
    protected void tickServer(ServerLevel level) {
        long previousHeat = heat.stored(), previousHistory = activityHistory;
        boolean previousActive = active;
        // The source checks/binds its shell but does not gate buffered heat or fuel on the result.
        long perOutlet = HeatExchangerRules.perOutlet(settings.rate(), heat.stored());
        if (perOutlet > 0) {
            heat.extract(perOutlet * 8, false);
            var emitted = settings.energyType();
            if (emitted != null)
                for (var output : gregtech.content.multiblock.OriginalMultiblockOutputRules.HEAT_EXCHANGER_ENERGY) {
                    gregtech.engine.multiblock.StructureOutputs.energy(this, output, emitted, 1, perOutlet);
                    if (!canMutate()) return;
                }
            setChanged();
        }
        if (heat.stored() < settings.bufferTarget()) {
            active = false;
            if (cold.getAmount() < settings.outputBackpressure()) burnFuel();
        }
        if (heat.stored() < 8) heat.restore(0);
        activityHistory = (activityHistory << 1) | (active ? 1 : 0);
        if (previousHeat != heat.stored() || previousHistory != activityHistory || previousActive != active)
            setChanged();
        gregtech.engine.multiblock.StructureOutputs.fluid(
                this,
                gregtech.content.multiblock.OriginalMultiblockOutputRules.HEAT_EXCHANGER_FLUID,
                1,
                cold,
                Integer.MAX_VALUE);
    }

    private void burnFuel() {
        var result = gregtech.engine.fluid.HotFluidFuelCycle.charge(
                settings, hot, cold, heat.stored(), activityHistory, lastRecipe);
        heat.restore(result.heat());
        lastRecipe = result.recipe();
        active = result.active();
        if (active) setChanged();
    }

    @Override
    public GTFluidHandler portFluids(MultiblockLayout.Role role) {
        return role == MultiblockLayout.Role.FLUID_INPUT ? ports.tool(true) : null;
    }

    @Override
    public GTFluidHandler portFluidTank(MultiblockLayout.Role role, int tank) {
        if (role == null || tank < 0 || tank >= getTanks()) return null;
        return new gregtech.engine.fluid.FluidPort(
                tank == 0 ? hot : cold,
                tank == 0 && role.allows(gregtech.api.multiblock.PortChannel.FLUID_INPUT),
                tank > 0 && role.allows(gregtech.api.multiblock.PortChannel.FLUID_OUTPUT));
    }

    @Override
    public int getTanks() {
        return 2;
    }

    @Override
    public FluidAmount getFluidInTank(int tank) {
        return ports.getFluidInTank(tank);
    }

    @Override
    public int getTankCapacity(int tank) {
        return ports.getTankCapacity(tank);
    }

    @Override
    public long getTankCapacityLong(int tank) {
        return ports.getTankCapacityLong(tank);
    }

    @Override
    public boolean isFluidValid(int tank, FluidAmount stack) {
        return ports.isFluidValid(tank, stack);
    }

    @Override
    public int fill(FluidAmount stack, FluidAction action) {
        connect();
        return ports.fill(stack, action);
    }

    @Override
    public FluidAmount drain(FluidAmount stack, FluidAction action) {
        connect();
        return ports.drain(stack, action);
    }

    @Override
    public FluidAmount drain(int amount, FluidAction action) {
        connect();
        return ports.drain(amount, action);
    }

    @Override
    public boolean isEnergyType(EnergyType type, Direction side, boolean emitting) {
        return emitting && type != null && type == settings.energyType();
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType type, Direction side, boolean theoretical) {
        return (side == null || side == Direction.UP)
                && WithMachineEnergy.super.isEnergyEmittingTo(type, side, theoretical);
    }

    @Override
    public Collection<EnergyType> getEnergyTypes(Direction side) {
        return settings.energyType() == null ? List.of() : List.of(settings.energyType());
    }

    @Override
    public long getEnergySizeOutputRecommended(EnergyType type, Direction side) {
        return settings.rate();
    }

    @Override
    public long getEnergySizeOutputMin(EnergyType type, Direction side) {
        return settings.rate();
    }

    @Override
    public long getEnergySizeOutputMax(EnergyType type, Direction side) {
        return settings.rate();
    }

    @Override
    public long getEnergyOffered(EnergyType type, Direction side, long size) {
        return Math.min(settings.rate(), heat.stored());
    }

    @Override
    public long getEnergyStored(EnergyType type, Direction side) {
        return type != null && type == settings.energyType() ? heat.stored() : 0;
    }

    @Override
    public long getEnergyCapacity(EnergyType type, Direction side) {
        return type != null && type == settings.energyType() ? settings.bufferTarget() : 0;
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeMachine(tag, lookup);
        HeatExchangerData.save(tag, settings);
        tag.putLong("gt.energy", heat.stored());
        tag.putBoolean("gt.active", active);
        tag.putLong("gt.active.data", activityHistory);
        tag.putBoolean("gt.state.str", structureOkay);
        tanks.write(tag, "gt.hot", "gt.cold", lookup);
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readMachine(tag, lookup);
        settings = HeatExchangerData.settings(tag);
        lastRecipe = null;
        heat.restore(tag.getLong(tag.contains("gt.energy") ? "gt.energy" : "gt.hu"));
        active = tag.getBoolean("gt.active");
        activityHistory = tag.getLong("gt.active.data");
        structureOkay = tag.getBoolean("gt.state.str");
        HeatExchangerData.restore(
                hot,
                tag.getCompound(tag.contains("gt.hot") ? "gt.hot" : "gt.tank.0"),
                settings.inputCapacity(),
                lookup);
        HeatExchangerData.restore(
                cold, tag.getCompound(tag.contains("gt.cold") ? "gt.cold" : "gt.tank.1"), Long.MAX_VALUE, lookup);
    }
}
