package gregtech.engine.inventory;

import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackCompat;
import java.util.function.BooleanSupplier;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * Version-neutral slot-backed item stack inventory matching Forge/NeoForge {@code ItemStackHandler}
 * semantics and NBT layout.
 */
public class GTItemStackHandler implements GTItemHandlerModifiable {
    protected NonNullList<ItemStack> stacks;

    public GTItemStackHandler() {
        this(1);
    }

    public GTItemStackHandler(int size) {
        this.stacks = NonNullList.withSize(size, ItemStack.EMPTY);
    }

    public GTItemStackHandler(NonNullList<ItemStack> stacks) {
        this.stacks = stacks;
    }

    public void setSize(int size) {
        this.stacks = NonNullList.withSize(size, ItemStack.EMPTY);
    }

    @Override
    public void setStackInSlot(int slot, @NotNull ItemStack stack) {
        validateSlotIndex(slot);
        this.stacks.set(slot, stack);
        onContentsChanged(slot);
    }

    @Override
    public int getSlots() {
        return stacks.size();
    }

    @Override
    public @NotNull ItemStack getStackInSlot(int slot) {
        validateSlotIndex(slot);
        return this.stacks.get(slot);
    }

    @Override
    public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }

        if (!isItemValid(slot, stack)) {
            return stack;
        }
        return insertAccepted(slot, stack, simulate, () -> true);
    }

    /** Admission has already run; do not call a recipe predicate again after checking its route. */
    protected final ItemStack insertAccepted(int slot, ItemStack stack, boolean simulate, BooleanSupplier canCommit) {
        validateSlotIndex(slot);

        ItemStack existing = this.stacks.get(slot);
        int count = existing.getCount();
        int limit = getStackLimit(slot, stack);

        if (!existing.isEmpty()) {
            if (!StackCompat.mergeable(stack, existing)) {
                return stack;
            }
            limit -= count;
        }

        if (limit <= 0) {
            return stack;
        }

        boolean reachedLimit = stack.getCount() > limit;

        if (!simulate) {
            ItemStack inserted = reachedLimit && existing.isEmpty() ? stack.copyWithCount(limit) : stack;
            if (!canCommit.getAsBoolean()
                    || slot >= stacks.size()
                    || stacks.get(slot) != existing
                    || existing.getCount() != count) return stack;
            if (existing.isEmpty()) stacks.set(slot, inserted);
            else existing.grow(reachedLimit ? limit : stack.getCount());
            onContentsChanged(slot);
        }

        return reachedLimit ? stack.copyWithCount(stack.getCount() - limit) : ItemStack.EMPTY;
    }

    @Override
    public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (amount <= 0) {
            return ItemStack.EMPTY;
        }

        validateSlotIndex(slot);

        ItemStack existing = this.stacks.get(slot);
        if (existing.isEmpty()) {
            return ItemStack.EMPTY;
        }

        int toExtract = Math.min(amount, existing.getMaxStackSize());

        if (existing.getCount() <= toExtract) {
            if (!simulate) {
                this.stacks.set(slot, ItemStack.EMPTY);
                onContentsChanged(slot);
                return existing;
            } else {
                return existing.copy();
            }
        } else {
            if (!simulate) {
                this.stacks.set(slot, existing.copyWithCount(existing.getCount() - toExtract));
                onContentsChanged(slot);
            }
            return existing.copyWithCount(toExtract);
        }
    }

    @Override
    public int getSlotLimit(int slot) {
        return StackCompat.defaultSlotLimit();
    }

    protected int getStackLimit(int slot, @NotNull ItemStack stack) {
        return Math.min(getSlotLimit(slot), stack.getMaxStackSize());
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        return true;
    }

    /**
     * Serializes non-empty slots and {@code Size} using the standard {@code ItemStackHandler} NBT
     * layout.
     */
    public CompoundTag saveNbt(@Nullable HolderLookup.Provider lookup) {
        ListTag list = new ListTag();
        for (int i = 0; i < stacks.size(); i++) {
            ItemStack stack = stacks.get(i);
            if (!stack.isEmpty()) {
                Tag saved = NbtCompat.saveItem(stack, lookup);
                if (saved instanceof CompoundTag itemTag) {
                    itemTag.putInt("Slot", i);
                    list.add(itemTag);
                }
            }
        }
        CompoundTag nbt = new CompoundTag();
        nbt.put("Items", list);
        nbt.putInt("Size", stacks.size());
        return nbt;
    }

    /**
     * Restores slots from the standard {@code ItemStackHandler} NBT layout without mutating
     * {@code tag} or firing {@link #onContentsChanged(int)}, invoking {@link #onLoad()} once.
     */
    public void loadNbt(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        setSize(tag.contains("Size", Tag.TAG_INT) ? tag.getInt("Size") : stacks.size());
        ListTag list = tag.getList("Items", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag itemTag = list.getCompound(i);
            int slot = itemTag.getInt("Slot");
            if (slot >= 0 && slot < stacks.size()) {
                ItemStack parsed = NbtCompat.readItem(itemTag, lookup);
                if (!parsed.isEmpty()) {
                    stacks.set(slot, parsed);
                }
            }
        }
        onLoad();
    }

    protected void validateSlotIndex(int slot) {
        if (slot < 0 || slot >= stacks.size()) {
            throw new RuntimeException("Slot " + slot + " not in valid range - [0," + stacks.size() + ")");
        }
    }

    protected void onLoad() {}

    protected void onContentsChanged(int slot) {}
}
