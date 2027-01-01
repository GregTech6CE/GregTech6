package gregtech.content.block.misc;

import gregtech.content.blockentity.CFoamBlockEntity;
import gregtech.content.cover.CoverHostBlock;
import gregtech.content.cover.CoverHostHooks;
import gregtech.content.cover.CoverHostProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Only wet GT6 construction foam has a drying block entity. Hardened foam is an ordinary block. */
public class FreshCFoamBlock extends CFoamBlock implements EntityBlock, CoverHostBlock {
    public FreshCFoamBlock(Properties properties) {
        super(true, CoverHostProperties.solid(properties));
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (CoverHostHooks.fullSelection(state, level, pos, context)) return Shapes.block();
        return CoverHostHooks.outline(level, pos, super.getShape(state, level, pos, context));
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return CoverHostHooks.collision(
                level, pos, this.hasCollision ? super.getShape(state, level, pos, context) : Shapes.empty());
    }

    @Override
    public VoxelShape getBlockSupportShape(BlockState state, BlockGetter level, BlockPos pos) {
        return CoverHostHooks.support(
                level,
                pos,
                this.hasCollision ? super.getShape(state, level, pos, CollisionContext.empty()) : Shapes.empty());
    }

    @Override
    public boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return CoverHostHooks.weakSignal(level, pos, side, super.getSignal(state, level, pos, side));
    }

    @Override
    public int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return CoverHostHooks.strongSignal(level, pos, side, super.getDirectSignal(state, level, pos, side));
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        CoverHostHooks.walk(level, pos, entity);
        super.stepOn(level, pos, state, entity);
    }

    @Override
    public boolean onDestroyedByPlayer(
            BlockState state,
            Level level,
            BlockPos pos,
            net.minecraft.world.entity.player.Player player,
            boolean willHarvest,
            net.minecraft.world.level.material.FluidState fluid) {
        return CoverHostHooks.onDestroyedByPlayer(
                level,
                pos,
                player,
                willHarvest,
                () -> super.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid));
    }

    @Override
    public boolean canDropFromExplosion(
            BlockState state, BlockGetter level, BlockPos pos, net.minecraft.world.level.Explosion explosion) {
        return CoverHostHooks.canDropFromExplosion(
                state, level, pos, explosion, () -> super.canDropFromExplosion(state, level, pos, explosion));
    }

    @Override
    public void onBlockExploded(
            BlockState state, Level level, BlockPos pos, net.minecraft.world.level.Explosion explosion) {
        CoverHostHooks.onBlockExploded(
                state, level, pos, explosion, () -> super.onBlockExploded(state, level, pos, explosion));
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        CoverHostHooks.onRemove(
                state, level, pos, newState, () -> super.onRemove(state, level, pos, newState, isMoving));
    }

    @Override
    public void playerDestroy(
            Level level,
            net.minecraft.world.entity.player.Player player,
            BlockPos pos,
            BlockState state,
            @javax.annotation.Nullable BlockEntity blockEntity,
            net.minecraft.world.item.ItemStack tool) {
        CoverHostHooks.playerDestroy(
                level,
                player,
                pos,
                blockEntity,
                () -> super.playerDestroy(level, player, pos, state, blockEntity, tool));
    }

    @Override
    public java.util.List<net.minecraft.world.item.ItemStack> getDrops(
            BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder builder) {
        return CoverHostHooks.drops(state, builder, super.getDrops(state, builder));
    }

    // Declared on the class that implements EntityBlock. Inherited copies are not remapped.
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return fresh() ? new CFoamBlockEntity(pos, state) : null;
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        if (!fresh() || level.isClientSide) return null;
        return (l, p, s, be) -> {
            if (be instanceof CFoamBlockEntity foam) foam.tick();
        };
    }
}
