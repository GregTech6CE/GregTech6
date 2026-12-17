package gregtech.gametest;

import gregtech.content.block.tool.MaterialAnvilBlock;
import gregtech.content.blockentity.tool.MaterialAnvilBlockEntity;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTManualStations;
import gregtech.content.registry.GTMultiblocks;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.engine.tool.MachineRotationType;
import gregtech.engine.tool.ToolInteractionSpec;
import gregtech.engine.tool.ToolInteractions;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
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
public final class ToolRotationTests {
    private ToolRotationTests() {}

    @GameTest(template = "test_empty", batch = "tool_rotation", timeoutTicks = 20)
    public static void anvilStepsBendAndOnlyTheTableStoresToolsAfterWrenchRotation(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var steel = GTMaterialRegistry.get("Steel");
        var block = GTManualStations.ANVILS.stream().map(entry -> entry.get())
                .filter(anvil -> anvil.material() == steel).findFirst().orElseThrow();
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var anvil = (MaterialAnvilBlockEntity) level.getBlockEntity(pos);
//? if >=1.21.1 {
        /*var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
*///?} else {
        var player = helper.makeMockPlayer();
//?}
        player.getAbilities().instabuild = false;
        var hammer = GTToolHelper.displayTool(GTToolType.HARD_HAMMER);
        var center = Vec3.atCenterOf(pos).add(0, 2 / 16d, 0);
        for (Direction facing : new Direction[] {Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.NORTH}) {
            var axis = Vec3.atLowerCornerOf(facing.getNormal());
            var end = level.getBlockState(pos).getShape(level, pos).clip(center.add(axis), center, pos);
            useAnvil(helper, player, end, GTToolHelper.displayTool(GTToolType.WRENCH));
            var state = level.getBlockState(pos);
            helper.assertTrue(state.getValue(MaterialAnvilBlock.FACING) == facing, "wrench turns anvil " + facing);
            var outline = state.getShape(level, pos);
            var table = outline.clip(center.add(0, 1, 0), center, pos);
            helper.assertTrue(table.getLocation().y - pos.getY() == .75, "raised table");
            for (boolean small : new boolean[] {true, false}) {
                var side = small ? facing.getCounterClockWise() : facing.getClockWise();
                var along = Vec3.atLowerCornerOf(side.getNormal());
                var point = center.add(along.scale(7 / 16d)).add(0, 1 / 16d, 0);
                var ray = along.add(0, 1, 0);
                var step = outline.clip(point.add(ray), point.subtract(ray), pos);
                var face = outline.clip(center.add(along), center, pos);
                helper.assertTrue(step.getDirection() == Direction.UP && step.getLocation().y - pos.getY() == 11 / 16d,
                        "inclined ray hits lowered step " + side);
                helper.assertTrue(face.getDirection() == side, "horizontal ray hits end " + side);
                useAnvil(helper, player, step, hammer.copy());
                helper.assertTrue(anvil.workpiece(0).isEmpty() && anvil.workpiece(1).isEmpty(),
                        "empty end does not store hammer");
                useAnvil(helper, player, table, hammer.copy());
                useAnvil(helper, player, step, ItemStack.EMPTY);
                helper.assertTrue(anvil.workpiece(1).is(hammer.getItem()), "end cannot withdraw stored hammer");
                useAnvil(helper, player, table, ItemStack.EMPTY);
                helper.assertTrue(anvil.workpiece(1).isEmpty() && player.getInventory().contains(hammer),
                        "table returns stored hammer");
                player.getInventory().clearContent();
                var slot = outline.clip(center.add(along.scale(.25)).add(0, 1, 0), center.add(along.scale(.25)), pos);
                int index = side == Direction.WEST || side == Direction.NORTH ? 0 : 1;
                for (boolean rod : new boolean[] {true, false}) {
                    var input = GTItems.getStack(rod ? MaterialPrefix.stick : MaterialPrefix.plate, steel);
                    var expected = rod ? (small ? MaterialPrefix.ring : MaterialPrefix.springSmall)
                            : (small ? MaterialPrefix.foil : MaterialPrefix.plateCurved);
                    useAnvil(helper, player, slot, input.copy());
                    helper.assertTrue(anvil.workpiece(index).is(input.getItem()), "table slot " + index);
                    useAnvil(helper, player, rod ? step : face, hammer.copy());
                    int count = player.getInventory().countItem(GTItems.getStack(expected, steel).getItem());
                    helper.assertTrue(count == (expected == MaterialPrefix.foil ? 2 : 1)
                                    && anvil.workpiece(index).isEmpty(),
                            facing + " anvil " + side + " should produce " + expected.getName());
                    player.getInventory().clearContent();
                }
                useAnvil(helper, player, table, GTItems.getStack(MaterialPrefix.ring, steel, 4));
                useAnvil(helper, player, step, ItemStack.EMPTY);
                helper.assertTrue(anvil.workpiece(0).getCount() == 2 && anvil.workpiece(1).getCount() == 2,
                        "end splits work across both slots");
                useAnvil(helper, player, table, hammer.copy());
                helper.assertTrue(player.getInventory().contains(GTItems.getStack(MaterialPrefix.chain, steel)),
                        "table forges split rings into chain");
                player.getInventory().clearContent();
            }
        }
        helper.succeed();
    }

    private static void useAnvil(GameTestHelper helper, Player player, BlockHitResult hit, ItemStack stack) {
        var level = helper.getLevel();
        var state = level.getBlockState(hit.getBlockPos());
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
//? if >=1.21.1 {
        /*boolean used = state.useItemOn(stack, level, player, InteractionHand.MAIN_HAND, hit).consumesAction();
*///?} else {
        boolean used = state.use(level, player, InteractionHand.MAIN_HAND, hit).consumesAction();
//?}
        helper.assertTrue(used, "anvil handled " + hit);
    }

    @GameTest(template = "test_empty", batch = "tool_rotation", timeoutTicks = 20)
    public static void rotationPreviewsRespectMachineAndVanillaFacingLimits(GameTestHelper helper) {
        var wrench = GTToolHelper.displayTool(GTToolType.WRENCH);
        var horizontal = EnumSet.of(Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST);
        checkPreview(helper, wrench, Blocks.BARREL.defaultBlockState(), horizontal);
        checkPreview(helper, wrench, Blocks.HOPPER.defaultBlockState(), EnumSet.complementOf(EnumSet.of(Direction.UP)));
        checkPreview(helper, wrench, Blocks.OBSERVER.defaultBlockState(), EnumSet.allOf(Direction.class));
        checkPreview(helper, wrench, GTMultiblocks.HEAT_EXCHANGER_MAIN.get().defaultBlockState(), EnumSet.of(Direction.DOWN));

        var horizontalFacing = ToolInteractionSpec.facing(BlockStateProperties.HORIZONTAL_FACING, MachineRotationType.ALL);
        for (var side : Direction.values())
            helper.assertTrue(horizontalFacing.allows(side) == horizontal.contains(side),
                    "even the all-faces policy respects a horizontal facing property on " + side);
        helper.succeed();
    }

    private static void checkPreview(GameTestHelper helper, ItemStack wrench, BlockState state, EnumSet<Direction> faces) {
        var preview = ToolInteractions.preview(state, wrench);
        helper.assertTrue(preview != null, "the wrench offers a face grid on " + state);
        for (var side : Direction.values())
            helper.assertTrue(preview.allows(state, side) == faces.contains(side),
                    "wrench preview for " + state + " on " + side);
    }

    @GameTest(template = "test_empty", batch = "tool_rotation", timeoutTicks = 20)
    public static void wrenchUsesDeclaredPolicyBeforeTheFallback(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0.5, 0, 0), Direction.EAST, pos, false);
//? if >=1.21.1 {
        /*var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
*///?} else {
        var player = helper.makeMockPlayer();
//?}
        player.setItemInHand(InteractionHand.MAIN_HAND, GTToolHelper.displayTool(GTToolType.WRENCH));
        var exchanger = GTMultiblocks.HEAT_EXCHANGER_MAIN.get().defaultBlockState();
        level.setBlockAndUpdate(pos, exchanger);
        helper.assertTrue(MachineRotationType.handleWrench(exchanger, level, pos, player, InteractionHand.MAIN_HAND,
                hit, BlockStateProperties.FACING, MachineRotationType.ALL), "the controller handles the tool");
        helper.assertTrue(level.getBlockState(pos).getValue(BlockStateProperties.FACING) == Direction.DOWN,
                "the controller's bottom-only declaration rejects an eastward turn");

        var dispenser = Blocks.DISPENSER.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.NORTH);
        level.setBlockAndUpdate(pos, dispenser);
        helper.assertTrue(MachineRotationType.handleWrench(dispenser, level, pos, player, InteractionHand.MAIN_HAND,
                hit, BlockStateProperties.FACING, MachineRotationType.ALL), "the fallback handles the dispenser");
        helper.assertTrue(level.getBlockState(pos).getValue(BlockStateProperties.FACING) == Direction.EAST,
                "the fallback applies the selected face to an undeclared block");
        helper.succeed();
    }
}
