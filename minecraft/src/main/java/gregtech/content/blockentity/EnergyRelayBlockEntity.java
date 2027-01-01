package gregtech.content.blockentity;

import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.energy.EnergyType;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.content.data.GregTechTags;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.energy.GTEnergyStorage;
import gregtech.engine.energy.IEnergyBlock;
import java.util.*;
import java.util.function.BiFunction;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Forwards signed GT energy queries and external FE; subclasses own target resolution. */
public abstract class EnergyRelayBlockEntity extends CapabilityRelayBlockEntity implements IEnergyBlock {
    private final Map<Direction, GTEnergyStorage> flux = new EnumMap<>(Direction.class);

    protected EnergyRelayBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        exposeEnergy(this::energyPort);
    }

    protected abstract boolean supportsEnergy();

    private @Nullable GTEnergyStorage energyPort(@Nullable Direction side) {
        if (isRemoved() || side == null || !exposes(side) || !supportsEnergy()) return null;
        return flux.computeIfAbsent(side, EnergyRelay::new);
    }

    private final class EnergyRelay implements GTEnergyStorage {
        private final Direction side;

        EnergyRelay(Direction side) {
            this.side = side;
        }

        @Override
        public int receiveEnergy(int amount, boolean simulate) {
            return amount <= 0
                    ? 0
                    : forward(
                            side,
                            BlockCapabilities::energyStorage,
                            0,
                            !simulate,
                            (recipient, open) -> open.getAsBoolean() ? recipient.receiveEnergy(amount, simulate) : 0);
        }

        @Override
        public int extractEnergy(int amount, boolean simulate) {
            return amount <= 0
                    ? 0
                    : forward(
                            side,
                            BlockCapabilities::energyStorage,
                            0,
                            !simulate,
                            (recipient, open) -> open.getAsBoolean() ? recipient.extractEnergy(amount, simulate) : 0);
        }

        @Override
        public int getEnergyStored() {
            return forward(side, BlockCapabilities::energyStorage, 0, GTEnergyStorage::getEnergyStored);
        }

        @Override
        public int getMaxEnergyStored() {
            return forward(side, BlockCapabilities::energyStorage, 0, GTEnergyStorage::getMaxEnergyStored);
        }

        @Override
        public boolean canExtract() {
            return forward(side, BlockCapabilities::energyStorage, false, GTEnergyStorage::canExtract);
        }

        @Override
        public boolean canReceive() {
            return forward(side, BlockCapabilities::energyStorage, false, GTEnergyStorage::canReceive);
        }
    }

    private <T> T forwardEnergy(Direction side, T absent, BiFunction<EnergyBlock, Direction, T> operation) {
        return forwardEnergy(side, absent, false, operation);
    }

    /** Keep the remote endpoint and the cycle guard for both halves of a machine pull. */
    public final long pullEnergy(EnergyType type, Direction side, long size, LongSupplier demand) {
        if (!GregTechTags.Energy.isKnown(type) || !permitsTransfer(true) || !supportsEnergy()) return 0;
        record Source(EnergyBlock block, Direction face) {}
        return forward(
                side,
                (entity, face) -> entity instanceof EnergyBlock source ? new Source(source, face) : null,
                0L,
                true,
                (source, open) -> EnergyTransfer.pull(
                        source.block(),
                        type,
                        source.face(),
                        size,
                        () -> open.getAsBoolean() && supportsEnergy() ? demand.getAsLong() : 0));
    }

    private <T> T forwardEnergy(
            Direction side, T absent, boolean execute, BiFunction<EnergyBlock, Direction, T> operation) {
        if (side == null || level == null || !permitsTransfer(execute) || !supportsEnergy()) return absent;
        return this.<Supplier<T>, T>forward(
                side,
                (entity, face) -> entity instanceof EnergyBlock energy ? () -> operation.apply(energy, face) : null,
                absent,
                execute,
                (action, open) -> open.getAsBoolean() && supportsEnergy() ? action.get() : absent);
    }

    @Override
    public boolean isEnergyType(EnergyType type, Direction side, boolean emitting) {
        return forwardEnergy(
                side, false, (recipient, recipientSide) -> recipient.isEnergyType(type, recipientSide, emitting));
    }

    @Override
    public Collection<EnergyType> getEnergyTypes(Direction side) {
        return forwardEnergy(
                side, List.of(), (recipient, recipientSide) -> List.copyOf(recipient.getEnergyTypes(recipientSide)));
    }

    @Override
    public boolean isEnergyAcceptingFrom(EnergyType type, Direction side, boolean theoretical) {
        return forwardEnergy(
                side,
                false,
                (recipient, recipientSide) -> recipient.isEnergyAcceptingFrom(type, recipientSide, theoretical));
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType type, Direction side, boolean theoretical) {
        return forwardEnergy(
                side,
                false,
                (recipient, recipientSide) -> recipient.isEnergyEmittingTo(type, recipientSide, theoretical));
    }

    @Override
    public long doEnergyInjection(EnergyType type, Direction side, long size, long amount, boolean execute) {
        if (!GregTechTags.Energy.isKnown(type)) return 0;
        return forwardEnergy(
                side,
                0L,
                execute,
                (recipient, recipientSide) -> recipient.doEnergyInjection(type, recipientSide, size, amount, execute));
    }

    @Override
    public long doEnergyExtraction(EnergyType type, Direction side, long size, long amount, boolean execute) {
        if (!GregTechTags.Energy.isKnown(type)) return 0;
        return forwardEnergy(
                side,
                0L,
                execute,
                (recipient, recipientSide) -> recipient.doEnergyExtraction(type, recipientSide, size, amount, execute));
    }

    @Override
    public long getEnergyDemanded(EnergyType type, Direction side, long size) {
        return size == 0 || size == Long.MIN_VALUE
                ? 0
                : forwardEnergy(
                        side, 0L, (recipient, recipientSide) -> recipient.getEnergyDemanded(type, recipientSide, size));
    }

    @Override
    public long getEnergyOffered(EnergyType type, Direction side, long size) {
        return size == 0 || size == Long.MIN_VALUE
                ? 0
                : forwardEnergy(
                        side, 0L, (recipient, recipientSide) -> recipient.getEnergyOffered(type, recipientSide, size));
    }

    @Override
    public long getEnergySizeInputMin(EnergyType type, Direction side) {
        return forwardEnergy(
                side, 0L, (recipient, recipientSide) -> recipient.getEnergySizeInputMin(type, recipientSide));
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType type, Direction side) {
        return forwardEnergy(
                side, 0L, (recipient, recipientSide) -> recipient.getEnergySizeInputRecommended(type, recipientSide));
    }

    @Override
    public long getEnergySizeInputMax(EnergyType type, Direction side) {
        return forwardEnergy(
                side, 0L, (recipient, recipientSide) -> recipient.getEnergySizeInputMax(type, recipientSide));
    }

    @Override
    public long getEnergySizeOutputMin(EnergyType type, Direction side) {
        return forwardEnergy(
                side, 0L, (recipient, recipientSide) -> recipient.getEnergySizeOutputMin(type, recipientSide));
    }

    @Override
    public long getEnergySizeOutputRecommended(EnergyType type, Direction side) {
        return forwardEnergy(
                side, 0L, (recipient, recipientSide) -> recipient.getEnergySizeOutputRecommended(type, recipientSide));
    }

    @Override
    public long getEnergySizeOutputMax(EnergyType type, Direction side) {
        return forwardEnergy(
                side, 0L, (recipient, recipientSide) -> recipient.getEnergySizeOutputMax(type, recipientSide));
    }

    @Override
    public boolean hasEnergySurface(Direction side) {
        return forwardEnergy(side, false, (recipient, recipientSide) -> recipient.hasEnergySurface(recipientSide));
    }

    @Override
    public boolean isEnergyCapacitorType(EnergyType type, Direction side) {
        return forwardEnergy(
                side, false, (recipient, recipientSide) -> recipient.isEnergyCapacitorType(type, recipientSide));
    }

    @Override
    public long getEnergyStored(EnergyType type, Direction side) {
        return forwardEnergy(side, 0L, (recipient, recipientSide) -> recipient.getEnergyStored(type, recipientSide));
    }

    @Override
    public long getEnergyCapacity(EnergyType type, Direction side) {
        return forwardEnergy(side, 0L, (recipient, recipientSide) -> recipient.getEnergyCapacity(type, recipientSide));
    }

    @Override
    public Collection<EnergyType> getEnergyCapacitorTypes(Direction side) {
        return forwardEnergy(
                side,
                List.of(),
                (recipient, recipientSide) -> List.copyOf(recipient.getEnergyCapacitorTypes(recipientSide)));
    }
}
