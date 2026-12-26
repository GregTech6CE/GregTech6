package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.api.platform.machine.MachineControl;
import gregtech.api.platform.machine.PartKey;
import gregtech.content.block.machine.LargeGasTurbineControllerBlock;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.content.cover.CoverDrops;
import gregtech.content.data.*;
import gregtech.content.multiblock.AxialStructureTransform;
import gregtech.content.multiblock.OriginalGeneratorParameters;
import gregtech.content.multiblock.OriginalGeneratorParameters.GasGrade;
import gregtech.content.registry.*;
import gregtech.engine.energy.EnergyConversionMeter;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidPort;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.fluid.GTFluidTank;
import gregtech.engine.machine.ControlPanel;
import gregtech.engine.multiblock.*;
import gregtech.engine.multiblock.tracking.PatternMatch;
import gregtech.engine.multiblock.tracking.StructureDefinition.ClaimPolicy;
import gregtech.engine.multiblock.tracking.StructureLink;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import gregtech.engine.recipe.FluidFuelBatch;
import gregtech.engine.recipe.Recipe;
import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;

/** GT6 gas turbines: solid 3x3x4 structure, front fuel and bottom exhaust. */
public class LargeGasTurbineControllerBlockEntity extends MachineBlockEntity
        implements WithMachineEnergy,
                CoverDrops.Machine,
                MultiblockPortOwner,
                GTFluidHandler,
                MachineControl.Provider,
                TrackedMultiblock {
    public GasGrade grade() {
        return ((LargeGasTurbineControllerBlock) getBlockState().getBlock()).grade();
    }

    private long fuelEnergy, ruStored;
    private final ShaftOutput shaft = ShaftOutput.install(parts, this, this::syncMachineToClient);

    public EnergyConversionMeter conversionMeter() {
        return shaft.meter();
    }

    private static final PartKey<ControlPanel> CONTROL = new PartKey<>("gt6ce:control", ControlPanel.class);
    private boolean converting, emitted;
    private final ControlPanel control =
            parts.add(CONTROL, context -> new ControlPanel(context, () -> converting, () -> emitted));

    @Override
    public MachineControl machineControl(Direction side) {
        connect();
        return control.view();
    }

    private final StructureLink structure = installStructure(this);
    private final gregtech.engine.multiblock.tracking.StructureDefinition.Declarative definition =
            gregtech.engine.multiblock.tracking.FixedStructures.declarative(this, this::structureCells, List.of());
    private final GTFluidTank fuel =
            new GTFluidTank(grade().inputMaximum() * 4, stack -> FuelRecipeMaps.Gas.containsInput(stack)) {

                @Override
                protected void onContentsChanged() {
                    setChanged();
                }
            };
    private final GTFluidTank[] exhaust = {tank(), tank(), tank()};

    private GTFluidTank tank() {
        return new GTFluidTank(grade().inputMaximum() * 16) {

            @Override
            protected void onContentsChanged() {
                setChanged();
            }
        };
    }

    private final GTFluidHandler input = new FluidPort(this, true, false), output = new FluidPort(this, false, true);

    public LargeGasTurbineControllerBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.LARGE_GAS_TURBINE.get(), pos, state, StateFormat.FLAT);
        exposeFluids(side -> side == null || side == front() ? this : null);
    }

    public Direction front() {
        return getBlockState().getValue(DirectionalBlock.FACING);
    }

    @Override
    public void setBlockState(BlockState state) {
        Direction before = front();
        super.setBlockState(state);
        if (front() != before) invalidateBlockCapabilities();
    }

    public boolean isRotorFormed() {
        return shaft.formed();
    }

    public boolean isRotorActive() {
        return shaft.active();
    }

    public void toggleStopped() {
        connect();
        control.view().setEnabled(control.stopped());
    }

    public gregtech.engine.multiblock.tracking.StructureDefinition.Declarative createStructureDefinition() {
        return definition;
    }

    private java.util.List<gregtech.engine.multiblock.tracking.CompiledPattern.FixedCell> structureCells(
            Direction front) {
        var cells = new java.util.ArrayList<gregtech.engine.multiblock.tracking.CompiledPattern.FixedCell>(
                gregtech.content.multiblock.TurbineStructure.LAYOUT.cells().size());
        for (var cell : gregtech.content.multiblock.TurbineStructure.LAYOUT.cells()) {
            var role = AxialStructureTransform.role(front, cell.right(), cell.up(), cell.back(), true);
            var spec = new gregtech.content.multiblock.LargeMachineLayouts.Cell(
                    cell.right(),
                    cell.up(),
                    cell.back(),
                    grade().wallId(),
                    role,
                    null,
                    role == MultiblockLayout.Role.ENERGY_OUTPUT ? 3 : -1,
                    java.util.List.of(),
                    gregtech.content.multiblock.OriginalMultiblockPortRules.turbine(
                            gregtech.api.multiblock.StructureRole.valueOf(role.name()), true));
            var offset = AxialStructureTransform.at(BlockPos.ZERO, front, cell.right(), cell.up(), cell.back());
            cells.add(new gregtech.engine.multiblock.tracking.CompiledPattern.FixedCell(
                    offset.getX(), offset.getY(), offset.getZ(), spec));
        }
        return cells;
    }

    @Override
    public boolean applyStructure(PatternMatch match) {
        return structure.bind(match, ClaimPolicy.ATOMIC);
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
    public boolean isStructureOk() {
        return structure.formed();
    }

    @Override
    protected void tickServer(ServerLevel level) {
        converting = false;
        emitted = false;
        boolean formed = isStructureOk();
        if (!formed) {
            shaft.updateRotor(false, false);
            return;
        }
        if (ruStored > 0 && shaft.emit(GregTechTags.Energy.RU, ruStored)) {
            emitted = true;
            ruStored = 0;
            setChanged();
        }
        if (!canMutate()) return;
        if (control.stopped() || ruStored > 0) {
            shaft.updateRotor(true, emitted);
            return;
        }
        if (fuelEnergy < grade().inputMaximum()
                && Arrays.stream(exhaust).allMatch(t -> t.getFluidAmount() < t.getCapacity() / 2)) {
            FluidAmount input = fuel.getFluid();
            var candidates = FuelRecipeMaps.Gas.fluidInputCandidates(input);
            Iterable<Recipe> rows = candidates != null ? candidates : FuelRecipeMaps.Gas.recipeRows;
            // The exhaust contents and capacities only change when a plan is applied.
            var exhaustFluids =
                    Arrays.stream(exhaust).map(GTFluidTank::getFluid).toList();
            int[] exhaustCapacities =
                    Arrays.stream(exhaust).mapToInt(GTFluidTank::getCapacity).toArray();
            long needed = grade().inputMaximum() - fuelEnergy;
            for (var recipe : rows) {
                var plan = FluidFuelBatch.plan(recipe, input, exhaustFluids, exhaustCapacities, needed, 10000);
                if (plan == null || plan.energy() > Long.MAX_VALUE - fuelEnergy) continue;
                fuel.setFluid(plan.input());
                for (int i = 0; i < exhaust.length; i++)
                    exhaust[i].setFluid(plan.outputs().get(i));
                fuelEnergy += plan.energy();
                setChanged();
                break;
            }
        }
        // Source converters accept any packet in the advertised half-to-double nominal range.
        // Bound HU before multiplying, including when a saved buffer is near Long.MAX_VALUE.
        long convertibleHeat = Math.min(fuelEnergy, (long) grade().inputMaximum());
        long rotation = OriginalGeneratorParameters.convert(convertibleHeat, grade().output(), grade().input());
        if (rotation >= grade().outputMinimum()) {
            long heatNumerator = rotation * grade().input();
            long heatUsed = heatNumerator / grade().output() + (heatNumerator % grade().output() == 0 ? 0 : 1);
            converting = true;
            fuelEnergy -= heatUsed;
            ruStored = rotation;
            setChanged();
        }
        shaft.updateRotor(true, converting || emitted);
    }

    @Override
    public GTFluidHandler portFluids(MultiblockLayout.Role role) {
        return switch (role) {
            case FLUID_INPUT -> input;
            case FLUID_OUTPUT -> output;
            case FLUID_IO -> this;
            default -> null;
        };
    }

    @Override
    public Collection<EnergyType> portEnergyTypes(MultiblockLayout.Role role) {
        return role == MultiblockLayout.Role.ENERGY_OUTPUT ? List.of(GregTechTags.Energy.RU) : List.of();
    }

    @Override
    public boolean emitsPortEnergy(MultiblockLayout.Role role, EnergyType type) {
        return role == MultiblockLayout.Role.ENERGY_OUTPUT && type == GregTechTags.Energy.RU;
    }

    @Override
    public long portEnergyOutputSize(MultiblockLayout.Role role, EnergyType type) {
        return emitsPortEnergy(role, type) ? grade().output() : 0;
    }

    @Override
    public GTFluidHandler portFluidTank(MultiblockLayout.Role role, int tank) {
        if (role == null || tank < 0 || tank >= getTanks()) return null;
        return new gregtech.engine.fluid.FluidPort(
                tank == 0 ? fuel : exhaust[tank - 1],
                tank == 0 && role.allows(gregtech.api.multiblock.PortChannel.FLUID_INPUT),
                tank > 0 && role.allows(gregtech.api.multiblock.PortChannel.FLUID_OUTPUT));
    }

    @Override
    public int getTanks() {
        return 4;
    }

    @Override
    public FluidAmount getFluidInTank(int tank) {
        return tank == 0 ? fuel.getFluid() : tank > 0 && tank < 4 ? exhaust[tank - 1].getFluid() : FluidAmount.EMPTY;
    }

    @Override
    public int getTankCapacity(int tank) {
        return tank == 0 ? fuel.getCapacity() : tank > 0 && tank < 4 ? exhaust[tank - 1].getCapacity() : 0;
    }

    @Override
    public boolean isFluidValid(int tank, FluidAmount stack) {
        return tank == 0 && !control.stopped() && fuel.isFluidValid(stack);
    }

    @Override
    public int fill(FluidAmount stack, FluidAction action) {
        return control.stopped() ? 0 : fuel.fill(stack, action);
    }

    @Override
    public FluidAmount drain(FluidAmount stack, FluidAction action) {
        for (var tank : exhaust) {
            var result = tank.drain(stack, action);
            if (!result.isEmpty()) return result;
        }
        return FluidAmount.EMPTY;
    }

    @Override
    public FluidAmount drain(int amount, FluidAction action) {
        for (int i = 0; i < 3; i++) {
            var result =
                    exhaust[(i + (level == null ? 0 : (int) (level.getGameTime() / 20 % 3))) % 3].drain(amount, action);
            if (!result.isEmpty()) return result;
        }
        return FluidAmount.EMPTY;
    }

    // Rotation exits the rear structural block, never directly from the front controller.

    @Override
    public long getEnergyStored(EnergyType type, Direction side) {
        return type == GregTechTags.Energy.RU ? ruStored : type == GregTechTags.Energy.HU ? fuelEnergy : 0;
    }

    @Override
    public long getEnergyCapacity(EnergyType type, Direction side) {
        return type == GregTechTags.Energy.RU
                ? grade().outputMaximum()
                : type == GregTechTags.Energy.HU ? grade().inputMaximum() : 0;
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeMachine(tag, lookup);
        tag.putLong("gt.ru", ruStored);
        tag.putLong("gt.fuel", fuelEnergy);
        tag.putBoolean("gt.stopped", control.stopped());
        shaft.save(tag);
        tag.put("gt.tank", gregtech.bridge.stack.NbtCompat.writeTank(fuel, new CompoundTag(), lookup));
        for (int i = 0; i < 3; i++)
            tag.put("gt.exhaust" + i, gregtech.bridge.stack.NbtCompat.writeTank(exhaust[i], new CompoundTag(), lookup));
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readMachine(tag, lookup);
        ruStored = Math.max(0, Math.min(grade().outputMaximum(), tag.getLong("gt.ru")));
        fuelEnergy = Math.max(0, tag.getLong("gt.fuel"));
        control.restoreStopped(tag.getBoolean("gt.stopped"));
        shaft.load(tag);
        gregtech.bridge.stack.NbtCompat.readTank(fuel, tag.getCompound("gt.tank"), lookup);
        for (int i = 0; i < 3; i++)
            gregtech.bridge.stack.NbtCompat.readTank(exhaust[i], tag.getCompound("gt.exhaust" + i), lookup);
    }
}
