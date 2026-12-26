package gregtech.content.blockentity.energy;

import gregtech.api.energy.EnergyType;
import gregtech.api.platform.machine.MachineControl;
import gregtech.api.platform.machine.PartKey;
import gregtech.content.block.energy.LaserConverterBlock;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.cover.CoverDrops;
import gregtech.content.energy.LaserSpec;
import gregtech.content.registry.GTBlockEntities;
import gregtech.engine.energy.EnergyConversionMeter;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.energy.LaserWorkRules;
import gregtech.engine.energy.MachineEnvironmentalChecks;
import gregtech.engine.machine.ControlPanel;
import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** Packet-preserving conversion, with the original 50% EU/LU and 8:1 RF/LU ratios. */
public final class LaserConverterBlockEntity extends MachineBlockEntity
        implements WithMachineEnergy, CoverDrops.Machine, MachineControl.Provider {
    private static final PartKey<ControlPanel> CONTROL = new PartKey<>("gt6ce:control", ControlPanel.class);
    private static final PartKey<LaserConversion> CONVERSION = new PartKey<>("gt6ce:laser", LaserConversion.class);
    private final ControlPanel control;
    private final LaserConversion conversion;
    private final LaserSpec spec;
    private boolean emitted;

    public EnergyConversionMeter conversionMeter() {
        return conversion.meter;
    }

    public long lastInput() {
        return level == null ? 0 : conversion.meter.input(level.getGameTime());
    }

    public long lastOutput() {
        return level == null ? 0 : conversion.meter.output(level.getGameTime());
    }

    @Override
    public MachineControl machineControl(Direction side) {
        connect();
        return control.view();
    }

    public LaserConverterBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.LASER_CONVERTER.get(), pos, state, StateFormat.FLAT);
        spec = ((LaserConverterBlock) state.getBlock()).spec();
        control = parts.add(
                CONTROL,
                c -> new ControlPanel(c, () -> getBlockState().getValue(LaserConverterBlock.ACTIVE), () -> emitted));
        conversion = parts.add(CONVERSION, c -> new LaserConversion(c, spec, control));
        if (spec.kind() == LaserSpec.Kind.FLUX)
            exposeEnergy(side -> side == null || side != front() ? conversion : null);
    }

    public LaserSpec spec() {
        return spec;
    }

    public Direction front() {
        return getBlockState().getValue(LaserConverterBlock.FACING);
    }

    @Override
    public void setBlockState(BlockState state) {
        Direction previousFront = front();
        super.setBlockState(state);
        if (front() != previousFront) {
            invalidateBlockCapabilities();
        }
    }

    public void toggleStopped() {
        machineControl(null).setEnabled(control.stopped());
    }

    @Override
    protected void tickServer(ServerLevel level) {
        long output = conversion.output();
        boolean active = LaserWorkRules.active(spec, output, control.stopped());
        emitted = active && EnergyTransfer.emitEnergyToSide(spec.outputType(), front(), output, 1, this) > 0;
        if (emitted) conversion.meter.output(level.getGameTime(), output, 1);
        conversion.dissipate();
        if (!canMutate()) return;
        if (getBlockState().getValue(LaserConverterBlock.ACTIVE) != active)
            level.setBlockAndUpdate(worldPosition, getBlockState().setValue(LaserConverterBlock.ACTIVE, active));
        if (active) MachineEnvironmentalChecks.tick(this);
    }

    @Override
    public boolean isEnergyType(EnergyType type, Direction side, boolean emitting) {
        return type == (emitting ? spec.outputType() : spec.inputType());
    }

    @Override
    public Collection<EnergyType> getEnergyTypes(Direction side) {
        return List.of(spec.inputType(), spec.outputType());
    }

    @Override
    public boolean isEnergyAcceptingFrom(EnergyType type, Direction side, boolean theoretical) {
        return type == spec.inputType()
                && (theoretical || !control.stopped())
                && LaserWorkRules.acceptsFace(
                        spec.backInputOnly(), front().ordinal(), side == null ? -1 : side.ordinal());
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType type, Direction side, boolean theoretical) {
        return type == spec.outputType() && (side == null || side == front());
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType type, Direction side) {
        return type == spec.inputType() ? spec.input() : 0;
    }

    @Override
    public long getEnergySizeOutputRecommended(EnergyType type, Direction side) {
        return type == spec.outputType() ? spec.output() : 0;
    }

    @Override
    public long getEnergyDemanded(EnergyType type, Direction side, long size) {
        return isEnergyAcceptingFrom(type, side, false) && size > 0
                ? conversion.accept(size, Long.MAX_VALUE, false)
                : 0;
    }

    @Override
    public long getEnergyOffered(EnergyType type, Direction side, long size) {
        return 0;
    }

    @Override
    public long doInject(EnergyType type, Direction side, long size, long amount, boolean execute) {
        return isEnergyAcceptingFrom(type, side, false) ? conversion.accept(size, amount, execute) : 0;
    }

    @Override
    public long getEnergyStored(EnergyType type, Direction side) {
        return type == spec.inputType() ? conversion.getEnergyStored() : 0;
    }

    @Override
    public long getEnergyCapacity(EnergyType type, Direction side) {
        return type == spec.inputType() ? conversion.getMaxEnergyStored() : 0;
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        tag.putLong("gt.laser.energy", conversion.getEnergyStored());
        tag.putBoolean("gt.stopped", control.stopped());
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        conversion.restore(tag.getLong("gt.laser.energy"));
        control.restoreStopped(tag.getBoolean("gt.stopped"));
    }
}
