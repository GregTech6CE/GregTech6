package gregtech.content.blockentity;

import gregtech.api.energy.EnergyType;
import gregtech.content.cover.CoverItems;
import gregtech.content.cover.PanelCoverHost;
import gregtech.engine.energy.IEnergyBlock;
import java.util.Collection;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;

/** Native GT machine endpoints use the entity itself for both the packet gate and its lock. */
public interface WithMachineEnergy extends IEnergyBlock {
    /** Check the entity before the native packet gate, including its undersized-packet branch. */
    boolean permitsTransfer(boolean execute);

    @Override
    default boolean isEnergyType(EnergyType type, @Nullable Direction side, boolean emitting) {
        return false;
    }

    @Override
    default long getEnergyDemanded(EnergyType type, @Nullable Direction side, long size) {
        return 0;
    }

    @Override
    default long getEnergyOffered(EnergyType type, @Nullable Direction side, long size) {
        return 0;
    }

    @Override
    default long getEnergySizeInputRecommended(EnergyType type, @Nullable Direction side) {
        return 0;
    }

    @Override
    default long getEnergySizeOutputRecommended(EnergyType type, @Nullable Direction side) {
        return 0;
    }

    @Override
    default Collection<EnergyType> getEnergyTypes(@Nullable Direction side) {
        return java.util.List.of();
    }

    /** GT6 {@code TileEntityBase06Covers#isFireProof} family: an opaque cover shields its face. */
    private boolean hasOpaqueCover(@Nullable Direction side) {
        return side != null && this instanceof PanelCoverHost host && CoverItems.isOpaque(host.getCover(side));
    }

    @Override
    default boolean isFireProof(Direction side) {
        return hasOpaqueCover(side);
    }

    @Override
    default boolean isWaterProof(Direction side) {
        return hasOpaqueCover(side);
    }

    @Override
    default boolean isRainProof(Direction side) {
        return hasOpaqueCover(side);
    }

    @Override
    default boolean isThunderProof(Direction side) {
        return hasOpaqueCover(side);
    }

    @Override
    default long doEnergyInjection(EnergyType type, @Nullable Direction side, long size, long amount, boolean execute) {
        synchronized (this) {
            if (!permitsTransfer(execute)) return 0;
            return IEnergyBlock.super.doEnergyInjection(type, side, size, amount, execute);
        }
    }

    @Override
    default long doEnergyExtraction(
            EnergyType type, @Nullable Direction side, long size, long amount, boolean execute) {
        synchronized (this) {
            if (!permitsTransfer(execute)) return 0;
            return IEnergyBlock.super.doEnergyExtraction(type, side, size, amount, execute);
        }
    }

    /** Capacitor discovery follows actual storage implementations, not input/output conversion. */
    @Override
    default Collection<EnergyType> getEnergyCapacitorTypes(@Nullable Direction side) {
        return getEnergyTypes(side).stream()
                .filter(type -> getEnergyCapacity(type, side) > 0)
                .toList();
    }

    @Override
    default boolean isEnergyCapacitorType(EnergyType type, @Nullable Direction side) {
        return getEnergyCapacitorTypes(side).contains(type);
    }
}
