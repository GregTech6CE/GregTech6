package gregtech.gametest;

import gregtech.content.block.OreBlock;
import gregtech.content.block.OreHostStone;
import gregtech.content.block.stone.StoneType;
import gregtech.content.block.stone.StoneVariant;
import gregtech.content.data.GregTechTags;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.ToolBlockConversionEvents;
import gregtech.content.energy.ChemicalBatterySpec;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.item.GTToolItem;
import gregtech.content.material.Materials;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTChemicalBatteries;
import gregtech.content.registry.GTItems;
import gregtech.content.tool.ElectricToolAssembly;
import gregtech.content.tool.ElectricToolWear;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.bridge.stack.StackData;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.bridge.platform.Mc;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** End-to-end GameTests for the HV Electric JackHammer across crafting, mode switching, crushing, and No Ores. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class ElectricJackHammerTests {
    private static final String BATCH = "electric_jackhammer";

    private ElectricJackHammerTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void jackHammerCraftingModularAssemblyAndBrokenHead(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var access = level.registryAccess();
        var assembly = ElectricToolAssembly.JACKHAMMER_HV;
        var jackItem = assembly.item();
        var stainless = GTMaterialRegistry.get("StainlessSteel");
        var curved = GTItems.getStack(MaterialPrefix.plateCurved, stainless, 1);
        var spring = GTItems.getStack(MaterialPrefix.spring, stainless, 1);
        var piston = new ItemStack(assembly.motorOrPistonItem());
        var steelStick = GTItems.getStack(MaterialPrefix.stick, Materials.Steel, 1);
        var bronzeStick = GTItems.getStack(MaterialPrefix.stick, Materials.Bronze, 1);
        var hvBattery = GTChemicalBatteries.item(ChemicalBatterySpec.Chemistry.LITHIUM_COBALT, 3);
        var lvBattery = GTChemicalBatteries.item(ChemicalBatterySpec.Chemistry.NICKEL_CADMIUM, 1);

        helper.assertFalse(
                curved.isEmpty() || spring.isEmpty() || piston.isEmpty() || steelStick.isEmpty(),
                "jackhammer crafting ingredients exist");

        // 1. Static 3x2 empty-chassis recipe works in rows 0-1 or rows 1-2 of a 3x3 crafting grid.
        var chassisQuery = RecipeLookupCompat.craftingQuery(
                grid(3, 3, curved, piston, curved, spring, ItemStack.EMPTY, spring, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY));
        var chassisMatch = chassisQuery.find(manager, level);
        helper.assertTrue(
                chassisMatch != null && assembly.chassisRecipeId().equals(chassisMatch.id()),
                "3x2 jackhammer chassis recipe matches");
        ItemStack emptyChassis = chassisQuery.assemble(chassisMatch, access);
        helper.assertTrue(
                emptyChassis.is(jackItem)
                        && !jackItem.hasHead(emptyChassis)
                        && jackItem.getEnergyCapacity(emptyChassis, GregTechTags.Energy.EU) == 0L,
                "jackhammer chassis output is a bare empty chassis");

        // 2. 2x2 modular head install requires exactly 3 matching sticks; rejects 2 sticks or mixed sticks.
        helper.assertTrue(
                RecipeLookupCompat.craftingQuery(grid(2, 2, emptyChassis, steelStick, steelStick, ItemStack.EMPTY))
                                .find(manager, level)
                        == null,
                "jackhammer rejects only 2 sticks");
        helper.assertTrue(
                RecipeLookupCompat.craftingQuery(grid(2, 2, emptyChassis, steelStick, steelStick, bronzeStick))
                                .find(manager, level)
                        == null,
                "jackhammer rejects mixed-material sticks");
        var headQuery =
                RecipeLookupCompat.craftingQuery(grid(2, 2, emptyChassis, steelStick, steelStick, steelStick));
        var headMatch = headQuery.find(manager, level);
        helper.assertTrue(
                headMatch != null && ElectricToolAssembly.MODULAR_RECIPE_ID.equals(headMatch.id()),
                "2x2 modular head install with 3 sticks matches");
        ItemStack headed = headQuery.assemble(headMatch, access);
        helper.assertTrue(
                headed.is(jackItem)
                        && jackItem.hasHead(headed)
                        && jackItem.headMaterial(headed) == Materials.Steel
                        && !jackItem.isPoweredUsable(headed),
                "headed jackhammer without battery has Steel head and is not yet powered");

        // 3. 2x2 battery install accepts HV battery and rejects wrong-tier battery.
        var wrongBatteryStack = new ItemStack(lvBattery);
        helper.assertTrue(
                RecipeLookupCompat.craftingQuery(grid(2, 2, headed, wrongBatteryStack, ItemStack.EMPTY, ItemStack.EMPTY))
                                .find(manager, level)
                        == null,
                "jackhammer rejects LV battery");
        var chargedHvBattery = new ItemStack(hvBattery);
        hvBattery.setCharge(chargedHvBattery, 400_000L);
        var batQuery =
                RecipeLookupCompat.craftingQuery(grid(2, 2, headed, chargedHvBattery, ItemStack.EMPTY, ItemStack.EMPTY));
        var batMatch = batQuery.find(manager, level);
        helper.assertTrue(batMatch != null, "2x2 HV battery install matches");
        ItemStack modularTool = batQuery.assemble(batMatch, access);
        helper.assertTrue(
                jackItem.isPoweredUsable(modularTool)
                        && jackItem.batteryItem(modularTool) == hvBattery
                        && jackItem.getEnergyStored(modularTool, GregTechTags.Energy.EU) == 400_000L,
                "modular jackhammer inherits HV battery and 400,000 EU");

        // 4. 3x3 direct assembly (SVS / XWX / YSY) yields an assembled HV JackHammer inheriting battery charge.
        var directQuery = RecipeLookupCompat.craftingQuery(
                grid(3, 3, steelStick, chargedHvBattery, steelStick, curved, piston, curved, spring, steelStick, spring));
        var directMatch = directQuery.find(manager, level);
        helper.assertTrue(
                directMatch != null && ElectricToolAssembly.DIRECT_RECIPE_ID.equals(directMatch.id()),
                "3x3 direct jackhammer assembly matches");
        ItemStack directTool = directQuery.assemble(directMatch, access);
        helper.assertTrue(
                directTool.is(jackItem)
                        && jackItem.hasHead(directTool)
                        && jackItem.headMaterial(directTool) == Materials.Steel
                        && jackItem.batteryItem(directTool) == hvBattery
                        && jackItem.getEnergyStored(directTool, GregTechTags.Energy.EU) == 400_000L,
                "direct jackhammer assembly produces Steel HV JackHammer with 400,000 EU");

        // 5. Durability multiplier matches GT6 (2x) and actual wear exhaustion triggers automatic
        //    head stripping, preserves empty chassis + HV battery, clears No Ores flag, and awards scrapGt.
        long expectedMaxWear = (long) Materials.Steel.getToolDurability() * 100L * 2L;
        helper.assertTrue(
                ElectricToolWear.maximum(jackItem, directTool) == expectedMaxWear,
                "jackhammer durability uses GT6 2x multiplier");
        StackData.putBoolean(directTool, ElectricToolItem.KEY_JACKHAMMER_NO_ORES, true);
        StackData.update(directTool, tag -> {
            var stats = tag.getCompound(GTToolHelper.ROOT);
            stats.putLong("k", expectedMaxWear - 1L);
            tag.put(GTToolHelper.ROOT, stats);
        });
        var survival = ToolParityRegressionTests.survivalPlayer(helper);
        try {
            survival.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 1, 1))));
            survival.getInventory().setItem(0, directTool);
            ElectricToolWear.apply(jackItem, directTool, 200L, bound -> 0);
            helper.assertTrue(ElectricToolWear.broken(jackItem, directTool), "wear roll hits broken threshold");
            jackItem.inventoryTick(directTool, level, survival, 0, true);
            ItemStack afterBreak = survival.getInventory().getItem(0);
            helper.assertTrue(
                    afterBreak.is(jackItem)
                            && !jackItem.hasHead(afterBreak)
                            && !jackItem.isJackHammerNoOresMode(afterBreak)
                            && jackItem.batteryItem(afterBreak) == hvBattery
                            && jackItem.getEnergyStored(afterBreak, GregTechTags.Energy.EU) == 400_000L,
                    "wear exhaustion strips head into empty jackhammer chassis, keeps HV battery/EU, and clears mode");
            Item steelScrap = GTItems.getStack(MaterialPrefix.scrapGt, Materials.Steel, 1).getItem();
            int scrapCount = survival.getInventory().countItem(steelScrap)
                    + countDropped(level, new AABB(helper.absolutePos(new BlockPos(1, 1, 1))).inflate(2.0D), steelScrap);
            helper.assertTrue(
                    scrapCount >= 1 && scrapCount <= 7,
                    "wear exhaustion awards 1..7 Steel scrapGt, found " + scrapCount);
        } finally {
            survival.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void jackHammerModeSwitchAndRightClickUtilities(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = ToolParityRegressionTests.survivalPlayer(helper);
        var assembly = ElectricToolAssembly.JACKHAMMER_HV;
        var jackItem = assembly.item();
        try {
            player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(0, 1, 0))));
            var stonePos = helper.absolutePos(new BlockPos(1, 1, 1));
            var chestPos = helper.absolutePos(new BlockPos(2, 1, 1));
            level.setBlockAndUpdate(stonePos, Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());

            // Unpowered / empty chassis cannot switch mode.
            ItemStack unpowered = jackItem.assembled(Materials.Steel, assembly.defaultBattery(), 0L);
            player.setItemInHand(InteractionHand.MAIN_HAND, unpowered);
            player.setShiftKeyDown(true);
            var unpoweredResult = useToolOn(level, player, unpowered, stonePos, Direction.UP);
            helper.assertTrue(
                    unpoweredResult == InteractionResult.PASS && !jackItem.isJackHammerNoOresMode(unpowered),
                    "0-EU jackhammer cannot switch mode");

            // Powered jackhammer toggles Normal -> NoOres -> Normal on non-BE block, ignores Chest BE.
            ItemStack charged = jackItem.assembledCharged(Materials.Steel, assembly.defaultBattery());
            player.setItemInHand(InteractionHand.MAIN_HAND, charged);
            helper.assertFalse(jackItem.isJackHammerNoOresMode(charged), "starts in Normal mode");

            var chestResult = useToolOn(level, player, charged, chestPos, Direction.UP);
            helper.assertTrue(
                    chestResult == InteractionResult.PASS && !jackItem.isJackHammerNoOresMode(charged),
                    "sneak-right-clicking a block entity does not toggle mode");

            var toNoOres = useToolOn(level, player, charged, stonePos, Direction.UP);
            helper.assertTrue(
                    toNoOres.consumesAction() && jackItem.isJackHammerNoOresMode(charged),
                    "sneak-right-clicking stone switches to No Ores mode");

            var toNormal = useToolOn(level, player, charged, stonePos, Direction.UP);
            helper.assertTrue(
                    toNormal.consumesAction() && !jackItem.isJackHammerNoOresMode(charged),
                    "sneak-right-clicking stone again switches back to Normal mode");

            // Non-sneaking right-click places a torch from inventory.
            player.setShiftKeyDown(false);
            player.getInventory().setItem(1, new ItemStack(Items.TORCH, 2));
            var torchResult = useToolOn(level, player, charged, stonePos, Direction.UP);
            helper.assertTrue(
                    torchResult.consumesAction()
                            && level.getBlockState(stonePos.above()).is(Blocks.TORCH)
                            && player.getInventory().getItem(1).getCount() == 1,
                    "right-clicking stone with jackhammer places a torch from inventory");

            // Non-sneaking right-click adjacent to fluid plugs the leak with cobblestone.
            var leakFloor = helper.absolutePos(new BlockPos(3, 1, 2));
            level.setBlockAndUpdate(leakFloor, Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(leakFloor.above(), Blocks.WATER.defaultBlockState());
            player.getInventory().setItem(2, new ItemStack(Blocks.COBBLESTONE, 2));
            var plugResult = useToolOn(level, player, charged, leakFloor, Direction.UP);
            helper.assertTrue(
                    plugResult.consumesAction()
                            && level.getBlockState(leakFloor.above()).is(Blocks.COBBLESTONE)
                            && player.getInventory().getItem(2).getCount() == 1,
                    "right-clicking next to water plugs the leak with expendable cobblestone");
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void miningDrillChecksTheReplacedCellBeforeFallingBackToTorches(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = ToolParityRegressionTests.survivalPlayer(helper);
        var assembly = ElectricToolAssembly.MINING_DRILL;
        var drill = assembly.item().assembledCharged(Materials.Steel, assembly.defaultBattery());
        var target = helper.absolutePos(new BlockPos(2, 2, 2));
        var client = new ClientTestLevel(level) {
            boolean allowed;

            @Override
            public boolean mayInteract(Player who, BlockPos pos) {
                helper.assertTrue(pos.equals(target), "expected permission check at " + target + ", got " + pos);
                return allowed;
            }

            @Override
            public void sendBlockUpdated(BlockPos pos, BlockState oldState, BlockState newState, int flags) {
                helper.fail("client prediction must not place a block");
            }
        };
        try {
            var hand = InteractionHand.MAIN_HAND;
            player.setItemInHand(hand, drill);
            var inventory = player.getInventory();
            inventory.setItem(1, new ItemStack(Items.TORCH, 2));
            inventory.setItem(2, new ItemStack(Blocks.COBBLESTONE, 2));
            level.setBlockAndUpdate(target.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(target, Blocks.SNOW.defaultBlockState());
            level.setBlockAndUpdate(target.east(), Blocks.WATER.defaultBlockState());

            var hit = new BlockHitResult(Vec3.atCenterOf(target), Direction.UP, target, false);
            var preview = new UseOnContext(client, player, hand, drill, hit);
            int changes = inventory.getTimesChanged();
            helper.assertTrue(drill.useOn(preview) == InteractionResult.PASS,
                    "a protected snow layer cannot be plugged");
            client.allowed = true;
            helper.assertTrue(drill.useOn(preview).consumesAction()
                            && level.getBlockState(target).is(Blocks.SNOW)
                            && inventory.getTimesChanged() == changes
                            && inventory.getItem(1).getCount() == 2 && inventory.getItem(2).getCount() == 2,
                    "the client claims a valid plug without placing or spending either supply");
            helper.assertTrue(player.gameMode.useItemOn(player, level, drill, hand, hit).consumesAction()
                            && level.getBlockState(target).is(Blocks.COBBLESTONE)
                            && inventory.getTimesChanged() > changes
                            && inventory.getItem(1).getCount() == 2 && inventory.getItem(2).getCount() == 1,
                    "water beside the snow layer permits a plug even when the cell above is dry");

            level.setBlockAndUpdate(target, Blocks.SNOW.defaultBlockState());
            level.setBlockAndUpdate(target.east(), Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(target.east().above(), Blocks.WATER.defaultBlockState());
            helper.assertTrue(drill.useOn(preview) == InteractionResult.PASS
                            && player.gameMode.useItemOn(player, level, drill, hand, hit).consumesAction()
                            && level.getBlockState(target).is(Blocks.TORCH)
                            && inventory.getItem(1).getCount() == 1 && inventory.getItem(2).getCount() == 1,
                    "water only beside the offset cell must not turn a dry torch placement into a plug");
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void blockedLeakAndTorchLeaveInventoryClean(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = ToolParityRegressionTests.survivalPlayer(helper);
        var assembly = ElectricToolAssembly.JACKHAMMER_HV;
        var hammer = assembly.item().assembledCharged(Materials.Steel, assembly.defaultBattery());
        try {
            var hand = InteractionHand.MAIN_HAND;
            player.setItemInHand(hand, hammer);
            var inventory = player.getInventory();
            inventory.setItem(1, new ItemStack(Items.TORCH));
            inventory.setItem(2, new ItemStack(Blocks.COBBLESTONE));
            var base = helper.absolutePos(new BlockPos(2, 1, 2));
            level.setBlockAndUpdate(base, Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(base.above(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(base.above().east(), Blocks.WATER.defaultBlockState());
            var hit = new BlockHitResult(Vec3.atCenterOf(base), Direction.UP, base, false);
            int changes = inventory.getTimesChanged();
            helper.assertTrue(!player.gameMode.useItemOn(player, level, hammer, hand, hit).consumesAction()
                            && inventory.getTimesChanged() == changes
                            && inventory.getItem(1).getCount() == 1 && inventory.getItem(2).getCount() == 1,
                    "failed plug and torch placements must not dirty inventory or debit stock");
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void jackHammerNormalModeCrushesStoneAndOresWithHammerDropsAndEnergy(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = ToolParityRegressionTests.survivalPlayer(helper);
        var assembly = ElectricToolAssembly.JACKHAMMER_HV;
        var jackItem = assembly.item();
        var dropRule = level.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS);
        boolean previousDropRule = dropRule.get();
        try {
            dropRule.set(true, level.getServer());
            var pos = helper.absolutePos(new BlockPos(2, 2, 2));
            var dropArea = new AABB(pos).inflate(1.0D);

            // Quality & glass vs slime/honey checks: Constantan (quality 1 + 1 = 2) cannot mine Obsidian;
            // Steel (2 + 1 = 3) mines Obsidian and Glass, while Slime/Honey (HalfTransparentBlock) are rejected.
            ItemStack constantanJack =
                    jackItem.assembledCharged(GTMaterialRegistry.get("Constantan"), assembly.defaultBattery());
            ItemStack steelJack = jackItem.assembledCharged(Materials.Steel, assembly.defaultBattery());
            helper.assertTrue(
                    constantanJack.getDestroySpeed(Blocks.OBSIDIAN.defaultBlockState()) == 0.0F,
                    "Constantan jackhammer (quality 2) cannot mine Obsidian");
            helper.assertTrue(
                    steelJack.getDestroySpeed(Blocks.OBSIDIAN.defaultBlockState()) > 50.0F
                            && steelJack.getDestroySpeed(Blocks.GLASS.defaultBlockState()) > 50.0F,
                    "Steel jackhammer (quality 3) mines Obsidian and Glass at high speed");
            helper.assertTrue(
                    steelJack.getDestroySpeed(Blocks.SLIME_BLOCK.defaultBlockState()) == 0.0F
                            && steelJack.getDestroySpeed(Blocks.HONEY_BLOCK.defaultBlockState()) == 0.0F,
                    "jackhammer does not treat Slime or Honey blocks as mineable glass");

            player.setItemInHand(InteractionHand.MAIN_HAND, steelJack);

            // 1. Stone converts through RM.Hammer to Cobblestone and spends ceil(200 * 1.5) + 200 = 500 EU.
            clearItemEntities(level, dropArea);
            level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            long chargeBeforeStone = jackItem.getEnergyStored(steelJack, GregTechTags.Energy.EU);
            player.gameMode.destroyBlock(pos);
            helper.assertTrue(level.getBlockState(pos).isAir(), "stone was broken");
            helper.assertTrue(
                    countDropped(level, dropArea, Items.COBBLESTONE) == 1,
                    "jackhammer converts stone to cobblestone");
            long stoneSpent = chargeBeforeStone - jackItem.getEnergyStored(steelJack, GregTechTags.Energy.EU);
            helper.assertTrue(stoneSpent == 500L, "stone conversion spends 500 EU, spent " + stoneSpent);

            // 2. Cobblestone converts through RM.Hammer to Gravel and spends ceil(200 * 2.0) + 200 = 600 EU.
            clearItemEntities(level, dropArea);
            level.setBlockAndUpdate(pos, Blocks.COBBLESTONE.defaultBlockState());
            long chargeBeforeCobble = jackItem.getEnergyStored(steelJack, GregTechTags.Energy.EU);
            player.gameMode.destroyBlock(pos);
            helper.assertTrue(level.getBlockState(pos).isAir(), "cobblestone was broken");
            helper.assertTrue(
                    countDropped(level, dropArea, Items.GRAVEL) == 1,
                    "jackhammer converts cobblestone to gravel");
            long cobbleSpent = chargeBeforeCobble - jackItem.getEnergyStored(steelJack, GregTechTags.Energy.EU);
            helper.assertTrue(cobbleSpent == 600L, "cobblestone conversion spends 600 EU, spent " + cobbleSpent);

            // 3. Non-default OreBlock host preservation (DEEPSLATE rock host & SAND sediment host)
            //    for both HV JackHammer (Normal mode) and manual HardHammer.
            var ironOreBlock = (OreBlock) GTBlocks.getObject(BlockMaterialPrefix.ore, Materials.Iron).get();
            var crushedTarget =
                    GTItems.getStack(MaterialPrefix.crushed, Materials.Iron.getTargetCrushingMaterial(), 1);
            helper.assertFalse(crushedTarget.isEmpty(), "target crushed ore for Iron exists");
            var deepslateIronOre = ironOreBlock.stateFor(OreHostStone.DEEPSLATE);
            clearItemEntities(level, dropArea);
            level.setBlockAndUpdate(pos, deepslateIronOre);
            long chargeBeforeOre = jackItem.getEnergyStored(steelJack, GregTechTags.Energy.EU);
            player.gameMode.destroyBlock(pos);
            helper.assertTrue(level.getBlockState(pos).isAir(), "normal-mode jackhammer breaks deepslate GT iron ore");
            helper.assertTrue(
                    countDropped(level, dropArea, crushedTarget.getItem()) >= 1,
                    "normal-mode jackhammer crushes deepslate GT iron ore into crushed Hematite");
            helper.assertTrue(
                    jackItem.getEnergyStored(steelJack, GregTechTags.Energy.EU) < chargeBeforeOre,
                    "normal-mode ore conversion consumes EU");

            // Manual HardHammer: deepslate host crushes to crushed Hematite, while non-default SAND
            // sediment host (which has no RM.Hammer recipe) must NOT falsely match the default STONE row.
            ItemStack hardHammer =
                    GTToolItem.create(GTToolType.HARD_HAMMER, Materials.Steel, GTMaterialRegistry.get("Wood"));
            var sandIronState = ironOreBlock.stateFor(OreHostStone.SAND);
            ItemStack sandIronStack = OreBlock.withStone(new ItemStack(ironOreBlock), sandIronState);
            var sandConvert =
                    ToolBlockConversionEvents.convert(level, sandIronState, List.of(sandIronStack), hardHammer);
            helper.assertFalse(
                    sandConvert.converted(),
                    "manual HardHammer must preserve SAND OreBlock host and not falsely match STONE Hammer recipe");
            helper.assertTrue(
                    sandConvert.drops().size() == 1
                            && OreBlock.stoneOfStack(sandConvert.drops().get(0)) == OreHostStone.SAND,
                    "unconverted SAND OreBlock retains its SAND host drop");
            player.setItemInHand(InteractionHand.MAIN_HAND, hardHammer);
            clearItemEntities(level, dropArea);
            level.setBlockAndUpdate(pos, deepslateIronOre);
            player.gameMode.destroyBlock(pos);
            helper.assertTrue(
                    level.getBlockState(pos).isAir() && countDropped(level, dropArea, crushedTarget.getItem()) >= 1,
                    "manual HardHammer crushes deepslate GT iron ore into crushed Hematite");
            player.setItemInHand(InteractionHand.MAIN_HAND, steelJack);

            // 3b. Crushing an XP-bearing ore (Diamond Ore) in Normal mode still awards XP orbs and crushed Diamond.
            var crushedDiamond = GTItems.getStack(MaterialPrefix.crushed, Materials.Diamond, 1);
            clearItemEntities(level, dropArea);
            for (var orb : level.getEntitiesOfClass(ExperienceOrb.class, dropArea)) orb.discard();
            level.setBlockAndUpdate(pos, Blocks.DIAMOND_ORE.defaultBlockState());
            player.gameMode.destroyBlock(pos);
            helper.assertTrue(level.getBlockState(pos).isAir(), "normal-mode jackhammer breaks diamond ore");
            helper.assertTrue(
                    countDropped(level, dropArea, crushedDiamond.getItem()) >= 1
                            && countDropped(level, dropArea, Items.DIAMOND) == 0,
                    "normal-mode jackhammer crushes diamond ore into crushed Diamond");
            helper.assertTrue(
                    !level.getEntitiesOfClass(ExperienceOrb.class, dropArea).isEmpty(),
                    "crushing an XP-bearing ore with jackhammer still spawns XP orbs");

            // 4. Netherrack has no Hammer recipe -> normal drop + block break EU ceil(200 * 0.4) = 80 EU.
            clearItemEntities(level, dropArea);
            level.setBlockAndUpdate(pos, Blocks.NETHERRACK.defaultBlockState());
            long chargeBeforeNether = jackItem.getEnergyStored(steelJack, GregTechTags.Energy.EU);
            player.gameMode.destroyBlock(pos);
            helper.assertTrue(level.getBlockState(pos).isAir(), "netherrack was broken");
            helper.assertTrue(
                    countDropped(level, dropArea, Items.NETHERRACK) == 1,
                    "netherrack keeps its normal drop");
            long netherSpent = chargeBeforeNether - jackItem.getEnergyStored(steelJack, GregTechTags.Energy.EU);
            helper.assertTrue(netherSpent == 80L, "netherrack break spends 80 EU, spent " + netherSpent);

            // 5. Creative mode breaks without conversion drops or EU consumption.
            clearItemEntities(level, dropArea);
            player.setGameMode(GameType.CREATIVE);
            level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            long chargeBeforeCreative = jackItem.getEnergyStored(steelJack, GregTechTags.Energy.EU);
            player.gameMode.destroyBlock(pos);
            helper.assertTrue(
                    level.getBlockState(pos).isAir()
                            && level.getEntitiesOfClass(ItemEntity.class, dropArea).isEmpty()
                            && jackItem.getEnergyStored(steelJack, GregTechTags.Energy.EU) == chargeBeforeCreative,
                    "creative mode breaks cleanly with no conversion drops and no EU loss");
        } finally {
            dropRule.set(previousDropRule, level.getServer());
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void jackHammerNoOresModeProtectsOresWhileMiningRockAndLayerOres(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = ToolParityRegressionTests.survivalPlayer(helper);
        var assembly = ElectricToolAssembly.JACKHAMMER_HV;
        var jackItem = assembly.item();
        var dropRule = level.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS);
        boolean previousDropRule = dropRule.get();
        try {
            dropRule.set(true, level.getServer());
            var pos = helper.absolutePos(new BlockPos(2, 2, 2));
            var dropArea = new AABB(pos).inflate(1.0D);

            ItemStack jack = jackItem.assembledCharged(Materials.Steel, assembly.defaultBattery());
            StackData.putBoolean(jack, ElectricToolItem.KEY_JACKHAMMER_NO_ORES, true);
            player.setItemInHand(InteractionHand.MAIN_HAND, jack);
            helper.assertTrue(jackItem.isJackHammerNoOresMode(jack), "jackhammer is in No Ores mode");

            var ironOre = (OreBlock) GTBlocks.getObject(BlockMaterialPrefix.ore, Materials.Iron).get();
            var smallIronOre = (OreBlock) GTBlocks.getObject(BlockMaterialPrefix.oreSmall, Materials.Iron).get();
            Block crystalOre = Mc.block(Mc.gregtechId("crystal_ore_pyrite"));
            helper.assertTrue(crystalOre != Blocks.AIR, "crystal_ore_pyrite is registered");

            // 1. All regular, small, vanilla, and crystal ores are refused and preserved intact.
            List<net.minecraft.world.level.block.state.BlockState> protectedOres = List.of(
                    Blocks.IRON_ORE.defaultBlockState(),
                    Blocks.DEEPSLATE_DIAMOND_ORE.defaultBlockState(),
                    ironOre.stateFor(OreHostStone.STONE),
                    ironOre.stateFor(OreHostStone.DEEPSLATE),
                    smallIronOre.stateFor(OreHostStone.STONE),
                    crystalOre.defaultBlockState());
            for (var oreState : protectedOres) {
                level.setBlockAndUpdate(pos, oreState);
                long chargeBefore = jackItem.getEnergyStored(jack, GregTechTags.Energy.EU);
                helper.assertTrue(
                        jack.getDestroySpeed(oreState) == 0.0F,
                        "No Ores mode reports 0 speed for " + oreState);
                helper.assertTrue(
                        oreState.getDestroyProgress(player, level, pos) == 0.0F,
                        "No Ores mode gives 0 destroy progress for " + oreState);
                helper.assertFalse(
                        oreState.canHarvestBlock(level, pos, player),
                        "No Ores mode cannot harvest " + oreState);
                helper.assertFalse(
                        player.gameMode.destroyBlock(pos),
                        "No Ores mode cancels survival break on " + oreState);
                helper.assertTrue(
                        level.getBlockState(pos).is(oreState.getBlock()),
                        "No Ores mode leaves " + oreState + " intact");
                helper.assertTrue(
                        jackItem.getEnergyStored(jack, GregTechTags.Energy.EU) == chargeBefore,
                        "No Ores rejection spends 0 EU on " + oreState);
            }

            // 2. Processed GT stone bricks are skipped in No Ores mode; natural GT stone is mined.
            Block graniteBricks = GTBlocks.getStone(StoneType.GRANITE_BLACK, StoneVariant.BRICKS);
            Block graniteStone = GTBlocks.getStone(StoneType.GRANITE_BLACK, StoneVariant.STONE);
            helper.assertTrue(graniteBricks != null && graniteStone != null, "GT black granite variants exist");
            helper.assertTrue(
                    jack.getDestroySpeed(graniteBricks.defaultBlockState()) == 0.0F,
                    "No Ores mode skips processed GT stone bricks");
            helper.assertTrue(
                    jack.getDestroySpeed(graniteStone.defaultBlockState()) > 50.0F,
                    "No Ores mode mines natural GT stone at full speed");

            // 3. Natural rock still crushes through RM.Hammer in No Ores mode.
            clearItemEntities(level, dropArea);
            level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            player.gameMode.destroyBlock(pos);
            helper.assertTrue(
                    level.getBlockState(pos).isAir() && countDropped(level, dropArea, Items.COBBLESTONE) == 1,
                    "No Ores mode mines and crushes stone into cobblestone");

            // 4. Massive layer ore (RockOreBlock) remains mineable and crushes via RM.Hammer in No Ores mode.
            Block bauxiteRockOre = Mc.block(Mc.gregtechId("block_ore_bauxite"));
            var bauxite = GTMaterialRegistry.get("Bauxite");
            ItemStack crushedBauxite = GTItems.getStack(MaterialPrefix.crushed, bauxite, 1);
            ItemStack rawBauxite = GTItems.getStack(MaterialPrefix.oreRaw, bauxite, 1);
            helper.assertTrue(
                    bauxiteRockOre != Blocks.AIR && !crushedBauxite.isEmpty() && !rawBauxite.isEmpty(),
                    "block_ore_bauxite and Bauxite crushed/raw forms are registered");
            clearItemEntities(level, dropArea);
            level.setBlockAndUpdate(pos, bauxiteRockOre.defaultBlockState());
            helper.assertTrue(
                    jack.getDestroySpeed(bauxiteRockOre.defaultBlockState()) > 50.0F
                            && bauxiteRockOre.defaultBlockState().canHarvestBlock(level, pos, player),
                    "No Ores mode can mine massive RockOreBlock layer ores");
            player.gameMode.destroyBlock(pos);
            helper.assertTrue(
                    level.getBlockState(pos).isAir()
                            && countDropped(level, dropArea, crushedBauxite.getItem()) == 2
                            && countDropped(level, dropArea, rawBauxite.getItem()) == 0,
                    "No Ores mode crushes block_ore_bauxite into 2 crushed Bauxite rather than raw ore");

            // 5. Instant-harvest everyday blocks (torches) remain breakable without spending EU.
            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos, Blocks.TORCH.defaultBlockState());
            long chargeBeforeTorch = jackItem.getEnergyStored(jack, GregTechTags.Energy.EU);
            helper.assertTrue(
                    player.gameMode.destroyBlock(pos)
                            && level.getBlockState(pos).isAir()
                            && jackItem.getEnergyStored(jack, GregTechTags.Energy.EU) == chargeBeforeTorch,
                    "No Ores mode still breaks torches with 0 EU");
        } finally {
            dropRule.set(previousDropRule, level.getServer());
            player.discard();
        }
        helper.succeed();
    }

    private static InteractionResult useToolOn(
            net.minecraft.server.level.ServerLevel level,
            Player player,
            ItemStack stack,
            BlockPos pos,
            Direction face) {
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false);
        return stack.useOn(new UseOnContext(level, player, InteractionHand.MAIN_HAND, stack, hit));
    }

    private static void clearItemEntities(net.minecraft.server.level.ServerLevel level, AABB area) {
        for (var entity : level.getEntitiesOfClass(ItemEntity.class, area)) {
            entity.discard();
        }
    }

    private static int countDropped(net.minecraft.server.level.ServerLevel level, AABB area, Item item) {
        return level.getEntitiesOfClass(ItemEntity.class, area, entity -> entity.getItem().is(item)).stream()
                .mapToInt(entity -> entity.getItem().getCount())
                .sum();
    }

    private static TransientCraftingContainer grid(int width, int height, ItemStack... items) {
        var menu = new AbstractContainerMenu(null, 0) {
            @Override
            public boolean stillValid(Player player) {
                return false;
            }

            @Override
            public ItemStack quickMoveStack(Player player, int slot) {
                return ItemStack.EMPTY;
            }
        };
        var container = new TransientCraftingContainer(menu, width, height);
        for (int i = 0; i < items.length && i < width * height; i++) {
            container.setItem(i, items[i].copy());
        }
        return container;
    }
}
