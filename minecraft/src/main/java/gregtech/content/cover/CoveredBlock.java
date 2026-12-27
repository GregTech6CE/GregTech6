package gregtech.content.cover;

import gregtech.bridge.block.GTBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Content-layer template base for {@link GTBlock} cover hosts. Final vanilla hooks ensure subclasses
 * always compose their {@code base*} geometry, redstone, and step-on behavior with attached covers.
 */
public abstract class CoveredBlock extends GTBlock implements CoverHostBlock {
    protected CoveredBlock(Properties properties) {
        this(properties, true);
    }

    protected CoveredBlock(Properties properties, boolean solid) {
        super(CoverHostProperties.of(properties, solid));
    }

    @Override
    public final VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (CoverHostHooks.fullSelection(state, level, pos, context)) return Shapes.block();
        return CoverHostHooks.outline(level, pos, baseShape(state, level, pos, context));
    }

    protected VoxelShape baseShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return super.getShape(state, level, pos, context);
    }

    @Override
    public final VoxelShape getCollisionShape(
            BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return CoverHostHooks.collision(level, pos, baseCollisionShape(state, level, pos, context));
    }

    protected VoxelShape baseCollisionShape(
            BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return this.hasCollision ? baseShape(state, level, pos, context) : Shapes.empty();
    }

    @Override
    public final VoxelShape getBlockSupportShape(BlockState state, BlockGetter level, BlockPos pos) {
        return CoverHostHooks.support(level, pos, baseSupportShape(state, level, pos));
    }

    protected VoxelShape baseSupportShape(BlockState state, BlockGetter level, BlockPos pos) {
        return baseCollisionShape(state, level, pos, CollisionContext.empty());
    }

    @Override
    public final boolean isSignalSource(BlockState state) {
        return coverSignalHost() || baseSignalSource(state);
    }

    protected boolean baseSignalSource(BlockState state) {
        return super.isSignalSource(state);
    }

    @Override
    public final int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return CoverHostHooks.weakSignal(level, pos, side, baseSignal(state, level, pos, side));
    }

    protected int baseSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return super.getSignal(state, level, pos, side);
    }

    @Override
    public final int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return CoverHostHooks.strongSignal(level, pos, side, baseDirectSignal(state, level, pos, side));
    }

    protected int baseDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return super.getDirectSignal(state, level, pos, side);
    }

    @Override
    public final void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        CoverHostHooks.walk(level, pos, entity);
        baseStepOn(level, pos, state, entity);
    }

    protected void baseStepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        super.stepOn(level, pos, state, entity);
    }
}
