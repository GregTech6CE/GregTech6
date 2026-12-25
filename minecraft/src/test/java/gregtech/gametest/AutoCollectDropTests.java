package gregtech.gametest;

import gregtech.content.cover.PanelCoverHost;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.bridge.platform.Mc;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

//? if >=1.21.1 {
/*import java.util.function.Consumer;
import java.util.concurrent.atomic.AtomicBoolean;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class AutoCollectDropTests {
    private static final String BATCH = "tool_auto_collect";
    private static final BlockPos TARGET = new BlockPos(0, 1, 0);

    private AutoCollectDropTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void collectingSawPreservesBreakAccountingAndDropRule(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(TARGET);
        var player = sawPlayer(helper);
        var inventory = player.getInventory();
        var mined = Stats.BLOCK_MINED.get(Blocks.OAK_PLANKS);
        var dropRule = level.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS);
        boolean originalRule = dropRule.get();
        try {
            float exhaustion = player.getFoodData().getExhaustionLevel();
            int stat = player.getStats().getValue(mined);
            dropRule.set(true, level.getServer());
            breakPlanks(helper, player, pos);
            helper.assertTrue(inventory.countItem(Items.OAK_PLANKS) == 1, "saw collects exactly one block");
            helper.assertTrue(player.getStats().getValue(mined) == stat + 1, "mined-block statistic increments");
            helper.assertTrue(player.getFoodData().getExhaustionLevel() > exhaustion, "normal mining uses exhaustion");
            helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(pos)).isEmpty(),
                    "the collected block does not also drop in the world");

            dropRule.set(false, level.getServer());
            breakPlanks(helper, player, pos);
            helper.assertTrue(inventory.countItem(Items.OAK_PLANKS) == 1, "doTileDrops disables collection");
            helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(pos)).isEmpty(),
                    "doTileDrops disables world drops");
        } finally {
            dropRule.set(originalRule, level.getServer());
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void collectingWrenchPreservesMachineBreakAccountingAndDropRule(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(TARGET);
        var player = ToolParityRegressionTests.survivalPlayer(helper);
        var inventory = player.getInventory();
        var tool = GTToolHelper.displayTool(GTToolType.WRENCH);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        var mixer = BuiltInRegistries.BLOCK.get(Mc.gregtechId("mixer_bronze"));
        var shutter = BuiltInRegistries.ITEM.get(Mc.gregtechId("shutter_cover"));
        var dropRule = level.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS);
        boolean originalRule = dropRule.get();
        try {
            dropRule.set(false, level.getServer());
            breakCoveredMachine(helper, player, pos, mixer, shutter);
            helper.assertTrue(inventory.countItem(mixer.asItem()) == 0 && inventory.countItem(shutter) == 0,
                    "doTileDrops disables wrench collection even with free inventory slots");
            helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(pos)).isEmpty(),
                    "doTileDrops disables machine and cover world drops");

            fillEmptySlots(player);
            breakCoveredMachine(helper, player, pos, mixer, shutter);
            helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(pos)).isEmpty(),
                    "doTileDrops disables all overflow from a full inventory");

            dropRule.set(true, level.getServer());
            breakCoveredMachine(helper, player, pos, mixer, shutter);
            var spilled = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos));
            helper.assertTrue(countDrops(spilled, mixer.asItem()) == 1 && countDrops(spilled, shutter) == 1,
                    "a full inventory spills the machine and its separate cover");
            spilled.forEach(ItemEntity::discard);

            inventory.clearContent();
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            var mined = Stats.BLOCK_MINED.get(mixer);
            int stat = player.getStats().getValue(mined);
            float exhaustion = player.getFoodData().getExhaustionLevel();
            breakCoveredMachine(helper, player, pos, mixer, shutter);
            helper.assertTrue(inventory.countItem(mixer.asItem()) == 1 && inventory.countItem(shutter) == 1,
                    "the wrench collects the permitted machine and cover drops");
            helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(pos)).isEmpty(),
                    "collected machine and cover drops are not also spawned");
            helper.assertTrue(player.getStats().getValue(mined) == stat + 1, "dismantling increments the mined statistic");
            helper.assertTrue(player.getFoodData().getExhaustionLevel() > exhaustion, "dismantling uses exhaustion");
        } finally {
            dropRule.set(originalRule, level.getServer());
            player.discard();
        }
        helper.succeed();
    }

//? if >=1.21.1 {
/*    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void collectingSawUsesFinalNeoForgeDrops(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(TARGET);
        var player = sawPlayer(helper);
        var inventory = player.getInventory();
        var dropRule = level.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS);
        boolean originalRule = dropRule.get();
        Consumer<BlockDropsEvent> cancel = event -> {
            if (event.getBreaker() == player && event.getPos().equals(pos)) event.setCanceled(true);
        };
        Consumer<BlockDropsEvent> replace = event -> {
            if (event.getBreaker() == player && event.getPos().equals(pos)) {
                event.getDrops().getFirst().setItem(new ItemStack(Items.GOLD_INGOT, 3));
            }
        };
        try {
            dropRule.set(true, level.getServer());
            NeoForge.EVENT_BUS.addListener(BlockDropsEvent.class, cancel);
            breakPlanks(helper, player, pos);
            helper.assertTrue(inventory.countItem(Items.OAK_PLANKS) == 0, "cancelled loot cannot enter inventory");
            helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(pos)).isEmpty(),
                    "cancelled loot does not spawn");

            NeoForge.EVENT_BUS.unregister(cancel);
            fillEmptySlots(player);
            inventory.setItem(1, new ItemStack(Items.GOLD_INGOT, 63));
            NeoForge.EVENT_BUS.addListener(BlockDropsEvent.class, replace);
            breakPlanks(helper, player, pos);
            helper.assertTrue(inventory.countItem(Items.GOLD_INGOT) == 64, "collects the replacement loot");
            var spilled = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos));
            helper.assertTrue(spilled.size() == 1 && spilled.getFirst().getItem().is(Items.GOLD_INGOT)
                    && spilled.getFirst().getItem().getCount() == 2, "spawns the uncollected replacement loot");
            spilled.forEach(ItemEntity::discard);
        } finally {
            NeoForge.EVENT_BUS.unregister(cancel);
            NeoForge.EVENT_BUS.unregister(replace);
            dropRule.set(originalRule, level.getServer());
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void collectingWrenchUsesFinalNeoForgeMachineDrops(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(TARGET);
        var player = ToolParityRegressionTests.survivalPlayer(helper);
        var inventory = player.getInventory();
        player.setItemInHand(InteractionHand.MAIN_HAND, GTToolHelper.displayTool(GTToolType.WRENCH));
        var mixer = BuiltInRegistries.BLOCK.get(Mc.gregtechId("mixer_bronze"));
        var machineItem = mixer.asItem();
        var shutter = BuiltInRegistries.ITEM.get(Mc.gregtechId("shutter_cover"));
        var dropRule = level.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS);
        boolean originalRule = dropRule.get();
        var sawMachineAndCover = new AtomicBoolean();
        Consumer<BlockDropsEvent> cancel = event -> {
            if (event.getBreaker() == player && event.getPos().equals(pos)) {
                var drops = event.getDrops();
                sawMachineAndCover.set(countDrops(drops, machineItem) == 1 && countDrops(drops, shutter) == 1);
                event.setCanceled(true);
            }
        };
        Consumer<BlockDropsEvent> replace = event -> {
            if (event.getBreaker() == player && event.getPos().equals(pos)) {
                event.getDrops().stream()
                        .filter(entity -> entity.getItem().is(machineItem))
                        .forEach(entity -> entity.setItem(new ItemStack(Items.GOLD_INGOT, 3)));
            }
        };
        try {
            dropRule.set(true, level.getServer());
            NeoForge.EVENT_BUS.addListener(BlockDropsEvent.class, cancel);
            breakCoveredMachine(helper, player, pos, mixer, shutter);
            helper.assertTrue(sawMachineAndCover.get(), "the drop event sees both the machine and its detached cover");
            helper.assertTrue(inventory.countItem(machineItem) == 0 && inventory.countItem(shutter) == 0,
                    "cancelled machine and cover drops cannot enter inventory");
            helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(pos)).isEmpty(),
                    "cancelled machine and cover drops cannot spawn");

            NeoForge.EVENT_BUS.unregister(cancel);
            NeoForge.EVENT_BUS.addListener(BlockDropsEvent.class, replace);
            breakCoveredMachine(helper, player, pos, mixer, shutter);
            helper.assertTrue(inventory.countItem(machineItem) == 0 && inventory.countItem(Items.GOLD_INGOT) == 3,
                    "the wrench collects the replacement for the machine drop");
            helper.assertTrue(inventory.countItem(shutter) == 1, "the unmodified cover is collected separately");
            helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(pos)).isEmpty(),
                    "the final collected drops are not also spawned");
        } finally {
            NeoForge.EVENT_BUS.unregister(cancel);
            NeoForge.EVENT_BUS.unregister(replace);
            dropRule.set(originalRule, level.getServer());
            player.discard();
        }
        helper.succeed();
    }
*///?}

    private static ServerPlayer sawPlayer(GameTestHelper helper) {
        var player = ToolParityRegressionTests.survivalPlayer(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, GTToolHelper.displayTool(GTToolType.SAW));
        return player;
    }

    private static void breakPlanks(GameTestHelper helper, ServerPlayer player, BlockPos pos) {
        helper.getLevel().setBlockAndUpdate(pos, Blocks.OAK_PLANKS.defaultBlockState());
        breakPlacedBlock(helper, player, pos);
    }

    private static void breakCoveredMachine(
            GameTestHelper helper, ServerPlayer player, BlockPos pos, Block machine, Item shutter) {
        var level = helper.getLevel();
        helper.assertTrue(machine != Blocks.AIR && shutter != Items.AIR, "the machine and shutter are registered");
        level.setBlockAndUpdate(pos, machine.defaultBlockState());
        helper.assertTrue(level.getBlockEntity(pos) instanceof PanelCoverHost host
                        && host.attachCover(Direction.UP, new ItemStack(shutter)),
                "the mixer accepts a shutter on its top side");
        breakPlacedBlock(helper, player, pos);
    }

    private static void breakPlacedBlock(GameTestHelper helper, ServerPlayer player, BlockPos pos) {
        helper.assertTrue(player.gameMode.destroyBlock(pos), "the server player breaks the block");
        helper.assertTrue(helper.getLevel().getBlockState(pos).isAir(), "the broken block leaves air");
    }

    private static void fillEmptySlots(ServerPlayer player) {
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.items.size(); slot++) {
            if (inventory.getItem(slot).isEmpty()) inventory.setItem(slot, new ItemStack(Items.STICK, 64));
        }
    }

    private static int countDrops(List<ItemEntity> drops, Item item) {
        return drops.stream().map(ItemEntity::getItem).filter(stack -> stack.is(item))
                .mapToInt(ItemStack::getCount).sum();
    }
}
