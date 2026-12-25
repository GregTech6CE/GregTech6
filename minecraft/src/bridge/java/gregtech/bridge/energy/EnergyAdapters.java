package gregtech.bridge.energy;

import gregtech.engine.energy.GTEnergyStorage;
import javax.annotation.Nullable;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.energy.IEnergyStorage;
*///?} else {
import net.minecraftforge.energy.IEnergyStorage;
//?}

/**
 * Single-point adapter between {@link GTEnergyStorage} and loader-native {@code IEnergyStorage}.
 *
 * <p>Symmetric unwrapping guarantees that round-tripping a GT storage through native capability
 * registration and back (or an external native storage through a GT relay and back) preserves
 * reference identity without double-wrapping.</p>
 */
public final class EnergyAdapters {
    private EnergyAdapters() {}

    @Nullable
    public static IEnergyStorage toNative(@Nullable GTEnergyStorage storage) {
        if (storage == null) return null;
        if (storage instanceof FromNative wrapped) return wrapped.delegate();
        return new ToNative(storage);
    }

    @Nullable
    public static GTEnergyStorage fromNative(@Nullable IEnergyStorage storage) {
        if (storage == null) return null;
        if (storage instanceof ToNative wrapped) return wrapped.delegate();
        return new FromNative(storage);
    }

    private record ToNative(GTEnergyStorage delegate) implements IEnergyStorage {
        @Override
        public int receiveEnergy(int maxReceive, boolean simulate) {
            return delegate.receiveEnergy(maxReceive, simulate);
        }

        @Override
        public int extractEnergy(int maxExtract, boolean simulate) {
            return delegate.extractEnergy(maxExtract, simulate);
        }

        @Override
        public int getEnergyStored() {
            return delegate.getEnergyStored();
        }

        @Override
        public int getMaxEnergyStored() {
            return delegate.getMaxEnergyStored();
        }

        @Override
        public boolean canExtract() {
            return delegate.canExtract();
        }

        @Override
        public boolean canReceive() {
            return delegate.canReceive();
        }
    }

    private record FromNative(IEnergyStorage delegate) implements GTEnergyStorage {
        @Override
        public int receiveEnergy(int maxReceive, boolean simulate) {
            return delegate.receiveEnergy(maxReceive, simulate);
        }

        @Override
        public int extractEnergy(int maxExtract, boolean simulate) {
            return delegate.extractEnergy(maxExtract, simulate);
        }

        @Override
        public int getEnergyStored() {
            return delegate.getEnergyStored();
        }

        @Override
        public int getMaxEnergyStored() {
            return delegate.getMaxEnergyStored();
        }

        @Override
        public boolean canExtract() {
            return delegate.canExtract();
        }

        @Override
        public boolean canReceive() {
            return delegate.canReceive();
        }
    }
}
