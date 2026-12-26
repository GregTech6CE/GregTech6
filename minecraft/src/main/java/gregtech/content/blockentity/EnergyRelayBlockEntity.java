package gregtech.content.blockentity;

import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.energy.EnergyType;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.content.data.GregTechTags;
import gregtech.engine.energy.GTEnergyStorage;
import gregtech.engine.energy.IEnergyBlock;
import java.util.*;
import java.util.function.BiFunction;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Forwards signed GT energy queries and external FE; subclasses own target resolution. */
public abstract class EnergyRelayBlockEntity extends CapabilityRelayBlockEntity implements IEnergyBlock {
    private final Map<Direction, GTEnergyStorage> flux = new EnumMap<>(Direction.class);
    private static final gregtech.engine.logistics.RelayVisitSet<EnergyRelayBlockEntity> ACTIVE =
            new gregtech.engine.logistics.RelayVisitSet<>();

    protected EnergyRelayBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        exposeEnergy(this::energyPort);
    }

    protected abstract boolean supportsEnergy();

    private @Nullable GTEnergyStorage energyPort(@Nullable Direction side) {
        if (isRemoved() || !supportsEnergy() || side == null) return null;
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
                            recipient -> recipient.receiveEnergy(amount, simulate));
        }

        @Override
        public int extractEnergy(int amount, boolean simulate) {
            return amount <= 0
                    ? 0
                    : forward(
                            side,
                            BlockCapabilities::energyStorage,
                            0,
                            recipient -> recipient.extractEnergy(amount, simulate));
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
        if (!supportsEnergy() || side == null || level == null || isRemoved()) return absent;
        var visited = ACTIVE.get();
        if (!visited.add(this)) return absent;
        try {
            var destination = target(side);
            if (destination == null) return absent;
            var destinationLevel = targetLevel(destination);
            if (!destinationLevel.hasChunkAt(destination.position())) return absent;
            var entity = destinationLevel.getBlockEntity(destination.position());
            if (entity == null || entity.isRemoved()) return absent;
            if (!(entity instanceof EnergyBlock energy)) return absent;
            return operation.apply(energy, destination.side());
        } finally {
            visited.remove(this);
            if (visited.isEmpty()) ACTIVE.remove();
        }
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
        if (!permitsTransfer(execute) || !GregTechTags.Energy.isKnown(type)) return 0;
        return forwardEnergy(
                side,
                0L,
                (recipient, recipientSide) -> recipient.doEnergyInjection(type, recipientSide, size, amount, execute));
    }

    @Override
    public long doEnergyExtraction(EnergyType type, Direction side, long size, long amount, boolean execute) {
        if (!permitsTransfer(execute) || !GregTechTags.Energy.isKnown(type)) return 0;
        return forwardEnergy(
                side,
                0L,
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
