package gregtech.content.block.tool;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;

public final class ScaffoldBlockItem extends BlockItem {
    public ScaffoldBlockItem(ScaffoldBlock block) {
        super(block, new Properties());
    }

    @Override
    protected boolean canPlace(BlockPlaceContext context, BlockState state) {
        var player = context.getPlayer();
        if (player == null || player.isShiftKeyDown()) return super.canPlace(context, state);

        var level = context.getLevel();
        var pos = context.getClickedPos();
        var shape = state.getCollisionShape(level, pos, CollisionContext.of(player));
        return state.canSurvive(level, pos)
                && level.isUnobstructed(player, shape.move(pos.getX(), pos.getY(), pos.getZ()));
    }
}
