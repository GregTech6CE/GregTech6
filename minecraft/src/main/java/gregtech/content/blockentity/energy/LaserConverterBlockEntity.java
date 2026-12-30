package gregtech.content.blockentity.energy;

import gregtech.api.energy.EnergyType;
import gregtech.api.platform.machine.MachineControl;
import gregtech.content.block.energy.LaserConverterBlock;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.cover.CoverDrops;
import gregtech.content.energy.LaserSpec;
import gregtech.content.registry.GTBlockEntities;
import gregtech.engine.energy.EnergyConversionMeter;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.energy.GTEnergyStorage;
import gregtech.engine.energy.LaserWorkRules;
import gregtech.engine.energy.MachineEnvironmentalChecks;
import gregtech.engine.machine.ControlPanel;
import gregtech.engine.machine.EnergyBuffer;
import gregtech.engine.machine.runtime.Change;
import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** Packet-preserving conversion, with the original 50% EU/LU and 8:1 RF/LU ratios. */
public final class LaserConverterBlockEntity extends MachineBlockEntity
        implements WithMachineEnergy, CoverDrops.Machine, MachineControl.Provider {
    private final ControlPanel control;
    private final EnergyBuffer energy;
    private final EnergyConversionMeter meter = new EnergyConversionMeter();
    private final LaserSpec spec;
    private boolean emitted;

    public EnergyConversionMeter conversionMeter() {
        return meter;
    }

    public long lastInput() {
        return level == null ? 0 : meter.input(level.getGameTime());
    }

    public long lastOutput() {
        return level == null ? 0 : meter.output(level.getGameTime());
    }

    @Override
    public MachineControl machineControl(Direction side) {
        connect();
        return control.view();
    }

    public LaserConverterBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.LASER_CONVERTER.get(), pos, state, StateFormat.FLAT);
        spec = ((LaserConverterBlock) state.getBlock()).spec();
        control = new ControlPanel(context, () -> getBlockState().getValue(LaserConverterBlock.ACTIVE), () -> emitted);
        energy = new EnergyBuffer(context, LaserWorkRules.capacity(spec));
        if (spec.kind() == LaserSpec.Kind.FLUX) {
            var input = new FluxInput();
            exposeEnergy(side -> side != front() ? input : null);
        }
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
            refreshPortAccess();
        }
    }

    public void toggleStopped() {
        machineControl(null).setEnabled(control.stopped());
    }

    @Override
    protected void tickServer(ServerLevel level) {
        long output = LaserWorkRules.converted(spec, energy.stored());
        boolean active = LaserWorkRules.active(spec, output, control.stopped());
        emitted = active && EnergyTransfer.emitEnergyToSide(spec.outputType(), front(), output, 1, this) > 0;
        if (emitted) meter.output(level.getGameTime(), output, 1);
        // All input dissipates this tick, including when the output is below threshold or blocked.
        if (energy.stored() != 0) {
            energy.restore(0);
            context.changed(Change.SAVE);
        }
        if (!canMutate()) return;
        if (getBlockState().getValue(LaserConverterBlock.ACTIVE) != active) {
            level.setBlockAndUpdate(worldPosition, getBlockState().setValue(LaserConverterBlock.ACTIVE, active));
            if (!context.revalidate()) return;
        }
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
                && (theoretical || !control.stopped() && permitsTransfer(false))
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
        return isEnergyAcceptingFrom(type, side, false) && size > 0 ? energy.roomFor(size) : 0;
    }

    @Override
    public long doInject(EnergyType type, Direction side, long size, long amount, boolean execute) {
        if (size <= 0 || !isEnergyAcceptingFrom(type, side, false)) return 0;
        long accepted = energy.receive(size, amount, execute);
        if (execute && accepted > 0 && level != null) meter.input(level.getGameTime(), size, accepted);
        return accepted;
    }

    @Override
    public long getEnergyStored(EnergyType type, Direction side) {
        return type == spec.inputType() ? energy.stored() : 0;
    }

    @Override
    public long getEnergyCapacity(EnergyType type, Direction side) {
        return type == spec.inputType() ? energy.capacity() : 0;
    }

    /** The native port guards the current face; FE and GT debit the same input allowance. */
    private final class FluxInput implements GTEnergyStorage {
        @Override
        public int receiveEnergy(int amount, boolean simulate) {
            return (int) doInject(spec.inputType(), null, 1, amount, !simulate);
        }

        @Override
        public int extractEnergy(int amount, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored() {
            return (int) energy.stored();
        }

        @Override
        public int getMaxEnergyStored() {
            return (int) energy.capacity();
        }

        @Override
        public boolean canExtract() {
            return false;
        }

        @Override
        public boolean canReceive() {
            return !control.stopped();
        }
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        energy.save(tag, "gt.laser.energy");
        tag.putBoolean("gt.stopped", control.stopped());
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        energy.load(tag, "gt.laser.energy");
        control.restoreStopped(tag.getBoolean("gt.stopped"));
    }
}
