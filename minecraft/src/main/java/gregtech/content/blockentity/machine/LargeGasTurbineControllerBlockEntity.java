package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.api.platform.machine.MachineControl;
import gregtech.content.block.machine.LargeGasTurbineControllerBlock;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.content.data.*;
import gregtech.content.multiblock.AxialStructureTransform;
import gregtech.content.multiblock.OriginalGeneratorParameters;
import gregtech.content.multiblock.OriginalGeneratorParameters.GasGrade;
import gregtech.content.registry.*;
import gregtech.engine.energy.EnergyConversionMeter;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidPort;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.machine.ControlPanel;
import gregtech.engine.machine.EnergyBuffer;
import gregtech.engine.machine.FuelCycle;
import gregtech.engine.machine.MachineTanks;
import gregtech.engine.multiblock.*;
import gregtech.engine.multiblock.tracking.PatternMatch;
import gregtech.engine.multiblock.tracking.StructureDefinition.ClaimPolicy;
import gregtech.engine.multiblock.tracking.StructureLink;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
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
                MultiblockPortOwner,
                GTFluidHandler.Delegating,
                MachineControl.Provider,
                TrackedMultiblock {
    @Override
    public boolean allowCovers(Direction side) {
        // MultiTileEntityLargeTurbineGas: every face except the front.
        Direction facing = blockFacing(net.minecraft.world.level.block.DirectionalBlock.FACING);
        return facing == null || side != facing;
    }

    public GasGrade grade() {
        return ((LargeGasTurbineControllerBlock) getBlockState().getBlock()).grade();
    }

    private final EnergyBuffer fuelEnergy = new EnergyBuffer(context);
    private final EnergyBuffer shaftEnergy = new EnergyBuffer(context, grade().outputMaximum());
    private final ShaftOutput shaft = new ShaftOutput(context, this, this::syncMachineToClient);

    public EnergyConversionMeter conversionMeter() {
        return shaft.meter();
    }

    private boolean converting, emitted;
    private final ControlPanel control = new ControlPanel(context, () -> converting, () -> emitted);

    @Override
    public MachineControl machineControl(Direction side) {
        connect();
        return control.view();
    }

    private final StructureLink structure = installStructure(this);
    private final gregtech.engine.multiblock.tracking.StructureDefinition.Declarative definition =
            gregtech.engine.multiblock.tracking.FixedStructures.declarative(this, this::structureCells, List.of());
    private final MachineTanks tanks = MachineTanks.singleInput(
            context,
            grade().inputMaximum() * 4,
            3,
            grade().inputMaximum() * 16,
            stack -> !control.stopped() && FuelRecipeMaps.Gas.containsInput(stack));
    private final FuelCycle cycle = new FuelCycle(context, FuelRecipeMaps.Gas, 10000, tanks, fuelEnergy);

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
        if (front() != before) refreshPortAccess();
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
        emitted = shaftEnergy.dispatch(
                        shaftEnergy.stored(), (amount, debit) -> shaft.emit(GregTechTags.Energy.RU, amount, debit))
                > 0;
        if (!canMutate()) return;
        if (control.stopped() || shaftEnergy.stored() > 0) {
            shaft.updateRotor(true, emitted);
            return;
        }
        if (fuelEnergy.stored() < grade().inputMaximum()
                && Arrays.stream(tanks.outputs()).allMatch(t -> t.getAmount() < t.getCapacity() / 2)) {
            cycle.burn(grade().inputMaximum() - fuelEnergy.stored(), false);
            if (!context.canMutate()) return;
        }
        // Source converters accept any packet in the advertised half-to-double nominal range.
        // Bound HU before multiplying, including when a saved buffer is near Long.MAX_VALUE.
        long convertibleHeat = Math.min(fuelEnergy.stored(), (long) grade().inputMaximum());
        long rotation = OriginalGeneratorParameters.convert(convertibleHeat, grade().output(), grade().input());
        if (rotation >= grade().outputMinimum()) {
            long heatNumerator = rotation * grade().input();
            long heatUsed = heatNumerator / grade().output() + (heatNumerator % grade().output() == 0 ? 0 : 1);
            converting = true;
            fuelEnergy.add(-heatUsed);
            shaftEnergy.restore(rotation);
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
        if (role == null || tank < 0) return null;
        return tanks.port(
                tank,
                role.allows(gregtech.api.multiblock.PortChannel.FLUID_INPUT),
                role.allows(gregtech.api.multiblock.PortChannel.FLUID_OUTPUT),
                this::isStructureOk);
    }

    @Override
    public GTFluidHandler delegate() {
        connect();
        return tanks.port();
    }

    @Override
    public FluidAmount drain(int amount, FluidAction action) {
        connect();
        if (!tanks.allowed(action)) return FluidAmount.EMPTY;
        var exhaust = tanks.outputs();
        int first = level == null ? 0 : (int) (level.getGameTime() / 20 % exhaust.length);
        for (int i = 0; i < exhaust.length; i++) {
            var result = exhaust[(i + first) % exhaust.length].drain(amount, action);
            if (!result.isEmpty()) return result;
        }
        return FluidAmount.EMPTY;
    }

    // Rotation exits the rear structural block, never directly from the front controller.

    @Override
    public long getEnergyStored(EnergyType type, Direction side) {
        return type == GregTechTags.Energy.RU
                ? shaftEnergy.stored()
                : type == GregTechTags.Energy.HU ? fuelEnergy.stored() : 0;
    }

    @Override
    public long getEnergyCapacity(EnergyType type, Direction side) {
        return type == GregTechTags.Energy.RU
                ? shaftEnergy.capacity()
                : type == GregTechTags.Energy.HU ? grade().inputMaximum() : 0;
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeMachine(tag, lookup);
        shaftEnergy.save(tag, "gt.ru");
        fuelEnergy.save(tag, "gt.fuel");
        tag.putBoolean("gt.stopped", control.stopped());
        shaft.save(tag);
        tanks.saveNative(tag, "gt.tank", i -> "gt.exhaust" + i, lookup);
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readMachine(tag, lookup);
        shaftEnergy.load(tag, "gt.ru");
        fuelEnergy.load(tag, "gt.fuel");
        control.restoreStopped(tag.getBoolean("gt.stopped"));
        shaft.load(tag);
        tanks.loadNative(tag, "gt.tank", i -> "gt.exhaust" + i, false, lookup);
    }
}
