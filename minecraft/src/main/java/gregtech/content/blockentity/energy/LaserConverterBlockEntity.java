package gregtech.content.blockentity.energy;

import gregtech.api.energy.EnergyType;
import gregtech.content.block.energy.LaserConverterBlock;
import gregtech.content.blockentity.GTEnergyBlockEntity;
import gregtech.content.energy.LaserSpec;
import gregtech.content.registry.GTBlockEntities;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.energy.GTEnergyStorage;
import gregtech.engine.energy.LaserWorkRules;
import gregtech.engine.energy.MachineEnvironmentalChecks;
import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

/** Packet-preserving conversion, with the original 50% EU/LU and 8:1 RF/LU ratios. */
public final class LaserConverterBlockEntity extends GTEnergyBlockEntity
        implements gregtech.api.platform.machine.MachineControl.Provider {
    private long energy;
    private boolean stopped;
    private boolean emitted;
    private final gregtech.engine.energy.EnergyConversionMeter conversionMeter =
            new gregtech.engine.energy.EnergyConversionMeter();

    public gregtech.engine.energy.EnergyConversionMeter conversionMeter() {
        return conversionMeter;
    }

    public long lastInput() {
        return level == null ? 0 : conversionMeter.input(level.getGameTime());
    }

    public long lastOutput() {
        return level == null ? 0 : conversionMeter.output(level.getGameTime());
    }

    private final gregtech.api.platform.machine.MachineControl control =
            gregtech.engine.machine.MachineControls.switchable(
                    this,
                    () -> !this.stopped,
                    value -> {
                        this.stopped = !value;
                        setChanged();
                    },
                    () -> getBlockState().getValue(LaserConverterBlock.ACTIVE),
                    () -> emitted);

    @Override
    public gregtech.api.platform.machine.MachineControl machineControl(Direction side) {
        return control;
    }

    private final GTEnergyStorage forgeEnergy = new ForgeEnergyInput();

    private final class ForgeEnergyInput implements GTEnergyStorage {
        @Override
        public int receiveEnergy(int amount, boolean simulate) {
            if (stopped || amount <= 0) return 0;
            int accepted = (int) Math.min(amount, spec().input() * 2 - energy);
            if (!simulate && accepted > 0) {
                energy += accepted;
                if (level != null) conversionMeter.input(level.getGameTime(), accepted);
                setChanged();
            }
            return accepted;
        }

        @Override
        public int extractEnergy(int amount, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored() {
            return (int) energy;
        }

        @Override
        public int getMaxEnergyStored() {
            return (int) (spec().input() * 2);
        }

        @Override
        public boolean canExtract() {
            return false;
        }

        @Override
        public boolean canReceive() {
            return !stopped;
        }
    }

    public LaserConverterBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.LASER_CONVERTER.get(), pos, state);
    }

    public LaserSpec spec() {
        return ((LaserConverterBlock) getBlockState().getBlock()).spec();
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
        stopped = !stopped;
        setChanged();
    }

    public void tick() {
        if (level == null || level.isClientSide) return;
        long output = LaserWorkRules.converted(spec(), energy);
        boolean active = LaserWorkRules.active(spec(), output, stopped);
        emitted = active && EnergyTransfer.emitEnergyToSide(spec().outputType(), front(), output, 1, this) > 0;
        if (emitted) conversionMeter.output(level.getGameTime(), output, 1);
        // These four GT6 converters waste their per-tick supply even if their output is disconnected.
        if (energy != 0) {
            energy = 0;
            setChanged();
        }
        if (getBlockState().getValue(LaserConverterBlock.ACTIVE) != active)
            level.setBlockAndUpdate(worldPosition, getBlockState().setValue(LaserConverterBlock.ACTIVE, active));
        if (active) MachineEnvironmentalChecks.tick(this);
    }

    @Override
    public boolean isEnergyType(EnergyType type, Direction side, boolean emitting) {
        return type == (emitting ? spec().outputType() : spec().inputType());
    }

    @Override
    public Collection<EnergyType> getEnergyTypes(Direction side) {
        return List.of(spec().inputType(), spec().outputType());
    }

    @Override
    public boolean isEnergyAcceptingFrom(EnergyType type, Direction side, boolean theoretical) {
        return type == spec().inputType()
                && (theoretical || !stopped)
                && LaserWorkRules.acceptsFace(
                        spec().backInputOnly(), front().ordinal(), side == null ? -1 : side.ordinal());
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType type, Direction side, boolean theoretical) {
        return type == spec().outputType() && (side == null || side == front());
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType type, Direction side) {
        return type == spec().inputType() ? spec().input() : 0;
    }

    @Override
    public long getEnergySizeOutputRecommended(EnergyType type, Direction side) {
        return type == spec().outputType() ? spec().output() : 0;
    }

    @Override
    public long getEnergyDemanded(EnergyType type, Direction side, long size) {
        return isEnergyAcceptingFrom(type, side, false) && size > 0 ? (spec().input() * 2 - energy) / size : 0;
    }

    @Override
    public long getEnergyOffered(EnergyType type, Direction side, long size) {
        return 0;
    }

    @Override
    public long doInject(EnergyType type, Direction side, long size, long amount, boolean execute) {
        if (size <= 0 || amount <= 0 || size > spec().input() * 2 || !isEnergyAcceptingFrom(type, side, false))
            return 0;
        long accepted = LaserWorkRules.packets(spec(), energy, size, amount);
        if (execute && accepted > 0) {
            energy += size * accepted;
            if (level != null) conversionMeter.input(level.getGameTime(), size * accepted);
            setChanged();
        }
        return accepted;
    }

    @Override
    public long getEnergyStored(EnergyType type, Direction side) {
        return type == spec().inputType() ? energy : 0;
    }

    @Override
    public long getEnergyCapacity(EnergyType type, Direction side) {
        return type == spec().inputType() ? spec().input() * 2 : 0;
    }

    @Override
    protected @Nullable GTEnergyStorage getEnergyCapability(@Nullable Direction side) {
        return spec().kind() == LaserSpec.Kind.FLUX && (side == null || side != front()) ? forgeEnergy : null;
    }

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        tag.putLong("gt.laser.energy", energy);
        tag.putBoolean("gt.stopped", stopped);
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        energy = LaserWorkRules.stored(spec(), tag.getLong("gt.laser.energy"));
        stopped = tag.getBoolean("gt.stopped");
    }
}
