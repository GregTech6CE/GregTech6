package gregtech.content.blockentity;

import gregtech.engine.capability.BlockCapabilities;
import gregtech.engine.energy.EnergyBlockViews;
import gregtech.engine.energy.IEnergyBlock;
import gregtech.content.data.GregTechTags.Tag;
import net.minecraft.core.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.energy.IEnergyStorage;
*///?} else {
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
//?}
import java.util.*;
import java.util.function.BiFunction;

/** Forwards signed GT energy queries and external FE; subclasses own target resolution. */
public abstract class EnergyRelayBlockEntity extends CapabilityRelayBlockEntity implements IEnergyBlock {
//? if >=1.21.1 {
    /*private final Map<Direction, IEnergyStorage> flux = new EnumMap<>(Direction.class);
*///?} else {
    private final Map<Direction, LazyOptional<IEnergyStorage>> flux = new EnumMap<>(Direction.class);
//?}
    private static final gregtech.engine.logistics.RelayVisitSet<EnergyRelayBlockEntity> ACTIVE =
            new gregtech.engine.logistics.RelayVisitSet<>();

    protected EnergyRelayBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    protected abstract boolean supportsEnergy();

//? if >=1.21.1 {
    /*public IEnergyStorage fluxHandler(Direction side) {
        if (isRemoved() || !supportsEnergy() || side == null) return null;
        return flux.computeIfAbsent(side, EnergyRelay::new);
    }
*///?} else {
    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
        if (!isRemoved() && supportsEnergy() && side != null && cap == ForgeCapabilities.ENERGY)
            return flux.computeIfAbsent(side, key -> LazyOptional.of(() -> new EnergyRelay(key))).cast();
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        flux.values().forEach(LazyOptional::invalidate);
        flux.clear();
    }
//?}

    private final class EnergyRelay implements IEnergyStorage {
        private final Direction side;

        EnergyRelay(Direction side) {
            this.side = side;
        }

        @Override
        public int receiveEnergy(int amount, boolean simulate) {
            return amount <= 0
                    ? 0
                    : forward(side, BlockCapabilities::energyStorage, 0, recipient -> recipient.receiveEnergy(amount, simulate));
        }

        @Override
        public int extractEnergy(int amount, boolean simulate) {
            return amount <= 0
                    ? 0
                    : forward(side, BlockCapabilities::energyStorage, 0, recipient -> recipient.extractEnergy(amount, simulate));
        }

        @Override
        public int getEnergyStored() {
            return forward(side, BlockCapabilities::energyStorage, 0, IEnergyStorage::getEnergyStored);
        }

        @Override
        public int getMaxEnergyStored() {
            return forward(side, BlockCapabilities::energyStorage, 0, IEnergyStorage::getMaxEnergyStored);
        }

        @Override
        public boolean canExtract() {
            return forward(side, BlockCapabilities::energyStorage, false, IEnergyStorage::canExtract);
        }

        @Override
        public boolean canReceive() {
            return forward(side, BlockCapabilities::energyStorage, false, IEnergyStorage::canReceive);
        }
    }
    private <T> T forwardEnergy(Direction side, T absent, BiFunction<IEnergyBlock, Direction, T> operation) {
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
            IEnergyBlock energy = EnergyBlockViews.view(entity);
            if (energy == null) return absent;
            return operation.apply(energy, destination.side());
        } finally {
            visited.remove(this);
            if (visited.isEmpty()) ACTIVE.remove();
        }
    }

    @Override
    public boolean isEnergyType(Tag type, Direction side, boolean emitting) {
        return forwardEnergy(side, false, (recipient, recipientSide) -> recipient.isEnergyType(type, recipientSide, emitting));
    }

    @Override
    public Collection<Tag> getEnergyTypes(Direction side) {
        return forwardEnergy(side, List.of(), (recipient, recipientSide) -> List.copyOf(recipient.getEnergyTypes(recipientSide)));
    }

    @Override
    public boolean isEnergyAcceptingFrom(Tag type, Direction side, boolean theoretical) {
        return forwardEnergy(side, false, (recipient, recipientSide) -> recipient.isEnergyAcceptingFrom(type, recipientSide, theoretical));
    }

    @Override
    public boolean isEnergyEmittingTo(Tag type, Direction side, boolean theoretical) {
        return forwardEnergy(side, false, (recipient, recipientSide) -> recipient.isEnergyEmittingTo(type, recipientSide, theoretical));
    }

    @Override
    public long doEnergyInjection(Tag type, Direction side, long size, long amount, boolean execute) {
        return forwardEnergy(side, 0L, (recipient, recipientSide) -> recipient.doEnergyInjection(type, recipientSide, size, amount, execute));
    }

    @Override
    public long doEnergyExtraction(Tag type, Direction side, long size, long amount, boolean execute) {
        return forwardEnergy(side, 0L, (recipient, recipientSide) -> recipient.doEnergyExtraction(type, recipientSide, size, amount, execute));
    }

    @Override
    public long getEnergyDemanded(Tag type, Direction side, long size) {
        return size == 0 || size == Long.MIN_VALUE ? 0 :
                forwardEnergy(side, 0L, (recipient, recipientSide) -> recipient.getEnergyDemanded(type, recipientSide, size));
    }

    @Override
    public long getEnergyOffered(Tag type, Direction side, long size) {
        return size == 0 || size == Long.MIN_VALUE ? 0 :
                forwardEnergy(side, 0L, (recipient, recipientSide) -> recipient.getEnergyOffered(type, recipientSide, size));
    }

    @Override
    public long getEnergySizeInputMin(Tag type, Direction side) {
        return forwardEnergy(side, 0L, (recipient, recipientSide) -> recipient.getEnergySizeInputMin(type, recipientSide));
    }

    @Override
    public long getEnergySizeInputRecommended(Tag type, Direction side) {
        return forwardEnergy(side, 0L, (recipient, recipientSide) -> recipient.getEnergySizeInputRecommended(type, recipientSide));
    }

    @Override
    public long getEnergySizeInputMax(Tag type, Direction side) {
        return forwardEnergy(side, 0L, (recipient, recipientSide) -> recipient.getEnergySizeInputMax(type, recipientSide));
    }

    @Override
    public long getEnergySizeOutputMin(Tag type, Direction side) {
        return forwardEnergy(side, 0L, (recipient, recipientSide) -> recipient.getEnergySizeOutputMin(type, recipientSide));
    }

    @Override
    public long getEnergySizeOutputRecommended(Tag type, Direction side) {
        return forwardEnergy(side, 0L, (recipient, recipientSide) -> recipient.getEnergySizeOutputRecommended(type, recipientSide));
    }

    @Override
    public long getEnergySizeOutputMax(Tag type, Direction side) {
        return forwardEnergy(side, 0L, (recipient, recipientSide) -> recipient.getEnergySizeOutputMax(type, recipientSide));
    }

    @Override
    public boolean hasEnergySurface(Direction side) {
        return forwardEnergy(side, false, (recipient, recipientSide) -> recipient.hasEnergySurface(recipientSide));
    }

    @Override
    public boolean isEnergyCapacitorType(Tag type, Direction side) {
        return forwardEnergy(side, false, (recipient, recipientSide) -> recipient.isEnergyCapacitorType(type, recipientSide));
    }

    @Override
    public long getEnergyStored(Tag type, Direction side) {
        return forwardEnergy(side, 0L, (recipient, recipientSide) -> recipient.getEnergyStored(type, recipientSide));
    }

    @Override
    public long getEnergyCapacity(Tag type, Direction side) {
        return forwardEnergy(side, 0L, (recipient, recipientSide) -> recipient.getEnergyCapacity(type, recipientSide));
    }

    @Override
    public Collection<Tag> getEnergyCapacitorTypes(Direction side) {
        return forwardEnergy(side, List.of(), (recipient, recipientSide) -> List.copyOf(recipient.getEnergyCapacitorTypes(recipientSide)));
    }
}
