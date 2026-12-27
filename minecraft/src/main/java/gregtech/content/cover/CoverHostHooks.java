package gregtech.content.cover;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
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

    public static VoxelShape shape(
            BlockState state, BlockGetter level, BlockPos pos, CollisionContext context, VoxelShape base) {
        return fullSelection(state, level, pos, context) ? Shapes.block() : outline(level, pos, base);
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
}
