package gregtech.engine.energy;

/**
 * Version-neutral external flux/energy storage port exposed by GT block entities
 * and queried on adjacent blocks.
 *
 * <p>On Forge 1.20.1 / NeoForge 1.21.1 this maps 1:1 to {@code IEnergyStorage} at the
 * bridge boundary ({@code EnergyAdapters}). On future transactional loaders (e.g.
 * {@code EnergyHandler}), {@code EnergyAdapters} absorbs transaction opening/commit.</p>
 */
public interface GTEnergyStorage {
    int receiveEnergy(int maxReceive, boolean simulate);

    int extractEnergy(int maxExtract, boolean simulate);

    int getEnergyStored();

    int getMaxEnergyStored();

    boolean canExtract();

    boolean canReceive();
}
