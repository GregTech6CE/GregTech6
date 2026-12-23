package gregtech.engine.energy;

import gregtech.api.energy.EnergyType;

/** Metadata for energy conductors (GT6 {@code ITileEntityEnergyDataConductor}). */
public interface IEnergyConductor {

    boolean isEnergyConducting(EnergyType energyType);

    long getEnergyMaxSize(EnergyType energyType);

    long getEnergyMaxPackets(EnergyType energyType);

    long getEnergyLossPerMeter(EnergyType energyType);
}
