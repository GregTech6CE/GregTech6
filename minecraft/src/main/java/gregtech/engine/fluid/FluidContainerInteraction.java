package gregtech.engine.fluid;

import gregtech.bridge.fluid.FluidCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.engine.mod.GregTechIdentity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Filled-first fluid container interaction with unified namespace-aware creative rules:
 * <ul>
 *   <li>GT6CE containers ({@code gt6ce:*}) always exchange with survival-equivalent accounting.</li>
 *   <li>External containers (vanilla buckets and third-party vessels) in Creative mode follow
 *       vanilla bucket parity: pouring into a GT6CE object preserves the held filled container
 *       without consuming it, while filling from a GT6CE object preserves the held empty container
 *       and delivers one filled copy to the inventory only if an identical filled stack is not
 *       already present.</li>
 *   <li>Pre-filled creative infinite fluid tanks only pour out and remain untouched in hand.</li>
 * </ul>
 */
public final class FluidContainerInteraction {
    private FluidContainerInteraction() {}

    /** Whether {@code stack} acts as a fluid container or pre-filled creative fluid tank. */
    public static boolean isFluidContainer(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (CreativeFluidTankData.isCreativeTank(stack)) return CreativeFluidTankData.hasFluid(stack);
        return StackCompat.fluidHandler(stack.copyWithCount(1)) != null;
    }

    /**
     * Whether {@code stack} is an empty tank block item ({@code TankBlock} or empty creative tank)
     * that should place directly against placed tanks rather than intercepting right-clicks as a
     * fluid container.
     */
    public static boolean isEmptyTankBlockItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (CreativeFluidTankData.isCreativeTank(stack)) {
            return !CreativeFluidTankData.hasFluid(stack);
        }
        return PortableTankHandler.accepts(stack.getItem())
                && StackCompat.fluidContained(stack.copyWithCount(1)).isEmpty();
    }

    /** Whether {@code stack} belongs to a namespace outside {@code gt6ce} (vanilla or third-party). */
    public static boolean isExternalContainer(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id != null && !GregTechIdentity.REGISTRY_NAMESPACE.equals(id.getNamespace());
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
        boolean creativeTank = CreativeFluidTankData.hasFluid(held);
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
        // Use the non-stow transfer and apply unified container delivery. A pre-filled creative tank
        // only ever pours out; filling it would silently overwrite its locked fluid.
        boolean emptying = filled || creativeTank;
        var result = emptying
                ? FluidCompat.tryEmptyContainer(held, tank, Integer.MAX_VALUE, player, true)
                : FluidCompat.tryFillContainer(held, tank, Integer.MAX_VALUE, player, true);
        if (!result.success() && emptying && !creativeTank) {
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
     *
     * <p>Pre-filled creative fluid tanks remain untouched in hand. In Creative mode, external
     * containers (non-{@code gt6ce} namespace) are never consumed: pouring preserves the held
     * filled container, and filling preserves the held empty container while adding the filled
     * result to the player inventory only when an identical stack is not already carried. GT6CE
     * containers and all survival transfers exchange normally via {@link #exchangeContainer}.</p>
     */
    public static void applyResult(
            Player player, InteractionHand hand, ItemStack held, ItemStack result, boolean emptyingContainer) {
        if (CreativeFluidTankData.hasFluid(held)) {
            syncInventory(player);
            return;
        }
        if (player.getAbilities().instabuild && isExternalContainer(held)) {
            if (!emptyingContainer) {
                deliverCreativeFilled(player, result);
            }
            syncInventory(player);
            return;
        }
        player.setItemInHand(hand, exchangeContainer(held, player, result));
        syncInventory(player);
    }

    private static void deliverCreativeFilled(Player player, ItemStack result) {
        if (result == null || result.isEmpty()) return;
        if (!hasMatchingStack(player, result)) {
            player.getInventory().add(result.copy());
        }
    }

    private static boolean hasMatchingStack(Player player, ItemStack candidate) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack existing = inv.getItem(i);
            if (!existing.isEmpty() && StackCompat.sameItem(existing, candidate)) {
                return true;
            }
        }
        return false;
    }

    public static void syncInventory(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.inventoryMenu.broadcastChanges();
            serverPlayer.inventoryMenu.sendAllDataToRemote();
        }
    }
}
