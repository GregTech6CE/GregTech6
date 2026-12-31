package gregtech.gametest;

import gregtech.api.addon.platform.AddonRecipes;
import gregtech.bridge.platform.Mc;
import gregtech.content.block.misc.AutoHammerBlockEntity;
import gregtech.content.block.tool.AdvancedButtonBlock;
import gregtech.content.block.tool.MaterialAnvilBlock;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.blockentity.tool.AdvancedButtonBlockEntity;
import gregtech.content.blockentity.tool.DustFunnelBlockEntity;
import gregtech.content.blockentity.tool.MaterialAnvilBlockEntity;
import gregtech.content.data.GregTechTags;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.Materials;
import gregtech.content.registry.GTElectricItems;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTManualStations;
import gregtech.content.registry.GTMultiblocks;
import gregtech.content.tool.AutoHammerControl.ReadinessMode;
import gregtech.content.tool.ElectricToolAssembly;
import gregtech.content.world.GarbageData;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler.FluidAction;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeInputs;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.engine.tool.MachineRotationType;
import gregtech.engine.tool.ToolInteractionSpec;
import gregtech.engine.tool.ToolInteractions;
import gregtech.testcompat.TestGameCompat;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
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

    private static void clickTool(GameTestHelper helper, ServerPlayer player, BlockPos pos, GTToolType type, int wear) {
        var stack = GTToolHelper.displayTool(type);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).relative(Direction.SOUTH, 0.5), Direction.SOUTH, pos, false);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        int before = stack.getDamageValue();
        var result = player.gameMode.useItemOn(player, helper.getLevel(), stack, InteractionHand.MAIN_HAND, hit);
        helper.assertTrue(result.consumesAction() && stack.getDamageValue() - before == wear,
                type + " should act once and cost " + wear + ", result=" + result + ", damage=" + stack.getDamageValue());
    }

    @GameTest(template = "test_empty", batch = "tool_rotation")
    public static void manualShiftToolsReachBlockSettings(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var player = ToolParityRegressionTests.survivalPlayer(helper);
        try {
            player.setShiftKeyDown(true);
            level.setBlockAndUpdate(pos.north(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId("advanced_button")).defaultBlockState());
            var button = (AdvancedButtonBlockEntity) level.getBlockEntity(pos);
            clickTool(helper, player, pos, GTToolType.SCREWDRIVER, 1);
            helper.assertTrue(button.maxLength() == 40, "shift adds twenty ticks");
            clickTool(helper, player, pos, GTToolType.WIRE_CUTTER, 1);
            helper.assertTrue(button.strength() == 14, "shift decreases strength");
            clickTool(helper, player, pos, GTToolType.SOFT_HAMMER, 10);
            helper.assertTrue(!button.isInverted() && level.getBlockState(pos).getValue(AdvancedButtonBlock.LIT),
                    "shift toggles light polarity only");
            clickTool(helper, player, pos, GTToolType.MONKEY_WRENCH, 10);
            helper.assertTrue(button.isLampMode(), "shift enables indicator mode");

            level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId("dust_funnel")).defaultBlockState());
            clickTool(helper, player, pos, GTToolType.MONKEY_WRENCH, 1);
            helper.assertTrue(((DustFunnelBlockEntity) level.getBlockEntity(pos)).mode() == 4, "reverse funnel mode");
            level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId("auto_hammer_bronze")).defaultBlockState());
            clickTool(helper, player, pos, GTToolType.MONKEY_WRENCH, 10);
            var hammer = (AutoHammerBlockEntity) level.getBlockEntity(pos);
            helper.assertTrue(hammer.readinessMode() == ReadinessMode.BOTH_SLOTS, "reverse hammer mode");
            player.setShiftKeyDown(false);
            clickTool(helper, player, pos, GTToolType.MONKEY_WRENCH, 10);
            helper.assertTrue(hammer.readinessMode() == ReadinessMode.NON_EMPTY, "normal click advances once");
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "tool_rotation")
    public static void buttonGesturesAreIndependentOfScrewdriverPowerSource(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).relative(Direction.SOUTH, 0.5), Direction.SOUTH, pos, false);
        var player = ToolParityRegressionTests.survivalPlayer(helper);
        var electric = GTElectricItems.ELECTRIC_SCREWDRIVER.get();
        var battery = ElectricToolAssembly.SCREWDRIVER.defaultBattery();
        try {
            level.setBlockAndUpdate(pos.north(), Blocks.STONE.defaultBlockState());
            for (boolean sneak : new boolean[] {false, true}) {
                player.setShiftKeyDown(sneak);
                for (var stack : List.of(GTToolHelper.displayTool(GTToolType.SCREWDRIVER),
                        electric.assembledCharged(Materials.Bronze, battery), electric.assembled(Materials.Bronze, battery, 0L))) {
                    level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId("advanced_button")).defaultBlockState());
                    var button = (AdvancedButtonBlockEntity) level.getBlockEntity(pos);
                    var hand = InteractionHand.MAIN_HAND;
                    player.setItemInHand(hand, stack);
                    boolean powered = stack.is(electric);
                    long energy = powered ? electric.getEnergyStored(stack, GregTechTags.Energy.EU) : 0;
                    int damage = stack.getDamageValue();
                    player.gameMode.useItemOn(player, level, stack, hand, hit);
                    boolean usable = !powered || energy > 0;
                    helper.assertTrue(button.maxLength() == (usable ? sneak ? 40 : 21 : 20),
                            "wrong pulse length: " + stack + ", shift=" + sneak + ", energy=" + energy);
                    if (powered)
                        helper.assertTrue(electric.getEnergyStored(stack, GregTechTags.Energy.EU) == Math.max(0, energy - 1),
                                "one powered adjustment consumes exactly one EU");
                    else helper.assertTrue(stack.getDamageValue() == damage + 1, "one manual adjustment");
                    level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                }
            }
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "tool_rotation")
    public static void plungerRecoversMachineOutputBeforeInput(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId("canner_galvanized_steel")).defaultBlockState());
        var machine = (BasicMachineBlockEntity) level.getBlockEntity(pos);
        var input = machine.getTanksInput()[0];
        var output = machine.getTanksOutput()[0];
        var water = FluidAmount.of(Fluids.WATER, 250);
        input.fill(water, FluidAction.EXECUTE);
        output.fill(water, FluidAction.EXECUTE);
        var player = ToolParityRegressionTests.survivalPlayer(helper);
        var pool = GarbageData.get(level);
        long before = waterIn(pool);
        try {
            clickTool(helper, player, pos, GTToolType.PLUNGER, 3);
            helper.assertTrue(output.isEmpty() && input.getAmount() == 250 && waterIn(pool) == before + 250,
                    "drainable output goes to garbage first");
            clickTool(helper, player, pos, GTToolType.PLUNGER, 3);
            helper.assertTrue(input.isEmpty() && waterIn(pool) == before + 500, "input recovered on second click");
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    private static long waterIn(GarbageData pool) {
        long total = 0;
        for (int i = 0; i < pool.fluidCount(); i++) {
            var fluid = pool.viewFluid(i);
            if (fluid.fluid() == Fluids.WATER) total += fluid.amount();
        }
        return total;
    }

    private static MaterialAnvilBlockEntity placeAnvil(GameTestHelper helper, BlockPos pos) {
        var steel = GTMaterialRegistry.get("Steel");
        var block = GTManualStations.ANVILS.stream().map(entry -> entry.get())
                .filter(anvil -> anvil.material() == steel).findFirst().orElseThrow();
        helper.getLevel().setBlockAndUpdate(pos, block.defaultBlockState());
        return (MaterialAnvilBlockEntity) helper.getLevel().getBlockEntity(pos);
    }

    private static Player mockPlayer(GameTestHelper helper) {
        var player = TestGameCompat.mockPlayer(helper);
        player.getAbilities().instabuild = false;
        return player;
    }

    @GameTest(template = "test_empty", batch = "tool_rotation", timeoutTicks = 20)
    public static void anvilKeepsRecipeInputOnEitherSideWithBothHammers(GameTestHelper helper) {
        var map = MachineRecipeMaps.Anvil;
        var added = new ArrayList<Recipe>();
        var line = AddonRecipes.Line.builder()
                .itemInputs(new ItemStack(Items.CHORUS_FRUIT), new ItemStack(Items.PHANTOM_MEMBRANE))
                .itemOutputs(new ItemStack(Items.POPPED_CHORUS_FRUIT))
                .keptInputs(1).duration(16).energyPerTick(16).build();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var anvil = placeAnvil(helper, pos);
        var player = mockPlayer(helper);
        var top = Vec3.atCenterOf(pos).add(0, .25, 0);
        var left = new BlockHitResult(top.add(-.25, 0, 0), Direction.UP, pos, false);
        var right = new BlockHitResult(top.add(.25, 0, 0), Direction.UP, pos, false);
        try {
            map.captureAdditions(added, () -> AddonRecipes.map(map.internalName).add(line));
            helper.assertTrue(added.size() == 1, "registered two-input anvil recipe");
            for (int kept = 0; kept < 2; kept++) {
                var fruit = new ItemStack(Items.CHORUS_FRUIT);
                var die = new ItemStack(Items.PHANTOM_MEMBRANE);
                var work = kept == 0 ? List.of(die, fruit) : List.of(fruit, die);
                var plan = RecipeInputs.consume(added.get(0), work, List.of(), 1);
                helper.assertTrue(plan.items().get(kept).is(Items.PHANTOM_MEMBRANE)
                        && plan.items().get(1 - kept).isEmpty(), "ordinary consumption keeps the die");
                for (boolean powered : new boolean[] {false, true}) {
                    useAnvil(helper, player, left, work.get(0).copy());
                    useAnvil(helper, player, right, work.get(1).copy());
                    if (powered) {
                        helper.assertTrue(anvil.usePoweredHammer(Direction.UP, 10000, 1) > 0, "powered strike");
                    } else {
                        useAnvil(helper, player, left, GTToolHelper.displayTool(GTToolType.HARD_HAMMER));
                        helper.assertTrue(player.getInventory().countItem(Items.POPPED_CHORUS_FRUIT) == 1, "hand strike");
                    }
                    helper.assertTrue(anvil.workpiece(1 - kept).isEmpty()
                            && anvil.workpiece(kept).is(Items.PHANTOM_MEMBRANE) && anvil.workpiece(kept).getCount() == 1,
                            "only the die remains in slot " + kept + ", powered=" + powered);
                    useAnvil(helper, player, kept == 0 ? left : right, ItemStack.EMPTY);
                    player.getInventory().clearContent();
                }
            }
        } finally {
            map.removeAll(added);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "tool_rotation", timeoutTicks = 20)
    public static void anvilStepsBendAndOnlyTheTableStoresToolsAfterWrenchRotation(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var steel = GTMaterialRegistry.get("Steel");
        var anvil = placeAnvil(helper, pos);
        var player = mockPlayer(helper);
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
        boolean used = TestGameCompat.useItemOn(state, stack, level, player, InteractionHand.MAIN_HAND, hit);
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
        var player = TestGameCompat.mockPlayer(helper);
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
