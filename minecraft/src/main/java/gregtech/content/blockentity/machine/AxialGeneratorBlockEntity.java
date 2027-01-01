package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.api.platform.machine.MachineControl;
import gregtech.content.block.machine.AxialGeneratorBlock;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.content.cover.CoverDrops;
import gregtech.content.data.GregTechTags;
import gregtech.content.multiblock.AxialStructureTransform;
import gregtech.content.multiblock.OriginalGeneratorParameters;
import gregtech.content.multiblock.OriginalGeneratorParameters.AxialGrade;
import gregtech.content.multiblock.SharedTurbineStructure;
import gregtech.engine.energy.EnergyConversionMeter;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.machine.ControlPanel;
import gregtech.engine.machine.EnergyBuffer;
import gregtech.engine.multiblock.*;
import gregtech.engine.multiblock.tracking.PatternMatch;
import gregtech.engine.multiblock.tracking.StructureDefinition.ClaimPolicy;
import gregtech.engine.multiblock.tracking.StructureLink;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Shared solid 3x3x4 assembly and rear shaft output. Storage belongs only to the controller. */
public abstract class AxialGeneratorBlockEntity extends MachineBlockEntity
        implements WithMachineEnergy,
                CoverDrops.Machine,
                MultiblockPortOwner,
                MachineControl.Provider,
                TrackedMultiblock {
    protected final EnergyBuffer energy;
    protected boolean stopped, overloaded;
    private boolean converting, emitted;
    protected final ShaftOutput shaft = new ShaftOutput(context, this, this::syncMachineToClient);

    public EnergyConversionMeter conversionMeter() {
        return shaft.meter();
    }

    private final MachineControl control = ControlPanel.switchable(
            context,
            () -> !this.stopped,
            value -> {
                this.stopped = !value || this.overloaded;
                setChanged();
            },
            () -> this.converting && !this.overloaded && isStructureOk(),
            () -> this.emitted && !this.overloaded && isStructureOk());

    @Override
    public MachineControl machineControl(Direction side) {
        connect();
        return control;
    }

    private final StructureLink structure = installStructure(this);

    private final gregtech.engine.multiblock.tracking.StructureDefinition.Declarative definition =
            gregtech.engine.multiblock.tracking.FixedStructures.declarative(this, this::structureCells, List.of());

    protected AxialGeneratorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, StateFormat.FLAT);
        // A steam batch can exceed the rated input and must reach the overload check intact.
        var grade = ((AxialGeneratorBlock) state.getBlock()).grade();
        energy = new EnergyBuffer(context, grade.steam() ? Long.MAX_VALUE : grade.inputMaximum());
    }

    public AxialGrade grade() {
        return ((AxialGeneratorBlock) getBlockState().getBlock()).grade();
    }

    public Direction front() {
        return getBlockState().getValue(DirectionalBlock.FACING);
    }

    public boolean isStopped() {
        return stopped;
    }

    public boolean isOverloaded() {
        return overloaded;
    }

    /** Synced visual state for the original GT6 large steam-turbine rotor. */
    public boolean isRotorFormed() {
        return shaft.formed();
    }

    public boolean isRotorActive() {
        return shaft.active();
    }

    protected boolean isConvertingThisTick() {
        return converting;
    }

    public void toggleStopped() {
        if (overloaded) {
            overloaded = false;
            stopped = true;
            energy.restore(0);
        } else stopped = !stopped;
        setChanged();
    }

    protected void overload() {
        overloaded = true;
        stopped = true;
        energy.restore(0);
        setChanged();
    }

    public static MultiblockLayout.Role role(BlockPos cell, boolean steam) {
        return role(cell, Direction.NORTH, steam);
    }

    public static MultiblockLayout.Role role(BlockPos cell, Direction front, boolean steam) {
        return AxialStructureTransform.role(front, cell.getX(), cell.getY(), cell.getZ(), steam);
    }

    public gregtech.engine.multiblock.tracking.StructureDefinition.Declarative createStructureDefinition() {
        return definition;
    }

    private List<gregtech.engine.multiblock.tracking.CompiledPattern.FixedCell> structureCells(Direction front) {
        AxialGrade grade = grade();
        var layout = SharedTurbineStructure.LAYOUT.cells();
        var cells = new ArrayList<gregtech.engine.multiblock.tracking.CompiledPattern.FixedCell>(layout.size());
        for (var cell : layout) {
            boolean coil = OriginalGeneratorParameters.usesCopperCoil(grade.steam(), cell.back());
            int part = coil ? 18040 : grade.materials().wallId();
            var role = AxialStructureTransform.role(front, cell.right(), cell.up(), cell.back(), grade.steam());
            var spec = new gregtech.content.multiblock.LargeMachineLayouts.Cell(
                    cell.right(),
                    cell.up(),
                    cell.back(),
                    part,
                    role,
                    null,
                    role == MultiblockLayout.Role.ENERGY_OUTPUT ? (grade.steam() ? 3 : 2) : -1,
                    List.of(),
                    grade.steam()
                            ? gregtech.content.multiblock.OriginalMultiblockPortRules.turbine(
                                    gregtech.api.multiblock.StructureRole.valueOf(role.name()), false)
                            : gregtech.api.multiblock.StructurePorts.DEFAULT);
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

    protected EnergyType outputType() {
        return grade().steam() ? GregTechTags.Energy.RU : GregTechTags.Energy.EU;
    }

    /** GT6 waste-energy converter: one variable-size packet per tick; unused energy dissipates. */
    protected void convertAndEmit() {
        converting = false;
        emitted = false;
        if (energy.stored() <= 0) return;
        long output = OriginalGeneratorParameters.convert(energy.stored(), grade().output(), grade().input());
        if (output > grade().outputMaximum()) {
            overload();
            return;
        }
        if (output >= grade().outputMinimum()) {
            converting = true;
            emitted = shaft.emit(outputType(), output);
        }
        energy.add(-grade().inputMaximum());
        setChanged();
    }

    @Override
    public GTFluidHandler portFluids(MultiblockLayout.Role role) {
        return null;
    }

    @Override
    public Collection<EnergyType> portEnergyTypes(MultiblockLayout.Role role) {
        return role == MultiblockLayout.Role.ENERGY_OUTPUT ? List.of(outputType()) : List.of();
    }

    @Override
    public boolean emitsPortEnergy(MultiblockLayout.Role role, EnergyType type) {
        return role == MultiblockLayout.Role.ENERGY_OUTPUT && type == outputType();
    }

    @Override
    public long portEnergyOutputSize(MultiblockLayout.Role role, EnergyType type) {
        return emitsPortEnergy(role, type) ? grade().output() : 0;
    }
    // Output is exclusively pushed at the rear port: no second extractable buffer at the main housing.

    @Override
    public long getEnergySizeOutputRecommended(EnergyType type, Direction side) {
        return type == outputType() ? grade().output() : 0;
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeMachine(tag, lookup);
        energy.save(tag, "gt.axial.energy");
        tag.putBoolean("gt.stopped", stopped);
        tag.putBoolean("gt.overloaded", overloaded);
        shaft.save(tag);
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readMachine(tag, lookup);
        energy.restore(Math.min(grade().inputMaximum(), tag.getLong("gt.axial.energy")));
        stopped = tag.getBoolean("gt.stopped");
        overloaded = tag.getBoolean("gt.overloaded");
        shaft.load(tag);
    }
}
