package gregtech.engine.fluid;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
//?}

/** Prepare one container on a copy, then commit one held item and return any output overflow. */
public final class HandContainerTransfer {
    private HandContainerTransfer() {}
    public record Filled(ItemStack container, int amount) {}
    public static Filled prepare(ItemStack held, FluidStack offered, boolean requireAll) {
        if (held.isEmpty() || offered.isEmpty()) return null;
        var handler = gregtech.engine.stack.StackCompat.fluidHandler(held.copyWithCount(1));
        if (handler == null) return null;
        int possible = handler.fill(offered.copy(), IFluidHandler.FluidAction.SIMULATE);
        if (possible <= 0 || requireAll && possible < offered.getAmount()) return null;
        int filled = handler.fill(offered.copy(), IFluidHandler.FluidAction.EXECUTE);
        if (filled <= 0 || requireAll && filled < offered.getAmount()) return null;
        return new Filled(handler.getContainer(), filled);
    }
    /** Fill and publish one container, then notify the physical source. */
    public static boolean fillFrom(FluidTransferSource source, Player player, InteractionHand hand) {
        var held = player.getItemInHand(hand);
        if (held.isEmpty()) return false;
        var item = gregtech.engine.stack.StackCompat.fluidHandler(held.copyWithCount(1));
        if (item == null) return false;
        var available = source.drain(Integer.MAX_VALUE, IFluidHandler.FluidAction.SIMULATE);
        if (available.isEmpty()) return false;
        try (var notifications = new FluidTransferNotifications()) {
            int sent = source.transferOut(available, notifications.receive(offered -> {
                int room = Math.min(offered.getAmount(), item.fill(offered.copy(), IFluidHandler.FluidAction.SIMULATE));
                if (room <= 0 || !source.permitsReservedOutput(offered)) return 0;
                int accepted = FluidTransferSource.deliver(FluidCompat.copyWithAmount(offered, room),
                        portion -> item.fill(portion, IFluidHandler.FluidAction.EXECUTE));
                return source.permitsReservedOutput(offered) ? accepted : 0;
            }));
            if (sent == 0) return false;
            replaceOne(player, hand, item.getContainer());
            return true;
        }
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
