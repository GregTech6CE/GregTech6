package gregtech.content.blockentity;

import gregtech.api.energy.EnergyType;
import gregtech.api.machine.HeatHandler;
import gregtech.content.cover.CoverItems;
import gregtech.content.cover.PanelCoverHost;
import gregtech.content.data.GregTechConstants;
import gregtech.engine.energy.IEnergyBlock;
import gregtech.engine.machine.EnergyView;
import java.util.Collection;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;

/** Native GT machine endpoints use the entity itself for both the packet gate and its lock. */
public interface WithMachineEnergy extends IEnergyBlock {
    /** Query-only facet. The host keeps the actual packet gate, lock and mutation hooks. */
    interface InputView {
        Collection<EnergyType> types();

        boolean supports(EnergyType type);

        boolean accepts(EnergyType type, @Nullable Direction side, boolean theoretical);

        long recommended(EnergyType type, @Nullable Direction side);

        long minimum(EnergyType type, @Nullable Direction side);

        long maximum(EnergyType type, @Nullable Direction side);

        long demanded(EnergyType type, @Nullable Direction side, long size);

        long stored(EnergyType type, @Nullable Direction side);

        long capacity(EnergyType type, @Nullable Direction side);
    }

    interface Input extends WithMachineEnergy {
        InputView energyInput();

        @Override
        default boolean isEnergyType(EnergyType type, @Nullable Direction side, boolean emitting) {
            return energyInput().supports(type);
        }

        @Override
        default Collection<EnergyType> getEnergyTypes(@Nullable Direction side) {
            return energyInput().types();
        }

        @Override
        default boolean isEnergyAcceptingFrom(EnergyType type, @Nullable Direction side, boolean theoretical) {
            return (theoretical || permitsTransfer(false)) && energyInput().accepts(type, side, theoretical);
        }

        @Override
        default boolean isEnergyEmittingTo(EnergyType type, @Nullable Direction side, boolean theoretical) {
            return false;
        }

        @Override
        default long getEnergyDemanded(EnergyType type, @Nullable Direction side, long size) {
            return energyInput().demanded(type, side, size);
        }

        @Override
        default long getEnergySizeInputRecommended(EnergyType type, @Nullable Direction side) {
            return energyInput().recommended(type, side);
        }

        @Override
        default long getEnergySizeInputMin(EnergyType type, @Nullable Direction side) {
            return energyInput().minimum(type, side);
        }

        @Override
        default long getEnergySizeInputMax(EnergyType type, @Nullable Direction side) {
            return energyInput().maximum(type, side);
        }

        @Override
        default long getEnergyStored(EnergyType type, @Nullable Direction side) {
            return energyInput().stored(type, side);
        }

        @Override
        default long getEnergyCapacity(EnergyType type, @Nullable Direction side) {
            return energyInput().capacity(type, side);
        }

        // A recipe budget is not an independently accessible capacitor.
        @Override
        default Collection<EnergyType> getEnergyCapacitorTypes(@Nullable Direction side) {
            return java.util.List.of();
        }

        @Override
        default long getEnergySizeOutputRecommended(EnergyType type, @Nullable Direction side) {
            return 1;
        }

        @Override
        default long getEnergySizeOutputMin(EnergyType type, @Nullable Direction side) {
            return 1;
        }

        @Override
        default long getEnergySizeOutputMax(EnergyType type, @Nullable Direction side) {
            return 1;
        }
    }

    /** Single-kind devices share type discovery; the block entity remains the GT packet endpoint. */
    interface Single extends WithMachineEnergy {
        EnergyType energyType();

        @Override
        default Collection<EnergyType> getEnergyTypes(@Nullable Direction side) {
            return java.util.List.of(energyType());
        }

        @Override
        default boolean isEnergyType(EnergyType type, @Nullable Direction side, boolean emitting) {
            return type == energyType();
        }
    }

    /** Both directions use the same stock. Device-specific limits and overloads stay on the host. */
    interface Capacitor extends Single {
        EnergyView energyStore();

        @Override
        default long getEnergyStored(EnergyType type, @Nullable Direction side) {
            return type == energyType() ? energyStore().stored() : 0;
        }

        @Override
        default long getEnergyCapacity(EnergyType type, @Nullable Direction side) {
            return type == energyType() ? energyStore().capacity() : 0;
        }
    }

    /** GT inspection of a heat buffer, independent of the device's packet faces and structure gates. */
    interface Thermal extends WithMachineEnergy, HeatHandler {
        /** An exchanger with an unknown configured output still has heat, but no GT energy type. */
        default @Nullable EnergyType thermalEnergyType() {
            return EnergyType.HU;
        }

        @Override
        default Collection<EnergyType> getEnergyTypes(@Nullable Direction side) {
            var type = thermalEnergyType();
            return type == null ? java.util.List.of() : java.util.List.of(type);
        }

        @Override
        default long getEnergyStored(EnergyType type, @Nullable Direction side) {
            return type != null && type == thermalEnergyType() ? heatStored() : 0;
        }

        @Override
        default long getEnergyCapacity(EnergyType type, @Nullable Direction side) {
            return type != null && type == thermalEnergyType() ? heatCapacity() : 0;
        }

        /** A buffered HU balance is not a tile temperature. */
        @Override
        default long temperatureK() {
            return GregTechConstants.DEF_ENV_TEMP;
        }
    }

    /** Non-recipe receiver. Demand and the packet acceptance rule belong to the device. */
    interface Receiver extends Single {
        @Override
        default boolean isEnergyType(EnergyType type, @Nullable Direction side, boolean emitting) {
            return !emitting && type == energyType();
        }

        @Override
        default boolean isEnergyAcceptingFrom(EnergyType type, @Nullable Direction side, boolean theoretical) {
            return type == energyType() && hasEnergySurface(side) && (theoretical || permitsTransfer(false));
        }

        @Override
        default boolean isEnergyEmittingTo(EnergyType type, @Nullable Direction side, boolean theoretical) {
            return false;
        }
    }

    /** Fixed-packet push source, never a pull endpoint. Do not advertise the working buffer as a battery. */
    interface Output extends Capacitor {
        @Override
        EnergyView.Output energyStore();

        boolean outputSide(@Nullable Direction side);

        boolean outputEnabled();

        @Override
        default boolean isEnergyType(EnergyType type, @Nullable Direction side, boolean emitting) {
            return emitting && type == energyType() && outputSide(side);
        }

        @Override
        default boolean isEnergyAcceptingFrom(EnergyType type, @Nullable Direction side, boolean theoretical) {
            return false;
        }

        @Override
        default boolean isEnergyEmittingTo(EnergyType type, @Nullable Direction side, boolean theoretical) {
            return isEnergyType(type, side, true) && (theoretical || permitsTransfer(false) && outputEnabled());
        }

        @Override
        default long getEnergySizeOutputRecommended(EnergyType type, @Nullable Direction side) {
            return isEnergyType(type, side, true) ? energyStore().packetSize() : 0;
        }

        @Override
        default long getEnergySizeOutputMin(EnergyType type, @Nullable Direction side) {
            return getEnergySizeOutputRecommended(type, side);
        }

        @Override
        default long getEnergySizeOutputMax(EnergyType type, @Nullable Direction side) {
            return getEnergySizeOutputRecommended(type, side);
        }

        @Override
        default Collection<EnergyType> getEnergyCapacitorTypes(@Nullable Direction side) {
            return java.util.List.of();
        }
    }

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
