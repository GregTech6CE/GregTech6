package gregtech.gametest;

import gregtech.content.block.tool.ScaffoldBlock;
import gregtech.content.registry.GTManualStations;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class ScaffoldTests {
    @GameTest(template = "test_empty", timeoutTicks = 30)
    public static void scaffoldPlacementAndSupport(GameTestHelper helper) {
        var block = GTManualStations.SCAFFOLDS.get(0).get();
        var base = new BlockPos(1, 2, 1);
        var top = base.above();
        helper.setBlock(base.below(), Blocks.STONE);
        helper.setBlock(base, block.defaultBlockState().setValue(ScaffoldBlock.FACING, Direction.EAST));
//? if >=1.21.1 {
        /*var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
*///?} else {
        var player = helper.makeMockPlayer();
//?}
        player.setYRot(0);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(block, 8));
        helper.runAfterDelay(3, () -> {
            check(helper, base, 1);
            helper.assertTrue(block.isLadder(helper.getBlockState(base), helper.getLevel(), helper.absolutePos(base), player),
                    "A standalone scaffold must be climbable");
            place(helper, player, base, Direction.UP);
            place(helper, player, top, Direction.EAST);
            player.setShiftKeyDown(true);
            place(helper, player, top.east(), Direction.EAST);
            place(helper, player, top, Direction.UP);
        });
        helper.runAfterDelay(7, () -> {
            check(helper, base, 2);
            check(helper, top.above(), 1);
            for (var pos : new BlockPos[] {top, top.above()}) {
                helper.assertTrue(helper.getBlockState(pos).getValue(ScaffoldBlock.FACING) == Direction.EAST,
                        "Stack must inherit the facing of the clicked scaffold");
            }
            check(helper, top.east(), 0);
            check(helper, top.east(2), 0);
            helper.setBlock(top.east(), Blocks.AIR);
        });
        helper.runAfterDelay(11, () -> {
            helper.assertTrue(helper.getBlockState(top.east(2)).isAir(), "Detached ledge must fall");
            helper.setBlock(top.above(), Blocks.AIR);
            helper.setBlock(top, Blocks.AIR);
        });
        helper.runAfterDelay(14, () -> {
            check(helper, base, 1);
            helper.succeed();
        });
    }

    private static void check(GameTestHelper helper, BlockPos pos, int design) {
        var state = helper.getBlockState(pos);
        helper.assertTrue(state.getBlock() instanceof ScaffoldBlock && state.getValue(ScaffoldBlock.DESIGN) == design,
                "Expected scaffold design " + design + " at " + pos + ", got " + state);
    }

    private static void place(GameTestHelper helper, Player player, BlockPos pos, Direction face) {
        var stack = player.getMainHandItem();
        var anchor = helper.absolutePos(pos);
        var hit = new BlockHitResult(Vec3.atCenterOf(anchor).relative(face, 0.5), face, anchor, false);
        var context = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack, hit);
        helper.assertTrue(((BlockItem) stack.getItem()).place(context).consumesAction(),
                "Placement failed on " + face + " of " + pos);
    }
}
