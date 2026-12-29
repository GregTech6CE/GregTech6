package gregtech.content.item.behavior;

import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;

/** GT_Tool_Sense and GT_Tool_Plow harvest the eligible neighbours in one 3x3x3 cube. */
public final class ToolAreaHarvest {
    private static final ThreadLocal<Boolean> HARVESTING = new ThreadLocal<>();

    private ToolAreaHarvest() {}

    public static void harvest(ServerPlayer player, ItemStack tool, GTToolType type, BlockState center, BlockPos pos) {
        if (HARVESTING.get() != null || player.isCreative() || !player.mayBuild() || !eligible(tool, center)) return;
        var level = player.serverLevel();
        int conversionCost = type == GTToolType.SENSE ? 100 : 10;
        HARVESTING.set(true);
        try {
            for (BlockPos cursor : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
                if (tool != player.getMainHandItem() || !GTToolHelper.isUsable(tool)) break;
                if (cursor.equals(pos) || !level.hasChunkAt(cursor)) continue;
                var next = cursor.immutable();
                var state = level.getBlockState(next);
                // mineBlock runs before removal. The other half of the center plant is already paid for.
                if (center.getBlock() instanceof DoublePlantBlock
                        && next.getX() == pos.getX()
                        && next.getZ() == pos.getZ()
                        && state.is(center.getBlock())) continue;
                if (!eligible(tool, state)
                        || state.getDestroySpeed(level, next) < 0
                        || !level.mayInteract(player, next)) continue;
                // Keep normal per-block wear, protection events and drops; suppress only recursive expansion.
                if (player.gameMode.destroyBlock(next)
                        && !level.getBlockState(next).is(state.getBlock()))
                    GTToolHelper.damageForUse(tool, conversionCost, player);
            }
        } finally {
            HARVESTING.remove();
        }
    }

    private static boolean eligible(ItemStack tool, BlockState state) {
        return !state.isAir()
                && !GTToolHelper.isInstantHarvestTarget(state)
                && GTToolHelper.canEffectiveHarvest(tool, state);
    }
}
