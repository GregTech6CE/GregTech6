package gregtech.util;

import gregtech.content.tool.PlayerBlockHarvest;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** GT container contents retain their original stacks; only actual stack-size limits split them. */
public final class GTItemDrops {
    private GTItemDrops() {}

    public static void dropItemStack(Level level, double x, double y, double z, ItemStack stack) {
        dropItemStack(level, null, x, y, z, stack);
    }

    public static void dropAtCenter(Level level, BlockPos source, ItemStack stack) {
        dropItemStack(level, source, source.getX() + .5, source.getY() + .5, source.getZ() + .5, stack);
    }

    public static void dropAtCorner(Level level, BlockPos source, ItemStack stack) {
        dropItemStack(level, source, source.getX(), source.getY(), source.getZ(), stack);
    }

    private static void dropItemStack(
            Level level, @Nullable BlockPos source, double x, double y, double z, ItemStack stack) {
        if (level == null || level.isClientSide || stack == null || stack.isEmpty()) return;
        int maximum = Math.max(1, stack.getMaxStackSize());
        while (!stack.isEmpty()) {
            int count = Math.min(maximum, stack.getCount());
            ItemEntity entity = new ItemEntity(level, x, y, z, stack.split(count));
            entity.setDefaultPickUpDelay();
            if (source == null || !PlayerBlockHarvest.captureMachineRemovalDrop(level, source, entity))
                level.addFreshEntity(entity);
        }
    }

    public static void dropContents(Level level, BlockPos pos, Container inventory) {
        if (level == null || level.isClientSide) return;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.removeItemNoUpdate(slot);
            dropAtCenter(level, pos, stack);
        }
        inventory.setChanged();
    }
}
