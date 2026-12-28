package gregtech.engine.inventory.menu;

import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.inventory.GTItemHandler;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Ghost slot that displays a fluid tank's contents directly from its native {@link FluidAmount}
 * sprite and tint with an amount overlay. Cannot be manipulated by the player.
 */
public class SlotFluid extends GTItemSlot {
    private final int tankIndex;
    private final boolean isInput;
    private FluidAmount fluid = FluidAmount.EMPTY;
    private long amount, capacity;

    public SlotFluid(GTItemHandler dummy, int slotIndex, int x, int y, int tankIndex, boolean isInput) {
        super(dummy, slotIndex, x, y);
        this.tankIndex = tankIndex;
        this.isInput = isInput;
    }

    public int tankIndex() {
        return tankIndex;
    }

    public boolean isInput() {
        return isInput;
    }

    public FluidAmount fluid() {
        return fluid;
    }

    public long amount() {
        return amount;
    }

    public long capacity() {
        return capacity;
    }

    public void setFluid(FluidAmount f, long amount, long capacity) {
        this.fluid = f != null ? f : FluidAmount.EMPTY;
        this.amount = Math.max(0, amount);
        this.capacity = Math.max(0, capacity);
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return false;
    }

    @Override
    public boolean mayPickup(Player player) {
        return false;
    }
}
