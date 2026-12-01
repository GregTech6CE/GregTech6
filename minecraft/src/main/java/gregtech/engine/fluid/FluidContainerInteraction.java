package gregtech.engine.fluid;

import gregtech.content.item.FluidDisplayItemLike;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
*///?} else {
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
//?}

/** Filled-first original interaction priority, with survival-equivalent creative container exchange. */
public final class FluidContainerInteraction {
    private FluidContainerInteraction() {}

    /** Client-safe container check; does not rely on unsynced client tank contents. */
    public static boolean canInteract(Player player, InteractionHand hand) {
        var held = player.getItemInHand(hand);
        return !held.isEmpty() && FluidUtil.getFluidHandler(held.copyWithCount(1)).isPresent();
    }

    /** Client-side prediction result for block interactions backed by {@link #use}. */
    public static InteractionResult clientResult(Player player, InteractionHand hand) {
        return canInteract(player, hand) ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }

    public static boolean use(Player player, InteractionHand hand, IFluidHandler tank) {
        var held = player.getItemInHand(hand);
        if (held.isEmpty()) return false;
        boolean display = held.getItem() instanceof FluidDisplayItemLike;
        // Probe one item: stacked containers are processed one at a time.
        var item = FluidUtil.getFluidHandler(held.copyWithCount(1)).orElse(null);
        if (item == null) return false;
        boolean filled = false;
        for (int i = 0; i < item.getTanks(); i++) {
            if (!item.getFluidInTank(i).isEmpty()) {
                filled = true;
                break;
            }
        }
        // FluidUtil's stow variants discard the filled container in creative mode, draining the tank without
        // returning anything. Use the non-stow transfer and apply unified container delivery. A display item
        // only ever pours out; filling it would silently replace the fluid it stands for.
        boolean emptying = filled || display;
        if (transfer(player, hand, held, item, tank, emptying)) return true;
        // Partially filled containers against output-only endpoints or full tanks fall back to filling.
        return emptying && !display && transfer(player, hand, held, item, tank, false);
    }

    /**
     * One-way pour from a held fluid container into {@code tank}, keeping stacked {@code copyWithCount(1)}
     * semantics without exposing reverse draining.
     */
    public static boolean pour(Player player, InteractionHand hand, IFluidHandler tank) {
        var held = player.getItemInHand(hand);
        if (held.isEmpty()) return false;
        var item = FluidUtil.getFluidHandler(held.copyWithCount(1)).orElse(null);
        if (item == null) return false;
        return transfer(player, hand, held, item, tank, true);
    }

    private static boolean transfer(Player player, InteractionHand hand, ItemStack held, IFluidHandlerItem item,
            IFluidHandler tank, boolean emptying) {
        var available = (emptying ? item : tank).drain(Integer.MAX_VALUE, FluidCompat.SIMULATE);
        if (available.isEmpty()) return false;
        SoundEvent sound;
        try (var notifications = new FluidTransferNotifications()) {
            Integer moved = emptying
                    ? FluidTransferAccess.receiveReserved(tank, available, notifications.supply(
                            room -> item.drain(FluidCompat.copyWithAmount(available, room), FluidCompat.EXECUTE)))
                    : FluidTransferAccess.offerReserved(tank, available, notifications.receive(offered -> {
                        int accepted = FluidTransferSource.deliver(offered, portion -> item.fill(portion, FluidCompat.EXECUTE));
                        return FluidTransferAccess.permitsReservedOutput(tank, offered) ? accepted : 0;
                    }));
            if (moved == null) {
                var result = emptying
                        ? FluidUtil.tryEmptyContainer(held, tank, Integer.MAX_VALUE, player, true)
                        : FluidUtil.tryFillContainer(held, tank, Integer.MAX_VALUE, player, true);
                if (!result.isSuccess()) return false;
                applyResult(player, hand, held, result.getResult(), emptying);
                return true;
            }
            if (moved == 0) return false;
            applyResult(player, hand, held, item.getContainer(), emptying);
            sound = FluidCompat.bucketSound(FluidCompat.copyWithAmount(available, moved), emptying);
        }
        if (sound != null) {
            player.level().playSound(null, player.getX(), player.getY() + 0.5, player.getZ(), sound, SoundSource.BLOCKS, 1, 1);
        }
        return true;
    }

    /**
     * Swaps one held container for {@code result}. The replacement lands in the hand while the stack
     * lasts, otherwise in the inventory or on the ground, exactly as a survival bucket would behave.
     */
    public static ItemStack exchangeContainer(ItemStack held, Player player, ItemStack result) {
        if (held.isEmpty()) return result.copy();
        held.shrink(1);
        if (held.isEmpty()) return result.copy();
        if (!result.isEmpty()) {
            var delivered = result.copy();
            if (!player.getInventory().add(delivered)) player.drop(delivered, false);
        }
        return held;
    }

    /**
     * Applies replacement container delivery and syncs {@link ServerPlayer} inventory slots immediately.
     * Every real container exchanges like a survival bucket. A display item is a creative fluid
     * stand-in rather than a finite vessel, so holding players keep it untouched in any mode.
     */
    public static void applyResult(
            Player player, InteractionHand hand, ItemStack held, ItemStack result, boolean emptyingContainer) {
        if (held.getItem() instanceof FluidDisplayItemLike) {
            syncInventory(player);
            return;
        }
        player.setItemInHand(hand, exchangeContainer(held, player, result));
        syncInventory(player);
    }

    public static void syncInventory(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.inventoryMenu.broadcastChanges();
            serverPlayer.inventoryMenu.sendAllDataToRemote();
        }
    }
}
