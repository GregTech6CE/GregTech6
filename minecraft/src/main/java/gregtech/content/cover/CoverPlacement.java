package gregtech.content.cover;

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

    public static boolean coverGrid(BlockGetter level, BlockPos pos, Player player) {
        if (level == null) return false;
        ItemStack stack = held(player);
        boolean previewing = placing(player) && CoverItems.isCover(stack);
        if (!previewing && !usesCoverToolGrid(level, pos, stack)) return false;
        var host = CoverWorldInteraction.existingHost(level, pos);
        if (host == null) return false;
        if (previewing) return CoverAdmission.allowAnyCover(host.coverOwner());
        // Legacy vessel and pile covers can only be removed, not configured.
        return host.hasAttachedCovers()
                && (!CoverAdmission.recoveryOnly(host.coverOwner())
                        || GTToolHelper.matchesTool(stack, GTToolType.CROWBAR));
    }

    /**
     * Whether the cell the player is aiming at would really accept {@code held}. The face overlay
     * colours the grid with this, so occupied slots, refused host faces and covers the host cannot
     * support show as invalid before the click.
     */
    public static boolean canPlace(BlockGetter level, BlockPos pos, Direction side, ItemStack held) {
        if (level == null || side == null || held.isEmpty()) return false;
        var host = CoverWorldInteraction.existingHost(level, pos);
        if (host == null) return false;
        if (gregtech.content.logistics.LogisticsCoverType.of(held) != null)
            return host.coverOwner() instanceof gregtech.content.logistics.LogisticsCoverHost logistics
                    && logistics.logisticsCovers().canAttach(side, held);
        return CoverItems.isCover(held)
                && CoverAdmission.allowCover(host.coverOwner(), side, held)
                && host.getCover(side).isEmpty()
                && (!(host instanceof CoverStore.Hooks hooks) || hooks.canAttach(side, held))
                && host.panels().canAttach(side, held);
    }

    public static boolean fullSelection(BlockGetter level, BlockPos pos, BlockState state, Player player) {
        return coverGrid(level, pos, player) || ToolInteractions.describe(state, held(player)) != null;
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
                && ToolInteractions.describe(state, held(player)) != null;
    }

    public static int quotaFaces(BlockGetter level, BlockPos pos) {
        if (!(CoverWorldInteraction.existingBlockEntity(level, pos)
                instanceof gregtech.content.logistics.LogisticsCoverHost host)) return 0;
        int faces = 0;
        for (var side : Direction.values()) {
            var type = gregtech.content.logistics.LogisticsCoverType.of(
                    host.logisticsCovers().active(side));
            if (type != null && type.targetStackSize()) faces |= 1 << side.ordinal();
        }
        return faces;
    }

    public static int attachedFaces(BlockGetter level, BlockPos pos) {
        var host = CoverWorldInteraction.existingHost(level, pos);
        if (host == null) return 0;
        int faces = 0;
        for (var side : net.minecraft.core.Direction.values()) {
            boolean attached = !host.getCover(side).isEmpty();
            if (host.coverOwner() instanceof gregtech.content.logistics.LogisticsCoverHost logistics)
                attached |= !logistics.logisticsCovers().get(side).isEmpty();
            if (attached) faces |= 1 << side.ordinal();
        }
        return faces;
    }
}
