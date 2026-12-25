package gregtech.engine.fluid;

import gregtech.bridge.fluid.FluidCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.item.FluidDisplayItemLike;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Filled-first original interaction priority, with survival-equivalent creative container exchange. */
public final class FluidContainerInteraction {
    private FluidContainerInteraction() {}

    /** Whether {@code stack} acts as a fluid container or creative fluid display carrier. */
    public static boolean isFluidContainer(ItemStack stack) {
        return !stack.isEmpty()
                && (stack.getItem() instanceof FluidDisplayItemLike
                        || StackCompat.fluidHandler(stack.copyWithCount(1)) != null);
    }

    /** Client-safe container check; does not rely on unsynced client tank contents. */
    public static boolean canInteract(Player player, InteractionHand hand) {
        return isFluidContainer(player.getItemInHand(hand));
    }

    /** Client-side prediction result for block interactions backed by {@link #use}. */
    public static InteractionResult clientResult(Player player, InteractionHand hand) {
        return canInteract(player, hand) ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }

    /**
     * Server-side block interaction matching {@link #clientResult(Player, InteractionHand)}:
     * claims any held fluid container with {@link InteractionResult#CONSUME} even when the
     * target refuses the transfer, preventing portable tanks from placing as blocks and
     * vanilla buckets from spilling into the world.
     */
    public static InteractionResult interact(Player player, InteractionHand hand, GTFluidHandler tank) {
        if (!canInteract(player, hand)) return InteractionResult.PASS;
        use(player, hand, tank);
        return InteractionResult.CONSUME;
    }

    public static boolean use(Player player, InteractionHand hand, GTFluidHandler tank) {
        var held = player.getItemInHand(hand);
        if (held.isEmpty()) return false;
        boolean display = held.getItem() instanceof FluidDisplayItemLike;
        // Probe one item: stacked containers are processed one at a time.
        var item = StackCompat.fluidHandler(held.copyWithCount(1));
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
        var result = emptying
                ? FluidCompat.tryEmptyContainer(held, tank, Integer.MAX_VALUE, player, true)
                : FluidCompat.tryFillContainer(held, tank, Integer.MAX_VALUE, player, true);
        if (!result.success() && emptying && !display) {
            // Partially filled containers against output-only endpoints or full tanks fall back to filling.
            emptying = false;
            result = FluidCompat.tryFillContainer(held, tank, Integer.MAX_VALUE, player, true);
        }
        if (!result.success()) return false;
        applyResult(player, hand, held, result.result(), emptying);
        return true;
    }

    /**
     * One-way pour from a held fluid container into {@code tank}, keeping stacked {@code copyWithCount(1)}
     * semantics without exposing reverse draining.
     */
    public static boolean pour(Player player, InteractionHand hand, GTFluidHandler tank) {
        var held = player.getItemInHand(hand);
        if (held.isEmpty()) return false;
        var result = FluidCompat.tryEmptyContainer(held, tank, Integer.MAX_VALUE, player, true);
        if (!result.success()) return false;
        applyResult(player, hand, held, result.result(), true);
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
