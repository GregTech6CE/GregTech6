package gregtech.bridge.inventory;

import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemHandlerModifiable;
import javax.annotation.Nullable;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
*///?} else {
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
//?}

/**
 * Single-point adapter between {@link GTItemHandler} / {@link GTItemHandlerModifiable} and
 * loader-native {@code IItemHandler} / {@code IItemHandlerModifiable}.
 *
 * <p>Symmetric unwrapping guarantees that round-tripping a GT handler through native capability
 * registration and back (or an external native handler through a GT relay and back) preserves
 * reference identity and modifiable capability without double-wrapping.</p>
 */
public final class ItemHandlerAdapters {
    private ItemHandlerAdapters() {}

    @Nullable
    public static IItemHandler toNative(@Nullable GTItemHandler handler) {
        if (handler == null) return null;
        if (handler instanceof FromNativeModifiable wrapped) return wrapped.delegate();
        if (handler instanceof FromNative wrapped) return wrapped.delegate();
        if (handler instanceof GTItemHandlerModifiable modifiable) return new ToNativeModifiable(modifiable);
        return new ToNative(handler);
    }

    @Nullable
    public static GTItemHandler fromNative(@Nullable IItemHandler handler) {
        if (handler == null) return null;
        if (handler instanceof ToNativeModifiable wrapped) return wrapped.delegate();
        if (handler instanceof ToNative wrapped) return wrapped.delegate();
        if (handler instanceof IItemHandlerModifiable modifiable) return new FromNativeModifiable(modifiable);
        return new FromNative(handler);
    }

    private record ToNative(GTItemHandler delegate) implements IItemHandler {
        @Override
        public int getSlots() {
            return delegate.getSlots();
        }

        @Override
        public @NotNull ItemStack getStackInSlot(int slot) {
            return delegate.getStackInSlot(slot);
        }

        @Override
        public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return delegate.insertItem(slot, stack, simulate);
        }

        @Override
        public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            return delegate.extractItem(slot, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return delegate.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return delegate.isItemValid(slot, stack);
        }
    }

    private record ToNativeModifiable(GTItemHandlerModifiable delegate) implements IItemHandlerModifiable {
        @Override
        public int getSlots() {
            return delegate.getSlots();
        }

        @Override
        public @NotNull ItemStack getStackInSlot(int slot) {
            return delegate.getStackInSlot(slot);
        }

        @Override
        public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return delegate.insertItem(slot, stack, simulate);
        }

        @Override
        public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            return delegate.extractItem(slot, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return delegate.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return delegate.isItemValid(slot, stack);
        }

        @Override
        public void setStackInSlot(int slot, @NotNull ItemStack stack) {
            delegate.setStackInSlot(slot, stack);
        }
    }

    private record FromNative(IItemHandler delegate) implements GTItemHandler {
        @Override
        public int getSlots() {
            return delegate.getSlots();
        }

        @Override
        public @NotNull ItemStack getStackInSlot(int slot) {
            return delegate.getStackInSlot(slot);
        }

        @Override
        public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return delegate.insertItem(slot, stack, simulate);
        }

        @Override
        public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            return delegate.extractItem(slot, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return delegate.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return delegate.isItemValid(slot, stack);
        }
    }

    private record FromNativeModifiable(IItemHandlerModifiable delegate) implements GTItemHandlerModifiable {
        @Override
        public int getSlots() {
            return delegate.getSlots();
        }

        @Override
        public @NotNull ItemStack getStackInSlot(int slot) {
            return delegate.getStackInSlot(slot);
        }

        @Override
        public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return delegate.insertItem(slot, stack, simulate);
        }

        @Override
        public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            return delegate.extractItem(slot, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return delegate.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return delegate.isItemValid(slot, stack);
        }

        @Override
        public void setStackInSlot(int slot, @NotNull ItemStack stack) {
            delegate.setStackInSlot(slot, stack);
        }
    }
}
