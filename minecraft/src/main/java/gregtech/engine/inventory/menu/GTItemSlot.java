package gregtech.engine.inventory.menu;

import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemHandlerModifiable;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * Pure-vanilla {@link Slot} backed by a {@link GTItemHandler}, replacing loader
 * {@code SlotItemHandler} without mutating the backing slot during capacity queries.
 */
public class GTItemSlot extends Slot {
    private static final Container EMPTY_INVENTORY = new SimpleContainer(0);
    private final GTItemHandler itemHandler;
    protected final int index;

    public GTItemSlot(GTItemHandler itemHandler, int index, int xPosition, int yPosition) {
        super(EMPTY_INVENTORY, index, xPosition, yPosition);
        this.itemHandler = itemHandler;
        this.index = index;
    }

    @Override
    public boolean mayPlace(@NotNull ItemStack stack) {
        return !stack.isEmpty() && itemHandler.isItemValid(index, stack);
    }

    @Override
    public @NotNull ItemStack getItem() {
        return getItemHandler().getStackInSlot(index);
    }

    @Override
    public void set(@NotNull ItemStack stack) {
        ((GTItemHandlerModifiable) getItemHandler()).setStackInSlot(index, stack);
        setChanged();
    }

    @Override
    public void onQuickCraft(@NotNull ItemStack oldStackIn, @NotNull ItemStack newStackIn) {}

    @Override
    public int getMaxStackSize() {
        return itemHandler.getSlotLimit(index);
    }

    @Override
    public int getMaxStackSize(@NotNull ItemStack stack) {
        return Math.min(stack.getMaxStackSize(), getMaxStackSize());
    }

    @Override
    public boolean mayPickup(Player playerIn) {
        return !getItemHandler().extractItem(index, 1, true).isEmpty();
    }

    @Override
    public @NotNull ItemStack remove(int amount) {
        return getItemHandler().extractItem(index, amount, false);
    }

    public GTItemHandler getItemHandler() {
        return itemHandler;
    }

    @Override
    public boolean isSameInventory(Slot other) {
        return other instanceof GTItemSlot slot && slot.itemHandler == this.itemHandler;
    }
}
