package gregtech.gametest;

import gregtech.api.material.GTValues;
import gregtech.content.blockentity.machine.SmeltingCrucibleBlockEntity;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.food.GTFoodItems;
import gregtech.content.material.Materials;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTTanks;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.engine.fluid.FluidAmount;
import gregtech.bridge.fluid.FluidCompat;
import gregtech.engine.fluid.FluidContainerInteraction;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.fluid.MoltenFluidHandler;
import gregtech.engine.fluid.PotionBottleHandler;
import gregtech.engine.machine.crucible.CrucibleItemInput;
import gregtech.engine.machine.crucible.CrucibleMaterialStack;
import gregtech.engine.machine.crucible.ThermalStep;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.bridge.stack.StackCompat;
import gregtech.bridge.platform.Mc;
import gregtech.testcompat.TestGameCompat;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
//? if >=1.21.1 {
/*import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** Finite bottles and material-only crucibles must not discard or invent stack data. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class CrucibleFluidTests {
    private static final String BATCH = "crucible_fluid";
    private static final int MERCURY = 144;

    private CrucibleFluidTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void onlyPlainWaterBottlesCanBeEmptied(GameTestHelper helper) {
        var plain = FluidCompat.waterBottle();
        var named = plain.copy();
        Mc.setCustomName(named, Component.literal("Sample"));
        var dyed = plain.copy();
        var brew = plain.copy();
        var speed = new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200);
        var player = TestGameCompat.mockPlayer(helper);
//? if >=1.21.1 {
        /*dyed.set(DataComponents.POTION_CONTENTS,
                new PotionContents(Optional.of(Potions.WATER), Optional.of(0x123456), List.of()));
        brew.set(DataComponents.POTION_CONTENTS, new PotionContents(Potions.WATER).withEffectAdded(speed));
*///?} else {
        dyed.getOrCreateTag().putInt("CustomPotionColor", 0x123456);
        net.minecraft.world.item.alchemy.PotionUtils.setCustomEffects(brew, List.of(speed));
//?}
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, GTTanks.DRUM_BRONZE.get().defaultBlockState());
        var tank = BlockCapabilities.fluidHandler(level, pos, Direction.UP);
        var hand = InteractionHand.MAIN_HAND;
        var water = FluidAmount.of(Fluids.WATER, 250);
        for (var bottle : List.of(named, dyed, brew, plain)) {
            boolean allowed = bottle == plain;
            var expected = allowed ? new ItemStack(Items.GLASS_BOTTLE) : bottle;
            var handler = StackCompat.fluidHandlerOrThrow(bottle.copy());
            var preview = handler.drain(250, GTFluidHandler.FluidAction.SIMULATE);
            helper.assertTrue(preview.amount() == (allowed ? 250 : 0)
                    && StackCompat.sameItem(handler.getContainer(), bottle), "preview preserves " + bottle);
            var drained = handler.drain(water, GTFluidHandler.FluidAction.EXECUTE);
            helper.assertTrue((allowed ? FluidCompat.matches(water, drained) : drained.isEmpty())
                    && StackCompat.sameItem(handler.getContainer(), expected), "item capability: " + bottle);
            var row = MachineRecipeMaps.Canner.findRecipe(List.of(bottle), List.of(), false, 1, 1);
            helper.assertTrue((row != null) == allowed, "canner: " + bottle);
            player.setItemInHand(hand, bottle.copy());
            helper.assertTrue(FluidContainerInteraction.use(player, hand, tank) == allowed
                    && StackCompat.sameItem(player.getItemInHand(hand), expected)
                    && tank.getFluidInTank(0).amount() == (allowed ? 250 : 0), "hand pour: " + bottle);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void crucibleDoesNotCopyDrainRequestData(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId("smelting_crucible_ceramic")).defaultBlockState());
        var tank = BlockCapabilities.fluidHandler(level, pos, Direction.UP);
        var simulate = GTFluidHandler.FluidAction.SIMULATE;
        var execute = GTFluidHandler.FluidAction.EXECUTE;
        helper.assertTrue(tank.fill(FluidAmount.of(Fluids.WATER, 1000), execute) == 1000, "one unit of water");
        var water = FluidAmount.of(Fluids.WATER, 250);
        var taggedNative = FluidCompat.toNative(water);
//? if >=1.21.1 {
        /*taggedNative.set(DataComponents.CUSTOM_NAME, Component.literal("X"));
*///?} else {
        taggedNative.getOrCreateTag().putString("sample", "X");
//?}
        var tagged = FluidCompat.fromNative(taggedNative);
        helper.assertTrue(tank.drain(tagged, simulate).isEmpty() && tank.drain(tagged, execute).isEmpty(),
                "a material cannot supply the requested data");
        helper.assertTrue(FluidCompat.matches(tank.drain(250, simulate), water)
                && FluidCompat.matches(tank.drain(water, simulate), water)
                && tank.getFluidInTank(0).amount() == 1000, "rejection and simulation leave the crucible intact");
        var flowing = FluidAmount.of(Fluids.FLOWING_WATER, 250);
        helper.assertTrue(FluidCompat.matches(tank.drain(water, execute), water)
                && FluidCompat.matches(tank.drain(flowing, execute), flowing)
                && FluidCompat.matches(tank.drain(250, execute), water)
                && FluidCompat.matches(tank.getFluidInTank(0), water), "three withdrawals leave one plain portion");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void glassBottleFillsFromCrucibleMercury(GameTestHelper helper) {
        Item bottle = GTFoodItems.itemOrNull("mercury_bottle");
        helper.assertTrue(bottle != null, "mercury_bottle is registered");
        var handler = new PotionBottleHandler(new ItemStack(Items.GLASS_BOTTLE));
        helper.assertTrue(
                handler.fill(GTFluids.amount("GenLiquid_Mercury", MERCURY - 1), GTFluidHandler.FluidAction.SIMULATE) == 0,
                "a partial material unit does not fill the bottle");
        int filled = handler.fill(GTFluids.amount("GenLiquid_Mercury", MERCURY), GTFluidHandler.FluidAction.EXECUTE);
        helper.assertTrue(filled == MERCURY, "the glass bottle takes one material unit of mercury");
        helper.assertTrue(handler.getContainer().is(bottle), "the filled container is mercury_bottle");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void mercuryBottlePoursBackIntoTheCrucible(GameTestHelper helper) {
        Item bottle = GTFoodItems.itemOrNull("mercury_bottle");
        helper.assertTrue(bottle != null, "mercury_bottle is registered");
        var handler = new PotionBottleHandler(new ItemStack(bottle));
        FluidAmount contents = handler.drain(MERCURY, GTFluidHandler.FluidAction.SIMULATE);
        helper.assertTrue(contents.amount() == MERCURY, "the bottle holds one material unit");
        helper.assertTrue(MoltenFluidHandler.material(contents) != null, "the crucible accepts the bottle contents");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void coldIngotsEnterSmallCrucibleContentWithThermalMassAndSolidDisplay(GameTestHelper helper) {
        var level = helper.getLevel();
        var loadedPos = helper.absolutePos(new BlockPos(1, 1, 1));
        var emptyPos = helper.absolutePos(new BlockPos(3, 1, 1));
        var junkPos = helper.absolutePos(new BlockPos(5, 1, 1));
        var crucibleBlock = Mc.block(Mc.gregtechId("smelting_crucible_ceramic")).defaultBlockState();
        level.setBlockAndUpdate(loadedPos, crucibleBlock);
        level.setBlockAndUpdate(emptyPos, crucibleBlock);
        level.setBlockAndUpdate(junkPos, crucibleBlock);

        var loaded = (SmeltingCrucibleBlockEntity) level.getBlockEntity(loadedPos);
        var empty = (SmeltingCrucibleBlockEntity) level.getBlockEntity(emptyPos);
        var junkVessel = (SmeltingCrucibleBlockEntity) level.getBlockEntity(junkPos);
        helper.assertTrue(loaded != null && empty != null && junkVessel != null, "crucible fixtures missing");

        var bronzeIngot = GTItems.getStack(MaterialPrefix.ingot, Materials.Bronze, 64);
        helper.assertTrue(!bronzeIngot.isEmpty(), "bronze ingot missing");
        helper.assertTrue(
                level.addFreshEntity(new ItemEntity(
                        level, loadedPos.getX() + 0.5, loadedPos.getY() + 0.5, loadedPos.getZ() + 0.5, bronzeIngot)),
                "bronze stack drop failed");

        for (int i = 0; i < 16; i++) {
            SmeltingCrucibleBlockEntity.serverTick(level, loadedPos, loaded.getBlockState(), loaded);
            SmeltingCrucibleBlockEntity.serverTick(level, emptyPos, empty.getBlockState(), empty);
        }

        long initialTemp = loaded.getTemperature();
        helper.assertTrue(initialTemp < Materials.Bronze.getMeltingPoint(),
                "test requires crucible below bronze melting point");
        helper.assertTrue(loaded.getCrucibleContentAmount() == 16L * GTValues.U
                        && loaded.getContentView().isEmpty()
                        && loaded.getSolidQueueView().size() == 1
                        && loaded.getSolidQueueView().get(0).getCount() == 16,
                "16 bronze ingots must enter crucible solid queue while cold, got " + loaded.getCrucibleContentAmount());
        helper.assertTrue(loaded.getCacheStack().getCount() == 48,
                "48 overflow bronze ingots must stay in cache, got " + loaded.getCacheStack().getCount());
        helper.assertTrue(loaded.getDisplayFillPercent() == 100
                        && loaded.getDisplayedHeight() != 0
                        && loaded.getDisplayedMaterial() == Materials.Bronze
                        && !loaded.isDisplayedMolten(),
                "cold bronze charge must display full solid content");

        // Jade server data reports exact material units / capacity and coalesced queued solid entries.
        var jadeData = new net.minecraft.nbt.CompoundTag();
        gregtech.compat.jade.CrucibleJadeProvider.appendCrucibleData(jadeData, loaded);
        helper.assertTrue(jadeData.getLong("gt_crucible_used_units") == 16L * GTValues.U
                        && jadeData.getLong("gt_crucible_capacity_units") == 16L * GTValues.U
                        && jadeData.getList("gt_crucible_solids", net.minecraft.nbt.Tag.TAG_COMPOUND).size() == 1
                        && jadeData.getList("gt_crucible_solids", net.minecraft.nbt.Tag.TAG_COMPOUND)
                                .getCompound(0)
                                .getInt("count") == 16,
                "Jade data must report exact units/capacity and queued solid count");

        // Additional tick must keep capacity bounded at 16 U.
        SmeltingCrucibleBlockEntity.serverTick(level, loadedPos, loaded.getBlockState(), loaded);
        helper.assertTrue(loaded.getCrucibleContentAmount() == 16L * GTValues.U
                        && loaded.getCacheStack().getCount() == 48,
                "overflow ingots must not bypass capacity");

        // Identical heat input heats the loaded crucible strictly slower according to hull + 16 U bronze mass,
        // without counting the 48 overflow ingots remaining in cache.
        long loadedCost = ThermalStep.requiredEnergy(
                loaded.spec().smeltingThermalMassKg() + loaded.weightKilograms(gregtech.api.machine.BlockFace.UP));
        long emptyCost = ThermalStep.requiredEnergy(empty.spec().smeltingThermalMassKg());
        helper.assertTrue(loadedCost > emptyCost, "16 U bronze must increase thermal mass");
        long pulseHU = loadedCost * 10L;
        loaded.insertHeat(pulseHU, false);
        empty.insertHeat(pulseHU, false);
        SmeltingCrucibleBlockEntity.serverTick(level, loadedPos, loaded.getBlockState(), loaded);
        SmeltingCrucibleBlockEntity.serverTick(level, emptyPos, empty.getBlockState(), empty);
        helper.assertTrue(loaded.getTemperature() == initialTemp + 10L,
                "loaded crucible must heat at exact hull + queued solid thermal mass, got " + loaded.getTemperature());
        helper.assertTrue(empty.getTemperature() > loaded.getTemperature(),
                "empty crucible must heat faster than bronze-loaded crucible");

        // Heating to melting point unpacks and melts all 16 U at once without falling back below melting point.
        long deltaK = Materials.Bronze.getMeltingPoint() - loaded.getTemperature();
        loaded.insertHeat(deltaK * loadedCost, false);
        SmeltingCrucibleBlockEntity.serverTick(level, loadedPos, loaded.getBlockState(), loaded);
        helper.assertTrue(loaded.getTemperature() >= Materials.Bronze.getMeltingPoint()
                        && loaded.isDisplayedMolten()
                        && loaded.getSolidQueueView().isEmpty()
                        && loaded.getCrucibleContentAmount() == 16L * GTValues.U
                        && loaded.getCacheStack().getCount() == 48,
                "all 16 U bronze must unpack and melt smoothly at melting point without stuttering");

        // Pincers still safely retrieve overflow ingots from hot crucible cache without heat damage.
        var player = TestGameCompat.serverPlayer(level, "crucible_pincers", GameType.SURVIVAL, packet -> {});
        try {
            for (int tick = 0; tick < 65; tick++) player.tick();
            var pincers = GTToolHelper.displayTool(GTToolType.PINCERS);
            int damageBefore = pincers.getDamageValue();
            player.setItemInHand(InteractionHand.MAIN_HAND, pincers);
            var hit = new BlockHitResult(
                    Vec3.atCenterOf(loadedPos).relative(Direction.UP, 0.5), Direction.UP, loadedPos, false);
            var res = player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
            helper.assertTrue(res.consumesAction()
                            && loaded.getCacheStack().isEmpty()
                            && player.getInventory().countItem(bronzeIngot.getItem()) == 48
                            && player.getHealth() == 20.0F
                            && player.getMainHandItem().getDamageValue() == damageBefore + 1,
                    "pincers must retrieve all 48 overflow ingots without heat damage and cost 1 durability");

            // Unparseable junk stays in cache (not burned) and can be retrieved with pincers.
            var junk = new ItemStack(Items.ECHO_SHARD, 3);
            helper.assertTrue(CrucibleItemInput.parse(junk).isEmpty(), "echo shard must be unparseable junk");
            helper.assertTrue(
                    level.addFreshEntity(new ItemEntity(
                            level, junkPos.getX() + 0.5, junkPos.getY() + 0.5, junkPos.getZ() + 0.5, junk)),
                    "junk drop failed");
            SmeltingCrucibleBlockEntity.serverTick(level, junkPos, junkVessel.getBlockState(), junkVessel);
            helper.assertTrue(junkVessel.getCrucibleContentAmount() == 0
                            && junkVessel.getCacheStack().is(Items.ECHO_SHARD)
                            && junkVessel.getCacheStack().getCount() == 3,
                    "unparseable junk must remain in cache without entering content");
            int damageBeforeJunk = player.getMainHandItem().getDamageValue();
            var junkHit = new BlockHitResult(
                    Vec3.atCenterOf(junkPos).relative(Direction.UP, 0.5), Direction.UP, junkPos, false);
            var junkRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, junkHit);
            helper.assertTrue(junkRes.consumesAction()
                            && junkVessel.getCacheStack().isEmpty()
                            && junkVessel.getCrucibleContentAmount() == 0
                            && player.getInventory().countItem(Items.ECHO_SHARD) == 3
                            && player.getMainHandItem().getDamageValue() == damageBeforeJunk + 1,
                    "pincers must retrieve unparseable junk from cache with 1 durability");
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 60)
    public static void coldSolidQueueSupportsLifoIntactRetrievalAlloyUnpackAndPostMeltScrap(GameTestHelper helper) {
        var level = helper.getLevel();
        var crucibleBlock = Mc.block(Mc.gregtechId("smelting_crucible_ceramic")).defaultBlockState();
        var lifoPos = helper.absolutePos(new BlockPos(1, 1, 1));
        var alloyPos = helper.absolutePos(new BlockPos(3, 1, 1));
        var scrapPos = helper.absolutePos(new BlockPos(5, 1, 1));
        level.setBlockAndUpdate(lifoPos, crucibleBlock);
        level.setBlockAndUpdate(alloyPos, crucibleBlock);
        level.setBlockAndUpdate(scrapPos, crucibleBlock);

        var lifo = (SmeltingCrucibleBlockEntity) level.getBlockEntity(lifoPos);
        var alloy = (SmeltingCrucibleBlockEntity) level.getBlockEntity(alloyPos);
        var scrap = (SmeltingCrucibleBlockEntity) level.getBlockEntity(scrapPos);
        helper.assertTrue(lifo != null && alloy != null && scrap != null, "crucible fixtures missing");

        var copperIngot = GTItems.getStack(MaterialPrefix.ingot, Materials.Copper, 2);
        var bronzeIngot = GTItems.getStack(MaterialPrefix.ingot, Materials.Bronze, 2);
        var ironDust = GTItems.getStack(MaterialPrefix.dust, Materials.Iron, 2);
        var bronzeScrapItem = GTItems.getStack(MaterialPrefix.scrapGt, Materials.Bronze, 1).getItem();

        // 1. Drop copper ingots, then bronze ingots, then iron dust into cold crucible.
        for (ItemStack batch : List.of(copperIngot.copy(), bronzeIngot.copy(), ironDust.copy())) {
            helper.assertTrue(
                    level.addFreshEntity(new ItemEntity(
                            level, lifoPos.getX() + 0.5, lifoPos.getY() + 0.5, lifoPos.getZ() + 0.5, batch)),
                    "drop failed for " + batch);
            for (int t = 0; t < 2; t++) SmeltingCrucibleBlockEntity.serverTick(level, lifoPos, crucibleBlock, lifo);
        }
        helper.assertTrue(lifo.getCacheStack().isEmpty()
                        && lifo.getContentView().isEmpty()
                        && lifo.getSolidQueueView().size() == 3
                        && lifo.getCrucibleContentAmount() == 6L * GTValues.U,
                "ingots and dust must all stay queued intact while cold");

        // NBT save/load roundtrip preserves solidQueue and display fill.
        var saved = gregtech.bridge.stack.NbtCompat.saveWithoutMetadata(lifo, level.registryAccess());
        gregtech.bridge.stack.NbtCompat.loadBlockEntity(lifo, saved, level.registryAccess());
        helper.assertTrue(lifo.getSolidQueueView().size() == 3
                        && lifo.getCrucibleContentAmount() == 6L * GTValues.U
                        && lifo.getDisplayedHeight() != 0,
                "solid queue must survive NBT roundtrip");

        var player = TestGameCompat.serverPlayer(level, "crucible_lifo", GameType.SURVIVAL, packet -> {});
        try {
            for (int tick = 0; tick < 65; tick++) player.tick();
            var lifoHit = new BlockHitResult(
                    Vec3.atCenterOf(lifoPos).relative(Direction.UP, 0.5), Direction.UP, lifoPos, false);

            // Empty hand takes 1 item at a time from LIFO top (iron dust), stacking onto clicking hand.
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            var h1 = player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, lifoHit);
            helper.assertTrue(h1.consumesAction()
                            && StackCompat.sameItem(player.getMainHandItem(), ironDust)
                            && player.getMainHandItem().getCount() == 1,
                    "empty hand must take 1 intact iron dust from LIFO top");
            var h2 = player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, lifoHit);
            helper.assertTrue(h2.consumesAction()
                            && StackCompat.sameItem(player.getMainHandItem(), ironDust)
                            && player.getMainHandItem().getCount() == 2,
                    "repeated click while holding matching dust must take 2nd intact dust");

            // Shovels (both GT shovel and vanilla shovel) do not touch queued solids; only pincers retrieve intact stacks.
            var shovel = GTToolHelper.displayTool(GTToolType.SHOVEL);
            int shovelDamageBefore = shovel.getDamageValue();
            player.setItemInHand(InteractionHand.MAIN_HAND, shovel);
            var s1 = player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, lifoHit);
            helper.assertTrue(!s1.consumesAction()
                            && player.getInventory().countItem(bronzeIngot.getItem()) == 0
                            && player.getInventory().countItem(bronzeScrapItem) == 0
                            && player.getMainHandItem().getDamageValue() == shovelDamageBefore,
                    "GT shovel must not retrieve queued intact solids or turn them into scrap");

            var vanillaShovel = new ItemStack(Items.IRON_SHOVEL);
            player.setItemInHand(InteractionHand.MAIN_HAND, vanillaShovel);
            var vs1 = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, lifoHit);
            helper.assertTrue(!vs1.consumesAction()
                            && player.getInventory().countItem(bronzeIngot.getItem()) == 0
                            && player.getMainHandItem().getDamageValue() == 0,
                    "vanilla shovel must not retrieve queued intact solids");

            // Pincers take coalesced top entries LIFO (2 bronze ingots, then 2 copper ingots) intact with 1 durability each.
            var pincers = GTToolHelper.displayTool(GTToolType.PINCERS);
            int pincersDamageBefore = pincers.getDamageValue();
            player.setItemInHand(InteractionHand.MAIN_HAND, pincers);
            var p1 = player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, lifoHit);
            helper.assertTrue(p1.consumesAction()
                            && player.getInventory().countItem(bronzeIngot.getItem()) == 2
                            && player.getInventory().countItem(bronzeScrapItem) == 0
                            && player.getMainHandItem().getDamageValue() == pincersDamageBefore + 1,
                    "pincers must retrieve whole bronze ingot stack intact without turning it into scrap");

            var p2 = player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, lifoHit);
            helper.assertTrue(p2.consumesAction()
                            && player.getInventory().countItem(copperIngot.getItem()) == 2
                            && lifo.getSolidQueueView().isEmpty()
                            && lifo.getCrucibleContentAmount() == 0
                            && player.getMainHandItem().getDamageValue() == pincersDamageBefore + 2,
                    "pincers must retrieve remaining copper ingot stack intact");

            // Shovel ignores cache junk; pincers retrieve unparseable junk from cache.
            helper.assertTrue(
                    level.addFreshEntity(new ItemEntity(
                            level, lifoPos.getX() + 0.5, lifoPos.getY() + 0.5, lifoPos.getZ() + 0.5,
                            new ItemStack(Items.ECHO_SHARD, 2))),
                    "echo shard drop failed");
            SmeltingCrucibleBlockEntity.serverTick(level, lifoPos, crucibleBlock, lifo);
            player.setItemInHand(InteractionHand.MAIN_HAND, GTToolHelper.displayTool(GTToolType.SHOVEL));
            var sJunk = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, lifoHit);
            helper.assertTrue(!sJunk.consumesAction() && lifo.getCacheStack().is(Items.ECHO_SHARD),
                    "shovel must leave unparseable cache junk untouched");
            player.setItemInHand(InteractionHand.MAIN_HAND, GTToolHelper.displayTool(GTToolType.PINCERS));
            var pJunk = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, lifoHit);
            helper.assertTrue(pJunk.consumesAction()
                            && lifo.getCacheStack().isEmpty()
                            && player.getInventory().countItem(Items.ECHO_SHARD) == 2,
                    "pincers must retrieve unparseable junk from cache");

            // 2. Alloy reaction unpack: 3 nickel ingots + 1 copper ingot at constantan melting point (1542 K < nickel 1728 K)
            // unpacks only 1 nickel ingot to alloy into 2 U molten constantan, leaving 2 excess nickel ingots intact!
            var nickelIngot = GTItems.getStack(MaterialPrefix.ingot, Materials.Nickel, 3);
            var singleCopperIngot = GTItems.getStack(MaterialPrefix.ingot, Materials.Copper, 1);
            helper.assertTrue(
                    level.addFreshEntity(new ItemEntity(
                            level, alloyPos.getX() + 0.5, alloyPos.getY() + 0.5, alloyPos.getZ() + 0.5, nickelIngot)),
                    "nickel drop failed");
            for (int t = 0; t < 3; t++) SmeltingCrucibleBlockEntity.serverTick(level, alloyPos, crucibleBlock, alloy);
            helper.assertTrue(
                    level.addFreshEntity(new ItemEntity(
                            level, alloyPos.getX() + 0.5, alloyPos.getY() + 0.5, alloyPos.getZ() + 0.5,
                            singleCopperIngot)),
                    "copper drop failed");
            SmeltingCrucibleBlockEntity.serverTick(level, alloyPos, crucibleBlock, alloy);

            long alloyCost = ThermalStep.requiredEnergy(
                    alloy.spec().smeltingThermalMassKg() + alloy.weightKilograms(gregtech.api.machine.BlockFace.UP));
            long alloyDelta = Materials.Constantan.getMeltingPoint() - alloy.getTemperature();
            alloy.insertHeat(alloyDelta * alloyCost, false);
            // Tick 1 raises temperature to constantan melting point and melts copper; tick 2 triggers reaction deficit.
            SmeltingCrucibleBlockEntity.serverTick(level, alloyPos, crucibleBlock, alloy);
            SmeltingCrucibleBlockEntity.serverTick(level, alloyPos, crucibleBlock, alloy);
            helper.assertTrue(alloy.getTemperature() < Materials.Nickel.getMeltingPoint()
                            && alloy.getTemperature() >= Materials.Constantan.getMeltingPoint(),
                    "alloy crucible must sit between constantan and nickel melting points");
            helper.assertTrue(alloy.getContentView().size() == 1
                            && alloy.getContentView().get(0).material.resolve() == Materials.Constantan.resolve()
                            && alloy.getContentView().get(0).amount == 2L * GTValues.U,
                    "1 copper ingot + 1 nickel ingot must react into 2 U constantan below nickel melting point");
            helper.assertTrue(alloy.getSolidQueueView().size() == 1
                            && alloy.getSolidQueueView().get(0).is(nickelIngot.getItem())
                            && alloy.getSolidQueueView().get(0).getCount() == 2,
                    "2 excess nickel ingots must stay intact in solid queue");

            // Retrieve the 2 excess nickel ingots intact from the hot crucible with pincers without heat damage.
            var alloyHit = new BlockHitResult(
                    Vec3.atCenterOf(alloyPos).relative(Direction.UP, 0.5), Direction.UP, alloyPos, false);
            float healthBeforeHotPincers = player.getHealth();
            player.setItemInHand(InteractionHand.MAIN_HAND, GTToolHelper.displayTool(GTToolType.PINCERS));
            var hotTake = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, alloyHit);
            helper.assertTrue(hotTake.consumesAction()
                            && alloy.getSolidQueueView().isEmpty()
                            && alloy.isDisplayedMolten()
                            && player.getInventory().countItem(nickelIngot.getItem()) == 2
                            && player.getHealth() == healthBeforeHotPincers,
                    "pincers must retrieve 2 excess nickel ingots from hot crucible without heat damage");

            // 3. Post-melt solidified content (solidQueue empty, content solid): pincers PASS, shovel scrapes scrapGt.
            helper.assertTrue(
                    scrap.addMaterialStacks(List.of(CrucibleMaterialStack.of(Materials.Bronze, GTValues.U)), 293L),
                    "direct solid bronze content setup failed");
            var scrapHit = new BlockHitResult(
                    Vec3.atCenterOf(scrapPos).relative(Direction.UP, 0.5), Direction.UP, scrapPos, false);
            player.setItemInHand(InteractionHand.MAIN_HAND, GTToolHelper.displayTool(GTToolType.PINCERS));
            var pincersOnScrap = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, scrapHit);
            helper.assertTrue(!pincersOnScrap.consumesAction()
                            && scrap.getCrucibleContentAmount() == GTValues.U,
                    "pincers must not scrape unpacked solid content");
            player.setItemInHand(InteractionHand.MAIN_HAND, GTToolHelper.displayTool(GTToolType.SHOVEL));
            var shovelOnScrap = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, scrapHit);
            helper.assertTrue(shovelOnScrap.consumesAction()
                            && scrap.getCrucibleContentAmount() == 0
                            && player.getInventory().countItem(bronzeScrapItem) == 9,
                    "shovel must scrape unpacked solidified bronze into 9 scrapGt");
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 60)
    public static void unparseableQueuedSolidSurvivesReloadAndPincersRetrieval(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        var crucibleBlock = Mc.block(Mc.gregtechId("smelting_crucible_ceramic")).defaultBlockState();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, crucibleBlock);
        var vessel = (SmeltingCrucibleBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(vessel != null, "reload crucible fixture missing");

        var bronzeIngot = GTItems.getStack(MaterialPrefix.ingot, Materials.Bronze, 1);
        var saved = gregtech.bridge.stack.NbtCompat.saveWithoutMetadata(vessel, lookup);
        var solidsTag = new net.minecraft.nbt.ListTag();
        solidsTag.add(gregtech.bridge.stack.NbtCompat.saveItem(bronzeIngot.copy(), lookup));
        solidsTag.add(gregtech.bridge.stack.NbtCompat.saveItem(new ItemStack(Items.ECHO_SHARD, 3), lookup));
        saved.put("gt.solids", solidsTag);
        gregtech.bridge.stack.NbtCompat.loadBlockEntity(vessel, saved, lookup);
        helper.assertTrue(vessel.getSolidQueueView().size() == 2
                        && vessel.getSolidQueueView().get(1).is(Items.ECHO_SHARD)
                        && vessel.getSolidQueueView().get(1).getCount() == 3
                        && vessel.getCrucibleContentAmount() == GTValues.U,
                "unparseable queued solid must survive readMachine without inflating material amount");
        var resaved = gregtech.bridge.stack.NbtCompat.saveWithoutMetadata(vessel, lookup);
        gregtech.bridge.stack.NbtCompat.loadBlockEntity(vessel, resaved, lookup);
        helper.assertTrue(vessel.getSolidQueueView().size() == 2
                        && vessel.getSolidQueueView().get(1).is(Items.ECHO_SHARD)
                        && vessel.getSolidQueueView().get(1).getCount() == 3,
                "unparseable queued solid must survive a second save/load roundtrip");

        var player = TestGameCompat.serverPlayer(level, "crucible_reload_pincers", GameType.SURVIVAL, packet -> {});
        try {
            player.setItemInHand(InteractionHand.MAIN_HAND, GTToolHelper.displayTool(GTToolType.PINCERS));
            var hit = new BlockHitResult(Vec3.atCenterOf(pos).relative(Direction.UP, 0.5), Direction.UP, pos, false);
            var takeUnparseable = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
            helper.assertTrue(takeUnparseable.consumesAction()
                            && player.getInventory().countItem(Items.ECHO_SHARD) == 3
                            && vessel.getSolidQueueView().size() == 1,
                    "pincers must retrieve preserved unparseable queued solid intact");
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 60)
    public static void hotMoltenFluidMixUnpacksMeltedSolidImmediately(GameTestHelper helper) {
        var level = helper.getLevel();
        var crucibleBlock = Mc.block(Mc.gregtechId("smelting_crucible_ceramic")).defaultBlockState();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, crucibleBlock);
        var vessel = (SmeltingCrucibleBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(vessel != null, "mix crucible fixture missing");

        var tinIngot = GTItems.getStack(MaterialPrefix.ingot, Materials.Tin, 1);
        helper.assertTrue(
                level.addFreshEntity(
                        new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, tinIngot)),
                "tin drop failed");
        SmeltingCrucibleBlockEntity.serverTick(level, pos, crucibleBlock, vessel);
        helper.assertTrue(vessel.getSolidQueueView().size() == 1 && vessel.getContentView().isEmpty(),
                "cold tin ingot must start in solidQueue");
        int simulatedCopper = vessel.fillMoltenMaterial(Materials.Copper, 864, 1400L, false);
        helper.assertTrue(simulatedCopper == 864
                        && vessel.getSolidQueueView().size() == 1
                        && vessel.getContentView().isEmpty()
                        && vessel.getTemperature() < Materials.Tin.getMeltingPoint(),
                "simulated hot fluid injection must not alter solidQueue or temperature");
        int committedCopper = vessel.fillMoltenMaterial(Materials.Copper, 864, 1400L, true);
        helper.assertTrue(committedCopper == 864
                        && vessel.getTemperature() >= Materials.Tin.getMeltingPoint()
                        && vessel.getSolidQueueView().isEmpty()
                        && vessel.drainMoltenMaterial(Materials.Tin, 144, false) == 144,
                "committed hot fluid injection must immediately unpack melted tin so it is drainable before next tick");

        var player = TestGameCompat.serverPlayer(level, "crucible_hot_mix", GameType.SURVIVAL, packet -> {});
        try {
            player.setItemInHand(InteractionHand.MAIN_HAND, GTToolHelper.displayTool(GTToolType.PINCERS));
            var hit = new BlockHitResult(Vec3.atCenterOf(pos).relative(Direction.UP, 0.5), Direction.UP, pos, false);
            var pincersResult = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
            helper.assertTrue(!pincersResult.consumesAction(),
                    "melted tin unpacked by hot molten copper must no longer be retrievable by pincers");
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 60)
    public static void emptyMainHandYieldsToOffhandPincersOnHotCrucible(GameTestHelper helper) {
        var level = helper.getLevel();
        var crucibleBlock = Mc.block(Mc.gregtechId("smelting_crucible_ceramic")).defaultBlockState();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, crucibleBlock);
        var vessel = (SmeltingCrucibleBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(vessel != null, "off-hand crucible fixture missing");

        var bronzeIngot = GTItems.getStack(MaterialPrefix.ingot, Materials.Bronze, 2);
        helper.assertTrue(
                level.addFreshEntity(
                        new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, bronzeIngot)),
                "bronze drop failed");
        for (int t = 0; t < 2; t++) SmeltingCrucibleBlockEntity.serverTick(level, pos, crucibleBlock, vessel);
        long cost = ThermalStep.requiredEnergy(
                vessel.spec().smeltingThermalMassKg() + vessel.weightKilograms(gregtech.api.machine.BlockFace.UP));
        vessel.insertHeat((700L - vessel.getTemperature()) * cost, false);
        SmeltingCrucibleBlockEntity.serverTick(level, pos, crucibleBlock, vessel);
        helper.assertTrue(vessel.getTemperature() >= 700L
                        && vessel.getSolidQueueView().size() == 1
                        && vessel.getSolidQueueView().get(0).getCount() == 2,
                "off-hand test crucible must be at >=700 K with 2 queued bronze ingots");

        var player = TestGameCompat.serverPlayer(level, "crucible_offhand_pincers", GameType.SURVIVAL, packet -> {});
        try {
            for (int tick = 0; tick < 65; tick++) player.tick();
            var offhandPincers = GTToolHelper.displayTool(GTToolType.PINCERS);
            int pincersDamageBefore = offhandPincers.getDamageValue();
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.setItemInHand(InteractionHand.OFF_HAND, offhandPincers);
            helper.assertTrue(!vessel.canHandleUse(player, InteractionHand.MAIN_HAND)
                            && vessel.canHandleUse(player, InteractionHand.OFF_HAND),
                    "server must yield empty main hand to off-hand pincers");

            var hit = new BlockHitResult(Vec3.atCenterOf(pos).relative(Direction.UP, 0.5), Direction.UP, pos, false);
            var mainRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
            helper.assertTrue(!mainRes.consumesAction()
                            && player.getHealth() == 20.0F
                            && vessel.getSolidQueueView().size() == 1,
                    "empty main hand must pass when off-hand holds pincers");
            var offRes = player.gameMode.useItemOn(
                    player, level, player.getOffhandItem(), InteractionHand.OFF_HAND, hit);
            helper.assertTrue(offRes.consumesAction()
                            && vessel.getSolidQueueView().isEmpty()
                            && player.getInventory().countItem(bronzeIngot.getItem()) == 2
                            && player.getHealth() == 20.0F
                            && player.getOffhandItem().getDamageValue() == pincersDamageBefore + 1,
                    "off-hand pincers must take both bronze ingots safely with 1 durability and zero heat damage");
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 60)
    public static void crucibleUpdateTagOmitsFullQueueAndSyncsPrediction(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        var crucibleBlock = Mc.block(Mc.gregtechId("smelting_crucible_ceramic")).defaultBlockState();
        var sourcePos = helper.absolutePos(new BlockPos(1, 1, 1));
        var replicaPos = helper.absolutePos(new BlockPos(3, 1, 1));
        level.setBlockAndUpdate(sourcePos, crucibleBlock);
        level.setBlockAndUpdate(replicaPos, crucibleBlock);
        var source = (SmeltingCrucibleBlockEntity) level.getBlockEntity(sourcePos);
        var replica = (SmeltingCrucibleBlockEntity) level.getBlockEntity(replicaPos);
        helper.assertTrue(source != null && replica != null, "sync crucible fixtures missing");

        var twoBronze = GTItems.getStack(MaterialPrefix.ingot, Materials.Bronze, 2);
        helper.assertTrue(
                level.addFreshEntity(new ItemEntity(
                        level, sourcePos.getX() + 0.5, sourcePos.getY() + 0.5, sourcePos.getZ() + 0.5, twoBronze)),
                "bronze drop failed");
        for (int t = 0; t < 2; t++) SmeltingCrucibleBlockEntity.serverTick(level, sourcePos, crucibleBlock, source);

        var updateTag = gregtech.bridge.stack.NbtCompat.getUpdateTag(source, lookup);
        helper.assertTrue(!updateTag.contains("gt.solids"),
                "crucible update tag must not serialize full gt.solids list");
        gregtech.testcompat.TestSyncCompat.handleUpdateTag(replica, updateTag, lookup);
        helper.assertTrue(replica.getDisplayedHeight() == source.getDisplayedHeight()
                        && replica.getDisplayedMaterial() == source.getDisplayedMaterial()
                        && replica.isDisplayedMolten() == source.isDisplayedMolten()
                        && replica.getTemperature() == source.getTemperature(),
                "client update tag must sync crucible display snapshot and temperature");

        var player = TestGameCompat.serverPlayer(level, "crucible_sync_predict", GameType.SURVIVAL, packet -> {});
        try {
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.setItemInHand(InteractionHand.OFF_HAND, GTToolHelper.displayTool(GTToolType.PINCERS));
            helper.assertTrue(!replica.canHandleUse(player, InteractionHand.MAIN_HAND)
                            && replica.canHandleUse(player, InteractionHand.OFF_HAND),
                    "synced client crucible must match server off-hand pincers prediction");
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 60)
    public static void tinyDustChargeDisplaysMinimumSolidHeight(GameTestHelper helper) {
        var level = helper.getLevel();
        var crucibleBlock = Mc.block(Mc.gregtechId("smelting_crucible_ceramic")).defaultBlockState();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, crucibleBlock);
        var vessel = (SmeltingCrucibleBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(vessel != null, "tiny dust crucible fixture missing");

        var tinyIron = GTItems.getStack(MaterialPrefix.dustDiv72, Materials.Iron, 1);
        helper.assertTrue(
                level.addFreshEntity(
                        new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, tinyIron)),
                "tiny iron dust drop failed");
        SmeltingCrucibleBlockEntity.serverTick(level, pos, crucibleBlock, vessel);
        helper.assertTrue(vessel.getSolidQueueView().size() == 1
                        && vessel.getDisplayedHeight() == 1
                        && vessel.getDisplayedMaterial() == Materials.Iron
                        && !vessel.isDisplayedMolten(),
                "tiny 1/72 dust charge must display at least height 1 instead of empty");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 60)
    public static void batchUnpackPreservesRemainingQueueOrder(GameTestHelper helper) {
        var level = helper.getLevel();
        var crucibleBlock = Mc.block(Mc.gregtechId("smelting_crucible_ceramic")).defaultBlockState();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, crucibleBlock);
        var vessel = (SmeltingCrucibleBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(vessel != null, "batch unpack crucible fixture missing");

        var tinDust = GTItems.getStack(MaterialPrefix.dustSmall, Materials.Tin, 1);
        var copperDust = GTItems.getStack(MaterialPrefix.dustSmall, Materials.Copper, 1);
        var ironDust = GTItems.getStack(MaterialPrefix.dustSmall, Materials.Iron, 1);
        for (var stack : List.of(tinDust, copperDust, tinDust, ironDust)) {
            helper.assertTrue(
                    level.addFreshEntity(new ItemEntity(
                            level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack.copy())),
                    "dust drop failed");
            SmeltingCrucibleBlockEntity.serverTick(level, pos, crucibleBlock, vessel);
        }
        helper.assertTrue(vessel.getSolidQueueView().size() == 4,
                "alternating small dusts must occupy 4 distinct solidQueue entries");

        long cost = ThermalStep.requiredEnergy(
                vessel.spec().smeltingThermalMassKg() + vessel.weightKilograms(gregtech.api.machine.BlockFace.UP));
        vessel.insertHeat((Materials.Tin.getMeltingPoint() + 50L - vessel.getTemperature()) * cost, false);
        SmeltingCrucibleBlockEntity.serverTick(level, pos, crucibleBlock, vessel);

        var remaining = vessel.getSolidQueueView();
        helper.assertTrue(remaining.size() == 2
                        && StackCompat.sameItem(remaining.get(0), copperDust)
                        && StackCompat.sameItem(remaining.get(1), ironDust)
                        && vessel.drainMoltenMaterial(Materials.Tin, 72, false) == 72,
                "batch melting must unpack both tin dusts while preserving copper->iron FIFO queue order");
        helper.succeed();
    }
}
