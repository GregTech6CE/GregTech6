package gregtech.engine.energy;

import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.energy.EnergyType;
import gregtech.content.data.GregTechTags;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;

/** Shared packet rules for native and addon endpoints, based on GT6 {@code TileEntityBase01Root}. */
public final class EnergyBlockDefaults {
    private EnergyBlockDefaults() {}

    private static boolean validPacket(@Nullable EnergyType type, long size, long amount) {
        return size != 0 && size != Long.MIN_VALUE && amount > 0 && GregTechTags.Energy.isKnown(type);
    }

    public static long doEnergyInjection(
            EnergyBlock self,
            EnergyType energyType,
            @Nullable Direction side,
            long size,
            long amount,
            boolean doInject) {
        if (!validPacket(energyType, size, amount) || !self.isEnergyAcceptingFrom(energyType, side, false)) {
            return 0;
        }
        long minimum = self.getEnergySizeInputMin(energyType, side);
        // The upstream gate consumes undersized packets without calling doInject. Keep inspection informed.
        if (doInject
                && self instanceof IEnergyBlock machine
                && !GregTechTags.Energy.isSizeIrrelevant(energyType)
                && Math.abs(size) < minimum) machine.onInsufficientEnergy(energyType, side);
        return EnergyGate.gateInjection(
                energyType, true, size, minimum, amount, () -> self.doInject(energyType, side, size, amount, doInject));
    }

    public static long doEnergyExtraction(
            EnergyBlock self,
            EnergyType energyType,
            @Nullable Direction side,
            long size,
            long amount,
            boolean doExtract) {
        if (!validPacket(energyType, size, amount) || !self.isEnergyEmittingTo(energyType, side, false)) {
            return 0;
        }
        return EnergyGate.gateExtraction(
                energyType,
                true,
                size,
                self.getEnergySizeOutputMin(energyType, side),
                amount,
                () -> self.doExtract(energyType, side, size, amount, doExtract));
    }
}
