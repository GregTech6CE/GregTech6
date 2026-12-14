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
    @GameTest(template = "test_empty", timeoutTicks = 35)
    public static void platformNeedsAnUnbrokenColumn(GameTestHelper helper) {
        var block = GTManualStations.SCAFFOLDS.get(0).get();
        var anchor = new BlockPos(1, 4, 1);
        var ledge = anchor.east();
        helper.setBlock(anchor.below(), Blocks.STONE);
        helper.setBlock(anchor, block);
        helper.setBlock(ledge, block);
        helper.setBlock(ledge.above(), block);
        helper.setBlock(ledge.south(), block);
        helper.runAfterDelay(5, () -> {
            check(helper, ledge, 0);
            helper.assertTrue(helper.getBlockState(ledge.above()).isAir(), "A ledge cannot carry a column");
            helper.assertTrue(helper.getBlockState(ledge.south()).isAir(), "Support cannot turn a corner");
            helper.setBlock(ledge.below(3), Blocks.STONE);
            helper.setBlock(ledge.below(2), block);
            helper.setBlock(ledge.below(), block);
        });
        helper.runAfterDelay(10, () -> {
            check(helper, ledge, 1);
            check(helper, ledge.below(), 2);
            check(helper, ledge.below(2), 2);
            helper.setBlock(ledge.above(), block);
        });
        helper.runAfterDelay(14, () -> {
            check(helper, ledge.above(), 1);
            helper.setBlock(ledge.below(3), Blocks.AIR);
        });
        helper.runAfterDelay(22, () -> {
            check(helper, ledge, 0);
            helper.assertTrue(helper.getBlockState(ledge.above()).isAir(), "Unsupported upper segment must fall");
            helper.assertTrue(helper.getBlockState(ledge.below()).isAir(), "Unsupported lower segment must fall");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", timeoutTicks = 25)
    public static void crossingDoesNotRelaySupport(GameTestHelper helper) {
        var block = GTManualStations.SCAFFOLDS.get(0).get();
        var anchor = new BlockPos(1, 3, 1);
        var crossing = anchor.east();
        for (var column : new BlockPos[] {anchor, anchor.south(), crossing.south()}) {
            helper.setBlock(column.below(), Blocks.STONE);
            helper.setBlock(column, block);
        }
        helper.setBlock(crossing, block);
        helper.setBlock(crossing.east(), block);
        helper.runAfterDelay(5, () -> {
            check(helper, crossing, 0);
            check(helper, crossing.east(), 0);
            helper.setBlock(anchor.below(), Blocks.AIR);
        });
        helper.runAfterDelay(10, () -> {
            check(helper, anchor, 0);
            check(helper, crossing, 0);
            helper.assertTrue(helper.getBlockState(crossing.east()).isAir(), "Far end lost its straight support");
            helper.succeed();
        });
    }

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
            var ledgeState = helper.getBlockState(top.east());
            var ledgeAbsPos = helper.absolutePos(top.east());
            var selectionBounds = ledgeState.getShape(helper.getLevel(), ledgeAbsPos).bounds();
            var collisionBounds = ledgeState.getCollisionShape(helper.getLevel(), ledgeAbsPos).bounds();
            helper.assertTrue(
                    Math.abs(selectionBounds.minY - 10.0 / 16.0) < 1e-6 && Math.abs(selectionBounds.maxY - 1.0) < 1e-6,
                    "Ledge selection shape must extend down to the underside ribs (y=10..16), got " + selectionBounds);
            helper.assertTrue(
                    Math.abs(collisionBounds.minY - 14.0 / 16.0) < 1e-6 && Math.abs(collisionBounds.maxY - 1.0) < 1e-6,
                    "Ledge collision shape must remain the two-pixel deck (y=14..16), got " + collisionBounds);
            helper.assertTrue(
                    helper.getBlockState(top.east(2)).getValue(ScaffoldBlock.FACING)
                            == ledgeState.getValue(ScaffoldBlock.FACING),
                    "Extended ledge must align facing with its supporting lateral platform");
            int beforeInvalid = player.getMainHandItem().getCount();
            rejectPlace(helper, player, top.east(2), Direction.UP);
            rejectPlace(helper, player, top.east(), Direction.SOUTH);
            player.setShiftKeyDown(false);
            rejectPlace(helper, player, top.east(2), Direction.DOWN);
            helper.assertTrue(
                    helper.getBlockState(top.east(2).above()).isAir(),
                    "Placing on top of an unsupported ledge must be rejected");
            helper.assertTrue(
                    helper.getBlockState(top.east().south()).isAir(),
                    "Placing around a corner from a ledge must be rejected");
            helper.assertTrue(
                    helper.getBlockState(top.east(2).below()).isAir(),
                    "Placing underneath an unsupported ledge must be rejected");
            helper.assertTrue(
                    player.getMainHandItem().getCount() == beforeInvalid,
                    "Rejected scaffold placement must not consume items");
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

    @GameTest(template = "test_empty", timeoutTicks = 25)
    public static void ledgeAlignsToSupportingLateralPlatform(GameTestHelper helper) {
        var block = GTManualStations.SCAFFOLDS.get(0).get();
        var colNorth = new BlockPos(1, 3, 1);
        var colSouth = colNorth.south();
        for (var col : new BlockPos[] {colNorth, colSouth}) {
            helper.setBlock(col.below(), Blocks.STONE);
            helper.setBlock(col, block.defaultBlockState().setValue(ScaffoldBlock.FACING, Direction.NORTH));
        }
        helper.setBlock(
                colNorth.east(),
                block.defaultBlockState()
                        .setValue(ScaffoldBlock.DESIGN, 0)
                        .setValue(ScaffoldBlock.FACING, Direction.WEST));
        helper.setBlock(
                colNorth.east(2),
                block.defaultBlockState()
                        .setValue(ScaffoldBlock.DESIGN, 0)
                        .setValue(ScaffoldBlock.FACING, Direction.NORTH));
//? if >=1.21.1 {
        /*var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
*///?} else {
        var player = helper.makeMockPlayer();
//?}
        player.setYRot(180);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(block, 4));
        helper.runAfterDelay(3, () -> {
            // Placing off colSouth beside existing ledge colNorth.east() aligns to colNorth.east() (WEST).
            place(helper, player, colSouth, Direction.EAST);
        });
        helper.runAfterDelay(6, () -> {
            check(helper, colSouth.east(), 0);
            helper.assertTrue(
                    helper.getBlockState(colSouth.east()).getValue(ScaffoldBlock.FACING) == Direction.WEST,
                    "Ledge built beside an existing lateral platform should align to it");
            helper.setBlock(
                    colSouth.east(),
                    block.defaultBlockState()
                            .setValue(ScaffoldBlock.DESIGN, 0)
                            .setValue(ScaffoldBlock.FACING, Direction.EAST));
            // Clicking south face of non-supporting colNorth.east(2) still prefers supporting west ledge colSouth.east().
            place(helper, player, colNorth.east(2), Direction.SOUTH);
        });
        helper.runAfterDelay(9, () -> {
            var placed = colSouth.east(2);
            check(helper, placed, 0);
            helper.assertTrue(
                    helper.getBlockState(placed).getValue(ScaffoldBlock.FACING) == Direction.EAST,
                    "Ledge must prefer the supporting lateral platform's facing over a non-supporting neighbor or player facing");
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

    private static void rejectPlace(GameTestHelper helper, Player player, BlockPos pos, Direction face) {
        var stack = player.getMainHandItem();
        var anchor = helper.absolutePos(pos);
        var hit = new BlockHitResult(Vec3.atCenterOf(anchor).relative(face, 0.5), face, anchor, false);
        var context = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack, hit);
        helper.assertTrue(!((BlockItem) stack.getItem()).place(context).consumesAction(),
                "Expected unsupported placement to be rejected on " + face + " of " + pos);
    }
}
