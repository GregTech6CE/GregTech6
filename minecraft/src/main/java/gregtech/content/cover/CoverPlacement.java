package gregtech.content.cover;

import gregtech.content.logistics.LogisticsCoverHost;
import gregtech.content.logistics.LogisticsCoverInteraction;
import gregtech.content.logistics.LogisticsCoverInteraction.ToolAction;
import gregtech.engine.tool.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;

/** A full targeting cube for cover installation and wrenching, never physical collision. */
public final class CoverPlacement {
    private CoverPlacement() {}

    public static ItemStack held(Player player) {
        return player.getMainHandItem().isEmpty() ? player.getOffhandItem() : player.getMainHandItem();
    }

    /** Whether the player is using the cover placement gesture; {@code covers.require_sneaking} decides. */
    public static boolean placing(Player player) {
        return !gregtech.GregTechConfig.Rule.COVER_SNEAK.enabled() || player.isShiftKeyDown();
    }

    public static boolean targetsAttachedCover(ItemStack stack) {
        return GTToolHelper.matchesTool(stack, GTToolType.CROWBAR) || GTToolHelper.isScrewdriver(stack);
    }

    static boolean usesCoverToolGrid(BlockGetter level, BlockPos pos, ItemStack stack) {
        return targetsAttachedCover(stack)
                || GTToolHelper.isWireCutter(stack)
                        && ComponentCoverFallback.hasLogistics(CoverWorldInteraction.existingBlockEntity(level, pos));
    }

    /** Resolve the original hit once for cover actions only. The host's own tools keep the original hit. */
    public static BlockHitResult coverHit(Player player, InteractionHand hand, BlockHitResult hit) {
        var held = player.getItemInHand(hand);
        return usesCoverToolGrid(player.level(), hit.getBlockPos(), held) || placing(player) && CoverItems.isCover(held)
                ? hit.withDirection(ToolInteractions.selectedFace(hit))
                : hit;
    }

    /** Before raycasting there is no cell yet; include a reachable second hand in the outline. */
    public static boolean coverGrid(BlockGetter level, BlockPos pos, Player player) {
        if (level == null) return false;
        var stack = player.getOffhandItem().isEmpty()
                ? player.getMainHandItem()
                : player.getItemInHand(gridHand(player, level.getBlockState(pos)));
        return coverGrid(level, pos, player, stack);
    }

    private static boolean coverGrid(BlockGetter level, BlockPos pos, Player player, ItemStack stack) {
        if (level == null) return false;
        boolean previewing = placing(player) && CoverItems.isCover(stack);
        if (!previewing && !usesCoverToolGrid(level, pos, stack)) return false;
        var host = CoverWorldInteraction.existingHost(level, pos);
        if (host == null) return false;
        if (previewing) return CoverAdmission.allowAnyCover(host.coverOwner());
        return host.hasAttachedCovers();
    }

    /** One hand for the entire highlight, including the connector beneath an empty grid cell. */
    public record Preview(InteractionHand hand, ItemStack held, ToolInteractionSpec tool, boolean coverGrid) {}

    public static Preview preview(Player player, BlockHitResult hit) {
        var level = player.level();
        var pos = hit.getBlockPos();
        var state = level.getBlockState(pos);
        var hand = previewHand(player, state, hit);
        var held = player.getItemInHand(hand);
        var tool = ToolInteractions.preview(state, held);
        // A vanilla empty-hand action (e.g. opening a barrel) can precede its wrench event.
        if (hand == InteractionHand.OFF_HAND && !(state.getBlock() instanceof ToolInteractionTarget))
            tool = null;
        // Secondary use normally skips the block. A declared tool gesture may still reach it via useOn.
        if (tool != null && state.getBlock() instanceof ToolInteractionTarget && player.isSecondaryUseActive()
                && !ShiftToolTarget.accepts(state.getBlock(), held, true)
                && !(held.getItem() instanceof PoweredToolItem && GTToolHelper.isMachineWrench(held)))
            tool = null;
        return new Preview(hand, held, tool, coverGrid(level, pos, player, held));
    }

    private static InteractionHand previewHand(Player player, BlockState state, BlockHitResult hit) {
        var candidate = gridHand(player, state);
        if (candidate == InteractionHand.MAIN_HAND) return candidate;
        var main = player.getMainHandItem();
        var host = CoverWorldInteraction.existingHost(player.level(), hit.getBlockPos());
        if (host != null) {
            var face = hit.getDirection();
            var installed = CoverAdmission.activeCover(host, face);
            if (CoverUtilityBehaviors.CRAFTING_TABLE.equals(CoverItems.behavior(installed))
                    || PanelCoverInteraction.clickPanel(host, hit, face, false)
                    || UtilityCoverInteraction.filterSample(installed, main) != null
                    || host instanceof LogisticsCoverHost logistics
                            && LogisticsCoverInteraction.filterSample(logistics.logisticsCovers().active(face), main) != null)
                return InteractionHand.MAIN_HAND;
        }
        return InteractionHand.OFF_HAND;
    }

    private static InteractionHand gridHand(Player player, BlockState state) {
        var main = player.getMainHandItem();
        if (player.getOffhandItem().isEmpty()) return InteractionHand.MAIN_HAND;
        if (!player.isSecondaryUseActive() && state.getBlock() instanceof CoverHostBlock block && block.usesEmptyHand())
            return InteractionHand.MAIN_HAND;
        if (main.isEmpty()) return InteractionHand.OFF_HAND;
        // Never run arbitrary useOn/use callbacks to predict a click. A plain sample or a depleted
        // tool can pass through a connector; the hit-specific filter check still gets first refusal.
        if (player.isShiftKeyDown() || placing(player) && CoverItems.isCover(main)) return InteractionHand.MAIN_HAND;
        boolean inert = main.getItem() instanceof PoweredToolItem powered
                ? !powered.canInteract(main)
                : main.getItem().getClass() == net.minecraft.world.item.Item.class
                        && main.getUseAnimation() == net.minecraft.world.item.UseAnim.NONE;
        return inert && state.getBlock() instanceof ToolInteractionTarget
                ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    }

    /** The cover decides whether the selected cell is adjustable, reserved, or free for the connector. */
    public static boolean validSelection(Player player, BlockHitResult hit, Preview preview) {
        var level = player.level();
        var pos = hit.getBlockPos();
        if (player.isSpectator() || !player.mayBuild() || !level.mayInteract(player, pos)) return false;
        var side = ToolInteractions.selectedFace(hit);
        var held = preview.held();
        if (preview.coverGrid()) {
            if (placing(player) && CoverItems.isCover(held)) return canPlace(level, pos, side, held);
            var host = CoverWorldInteraction.existingHost(level, pos);
            if (host == null) return false;
            if (host instanceof LogisticsCoverHost logistics) {
                var action = LogisticsCoverInteraction.toolAction(logistics.logisticsCovers(), side, held);
                if (action != ToolAction.PASS) return action != ToolAction.BLOCK;
            }
            if (GTToolHelper.matchesTool(held, GTToolType.CROWBAR))
                return !host.getCover(side).isEmpty() || host.canAdjustWith(held, player.isSecondaryUseActive());
            var cover = CoverAdmission.activeCover(host, side);
            if (ComponentCoverInteraction.action(ComponentCoverRuntime.kind(cover), held) != null
                    || UtilityCoverInteraction.filterAction(cover, held) != null
                    || PanelCoverRuntime.canConfigure(cover, GTToolHelper.isWireCutter(held), false)
                    || host.canAdjustWith(held, player.isSecondaryUseActive())) return true;
        }
        return preview.tool() != null && ToolInteractions.canApply(
                preview.tool(), level.getBlockState(pos), level, pos, player, held, side);
    }

    /**
     * Whether the cell the player is aiming at would really accept {@code held}. The face overlay
     * colours the grid with this, so occupied slots, refused host faces and covers the host cannot
     * support show as invalid before the click.
     */
    public static boolean canPlace(BlockGetter level, BlockPos pos, Direction side, ItemStack held) {
        if (level == null || side == null || held.isEmpty()) return false;
        var host = CoverWorldInteraction.existingHost(level, pos);
        return host != null && canPlace(host, side, held);
    }

    static boolean canPlace(PanelCoverHost host, Direction side, ItemStack held) {
        if (gregtech.content.logistics.LogisticsCoverType.of(held) != null)
            return host.coverOwner() instanceof LogisticsCoverHost logistics
                    && logistics.logisticsCovers().canAttach(side, held);
        return CoverItems.isCover(held)
                && CoverAdmission.allowCover(host.coverOwner(), side, held)
                && host.getCover(side).isEmpty()
                && (!(host instanceof CoverStore.Hooks hooks) || hooks.canAttach(side, held))
                && host.panels().canAttach(side, held);
    }

    public static boolean fullSelection(BlockGetter level, BlockPos pos, BlockState state, Player player) {
        var stack = player.getItemInHand(gridHand(player, state));
        return coverGrid(level, pos, player, stack) || ToolInteractions.describe(state, stack) != null;
    }

    public static boolean fullSelection(BlockGetter level, BlockPos pos, BlockState state, CollisionContext context) {
        return context instanceof EntityCollisionContext entityContext
                && entityContext.getEntity() instanceof Player player
                && fullSelection(level, pos, state, player);
    }

    /** Full-cube targeting helper for non-cover-host blocks that implement {@link ToolInteractionTarget}. */
    public static boolean toolFullSelection(BlockState state, CollisionContext context) {
        return context instanceof EntityCollisionContext entityContext
                && entityContext.getEntity() instanceof Player player
                && ToolInteractions.describe(state, player.getItemInHand(gridHand(player, state))) != null;
    }

    public static int quotaFaces(BlockGetter level, BlockPos pos) {
        return CoverWorldInteraction.existingBlockEntity(level, pos) instanceof LogisticsCoverHost host
                ? LogisticsCoverInteraction.quotaFaces(host.logisticsCovers()) : 0;
    }

    public static int attachedFaces(BlockGetter level, BlockPos pos) {
        var host = CoverWorldInteraction.existingHost(level, pos);
        if (host == null) return 0;
        int faces = 0;
        for (var side : net.minecraft.core.Direction.values()) {
            boolean attached = !host.getCover(side).isEmpty();
            if (host.coverOwner() instanceof LogisticsCoverHost logistics)
                attached |= !logistics.logisticsCovers().get(side).isEmpty();
            if (attached) faces |= 1 << side.ordinal();
        }
        return faces;
    }
}
