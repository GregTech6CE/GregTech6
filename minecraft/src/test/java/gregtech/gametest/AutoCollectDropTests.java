package gregtech.gametest;

import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

//? if >=1.21.1 {
/*import java.util.function.Consumer;
import net.minecraft.world.item.ItemStack;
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
            for (int slot = 0; slot < inventory.items.size(); slot++) {
                if (inventory.getItem(slot).isEmpty()) inventory.setItem(slot, new ItemStack(Items.STICK, 64));
            }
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
*///?}

    private static ServerPlayer sawPlayer(GameTestHelper helper) {
        var player = ToolParityRegressionTests.survivalPlayer(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, GTToolHelper.displayTool(GTToolType.SAW));
        return player;
    }

    private static void breakPlanks(GameTestHelper helper, ServerPlayer player, BlockPos pos) {
        helper.getLevel().setBlockAndUpdate(pos, Blocks.OAK_PLANKS.defaultBlockState());
        helper.assertTrue(player.gameMode.destroyBlock(pos), "saw breaks planks through the server player");
        helper.assertTrue(helper.getLevel().getBlockState(pos).isAir(), "broken planks leave air");
    }
}
