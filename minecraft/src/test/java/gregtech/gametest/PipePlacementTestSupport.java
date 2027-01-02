package gregtech.gametest;

import gregtech.bridge.platform.Mc;
import gregtech.testcompat.TestGameCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

final class PipePlacementTestSupport {
    static final String BATCH = "pipe_placement";

    private PipePlacementTestSupport() {}

    static Player mockPlayer(GameTestHelper helper) {
        return TestGameCompat.mockPlayer(helper);
    }

    /** Places {@code item} the way a player does: the item's own use-on path against {@code clicked}. */
    static boolean place(GameTestHelper helper, BlockPos clicked, Direction face, String item) {
        Player player = mockPlayer(helper);
        player.setShiftKeyDown(true);
        BlockPos target = clicked.relative(face);
        Vec3 hit = Vec3.atCenterOf(clicked).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(id(item)));
        var hitResult = new BlockHitResult(hit, face, clicked, false);
        var context = new BlockPlaceContext(helper.getLevel(), player, InteractionHand.MAIN_HAND, stack, hitResult);
        ((BlockItem) stack.getItem()).useOn(context);
        return helper.getLevel().getBlockState(target).is(BuiltInRegistries.BLOCK.get(id(item)));
    }

    static boolean connected(GameTestHelper helper, BlockPos pos, BooleanProperty face) {
        BlockState state = helper.getLevel().getBlockState(pos);
        return state.hasProperty(face) && state.getValue(face);
    }

    static Block block(String path) {
        return BuiltInRegistries.BLOCK.get(id(path));
    }

    static ResourceLocation id(String path) {
        return Mc.id("gt6ce", path);
    }

    static BlockPos at(GameTestHelper helper, int x, int y, int z) {
        return helper.absolutePos(new BlockPos(x, y, z));
    }

    static void clear(GameTestHelper helper, BlockPos... positions) {
        for (BlockPos pos : positions) {
            var entity = helper.getLevel().getBlockEntity(pos);
            if (entity instanceof Container container) {
                container.clearContent();
            }
            helper.getLevel().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }
}
