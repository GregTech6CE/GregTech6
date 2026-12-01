package gregtech.gametest;

import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.GregTechTags;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.block.misc.AutoHammerBlockEntity;
import gregtech.content.data.ToolBlockConversions;
import gregtech.content.data.generated.GT6Materials;
import gregtech.content.item.GTToolItem;
import gregtech.content.material.generated.StoneMaterials;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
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
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.stats.Stats;
//? if >=1.21.1 {
/*import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** Tool-driven block conversion through recipe lookup and player block destruction. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class ToolBlockConversionTests {
    private static final String BATCH = "tool_block_conversion";

    private ToolBlockConversionTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void universalSpadeLeavesOrdinaryBlocksAlone(GameTestHelper helper) {
        Block sand = BuiltInRegistries.BLOCK
                .getOptional(ResourceLocation.tryParse("gt6ce:sand_magnetite"))
                .orElse(null);
        helper.assertTrue(sand != null, "black sand is registered");
        ItemStack spade = universalSpade();
        helper.assertFalse(spade.isEmpty(), "the universal spade item is registered");

        List<ItemStack> drops = List.of(new ItemStack(sand));
        var result = ToolBlockConversions.convert(helper.getLevel(), sand.defaultBlockState(), drops, spade);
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

        var result = ToolBlockConversions.convert(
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
            var mined = Stats.BLOCK_MINED.get(Blocks.STONE);
            var used = Stats.ITEM_USED.get(club.getItem());
            int count = player.getStats().getValue(mined);
            int uses = player.getStats().getValue(used);
            float exhaustion = player.getFoodData().getExhaustionLevel();
            level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            helper.assertTrue(player.gameMode.destroyBlock(pos), "survival break completes through vanilla");
            helper.assertTrue(level.getBlockState(pos).isAir(), "survival break removes the stone");
            int rockCount = level.getEntitiesOfClass(ItemEntity.class, dropArea,
                            item -> item.getItem().is(rock.getItem()))
                    .stream()
                    .mapToInt(item -> item.getItem().getCount())
                    .sum();
            helper.assertTrue(rockCount >= 1 && rockCount <= 4, "survival break converts the stone to one to four rocks");
            helper.assertTrue(club.getDamageValue() > initialDamage, "survival conversion consumes club durability");
            helper.assertTrue(player.getStats().getValue(mined) == count + 1, "the conversion counts one block mined");
            helper.assertTrue(player.getStats().getValue(used) == uses + 1, "the conversion counts one use of the club");
            helper.assertTrue(player.getFoodData().getExhaustionLevel() > exhaustion,
                    "the conversion has normal mining exhaustion");
        } finally {
            dropRule.set(previousDropRule, level.getServer());
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void chiselHarvestsRecipeTargetsAndFallsBackToOrdinaryLoot(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var player = ToolParityRegressionTests.survivalPlayer(helper);
        var dropRule = level.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS);
        boolean previousDropRule = dropRule.get();
        try {
            dropRule.set(true, level.getServer());
            for (var type : List.of(GTToolType.CHISEL, GTToolType.POCKET_CHISEL)) {
                var tool = GTToolHelper.displayTool(type);
                player.setItemInHand(InteractionHand.MAIN_HAND, tool);
                level.setBlockAndUpdate(pos, Blocks.GRANITE.defaultBlockState());
                int previousBricks = player.getInventory().countItem(Items.STONE_BRICKS);
                int previousDamage = tool.getDamageValue();
                helper.assertTrue(player.gameMode.destroyBlock(pos) && level.getBlockState(pos).isAir(),
                        "the chisel harvests granite through the player break entry point");
                helper.assertTrue(player.getInventory().countItem(Items.STONE_BRICKS) == previousBricks + 1,
                        "the granite recipe provides one stone brick block");
                helper.assertTrue(tool.getDamageValue() == previousDamage + 150,
                        "the chisel pays its conversion wear once");
            }

            var worn = GTToolHelper.displayTool(GTToolType.CHISEL);
            worn.setDamageValue(GTToolHelper.getMaxDurability(worn) - 100);
            player.setItemInHand(InteractionHand.MAIN_HAND, worn);
            level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            helper.assertTrue(ToolBlockConversions.plan(level, pos, level.getBlockState(pos), null, player, worn) == null,
                    "a tool that cannot pay for the recipe leaves loot to the native harvest");
            helper.assertTrue(player.gameMode.destroyBlock(pos) && player.getInventory().countItem(Items.COBBLESTONE) == 1,
                    "a worn chisel recovers the ordinary drop from a supported block");

            var fresh = GTToolHelper.displayTool(GTToolType.CHISEL);
            player.setItemInHand(InteractionHand.MAIN_HAND, fresh);
            level.setBlockAndUpdate(pos, Blocks.DIRT.defaultBlockState());
            helper.assertTrue(ToolBlockConversions.plan(level, pos, level.getBlockState(pos), null, player, fresh) == null,
                    "a block without a matching recipe leaves loot to the native harvest");
            helper.assertTrue(player.gameMode.destroyBlock(pos) && player.getInventory().countItem(Items.DIRT) == 1,
                    "chisel recipes leave ordinary drops intact");
        } finally {
            dropRule.set(previousDropRule, level.getServer());
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void chiselPublishesDoublePlantConversionAndChargesOnce(GameTestHelper helper) {
        var level = helper.getLevel();
        var lower = helper.absolutePos(new BlockPos(2, 1, 2));
        var player = ToolParityRegressionTests.survivalPlayer(helper);
        var map = MachineRecipeMaps.Chisel;
        var row = new Recipe(new ItemStack[] {new ItemStack(Items.PEONY)},
                new ItemStack[] {new ItemStack(Items.GOLD_NUGGET)}, null, null, null, 1, 1, 0);
        var harvestChecks = new AtomicInteger();
        var denyHarvest = new AtomicBoolean();
        Consumer<PlayerEvent.HarvestCheck> harvestListener = event -> {
            if (event.getEntity() != player || !event.getTargetBlock().is(Blocks.PEONY)) return;
            harvestChecks.incrementAndGet();
            if (denyHarvest.get()) event.setCanHarvest(false);
        };
        //? if >=1.21.1 {
        /*var bus = NeoForge.EVENT_BUS;
        *///?} else {
        var bus = MinecraftForge.EVENT_BUS;
        //?}
        bus.addListener(EventPriority.LOWEST, false, PlayerEvent.HarvestCheck.class, harvestListener);
        try {
            helper.assertTrue(map.addRecipe(row) == row, "The test registers a direct chisel recipe for the peony");
            var chisel = GTToolHelper.displayTool(GTToolType.CHISEL);
            player.setItemInHand(InteractionHand.MAIN_HAND, chisel);
            var initialDamage = chisel.getDamageValue();
            var initialNuggets = player.getInventory().countItem(Items.GOLD_NUGGET);
            level.setBlockAndUpdate(lower.below(), Blocks.DIRT.defaultBlockState());
            DoublePlantBlock.placeAt(level, Blocks.PEONY.defaultBlockState(), lower, Block.UPDATE_ALL);

            //? if >=1.21.1 {
            /*var publications = new java.util.concurrent.atomic.AtomicInteger();
            java.util.function.Consumer<net.neoforged.neoforge.event.level.BlockDropsEvent> listener = event -> {
                if (event.getLevel() != level || !lower.equals(event.getPos()) || event.getBreaker() != player
                        || !event.getState().is(Blocks.PEONY)) return;
                if (publications.incrementAndGet() == 1) {
                    Block.dropResources(event.getState(), level, lower, null, player, event.getTool());
                } else {
                    var inner = event.getDrops();
                    helper.assertTrue(inner.size() == 1 && inner.getFirst().getItem().is(Items.PEONY),
                            "A nested publication with the same state, position, breaker and tool uses its own loot");
                    event.setCanceled(true);
                }
            };
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                    net.neoforged.neoforge.event.level.BlockDropsEvent.class, listener);
            try {
            *///?}
                helper.assertTrue(player.gameMode.destroyBlock(lower) && level.isEmptyBlock(lower)
                                && level.isEmptyBlock(lower.above()),
                        "A survival player removes both halves through the native destroy entry");
            //? if >=1.21.1 {
            /*} finally {
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(listener);
            }
            helper.assertTrue(publications.get() == 2, "The outer and inner peony events both ran");
            *///?}
            var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(lower).inflate(1));
            int onGround = drops.stream().filter(entity -> entity.getItem().is(Items.GOLD_NUGGET))
                    .mapToInt(entity -> entity.getItem().getCount()).sum();
            helper.assertTrue(player.getInventory().countItem(Items.GOLD_NUGGET) - initialNuggets + onGround == 1
                            && player.getInventory().countItem(Items.PEONY) == 0
                            && drops.stream().noneMatch(entity -> entity.getItem().is(Items.PEONY)),
                    "The early release produces the converted loot once");
            helper.assertTrue(chisel.getDamageValue() == initialDamage + 150,
                    "The conversion charges the same chisel once");

            int approvedChecks = harvestChecks.getAndSet(0);
            int damageAfterConversion = chisel.getDamageValue();
            denyHarvest.set(true);
            DoublePlantBlock.placeAt(level, Blocks.PEONY.defaultBlockState(), lower, Block.UPDATE_ALL);
            helper.assertTrue(player.gameMode.destroyBlock(lower) && level.isEmptyBlock(lower)
                            && level.isEmptyBlock(lower.above()),
                    "Denying the harvest check leaves ordinary peony removal in place");
            int nativePeonies = player.getInventory().countItem(Items.PEONY)
                    + level.getEntitiesOfClass(ItemEntity.class, new AABB(lower).inflate(1),
                            entity -> entity.getItem().is(Items.PEONY)).stream()
                            .mapToInt(entity -> entity.getItem().getCount()).sum();
            helper.assertTrue(nativePeonies == 1 && chisel.getDamageValue() == damageAfterConversion,
                    "A denied conversion yields one native peony and no conversion wear");
            //? if >=1.21.1 {
            /*int nativeChecks = 1;
            *///?} else {
            int nativeChecks = 2;
            //?}
            helper.assertTrue(approvedChecks == nativeChecks && harvestChecks.get() == nativeChecks,
                    "Only the loader's native harvest checks should run, got " + approvedChecks + " approved and "
                            + harvestChecks.get() + " denied checks");
            helper.succeed();
        } finally {
            bus.unregister(harvestListener);
            map.removeAll(List.of(row));
            player.discard();
        }
    }

    //? if <1.21.1 {
    @GameTest(template = "test_empty", batch = BATCH)
    public static void canceledPeonyBreakRetainsForgeEventOrdering(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = ToolParityRegressionTests.survivalPlayer(helper);
        var lower = helper.absolutePos(new BlockPos(2, 1, 2));
        level.setBlockAndUpdate(lower.below(), Blocks.DIRT.defaultBlockState());
        DoublePlantBlock.placeAt(level, Blocks.PEONY.defaultBlockState(), lower, Block.UPDATE_ALL);
        var events = new ArrayList<String>();
        Consumer<PlayerEvent.HarvestCheck> harvest = event -> {
            if (event.getEntity() == player && event.getTargetBlock().is(Blocks.PEONY)) events.add("HarvestCheck");
        };
        Consumer<BlockEvent.BreakEvent> breaking = event -> {
            if (event.getPlayer() == player && event.getPos().equals(lower)) {
                events.add("BreakEvent");
                event.setCanceled(true);
            }
        };
        MinecraftForge.EVENT_BUS.addListener(harvest);
        MinecraftForge.EVENT_BUS.addListener(breaking);
        try {
            helper.assertTrue(!player.gameMode.destroyBlock(lower) && level.getBlockState(lower).is(Blocks.PEONY)
                            && level.getBlockState(lower.above()).is(Blocks.PEONY),
                    "Canceling the native break retains both halves");
            helper.assertTrue(events.equals(List.of("HarvestCheck", "BreakEvent")),
                    "Forge canceled peony event order: " + events);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(breaking);
            MinecraftForge.EVENT_BUS.unregister(harvest);
            player.discard();
        }
        helper.succeed();
    }
    //?}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void automaticHammerUsesExactOreTier(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var ore = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "ore_naquadah"));
        helper.assertFalse(ore == Blocks.AIR, "the naquadah ore fixture is registered");
        for (String material : List.of("titanium", "tungsten_steel")) {
            var block = BuiltInRegistries.BLOCK.get(
                    ResourceLocation.fromNamespaceAndPath("gt6ce", "auto_hammer_" + material));
            level.setBlockAndUpdate(pos, block.defaultBlockState());
            var hammer = (AutoHammerBlockEntity) level.getBlockEntity(pos);
            var target = pos.relative(hammer.facing());
            level.setBlockAndUpdate(target, ore.defaultBlockState());
            var type = GregTechTags.Energy.KU;
            var inputSide = hammer.facing().getOpposite();
            hammer.doInject(type, inputSide, hammer.input(), 64, true);
            hammer.doInject(type, inputSide, -hammer.input(), 1, true);
            hammer.tick();
            helper.assertTrue(level.getBlockState(target).isAir() == material.equals("tungsten_steel"),
                    material + " automatic hammer respects the level-four ore requirement");
        }
        helper.succeed();
    }

    private static ItemStack universalSpade() {
        return GTToolItem.create(
                GTToolType.UNIVERSAL_SPADE, GTMaterialRegistry.get("Steel"), GTMaterialRegistry.get("Wood"));
    }
}
