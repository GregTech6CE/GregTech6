package gregtech.content.cover;

import java.util.List;
import java.util.function.BooleanSupplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Shared cover delegation for {@link CoverHostBlock} implementations without global mixins. */
public final class CoverHostHooks {
    private CoverHostHooks() {}

    public static boolean fullSelection(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return CoverPlacement.fullSelection(level, pos, state, context);
    }

    public static VoxelShape outline(BlockGetter level, BlockPos pos, VoxelShape base) {
        return CoverWorldInteraction.outline(level, pos, base);
    }

    public static VoxelShape collision(BlockGetter level, BlockPos pos, VoxelShape base) {
        return CoverWorldInteraction.collision(level, pos, base);
    }

    public static VoxelShape support(BlockGetter level, BlockPos pos, VoxelShape base) {
        return CoverWorldInteraction.support(level, pos, base);
    }

    public static int weakSignal(BlockGetter level, BlockPos pos, Direction query, int base) {
        int cover = CoverWorldInteraction.weakSignal(level, pos, query);
        return cover >= 0 ? cover : base;
    }

    public static int strongSignal(BlockGetter level, BlockPos pos, Direction query, int base) {
        int cover = CoverWorldInteraction.strongSignal(level, pos, query);
        return cover >= 0 ? cover : base;
    }

    public static void walk(Level level, BlockPos pos, Entity entity) {
        CoverWorldInteraction.walk(level, pos, entity);
    }

    public static boolean onDestroyedByPlayer(
            Level level, BlockPos pos, Player player, boolean willHarvest, BooleanSupplier baseDestroy) {
        if (level.isClientSide
                || !willHarvest
                || !(player instanceof ServerPlayer serverPlayer)
                || serverPlayer.isCreative()) {
            return baseDestroy.getAsBoolean();
        }
        var owner = CoverWorldInteraction.existingBlockEntity(level, pos);
        if (owner == null) return baseDestroy.getAsBoolean();
        CoverDrops.beginPlayerHarvest(serverPlayer, owner);
        boolean removed = false;
        try {
            removed = baseDestroy.getAsBoolean();
            return removed;
        } finally {
            CoverDrops.finishOrAbortHarvest(serverPlayer, owner, removed);
        }
    }

    public static boolean canDropFromExplosion(
            BlockState state, BlockGetter level, BlockPos pos, Explosion explosion, BooleanSupplier baseCanDrop) {
        boolean canDrop = baseCanDrop.getAsBoolean();
        if (level instanceof ServerLevel serverLevel) {
            var owner = CoverWorldInteraction.existingBlockEntity(serverLevel, pos);
            if (owner != null) CoverDrops.beginExplosionDropCheck(serverLevel, pos, owner, explosion, canDrop);
        }
        return canDrop;
    }

    public static void onBlockExploded(
            BlockState state, Level level, BlockPos pos, Explosion explosion, Runnable baseExploded) {
        if (level.isClientSide || !(level instanceof ServerLevel serverLevel)) {
            baseExploded.run();
            return;
        }
        var owner = CoverWorldInteraction.existingBlockEntity(level, pos);
        if (owner == null || CoverDrops.consumeExplosionHostDropped(serverLevel, pos, owner, explosion)) {
            baseExploded.run();
            return;
        }
        CoverDrops.withoutDrops(owner, baseExploded);
    }

    public static void onRemove(
            BlockState state, Level level, BlockPos pos, BlockState newState, Runnable baseOnRemove) {
        int strongFaces = 0;
        if (!level.isClientSide && !state.is(newState.getBlock())) {
            var owner = CoverWorldInteraction.existingBlockEntity(level, pos);
            if (owner != null) {
                for (var side : Direction.values()) {
                    if (state.getDirectSignal(level, pos, side.getOpposite()) > 0) {
                        strongFaces |= 1 << side.ordinal();
                    }
                }
                if (owner instanceof PanelCoverHost panelHost) PanelCoverRuntime.releaseControlsOnRemoval(panelHost);
                if (owner instanceof gregtech.content.blockentity.CoveredBlockEntity host) host.beginBlockReplacement();
                else CoverDrops.clearAll(owner, !CoverDrops.isDropSuppressed(owner));
            }
        }
        try {
            baseOnRemove.run();
        } finally {
            if (strongFaces != 0) {
                for (var side : Direction.values()) {
                    if ((strongFaces & (1 << side.ordinal())) == 0) continue;
                    var neighbor = pos.relative(side);
                    if (level.hasChunkAt(neighbor)) level.updateNeighborsAt(neighbor, state.getBlock());
                }
            }
        }
    }

    public static void playerDestroy(
            Level level, Player player, BlockPos pos, @Nullable BlockEntity blockEntity, Runnable baseDestroy) {
        if (!level.isClientSide) CoverDrops.enterPlayerDestroy(level, pos, blockEntity, player);
        try {
            baseDestroy.run();
        } finally {
            if (!level.isClientSide) CoverDrops.finishPlayerHarvest(level, pos, blockEntity, player);
        }
    }

    public static List<ItemStack> drops(BlockState state, LootParams.Builder builder, List<ItemStack> baseDrops) {
        var level = builder.getLevel();
        var owner = builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        var captured = CoverDrops.capture(state, level, owner, baseDrops);
        var breaker = builder.getOptionalParameter(LootContextParams.THIS_ENTITY);
        var origin = builder.getOptionalParameter(LootContextParams.ORIGIN);
        var pos = origin != null ? BlockPos.containing(origin) : (owner != null ? owner.getBlockPos() : null);
        if (owner != null && !CoverDrops.hasPlayerHarvest(owner) && state.getBlock() instanceof CoverHostBlock host) {
            boolean hostDropped = false;
            for (var stack : captured) {
                if (!stack.isEmpty() && host.isHostDrop(stack)) {
                    hostDropped = true;
                    break;
                }
            }
            CoverDrops.recordExplosionDropQuery(level, pos, owner, hostDropped);
        }
        return CoverDrops.appendHarvestDrops(level, pos, owner, breaker, captured);
    }
}
