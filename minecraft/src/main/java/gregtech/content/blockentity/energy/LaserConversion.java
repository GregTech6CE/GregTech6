package gregtech.content.blockentity.energy;

import gregtech.content.energy.LaserSpec;
import gregtech.engine.energy.EnergyConversionMeter;
import gregtech.engine.energy.GTEnergyStorage;
import gregtech.engine.energy.LaserWorkRules;
import gregtech.engine.machine.ControlPanel;
import gregtech.engine.machine.runtime.Change;
import gregtech.engine.machine.runtime.PartContext;

/** GT packets and FE share one input budget; a laser spends the entire tick even with no receiver. */
final class LaserConversion implements GTEnergyStorage {
    private final PartContext context;
    private final LaserSpec spec;
    private final ControlPanel control;
    private long energy;
    final EnergyConversionMeter meter = new EnergyConversionMeter();

    LaserConversion(PartContext context, LaserSpec spec, ControlPanel control) {
        this.context = context;
        this.spec = spec;
        this.control = control;
    }

    long accept(long size, long amount, boolean execute) {
        if (control.stopped()) return 0;
        long accepted = LaserWorkRules.packets(spec, energy, size, amount);
        if (execute && accepted > 0) {
            energy += size * accepted;
            var level = context.owner().getLevel();
            if (level != null) meter.input(level.getGameTime(), size * accepted);
            context.changed(Change.SAVE);
        }
        return accepted;
    }

    long output() {
        return LaserWorkRules.converted(spec, energy);
    }

    void dissipate() {
        if (energy == 0) return;
        energy = 0;
        context.changed(Change.SAVE);
    }

    void restore(long savedEnergy) {
        energy = LaserWorkRules.stored(spec, savedEnergy);
    }

    @Override
    public int receiveEnergy(int amount, boolean simulate) {
        return (int) accept(1, amount, !simulate);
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
        return (int) LaserWorkRules.capacity(spec);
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
