package gregtech.engine.energy;

import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.energy.EnergyType;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;

/** Native environmental and inspection hooks on top of the shared GT energy protocol. */
public interface IEnergyBlock extends EnergyBlock {
    default boolean isFireProof(Direction side) {
        return false;
    }

    default boolean isWaterProof(Direction side) {
        return false;
    }

    default boolean isRainProof(Direction side) {
        return false;
    }

    default boolean isThunderProof(Direction side) {
        return false;
    }

    /** Real undersized packets consumed by the gate without entering storage. */
    default void onInsufficientEnergy(EnergyType type, @Nullable Direction side) {}

    // Native transfers use the same gate locally, without going through the addon service.
    @Override
    default long doEnergyInjection(EnergyType type, @Nullable Direction side, long size, long amount, boolean execute) {
        return EnergyBlockDefaults.doEnergyInjection(this, type, side, size, amount, execute);
    }

    @Override
    default long doEnergyExtraction(
            EnergyType type, @Nullable Direction side, long size, long amount, boolean execute) {
        return EnergyBlockDefaults.doEnergyExtraction(this, type, side, size, amount, execute);
    }
}
