package gregtech.engine.inventory;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Local contents only: never traverse sided capabilities that may proxy another block. */
public interface BlockContents {
    void dropContents();

    /** Empty every slot before spawning the first item, since entity listeners can reenter the owner. */
    static ItemStack[] take(GTItemHandlerModifiable inventory) {
        var drops = new ItemStack[inventory.getSlots()];
        for (int slot = 0; slot < drops.length; slot++) {
            drops[slot] = inventory.getStackInSlot(slot).copy();
            inventory.setStackInSlot(slot, ItemStack.EMPTY);
        }
        return drops;
    }

    static void drop(BlockEntity owner, GTItemHandlerModifiable inventory) {
        if (owner.getLevel() == null || owner.getLevel().isClientSide || inventory == null) return;
        for (var stack : take(inventory)) drop(owner, stack);
    }

    static void drop(BlockEntity owner, ItemStack stack) {
        if (owner.getLevel() == null || owner.getLevel().isClientSide || stack == null || stack.isEmpty()) return;
        var pos = owner.getBlockPos();
        gregtech.util.GTItemDrops.dropItemStack(
                owner.getLevel(), pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5, stack.copy());
    }
}
