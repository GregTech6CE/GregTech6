package gregtech.engine.fluid;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Prepare one container on a copy, then commit one held item and return any output overflow. */
public final class HandContainerTransfer {
    private HandContainerTransfer() {}

    public record Filled(ItemStack container, int amount) {}

    public static Filled prepare(ItemStack held, FluidAmount offered, boolean requireAll) {
        if (held.isEmpty() || offered == null || offered.isEmpty()) return null;
        var handler = gregtech.engine.stack.StackCompat.gtFluidHandler(held.copyWithCount(1));
        if (handler == null) return null;
        int possible = handler.fill(offered, GTFluidHandler.FluidAction.SIMULATE);
        if (possible <= 0 || requireAll && possible < offered.amount()) return null;
        int filled = handler.fill(offered, GTFluidHandler.FluidAction.EXECUTE);
        if (filled <= 0 || requireAll && filled < offered.amount()) return null;
        return new Filled(handler.getContainer(), filled);
    }

    public static void replaceOne(Player player, InteractionHand hand, ItemStack result) {
        ItemStack remainder = player.getItemInHand(hand).copy();
        remainder.shrink(1);
        if (remainder.isEmpty()) player.setItemInHand(hand, result);
        else {
            player.setItemInHand(hand, remainder);
            give(player, result);
        }
    }

    public static void give(Player player, ItemStack stack) {
        if (!stack.isEmpty() && !player.addItem(stack)) player.drop(stack, false);
    }
}
