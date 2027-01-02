package gregtech.gametest;

import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.ToolBlockConversionEvents;
import gregtech.content.data.generated.GT6Materials;
import gregtech.content.item.GTToolItem;
import gregtech.content.material.generated.StoneMaterials;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.tool.GTToolType;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** Tool-driven block conversion through recipe lookup and player block destruction. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class ToolBlockConversionTests {
    private static final String BATCH = "tool_block_conversion";

    private ToolBlockConversionTests() {}

    @GameTest(template = "test_empty", batch = BATCH)
    public static void hammerSelectsForOneDropPerConversion(GameTestHelper helper) {
        var hammer = GTToolItem.create(GTToolType.HARD_HAMMER, GT6Materials.Compounds.Steel, GT6Materials.Woods.Spruce);
        var map = MachineRecipeMaps.Hammer;
        var drops = new ItemStack(Items.HEART_OF_THE_SEA, 2);
        var pair = new Recipe(new ItemStack[] {drops.copy()}, new ItemStack[] {new ItemStack(Items.NAUTILUS_SHELL)},
                null, null, null, 10, 16, 0).withPriority(10);
        var single = new Recipe(new ItemStack[] {drops.copyWithCount(1)}, new ItemStack[] {new ItemStack(Items.POPPED_CHORUS_FRUIT)},
                null, null, null, 10, 16, 0);
        try {
            helper.assertTrue(map.addRecipe(pair) == pair, "two-item hammer row must register");
            var state = Blocks.CHEST.defaultBlockState();
            var unchanged = ToolBlockConversionEvents.convert(helper.getLevel(), state, List.of(drops), hammer);
            helper.assertTrue(!unchanged.converted() && unchanged.conversions() == 0
                            && ItemStack.matches(unchanged.drops().get(0), drops),
                    "a batch-only recipe cannot run on an individual drop");
            helper.assertTrue(map.addRecipe(single) == single
                            && map.findRecipe(List.of(drops), List.of(), false, 1, 1) == pair,
                    "the same pair must still select the dedicated machine recipe");
            var converted = ToolBlockConversionEvents.convert(helper.getLevel(), state, List.of(drops), hammer);
            helper.assertTrue(converted.conversions() == 2 && converted.drops().size() == 2
                            && converted.drops().stream().allMatch(stack -> stack.is(Items.POPPED_CHORUS_FRUIT) && stack.getCount() == 1),
                    "two drops must pay for and receive two single conversions: " + converted);
        } finally {
            map.removeAll(List.of(pair, single));
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void universalSpadeLeavesOrdinaryBlocksAlone(GameTestHelper helper) {
        Block sand = BuiltInRegistries.BLOCK
                .getOptional(ResourceLocation.tryParse("gt6ce:sand_magnetite"))
                .orElse(null);
        helper.assertTrue(sand != null, "black sand is registered");
        ItemStack spade = universalSpade();
        helper.assertFalse(spade.isEmpty(), "the universal spade item is registered");

        List<ItemStack> drops = List.of(new ItemStack(sand));
        var result = ToolBlockConversionEvents.convert(helper.getLevel(), sand.defaultBlockState(), drops, spade);
        helper.assertFalse(result.converted(), "black sand is not in GT6's openable-crowbar set");
        helper.assertTrue(result.drops().size() == 1 && result.drops().get(0).getItem() == sand.asItem(),
                "the block keeps its own drop");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void universalSpadeUnboxesCrowbarBlocks(GameTestHelper helper) {
        var iron = GTMaterialRegistry.get("Iron");
        ItemStack block = GTBlocks.getStack(BlockMaterialPrefix.blockIngot, iron);
        helper.assertFalse(block.isEmpty(), "blockIngot iron is registered");
        Block carrier = ((BlockItem) block.getItem()).getBlock();
        ItemStack spade = universalSpade();
        helper.assertFalse(spade.isEmpty(), "the universal spade item is registered");

        var result = ToolBlockConversionEvents.convert(
                helper.getLevel(), carrier.defaultBlockState(), List.of(block), spade);
        helper.assertTrue(result.converted(), "blockIngot is in GT6's openable-crowbar set");
        ItemStack ingots = GTItems.getStack(MaterialPrefix.ingot, iron, 9);
        helper.assertTrue(result.drops().stream()
                        .anyMatch(stack -> stack.getItem() == ingots.getItem() && stack.getCount() == 9),
                "one blockIngot unpacks into nine ingots");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void clubSkipsStoneConversionInCreative(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var dropArea = new AABB(pos).inflate(0.5);
        var player = ToolParityRegressionTests.survivalPlayer(helper);
        var club = GTToolItem.create(GTToolType.CLUB, GT6Materials.Compounds.Steel, GT6Materials.Woods.Spruce);
        var rock = GTItems.getStack(MaterialPrefix.rockGt, StoneMaterials.Stone, 1);
        helper.assertFalse(club.isEmpty() || rock.isEmpty(), "club and stone rock fixtures are registered");
        var dropRule = level.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS);
        boolean previousDropRule = dropRule.get();
        try {
            dropRule.set(true, level.getServer());
            player.setItemInHand(InteractionHand.MAIN_HAND, club);
            int initialDamage = club.getDamageValue();
            player.setGameMode(GameType.CREATIVE);
            level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            helper.assertTrue(player.gameMode.destroyBlock(pos), "creative break completes through vanilla");
            helper.assertTrue(level.getBlockState(pos).isAir(), "creative break removes the stone");
            helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, dropArea).isEmpty(),
                    "creative break produces no items");
            helper.assertTrue(club.getDamageValue() == initialDamage, "creative break does not consume club durability");

            player.setGameMode(GameType.SURVIVAL);
            level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            player.gameMode.destroyBlock(pos);
            helper.assertTrue(level.getBlockState(pos).isAir(), "survival break removes the stone");
            int rockCount = level.getEntitiesOfClass(ItemEntity.class, dropArea,
                            item -> item.getItem().is(rock.getItem()))
                    .stream()
                    .mapToInt(item -> item.getItem().getCount())
                    .sum();
            helper.assertTrue(rockCount >= 1 && rockCount <= 4, "survival break converts the stone to one to four rocks");
            helper.assertTrue(club.getDamageValue() > initialDamage, "survival conversion consumes club durability");
        } finally {
            dropRule.set(previousDropRule, level.getServer());
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void hardHammerDropsAllSeventyTwoCrushedPerlite(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.tryParse("gt6ce:block_raw_perlite"));
        var crushed = GTItems.getStack(MaterialPrefix.crushed, GTMaterialRegistry.get("Perlite"), 1);
        var player = ToolParityRegressionTests.survivalPlayer(helper);
        var hammer = GTToolItem.create(GTToolType.HARD_HAMMER, GT6Materials.Compounds.Steel, GT6Materials.Woods.Spruce);
        var dropRule = level.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS);
        boolean previous = dropRule.get();
        try {
            dropRule.set(true, level.getServer());
            player.setItemInHand(InteractionHand.MAIN_HAND, hammer);
            level.setBlockAndUpdate(pos, block.defaultBlockState());
            player.gameMode.destroyBlock(pos);
            var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(0.5),
                    item -> item.getItem().is(crushed.getItem()));
            var counts = drops.stream().map(item -> item.getItem().getCount()).sorted().toList();
            helper.assertTrue(level.isEmptyBlock(pos) && counts.equals(List.of(8, 64)),
                    "expected two legal stacks of crushed perlite, got " + counts);
        } finally {
            dropRule.set(previous, level.getServer());
            player.discard();
        }
        helper.succeed();
    }

    private static ItemStack universalSpade() {
        return GTToolItem.create(
                GTToolType.UNIVERSAL_SPADE, GTMaterialRegistry.get("Steel"), GTMaterialRegistry.get("Wood"));
    }
}
