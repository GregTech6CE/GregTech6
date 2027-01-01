package gregtech.content.cover;

import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.shapes.*;

public final class CoverWorldInteraction {
    private CoverWorldInteraction() {}

    private static final ThreadLocal<Boolean> UNDERLYING_OUTLINE = ThreadLocal.withInitial(() -> false);

    /**
     * Read-only block-entity lookup for physics, shape, and signal queries.
     *
     * <p>For {@link Level}, {@link LevelChunk}, {@link ImposterProtoChunk}, and
     * {@link PathNavigationRegion}, this inspects already-registered chunk block entities directly
     * without loading chunks, promoting {@code pendingBlockEntities}, or creating a replacement
     * entity via {@code EntityCreationType.IMMEDIATE}, avoiding re-entrant recursion when a block
     * entity calls {@code sendBlockUpdated()} during {@code setLevel()}. {@code WorldGenRegion}
     * returns {@code null}. Other {@link BlockGetter} views (such as client
     * {@code RenderChunkRegion} snapshots) fall back to {@link BlockGetter#getBlockEntity(BlockPos)}
     * and filter removed entities.</p>
     */
    @Nullable
    public static BlockEntity existingBlockEntity(@Nullable BlockGetter level, @Nullable BlockPos pos) {
        if (level == null || pos == null) return null;
        if (level instanceof Level world) {
            if (world.isOutsideBuildHeight(pos)) return null;
            var chunks = world.getChunkSource();
            return chunks == null ? null : activeEntity(chunks.getChunkNow(pos.getX() >> 4, pos.getZ() >> 4), pos);
        }
        if (level instanceof LevelChunk chunk) return activeEntity(chunk, pos);
        if (level instanceof ImposterProtoChunk imposter) return activeEntity(imposter.getWrapped(), pos);
        if (level instanceof PathNavigationRegion region) {
            BlockGetter chunk = region.getChunkForCollisions(pos.getX() >> 4, pos.getZ() >> 4);
            return chunk instanceof LevelChunk levelChunk ? activeEntity(levelChunk, pos) : null;
        }
        if (level instanceof net.minecraft.server.level.WorldGenRegion) return null;
        BlockEntity entity = level.getBlockEntity(pos);
        return entity != null && !entity.isRemoved() ? entity : null;
    }

    @Nullable
    private static BlockEntity activeEntity(@Nullable LevelChunk chunk, BlockPos pos) {
        if (chunk == null) return null;
        BlockEntity entity = chunk.getBlockEntities().get(pos);
        return entity != null && !entity.isRemoved() ? entity : null;
    }

    @Nullable
    public static PanelCoverHost existingHost(@Nullable BlockGetter level, @Nullable BlockPos pos) {
        return existingBlockEntity(level, pos) instanceof PanelCoverHost host
                        && ComponentCoverFallback.ownClass(host.coverOwner())
                ? host
                : null;
    }

    /** Raw host outline: preserve attachment-art decisions even after covers join the public outline. */
    public static VoxelShape underlyingOutline(net.minecraft.world.level.block.entity.BlockEntity owner) {
        boolean previous = UNDERLYING_OUTLINE.get();
        UNDERLYING_OUTLINE.set(true);
        try {
            return owner.getBlockState().getShape(owner.getLevel(), owner.getBlockPos(), CollisionContext.empty());
        } finally {
            if (previous) UNDERLYING_OUTLINE.set(true);
            else UNDERLYING_OUTLINE.remove();
        }
    }

    public static VoxelShape outline(BlockGetter level, BlockPos pos, VoxelShape shape) {
        return UNDERLYING_OUTLINE.get() ? shape : collision(level, pos, shape);
    }

    /** Original AbstractCoverDefault.isSolid; torch/repeater and pressure valve override it false. */
    private static boolean hasSolidCover(PanelCoverHost host, Direction side) {
        var stack = CoverAdmission.activeCover(host, side);
        if (stack.isEmpty() && host.coverOwner() instanceof gregtech.content.logistics.LogisticsCoverHost logistics)
            stack = logistics.logisticsCovers().active(side);
        var id = CoverItems.behavior(stack);
        return id != null
                && !CoverItems.REDSTONE_TORCH.equals(id)
                && !CoverItems.REDSTONE_REPEATER.equals(id)
                && !CoverUtilityBehaviors.PRESSURE_VALVE.equals(id);
    }

    public static VoxelShape support(BlockGetter level, BlockPos pos, VoxelShape shape) {
        var host = existingHost(level, pos);
        if (host == null) return shape;
        for (var side : Direction.values())
            if (hasSolidCover(host, side)) {
                var box = CoverPlateGeometry.plate(side.ordinal());
                shape = Shapes.or(
                        shape, Shapes.box(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()));
            }
        return shape;
    }

    @Nullable
    private static PanelCoverHost emittingHost(BlockGetter level, BlockPos pos, Direction query) {
        var host = existingHost(level, pos);
        if (host == null) return null;
        var owner = host.coverOwner();
        if (owner instanceof gregtech.content.blockentity.machine.RecipePanels
                || owner instanceof gregtech.content.blockentity.energy.SignalWireBlockEntity) return null;
        var cover = CoverAdmission.activeCover(host, query.getOpposite());
        var panel = PanelCover.of(cover);
        var detector = MachineCoverSpec.of(cover);
        return panel != null && panel.output() || detector != null && detector.detector() ? host : null;
    }

    /** Returns emitting cover weak signal, or {@code -1} when no emitting cover handles this face. */
    public static int weakSignal(BlockGetter level, BlockPos pos, Direction query) {
        var host = emittingHost(level, pos, query);
        return host != null ? host.panels().signal(query.getOpposite()) : -1;
    }

    /** Returns emitting cover strong signal, or {@code -1} when no emitting cover handles this face. */
    public static int strongSignal(BlockGetter level, BlockPos pos, Direction query) {
        var host = emittingHost(level, pos, query);
        return host != null ? host.panels().strongSignal(query.getOpposite()) : -1;
    }
    /** Whether the underlying host already supplies a full face at the block boundary. */
    public static boolean isCoverSurface(net.minecraft.world.level.block.entity.BlockEntity owner, Direction side) {
        var level = owner.getLevel();
        return level != null && net.minecraft.world.level.block.Block.isFaceFull(underlyingOutline(owner), side);
    }
    /** Cover storage changes do not replace the block state, so vanilla needs an explicit shape update.
     * Let neighboring blocks decide their own survival and drops; full-size hosts still support them.
     */
    public static void removed(net.minecraft.world.level.block.entity.BlockEntity owner) {
        var level = owner.getLevel();
        var pos = owner.getBlockPos();
        if (level == null || level.isClientSide || level.getBlockEntity(pos) != owner) return;
        var state = owner.getBlockState();
        state.updateNeighbourShapes(level, pos, net.minecraft.world.level.block.Block.UPDATE_ALL);
        level.updateNeighborsAt(pos, state.getBlock());
    }
    /** GT6 onAfterCrowbar: item break, except decorative panels with their own dig sound. */
    public static void removalSound(
            net.minecraft.world.level.block.entity.BlockEntity owner, net.minecraft.world.item.ItemStack stack) {
        var level = owner.getLevel();
        if (level == null || level.isClientSide || stack.isEmpty()) return;
        var sound = net.minecraft.sounds.SoundEvents.ITEM_BREAK;
        if (stack.getItem() instanceof gregtech.content.item.PanelItemView panel)
            sound = panel.panelSpec().kind().equals("wood")
                    ? net.minecraft.sounds.SoundEvents.WOOD_BREAK
                    : net.minecraft.sounds.SoundEvents.STONE_BREAK;
        level.playSound(
                null,
                owner.getBlockPos(),
                sound,
                net.minecraft.sounds.SoundSource.BLOCKS,
                1F,
                .9F + level.random.nextFloat() * .2F);
    }

    public static void walk(Level level, BlockPos pos, Entity entity) {
        var host = existingHost(level, pos);
        if (host == null) return;
        var id = CoverItems.behavior(CoverAdmission.activeCover(host, Direction.UP));
        if (CoverUtilityBehaviors.ASPHALT_PANEL.equals(id)) CoverUtilityBehaviors.walkOverAsphalt(entity);
        if (CoverAttachmentBehaviors.DRAIN.equals(id) && !host.panels().stopped())
            CoverAttachmentBehaviors.walkOverDrain(level, pos, host.componentFluids(Direction.UP), entity);
    }
    /** Original ICover.BOXES_COVERS occupies two pixels inside the block boundary; art stays flush. */
    public static VoxelShape collision(BlockGetter level, BlockPos pos, VoxelShape shape) {
        var host = existingHost(level, pos);
        if (host == null) return shape;
        for (var side : Direction.values()) {
            var stack = CoverAdmission.activeCover(host, side);
            if (stack.isEmpty() && host.coverOwner() instanceof gregtech.content.logistics.LogisticsCoverHost logistics)
                stack = logistics.logisticsCovers().active(side);
            if (stack.isEmpty()) continue;
            var id = CoverItems.behavior(stack);
            var box = CoverPlateGeometry.attachment(id, side.ordinal());
            shape = Shapes.or(
                    shape, Shapes.box(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()));
        }
        return shape;
    }
}
