package gregtech.content.cover;

import gregtech.api.platform.machine.MachineControl;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.content.logistics.LogisticsCoverHost;
import gregtech.content.logistics.LogisticsCoverInteraction;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;

/** Small host boundary: storage and machine capabilities are independent of cover behavior. */
public interface PanelCoverHost {
    /** Owners that sample switches and run attachments themselves, on their own machine clock. */
    interface Controlled extends PanelCoverHost {
        MachineCoverSpec.State coverState();
    }

    /** Only the event hand is eligible. PASS leaves block, item and next-hand ordering to Minecraft. */
    default InteractionResult useCovers(Player player, InteractionHand hand, BlockHitResult original) {
        var hit = CoverPlacement.coverHit(player, hand, original);
        var result = this instanceof LogisticsCoverHost logistics
                ? LogisticsCoverInteraction.use(logistics, player.level(), player, hand, hit.getDirection())
                : InteractionResult.PASS;
        if (result == InteractionResult.PASS) result = ComponentCoverInteraction.use(this, player, hand, hit);
        if (result == InteractionResult.PASS) result = UtilityCoverInteraction.use(this, player, hand, hit);
        if (result == InteractionResult.PASS) result = PanelCoverInteraction.use(this, player, hand, hit, true);
        return result;
    }

    ItemStack getCover(Direction side);

    boolean attachCover(Direction side, ItemStack stack);

    ItemStack removeCover(Direction side);

    PanelCoverRuntime panels();

    /**
     * Clears every attached cover on whole-host removal without running live control,
     * connection rewrites, or per-face sync. When {@code emitDrops} is true, detached stacks
     * are routed through {@link CoverDrops#dropCover}.
     */
    default void clearCoversOnRemoval(boolean emitDrops) {
        for (var side : Direction.values()) {
            var cover = removeCover(side);
            if (emitDrops && !cover.isEmpty()) CoverDrops.dropCover(coverOwner(), cover);
        }
    }

    /** Side-effect-free shutter query for capability wrappers (must not allocate fallback storage). */
    default boolean isCoverShuttered(Direction side) {
        return !getCover(side).isEmpty() && panels().shuttered(side);
    }

    /** Side-effect-free controller-stop query for capability wrappers (must not allocate fallback storage). */
    default boolean isCoverStopped() {
        return hasAttachedCovers() && panels().stopped();
    }
    /** Both native cover stores share the original single all-covers stop lifetime. */
    default boolean hasAttachedCovers() {
        for (var face : Direction.values()) if (!getCover(face).isEmpty()) return true;
        if (coverOwner() instanceof gregtech.content.logistics.LogisticsCoverHost logistics)
            for (var face : Direction.values())
                if (!logistics.logisticsCovers().get(face).isEmpty()) return true;
        return false;
    }

    default boolean componentTicks() {
        return true;
    }

    default GTItemHandler componentItems(Direction side) {
        var owner = coverOwner();
        if (ComponentCoverFallback.uses(owner)) {
            // Forge can query a detached host; otherwise bind the lookup to this exact entity.
            var level = owner.getLevel();
            return level == null
                    ? BlockCapabilities.itemHandler(owner, side)
                    : BlockCapabilities.itemHandler(level, owner.getBlockPos(), owner.getBlockState(), owner, side);
        }
        if (owner instanceof GTItemHandler handler) return handler;
        if (owner.getLevel() == null) return null;
        return BlockCapabilities.itemHandler(owner, null);
    }

    default GTFluidHandler componentFluids(Direction side) {
        var owner = coverOwner();
        if (ComponentCoverFallback.uses(owner)) {
            var level = owner.getLevel();
            return level == null
                    ? BlockCapabilities.fluidHandler(owner, side)
                    : BlockCapabilities.fluidHandler(level, owner.getBlockPos(), owner.getBlockState(), owner, side);
        }
        if (owner instanceof GTFluidHandler handler) return handler;
        if (owner.getLevel() == null) return null;
        return BlockCapabilities.fluidHandler(owner, null);
    }

    default BlockEntity coverOwner() {
        return (BlockEntity) this;
    }
    /** Block-declared tool operation, shared by hosts that add their own tool actions. */
    static boolean blockConsumesTool(PanelCoverHost host, ItemStack tool) {
        var state = host.coverOwner().getBlockState();
        return gregtech.engine.tool.ToolInteractions.describe(state, tool) != null
                || gregtech.engine.tool.ShiftToolTarget.accepts(state.getBlock(), tool, true);
    }
    /** A bare cell may still adjust the machine. Reserving a tool against sampling alone is not an action. */
    default boolean canAdjustWith(ItemStack tool, boolean sneaking) {
        return gregtech.engine.tool.ShiftToolTarget.accepts(coverOwner().getBlockState().getBlock(), tool, sneaking);
    }

    /** Whether the host consumes this tool click before cover right-click handling. */
    default boolean consumesTool(ItemStack tool) {
        return blockConsumesTool(this, tool);
    }

    default MachineControl coverControl(Direction side) {
        var c = MachineControl.find(coverOwner(), side);
        return c != null ? c : CoverProgress.control(this, side);
    }

    default boolean coverPossible(Direction side) {
        var c = coverControl(side);
        return c != null && c.available() && (c.active() || c.progressMax() > 0);
    }

    default boolean coverSupportsPossible() {
        return false;
    }

    default boolean coverSuccess(Direction side) {
        return false;
    }
}
