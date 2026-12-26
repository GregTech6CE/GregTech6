package gregtech.engine.machine;

import gregtech.bridge.stack.HandlerNbt;
import gregtech.engine.inventory.GTItemHandler;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;

/** Machine-owned slots. Menus use the two physical handlers, transfers use the combined view. */
public final class MachineItemStore {
    private final MachineItemHandler items;
    private final MachineItemHandler potions;
    private final GTItemHandler view = new View();

    public MachineItemStore(int inputs, int outputs, int potionInputs, Runnable onChanged) {
        items = new MachineItemHandler(inputs + outputs, inputs, onChanged);
        potions = potionInputs > 0 ? new MachineItemHandler(potionInputs, potionInputs, onChanged) : null;
        if (potions != null) {
            items.setInputFilter(stack -> !(stack.getItem() instanceof PotionItem));
            potions.setInputFilter(stack -> stack.getItem() instanceof PotionItem);
        }
    }

    public MachineItemHandler items() {
        return items;
    }

    @Nullable
    public MachineItemHandler potionInput() {
        return potions;
    }

    public int potionCount() {
        return potions == null ? 0 : potions.getSlots();
    }

    public int visibleInputs() {
        return items.inputCount() + potionCount();
    }

    public GTItemHandler view() {
        return view;
    }

    public boolean hasInputSpace() {
        for (int i = 0; i < visibleInputs(); i++) {
            var stack = view.getStackInSlot(i);
            if (stack.isEmpty() || stack.getCount() < Math.min(stack.getMaxStackSize(), view.getSlotLimit(i)))
                return true;
        }
        return false;
    }

    public boolean hasOutput() {
        for (int i = items.inputCount(); i < items.getSlots(); i++)
            if (!items.getStackInSlot(i).isEmpty()) return true;
        return false;
    }

    public void save(CompoundTag tag, String itemKey, String potionKey, @Nullable HolderLookup.Provider lookup) {
        HandlerNbt.save(tag, itemKey, items, lookup);
        if (potions != null) HandlerNbt.save(tag, potionKey, potions, lookup);
    }

    public void load(CompoundTag tag, String itemKey, String potionKey, @Nullable HolderLookup.Provider lookup) {
        loadSlots(tag, itemKey, items, lookup);
        if (potions != null) loadSlots(tag, potionKey, potions, lookup);
    }

    private static void loadSlots(
            CompoundTag tag, String key, MachineItemHandler slots, @Nullable HolderLookup.Provider lookup) {
        // Full load, not a tracking delta. Missing slots must reset without notifying the machine.
        if (tag.contains(key, Tag.TAG_COMPOUND)) HandlerNbt.load(tag, key, slots, lookup);
        else slots.setSize(slots.getSlots());
    }

    /** Ordinary inputs, dedicated potion inputs, then ordinary outputs. */
    private final class View implements GTItemHandler {
        private boolean potionSlot(int slot) {
            return slot >= items.inputCount() && slot < visibleInputs();
        }

        private int ordinarySlot(int slot) {
            return slot < items.inputCount() ? slot : slot - potionCount();
        }

        @Override
        public int getSlots() {
            return items.getSlots() + potionCount();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            if (slot < 0 || slot >= getSlots()) return ItemStack.EMPTY;
            return potionSlot(slot)
                    ? potions.getStackInSlot(slot - items.inputCount())
                    : items.getStackInSlot(ordinarySlot(slot));
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (slot < 0 || slot >= visibleInputs()) return stack;
            return potionSlot(slot)
                    ? potions.insertItem(slot - items.inputCount(), stack, simulate)
                    : items.insertItem(slot, stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (slot < visibleInputs() || slot >= getSlots()) return ItemStack.EMPTY;
            return items.extractItem(ordinarySlot(slot), amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            if (slot < 0 || slot >= getSlots()) return 0;
            return potionSlot(slot)
                    ? potions.getSlotLimit(slot - items.inputCount())
                    : items.getSlotLimit(ordinarySlot(slot));
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            if (slot < 0 || slot >= visibleInputs()) return false;
            return potionSlot(slot)
                    ? potions.isItemValid(slot - items.inputCount(), stack)
                    : items.isItemValid(slot, stack);
        }
    }
}
