package gregtech.engine.machine;

import gregtech.bridge.stack.HandlerNbt;
import gregtech.bridge.stack.StackCompat;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemStackHandler;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/** One slot order for processing, menus, transfers and removal: ordinary inputs, dedicated inputs, outputs. */
public final class MachineItemStore extends GTItemStackHandler {
    /** Matching items belong only in this range. A manual range is hidden from pipes and automatic transfers. */
    public record DedicatedInputs(String key, int count, Predicate<ItemStack> accepts, boolean automated) {
        public DedicatedInputs {
            if (key.isEmpty() || count < 1 || accepts == null)
                throw new IllegalArgumentException("Invalid input range");
        }
    }

    private final int ordinary;
    private final Runnable onChanged;
    private Predicate<ItemStack> inputFilter = stack -> true;
    private BooleanSupplier emptyInputsOnly = () -> false;

    @Nullable
    private final DedicatedInputs dedicated;

    private final GTItemHandler view = new View();

    public MachineItemStore(int inputs, int outputs, Runnable onChanged) {
        this(inputs, outputs, null, onChanged);
    }

    public MachineItemStore(int inputs, int outputs, @Nullable DedicatedInputs dedicated, Runnable onChanged) {
        super(inputs + outputs + size(dedicated));
        ordinary = inputs;
        this.dedicated = dedicated;
        this.onChanged = onChanged;
    }

    private static int size(@Nullable DedicatedInputs inputs) {
        return inputs == null ? 0 : inputs.count();
    }

    public int inputCount() {
        return ordinary + size(dedicated);
    }

    public void setEmptyInputsOnly(BooleanSupplier rule) {
        emptyInputsOnly = rule;
    }

    /** Physical restrictions on ordinary input slots apply to menus as well as automation. */
    public void setInputFilter(@Nullable Predicate<ItemStack> filter) {
        inputFilter = filter == null ? stack -> true : filter;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        if (slot < 0 || slot >= inputCount()) return false;
        if (dedicated != null && slot >= ordinary) return dedicated.accepts().test(stack);
        return inputFilter.test(stack)
                && (dedicated == null || !dedicated.accepts().test(stack));
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        return insertItem(slot, stack, simulate, () -> true);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate, BooleanSupplier canCommit) {
        if (stack.isEmpty() || !isItemValid(slot, stack)) return stack;
        return insertInput(slot, stack, simulate, canCommit);
    }

    ItemStack insertFromPort(
            int slot,
            ItemStack stack,
            boolean simulate,
            @Nullable Predicate<ItemStack> automatic,
            BooleanSupplier canCommit) {
        if (stack.isEmpty() || !visible(slot)) return stack;
        if (automatic == null ? !isItemValid(slot, stack) : !acceptsAutomaticInput(slot, stack, automatic))
            return stack;
        return insertInput(slot, simulate ? stack : stack.copy(), simulate, canCommit);
    }

    /** Internal commit: the port supplies the complete admission and binding check. */
    ItemStack insertInput(int slot, ItemStack stack, boolean simulate, BooleanSupplier canCommit) {
        if (emptyInputsOnly.getAsBoolean() && !getStackInSlot(slot).isEmpty()) return stack;
        return insertAccepted(slot, stack, simulate, canCommit);
    }

    @Override
    protected void onContentsChanged(int slot) {
        onChanged.run();
    }

    private boolean visible(int slot) {
        return slot >= 0
                && slot < getSlots()
                && (dedicated == null || dedicated.automated() || slot < ordinary || slot >= inputCount());
    }

    /** GT6 {@code MultiTileEntityBasicMachine.canInsertItem2} keeps surplus items in their original input slot. */
    public boolean acceptsAutomaticInput(int slot, ItemStack stack, Predicate<ItemStack> ordinaryFilter) {
        if (stack.isEmpty() || !visible(slot) || !isItemValid(slot, stack)) return false;
        if (slot >= ordinary) return true;
        if (!ordinaryFilter.test(stack)) return false;
        for (int i = 0; i < inputCount(); i++) {
            var existing = getStackInSlot(i);
            if (!existing.isEmpty() && StackCompat.sameItem(existing, stack)) return i == slot;
        }
        return true;
    }

    public GTItemHandler view() {
        return view;
    }

    public boolean hasInputSpace() {
        for (int i = 0; i < inputCount(); i++) {
            if (!visible(i)) continue;
            var item = getStackInSlot(i);
            if (item.isEmpty() || item.getCount() < Math.min(item.getMaxStackSize(), getSlotLimit(i))) return true;
        }
        return false;
    }

    public boolean hasOutput() {
        for (int i = inputCount(); i < getSlots(); i++) if (!getStackInSlot(i).isEmpty()) return true;
        return false;
    }

    public void save(CompoundTag tag, String key, @Nullable HolderLookup.Provider lookup) {
        if (dedicated == null) {
            HandlerNbt.save(tag, key, this, lookup);
            return;
        }
        // Only the persisted layout skips the dedicated range when numbering outputs.
        var main = mainSlice(key);
        var extra = new GTItemStackHandler(dedicated.count());
        for (int i = 0; i < main.getSlots(); i++) main.setStackInSlot(i, getStackInSlot(liveSlot(i)));
        for (int i = 0; i < extra.getSlots(); i++) extra.setStackInSlot(i, getStackInSlot(ordinary + i));
        HandlerNbt.save(tag, key, main, lookup);
        HandlerNbt.save(tag, dedicated.key(), extra, lookup);
    }

    public void load(CompoundTag tag, String key, @Nullable HolderLookup.Provider lookup) {
        if (dedicated == null) {
            if (tag.contains(key, Tag.TAG_COMPOUND)) HandlerNbt.load(tag, key, this, lookup);
            else setSize(getSlots());
            return;
        }
        var main = mainSlice(key);
        var extra = new GTItemStackHandler(dedicated.count());
        HandlerNbt.load(tag, key, main, lookup);
        HandlerNbt.load(tag, dedicated.key(), extra, lookup);
        // A full read replaces every slot, including missing entries, without firing change listeners.
        for (int i = 0; i < main.getSlots(); i++) stacks.set(liveSlot(i), main.getStackInSlot(i));
        for (int i = 0; i < extra.getSlots(); i++) stacks.set(ordinary + i, extra.getStackInSlot(i));
    }

    private GTItemStackHandler mainSlice(String key) {
        if (dedicated.key().equals(key)) throw new IllegalArgumentException("Duplicate inventory key: " + key);
        return new GTItemStackHandler(getSlots() - dedicated.count());
    }

    private int liveSlot(int saved) {
        return saved < ordinary ? saved : saved + size(dedicated);
    }

    private final class View implements GTItemHandler {
        @Override
        public int getSlots() {
            return MachineItemStore.this.getSlots();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return visible(slot) ? MachineItemStore.this.getStackInSlot(slot) : ItemStack.EMPTY;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return visible(slot) ? MachineItemStore.this.insertItem(slot, stack, simulate) : stack;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate, BooleanSupplier canCommit) {
            return visible(slot) ? MachineItemStore.this.insertItem(slot, stack, simulate, canCommit) : stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (slot < inputCount() || slot >= getSlots()) return ItemStack.EMPTY;
            return MachineItemStore.this.extractItem(slot, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return visible(slot) ? MachineItemStore.this.getSlotLimit(slot) : 0;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return visible(slot) && MachineItemStore.this.isItemValid(slot, stack);
        }
    }
}
