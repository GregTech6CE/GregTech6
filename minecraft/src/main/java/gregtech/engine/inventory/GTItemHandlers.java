package gregtech.engine.inventory;

import gregtech.bridge.stack.StackCompat;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import javax.annotation.Nullable;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

/** Version-neutral item-handler insertion helpers and standard wrappers. */
public final class GTItemHandlers {
    private static final GTItemHandlerModifiable EMPTY = new EmptyItemHandler();

    private GTItemHandlers() {}

    /** Inserts {@code stack} into the first accepting slots of {@code dest} in slot order. */
    public static @NotNull ItemStack insertItem(
            @Nullable GTItemHandler dest, @NotNull ItemStack stack, boolean simulate) {
        return insertItem(dest, stack, simulate, null);
    }

    /** A receiver can close the source route during admission or between two slots. */
    public static @NotNull ItemStack insertItem(
            @Nullable GTItemHandler dest, @NotNull ItemStack stack, boolean simulate, @Nullable BooleanSupplier open) {
        if (dest == null || stack.isEmpty()) {
            return stack;
        }
        for (int i = 0; i < dest.getSlots(); i++) {
            if (open != null && !open.getAsBoolean()) break;
            stack = open == null ? dest.insertItem(i, stack, simulate) : dest.insertItem(i, stack, simulate, open);
            if (stack.isEmpty()) {
                return ItemStack.EMPTY;
            }
        }
        return stack;
    }

    /**
     * Inserts {@code stack} into {@code dest}, merging into existing matching stacks before
     * occupying empty slots. Non-stackable items fall back to {@link #insertItem}.
     */
    public static @NotNull ItemStack insertItemStacked(
            @Nullable GTItemHandler dest, @NotNull ItemStack stack, boolean simulate) {
        if (dest == null || stack.isEmpty()) {
            return stack;
        }
        if (!stack.isStackable()) {
            return insertItem(dest, stack, simulate);
        }

        int size = dest.getSlots();
        for (int i = 0; i < size; i++) {
            ItemStack slot = dest.getStackInSlot(i);
            if (!slot.isEmpty() && StackCompat.mergeable(slot, stack)) {
                stack = dest.insertItem(i, stack, simulate);
                if (stack.isEmpty()) {
                    break;
                }
            }
        }

        if (!stack.isEmpty()) {
            for (int i = 0; i < size; i++) {
                if (dest.getStackInSlot(i).isEmpty()) {
                    stack = dest.insertItem(i, stack, simulate);
                    if (stack.isEmpty()) {
                        break;
                    }
                }
            }
        }
        return stack;
    }

    /** Exposes the half-open slot slice {@code [minSlot, maxSlotExclusive)} of {@code compose}. */
    public static GTItemHandlerModifiable range(GTItemHandlerModifiable compose, int minSlot, int maxSlotExclusive) {
        return new RangedItemHandler(compose, minSlot, maxSlotExclusive);
    }

    /** Adapts a vanilla {@link Container} to {@link GTItemHandlerModifiable}. */
    public static GTItemHandlerModifiable ofContainer(Container inv) {
        return new ContainerItemHandler(inv);
    }

    /** Returns an immutable zero-slot {@link GTItemHandlerModifiable} singleton. */
    public static GTItemHandlerModifiable empty() {
        return EMPTY;
    }

    private static final class RangedItemHandler implements GTItemHandlerModifiable {
        private final GTItemHandlerModifiable compose;
        private final int minSlot;
        private final int maxSlot;

        RangedItemHandler(GTItemHandlerModifiable compose, int minSlot, int maxSlotExclusive) {
            Objects.requireNonNull(compose, "compose");
            if (minSlot < 0) {
                throw new IllegalArgumentException("Min slot must be non-negative: " + minSlot);
            }
            if (maxSlotExclusive <= minSlot) {
                throw new IllegalArgumentException("Max slot must be greater than min slot");
            }
            this.compose = compose;
            this.minSlot = minSlot;
            this.maxSlot = maxSlotExclusive;
        }

        @Override
        public int getSlots() {
            return maxSlot - minSlot;
        }

        @Override
        public @NotNull ItemStack getStackInSlot(int slot) {
            return checkSlot(slot) ? compose.getStackInSlot(slot + minSlot) : ItemStack.EMPTY;
        }

        @Override
        public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return checkSlot(slot) ? compose.insertItem(slot + minSlot, stack, simulate) : stack;
        }

        @Override
        public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            return checkSlot(slot) ? compose.extractItem(slot + minSlot, amount, simulate) : ItemStack.EMPTY;
        }

        @Override
        public void setStackInSlot(int slot, @NotNull ItemStack stack) {
            if (checkSlot(slot)) {
                compose.setStackInSlot(slot + minSlot, stack);
            }
        }

        @Override
        public int getSlotLimit(int slot) {
            return checkSlot(slot) ? compose.getSlotLimit(slot + minSlot) : 0;
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return checkSlot(slot) && compose.isItemValid(slot + minSlot, stack);
        }

        private boolean checkSlot(int localSlot) {
            return localSlot >= 0 && localSlot + minSlot < maxSlot;
        }
    }

    private static final class ContainerItemHandler implements GTItemHandlerModifiable {
        private final Container inv;

        ContainerItemHandler(Container inv) {
            this.inv = Objects.requireNonNull(inv, "inv");
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (o == null || getClass() != o.getClass()) return false;
            ContainerItemHandler that = (ContainerItemHandler) o;
            return inv.equals(that.inv);
        }

        @Override
        public int hashCode() {
            return inv.hashCode();
        }

        @Override
        public int getSlots() {
            return inv.getContainerSize();
        }

        @Override
        public @NotNull ItemStack getStackInSlot(int slot) {
            return inv.getItem(slot);
        }

        @Override
        public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            if (stack.isEmpty()) {
                return ItemStack.EMPTY;
            }

            ItemStack stackInSlot = inv.getItem(slot);
            if (!stackInSlot.isEmpty()) {
                if (stackInSlot.getCount() >= Math.min(stackInSlot.getMaxStackSize(), getSlotLimit(slot))) {
                    return stack;
                }
                if (!StackCompat.mergeable(stack, stackInSlot)) {
                    return stack;
                }
                if (!inv.canPlaceItem(slot, stack)) {
                    return stack;
                }

                int room = Math.min(stack.getMaxStackSize(), getSlotLimit(slot)) - stackInSlot.getCount();
                if (stack.getCount() <= room) {
                    if (!simulate) {
                        ItemStack copy = stack.copy();
                        copy.grow(stackInSlot.getCount());
                        inv.setItem(slot, copy);
                        inv.setChanged();
                    }
                    return ItemStack.EMPTY;
                } else {
                    ItemStack remainder = stack.copy();
                    if (!simulate) {
                        ItemStack merged = remainder.split(room);
                        merged.grow(stackInSlot.getCount());
                        inv.setItem(slot, merged);
                        inv.setChanged();
                        return remainder;
                    } else {
                        remainder.shrink(room);
                        return remainder;
                    }
                }
            } else {
                if (!inv.canPlaceItem(slot, stack)) {
                    return stack;
                }
                int limit = Math.min(stack.getMaxStackSize(), getSlotLimit(slot));
                if (limit < stack.getCount()) {
                    ItemStack remainder = stack.copy();
                    if (!simulate) {
                        inv.setItem(slot, remainder.split(limit));
                        inv.setChanged();
                        return remainder;
                    } else {
                        remainder.shrink(limit);
                        return remainder;
                    }
                } else {
                    if (!simulate) {
                        inv.setItem(slot, stack);
                        inv.setChanged();
                    }
                    return ItemStack.EMPTY;
                }
            }
        }

        @Override
        public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (amount <= 0) {
                return ItemStack.EMPTY;
            }

            ItemStack stackInSlot = inv.getItem(slot);
            if (stackInSlot.isEmpty()) {
                return ItemStack.EMPTY;
            }

            if (simulate) {
                if (stackInSlot.getCount() < amount) {
                    return stackInSlot.copy();
                } else {
                    return stackInSlot.copyWithCount(amount);
                }
            } else {
                int toExtract = Math.min(stackInSlot.getCount(), amount);
                ItemStack extracted = inv.removeItem(slot, toExtract);
                inv.setChanged();
                return extracted;
            }
        }

        @Override
        public void setStackInSlot(int slot, @NotNull ItemStack stack) {
            inv.setItem(slot, stack);
        }

        @Override
        public int getSlotLimit(int slot) {
            return inv.getMaxStackSize();
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return inv.canPlaceItem(slot, stack);
        }
    }

    private static final class EmptyItemHandler implements GTItemHandlerModifiable {
        @Override
        public int getSlots() {
            return 0;
        }

        @Override
        public @NotNull ItemStack getStackInSlot(int slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return stack;
        }

        @Override
        public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public void setStackInSlot(int slot, @NotNull ItemStack stack) {}

        @Override
        public int getSlotLimit(int slot) {
            return 0;
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return false;
        }
    }
}
