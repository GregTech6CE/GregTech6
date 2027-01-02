package gregtech.gametest;

import static gregtech.gametest.FluidToolAccessTestSupport.containedFluid;
import static gregtech.gametest.FluidToolAccessTestSupport.containerWithFluid;
import static gregtech.gametest.FluidToolAccessTestSupport.countItem;
import static gregtech.gametest.FluidToolAccessTestSupport.fluidCapability;
import static gregtech.gametest.FluidToolAccessTestSupport.verticalPipe;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.content.block.tool.FluidAttachmentBlock;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.registry.GTFluids;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.testcompat.TestGameCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluids;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** Player fluid container interactions across buckets, bottles, wooden buckets, and portable tanks. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class FluidContainerInteractionTests {
    private FluidContainerInteractionTests() {}

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void fluidContainerInteractionAlignsWithVanillaCreativeAndSurvival(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        Block tankBlock = BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_bronze"));
        level.setBlockAndUpdate(pos, tankBlock.defaultBlockState());
        var be = level.getBlockEntity(pos);
        helper.assertTrue(be instanceof TankBlockEntity, "The tank fixture did not create a TankBlockEntity");
        var tank = (TankBlockEntity) be;

        var creative = mockCreativePlayer(helper);
        creative.setItemInHand(
                net.minecraft.world.InteractionHand.MAIN_HAND,
                new ItemStack(net.minecraft.world.item.Items.WATER_BUCKET));
        helper.assertTrue(
                gregtech.engine.fluid.FluidContainerInteraction.use(
                        creative, net.minecraft.world.InteractionHand.MAIN_HAND, tank),
                "Creative water bucket did not fill the tank");
        helper.assertTrue(
                creative.getMainHandItem().is(net.minecraft.world.item.Items.WATER_BUCKET)
                        && countItem(creative, net.minecraft.world.item.Items.WATER_BUCKET) == 1
                        && countItem(creative, net.minecraft.world.item.Items.BUCKET) == 0
                        && tank.getFluidInTank(0).amount() == 1000,
                "Creative external water bucket fill did not preserve water bucket or fill 1000 mB");

        creative.setItemInHand(
                net.minecraft.world.InteractionHand.MAIN_HAND,
                new ItemStack(net.minecraft.world.item.Items.BUCKET));
        helper.assertTrue(
                gregtech.engine.fluid.FluidContainerInteraction.use(
                        creative, net.minecraft.world.InteractionHand.MAIN_HAND, tank),
                "Creative empty bucket did not drain the tank");
        helper.assertTrue(
                creative.getMainHandItem().is(net.minecraft.world.item.Items.BUCKET)
                        && countItem(creative, net.minecraft.world.item.Items.BUCKET) == 1
                        && countItem(creative, net.minecraft.world.item.Items.WATER_BUCKET) == 1
                        && tank.getFluidInTank(0).isEmpty(),
                "Creative external bucket drain did not preserve empty bucket and deliver one water bucket");

        creative.getInventory().clearContent();
        creative.setItemInHand(
                net.minecraft.world.InteractionHand.MAIN_HAND,
                new ItemStack(net.minecraft.world.item.Items.WATER_BUCKET));
        creative.getAbilities().instabuild = false;
        helper.assertTrue(
                gregtech.engine.fluid.FluidContainerInteraction.use(
                        creative, net.minecraft.world.InteractionHand.MAIN_HAND, tank),
                "Survival water bucket did not fill the tank");
        helper.assertTrue(
                creative.getMainHandItem().is(net.minecraft.world.item.Items.BUCKET)
                        && tank.getFluidInTank(0).amount() == 1000,
                "Survival fill did not swap to an empty bucket");

        helper.assertTrue(
                gregtech.engine.fluid.FluidContainerInteraction.use(
                        creative, net.minecraft.world.InteractionHand.MAIN_HAND, tank),
                "Survival empty bucket did not drain the tank");
        helper.assertTrue(
                creative.getMainHandItem().is(net.minecraft.world.item.Items.WATER_BUCKET)
                        && tank.getFluidInTank(0).isEmpty(),
                "Survival drain did not swap to a water bucket");
        helper.succeed();
    }

    @GameTest(template = "test_empty", setupTicks = 3, timeoutTicks = 40)
    public static void creativeEmptyBucketDrainsTankButNotPipeWithExistingWaterBucket(GameTestHelper helper) {
        var level = helper.getLevel();
        var pipe = verticalPipe(helper, 3, 2);
        var pipePos = pipe.getBlockPos();
        var drumPos = pipePos.below();
        var drum = FluidNetworkTests.drum(helper, drumPos);
        var water = FluidAmount.of(Fluids.WATER, 1000);
        var inlet = BlockCapabilities.fluidHandler(pipe, Direction.UP);
        helper.assertTrue(
                drum.fill(water, GTFluidHandler.FluidAction.EXECUTE) == 1000
                        && inlet != null && inlet.fill(water, GTFluidHandler.FluidAction.EXECUTE) == 1000
                        && drum.getFluidInTank(0).amount() == 2000,
                "the drum must receive a second bucket through the pipe");

        var player = GameTestPlayers.menuPlayer(helper);
        gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(false);
        try {
            player.initInventoryMenu();
            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.WATER_BUCKET));
            player.getInventory().selected = 1;
            player.getInventory().setItem(1, new ItemStack(net.minecraft.world.item.Items.BUCKET, 2));

            var drumHit = new net.minecraft.world.phys.BlockHitResult(
                    drumPos.getCenter(), Direction.NORTH, drumPos, false);
            var drumRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, drumHit);
            helper.assertTrue(
                    drumRes.consumesAction()
                            && drum.getFluidInTank(0).amount() == 1000
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.BUCKET)
                            && player.getMainHandItem().getCount() == 2
                            && countItem(player, net.minecraft.world.item.Items.WATER_BUCKET) == 1,
                    "Creative drum drain did not preserve stacked bucket and deduplicate existing water bucket");

            var pipeHit = new net.minecraft.world.phys.BlockHitResult(
                    pipePos.getCenter(), Direction.UP, pipePos, false);
            var pipeRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, pipeHit);
            helper.assertTrue(
                    pipeRes.consumesAction()
                            && pipe.getFluidInTank(0).isEmpty() && drum.getFluidInTank(0).equals(water)
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.BUCKET)
                            && player.getMainHandItem().getCount() == 2
                            && countItem(player, net.minecraft.world.item.Items.WATER_BUCKET) == 1,
                    "clicking the pipe must not draw back delivered water or duplicate the existing bucket");
        } finally {
            gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(null);
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", setupTicks = 3, timeoutTicks = 40)
    public static void creativeStackedGlassBottlesExtractRepeatedlyIntoInventory(GameTestHelper helper) {
        var level = helper.getLevel();
        var pipe = verticalPipe(helper, 3, 2);
        var pipePos = pipe.getBlockPos();
        var drumPos = pipePos.below();
        var drum = FluidNetworkTests.drum(helper, drumPos);
        var water = FluidAmount.of(Fluids.WATER, 1000);
        helper.assertTrue(pipe.fill(water, GTFluidHandler.FluidAction.EXECUTE) == 1000
                        && drum.getFluidInTank(0).equals(water),
                "water must reach the drum before bottle interactions");

        var player = GameTestPlayers.menuPlayer(helper);
        gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(false);
        try {
            player.initInventoryMenu();
            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.GLASS_BOTTLE, 4));
            var drumHit = new net.minecraft.world.phys.BlockHitResult(
                    drumPos.getCenter(), Direction.NORTH, drumPos, false);
            var pipeHit = new net.minecraft.world.phys.BlockHitResult(
                    pipePos.getCenter(), Direction.UP, pipePos, false);

            helper.assertTrue(
                    player.gameMode
                                    .useItemOn(
                                            player,
                                            level,
                                            player.getMainHandItem(),
                                            net.minecraft.world.InteractionHand.MAIN_HAND,
                                            drumHit)
                                    .consumesAction()
                            && player.gameMode
                                    .useItemOn(
                                            player,
                                            level,
                                            player.getMainHandItem(),
                                            net.minecraft.world.InteractionHand.MAIN_HAND,
                                            drumHit)
                                    .consumesAction()
                            && player.gameMode
                                    .useItemOn(
                                            player,
                                            level,
                                            player.getMainHandItem(),
                                            net.minecraft.world.InteractionHand.MAIN_HAND,
                                            pipeHit)
                                    .consumesAction(),
                    "Repeated creative glass bottle extractions failed");

            helper.assertTrue(
                    player.getMainHandItem().is(net.minecraft.world.item.Items.GLASS_BOTTLE)
                            && player.getMainHandItem().getCount() == 4
                            && drum.getFluidInTank(0).amount() == 500
                            && pipe.getFluidInTank(0).isEmpty()
                            && countWaterBottles(player) == 1,
                    "Stacked creative glass bottles did not stay intact and deliver one deduplicated water bottle");

            // Survival glass bottles still consume per fill and deliver every water bottle.
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.getInventory().clearContent();
            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.GLASS_BOTTLE, 4));
            helper.assertTrue(player.gameMode.useItemOn(
                                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, pipeHit)
                            .consumesAction()
                            && player.getMainHandItem().getCount() == 4 && countWaterBottles(player) == 0
                            && drum.getFluidInTank(0).amount() == 500,
                    "a survival bottle cannot drain the receiver through its pipe");
            helper.assertTrue(
                    player.gameMode
                                    .useItemOn(
                                            player,
                                            level,
                                            player.getMainHandItem(),
                                            net.minecraft.world.InteractionHand.MAIN_HAND,
                                            drumHit)
                                    .consumesAction()
                            && player.gameMode
                                    .useItemOn(
                                            player,
                                            level,
                                            player.getMainHandItem(),
                                            net.minecraft.world.InteractionHand.MAIN_HAND,
                                            drumHit)
                                    .consumesAction()
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.GLASS_BOTTLE)
                            && player.getMainHandItem().getCount() == 2
                            && drum.getFluidInTank(0).isEmpty()
                            && countWaterBottles(player) == 2,
                    "Survival glass bottles did not consume per fill");
        } finally {
            gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(null);
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void clientPredictionConsumesFluidContainersAndPassesOthers(GameTestHelper helper) {
        var player = mockCreativePlayer(helper);
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;

        for (var item : java.util.List.of(
                net.minecraft.world.item.Items.BUCKET,
                net.minecraft.world.item.Items.WATER_BUCKET,
                net.minecraft.world.item.Items.GLASS_BOTTLE)) {
            player.setItemInHand(hand, new ItemStack(item));
            helper.assertTrue(
                    gregtech.engine.fluid.FluidContainerInteraction.canInteract(player, hand)
                            && gregtech.engine.fluid.FluidContainerInteraction.clientResult(player, hand)
                                    == net.minecraft.world.InteractionResult.SUCCESS,
                    "Fluid container " + item + " must return SUCCESS on client prediction");
        }

        player.setItemInHand(hand, ItemStack.EMPTY);
        helper.assertTrue(
                !gregtech.engine.fluid.FluidContainerInteraction.canInteract(player, hand)
                        && gregtech.engine.fluid.FluidContainerInteraction.clientResult(player, hand)
                                == net.minecraft.world.InteractionResult.PASS,
                "Empty hand must return PASS on client prediction");

        player.setItemInHand(hand, new ItemStack(net.minecraft.world.item.Items.DIRT));
        helper.assertTrue(
                !gregtech.engine.fluid.FluidContainerInteraction.canInteract(player, hand)
                        && gregtech.engine.fluid.FluidContainerInteraction.clientResult(player, hand)
                                == net.minecraft.world.InteractionResult.PASS,
                "Unrelated item must return PASS on client prediction");
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void serverFluidContainerUseImmediatelySyncsInventoryMenuToRemote(GameTestHelper helper) {
        var level = helper.getLevel();
        var drumPos = helper.absolutePos(new BlockPos(2, 1, 2));
        Block drumBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_bronze"));
        level.setBlockAndUpdate(drumPos, drumBlock.defaultBlockState());
        var drum = (TankBlockEntity) level.getBlockEntity(drumPos);
        helper.assertTrue(drum != null, "The tank fixture did not create a TankBlockEntity");
        drum.fill(FluidAmount.of(Fluids.WATER, 1000), GTFluidHandler.FluidAction.EXECUTE);

        var sent = new java.util.ArrayList<net.minecraft.network.protocol.Packet<?>>();
        var player = TestGameCompat.serverPlayer(
                level, "sync-test", net.minecraft.world.level.GameType.CREATIVE, sent::add);
        gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(false);
        try {
            player.initInventoryMenu();
            // Creative external bucket with no existing water bucket: keeps empty bucket untouched and
            // delivers one water bucket immediately synced to the remote client.
            player.getInventory().selected = 1;
            player.getInventory().setItem(1, new ItemStack(net.minecraft.world.item.Items.BUCKET));
            player.inventoryMenu.broadcastChanges();
            sent.clear();

            var hit = new net.minecraft.world.phys.BlockHitResult(
                    drumPos.getCenter(), Direction.UP, drumPos, false);
            var res = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, hit);
            helper.assertTrue(res.consumesAction(), "useItemOn did not consume the container click");

            boolean syncedWaterBucket = false;
            for (var pkt : sent) {
                if (pkt instanceof net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket slotPkt
                        && slotPkt.getItem().is(net.minecraft.world.item.Items.WATER_BUCKET)) {
                    syncedWaterBucket = true;
                    break;
                }
                if (pkt instanceof net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket contentPkt
                        && contentPkt.getItems().stream()
                                .anyMatch(s -> s.is(net.minecraft.world.item.Items.WATER_BUCKET))) {
                    syncedWaterBucket = true;
                    break;
                }
            }
            helper.assertTrue(
                    syncedWaterBucket
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.BUCKET)
                            && countItem(player, net.minecraft.world.item.Items.BUCKET) == 1
                            && countItem(player, net.minecraft.world.item.Items.WATER_BUCKET) == 1,
                    "Server useItemOn did not preserve creative empty bucket and immediately sync water bucket");

            // Clicking again when inventory already contains a water bucket must not duplicate it.
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, hit);
            helper.assertTrue(
                    player.getMainHandItem().is(net.minecraft.world.item.Items.BUCKET)
                            && countItem(player, net.minecraft.world.item.Items.WATER_BUCKET) == 1,
                    "Creative external bucket duplicated an already-carried water bucket");

            sent.clear();
            player.inventoryMenu.broadcastChanges();
            boolean extraSlotSync = sent.stream()
                    .anyMatch(p -> p instanceof net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket);
            helper.assertTrue(!extraSlotSync, "InventoryMenu still had unsynced slot diffs after immediate sync");
        } finally {
            gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(null);
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void partialPortableContainerTopsUpOnTapNozzleAndFullDrum(GameTestHelper helper) {
        var level = helper.getLevel();
        var drumPos = helper.absolutePos(new BlockPos(2, 1, 2));
        var tapPos = drumPos.north();
        var nozzlePos = drumPos.east();

        Block drumBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_bronze"));
        Block tapBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "tap_ceramic"));
        Block nozzleBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "nozzle_steel"));
        level.setBlockAndUpdate(drumPos, drumBlock.defaultBlockState());
        level.setBlockAndUpdate(tapPos, tapBlock.defaultBlockState().setValue(FluidAttachmentBlock.FACING, Direction.SOUTH));
        level.setBlockAndUpdate(
                nozzlePos, nozzleBlock.defaultBlockState().setValue(FluidAttachmentBlock.FACING, Direction.WEST));

        var drum = (TankBlockEntity) level.getBlockEntity(drumPos);
        var gas = GTFluids.amount("Nitrogen", 4000);
        helper.assertTrue(drum != null && !gas.isEmpty(), "Tap/nozzle/drum fixture incomplete");

        var measuringPot = BuiltInRegistries.ITEM.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_measuring_pot"));
        var gasCylinder = BuiltInRegistries.ITEM.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_barometer_gas_cylinder"));

        var player = GameTestPlayers.menuPlayer(helper);
        try {
            player.initInventoryMenu();
            // 1. Failed tap interaction with non-drink measuring pot must consume the click and NOT place the pot block.
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.getInventory().selected = 0;
            player.getInventory().setItem(0, containerWithFluid(new ItemStack(measuringPot), Fluids.WATER, 400));
            var tapHit = new net.minecraft.world.phys.BlockHitResult(tapPos.getCenter(), Direction.NORTH, tapPos, false);
            var emptyTapRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tapHit);
            helper.assertTrue(
                    emptyTapRes.consumesAction()
                            && containedFluid(player.getMainHandItem()).amount() == 400
                            && drum.getFluidInTank(0).isEmpty()
                            && level.getBlockState(tapPos.north()).isAir(),
                    "Failed non-drink measuring pot tap interaction unexpectedly mutated state or placed a block");

            // 2. Survival partial measuring pot clicking water tap tops up to 1000 mB.
            helper.assertTrue(
                    drum.fill(FluidAmount.of(Fluids.WATER, 2000), GTFluidHandler.FluidAction.EXECUTE) == 2000,
                    "Drum did not accept water");
            var survivalTapRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tapHit);
            helper.assertTrue(
                    survivalTapRes.consumesAction()
                            && containedFluid(player.getMainHandItem()).amount() == 1000
                            && drum.getFluidInTank(0).amount() == 1400,
                    "Survival partial measuring pot did not top up via tap");

            // Full measuring pot cannot empty into tap and fallback fill is refused cleanly without placing.
            var fullTapRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tapHit);
            helper.assertTrue(
                    fullTapRes.consumesAction()
                            && containedFluid(player.getMainHandItem()).amount() == 1000
                            && drum.getFluidInTank(0).amount() == 1400
                            && level.getBlockState(tapPos.north()).isAir(),
                    "Full measuring pot unexpectedly mutated tap or placed block");

            // 3. Creative partial measuring pot clicking tap tops up directly in hand (no creative cloning).
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            player.getInventory().clearContent();
            player.getInventory().setItem(0, containerWithFluid(new ItemStack(measuringPot), Fluids.WATER, 1000));
            player.getInventory().selected = 1;
            player.getInventory().setItem(1, containerWithFluid(new ItemStack(measuringPot), Fluids.WATER, 400));
            var creativeTapRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tapHit);
            helper.assertTrue(
                    creativeTapRes.consumesAction()
                            && containedFluid(player.getMainHandItem()).amount() == 1000
                            && drum.getFluidInTank(0).amount() == 800
                            && countFilledContainerAmount(player, measuringPot, 1000) == 2,
                    "Creative partial measuring pot tap fallback did not swap hand container directly to 1000 mB");

            // 4. Survival partial gas cylinder on nozzle_steel (default rule=true).
            drum.drain(Integer.MAX_VALUE, GTFluidHandler.FluidAction.EXECUTE);
            helper.assertTrue(drum.fill(gas, GTFluidHandler.FluidAction.EXECUTE) == 4000,
                    "Drum did not accept Nitrogen");
            var nozzleHit = new net.minecraft.world.phys.BlockHitResult(
                    nozzlePos.getCenter(), Direction.EAST, nozzlePos, false);
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.getInventory().clearContent();
            player.getInventory().selected = 0;
            player.getInventory().setItem(0, containerWithFluid(new ItemStack(gasCylinder), gas.fluid(), 1000));
            var survivalNozzleRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, nozzleHit);
            helper.assertTrue(
                    survivalNozzleRes.consumesAction()
                            && containedFluid(player.getMainHandItem()).amount() == 5000
                            && drum.getFluidInTank(0).isEmpty(),
                    "Survival partial gas cylinder did not top up via nozzle: consumes="
                            + survivalNozzleRes.consumesAction()
                            + " res=" + survivalNozzleRes
                            + " hand=" + containedFluid(player.getMainHandItem()).amount()
                            + " drum=" + drum.getFluidInTank(0).amount());

            // 5. A full drum refuses the initial pour, so the partial cylinder should fill instead.
            gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(false);
            var drumHit = new net.minecraft.world.phys.BlockHitResult(drumPos.getCenter(), Direction.UP, drumPos, false);
            int capacity = drum.getTankCapacity(0);
            for (var mode : java.util.List.of(
                    net.minecraft.world.level.GameType.SURVIVAL, net.minecraft.world.level.GameType.CREATIVE)) {
                drum.fill(GTFluids.amount("Nitrogen", capacity), GTFluidHandler.FluidAction.EXECUTE);
                helper.assertTrue(drum.getFluidInTank(0).amount() == capacity, "Drum did not fill with Nitrogen");
                player.setGameMode(mode);
                player.getInventory().clearContent();
                player.getInventory().setItem(0, containerWithFluid(new ItemStack(gasCylinder), gas.fluid(), 1000));
                var result = player.gameMode.useItemOn(
                        player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, drumHit);
                helper.assertTrue(
                        result.consumesAction()
                                && containedFluid(player.getMainHandItem()).amount() == 8000
                                && drum.getFluidInTank(0).amount() == capacity - 7000
                                && countItem(player, gasCylinder) == 1,
                        mode + " did not top up exactly one gas cylinder from the full drum");
            }
        } finally {
            gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(null);
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", setupTicks = 3, timeoutTicks = 40)
    public static void partialPortableContainerFunnelFullTankAndNearlyFullTank(GameTestHelper helper) {
        var level = helper.getLevel();
        var drumPos = helper.absolutePos(new BlockPos(2, 1, 2));
        var funnelPos = drumPos.north();
        var pipe = verticalPipe(helper, 4, 2);
        var pipePos = pipe.getBlockPos();
        var sink = FluidNetworkTests.drum(helper, pipePos.below());

        Block drumBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_bronze"));
        Block funnelBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_funnel"));
        level.setBlockAndUpdate(drumPos, drumBlock.defaultBlockState());
        level.setBlockAndUpdate(
                funnelPos, funnelBlock.defaultBlockState().setValue(FluidAttachmentBlock.FACING, Direction.SOUTH));

        var drum = (TankBlockEntity) level.getBlockEntity(drumPos);
        helper.assertTrue(drum != null && sink != null, "Drum or pipe receiver missing");

        var measuringPot = BuiltInRegistries.ITEM.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_measuring_pot"));
        var portableTankItem = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_bronze"));

        var player = GameTestPlayers.menuPlayer(helper);
        try {
            player.initInventoryMenu();
            var funnelHit = new net.minecraft.world.phys.BlockHitResult(
                    funnelPos.getCenter(), Direction.NORTH, funnelPos, false);

            // 1. Funnel (input-only): Survival partial pot pours into drum; Creative keeps template & adds water.
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.getInventory().selected = 0;
            player.getInventory().setItem(0, containerWithFluid(new ItemStack(measuringPot), Fluids.WATER, 400));
            var funnelSurvRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, funnelHit);
            helper.assertTrue(
                    funnelSurvRes.consumesAction()
                            && containedFluid(player.getMainHandItem()).isEmpty()
                            && drum.getFluidInTank(0).amount() == 400,
                    "Survival partial pot did not pour into funnel");

            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            player.getInventory().setItem(0, containerWithFluid(new ItemStack(measuringPot), Fluids.WATER, 400));
            var funnelCreatRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, funnelHit);
            helper.assertTrue(
                    funnelCreatRes.consumesAction()
                            && containedFluid(player.getMainHandItem()).isEmpty()
                            && drum.getFluidInTank(0).amount() == 800,
                    "Creative partial pot did not empty hand container into funnel");

            // 2. Full bidirectional drum (rule=false) & PortableTankHandler: partial container falls back to fill.
            gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(false);
            int fullCap = drum.getTankCapacity(0);
            drum.fill(FluidAmount.of(Fluids.WATER, fullCap), GTFluidHandler.FluidAction.EXECUTE);
            var drumHit = new net.minecraft.world.phys.BlockHitResult(drumPos.getCenter(), Direction.UP, drumPos, false);

            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.getInventory().clearContent();
            player.getInventory().setItem(0, containerWithFluid(new ItemStack(measuringPot), Fluids.WATER, 400));
            var fullTankSurvRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, drumHit);
            helper.assertTrue(
                    fullTankSurvRes.consumesAction()
                            && containedFluid(player.getMainHandItem()).amount() == 1000
                            && drum.getFluidInTank(0).amount() == fullCap - 600,
                    "Survival partial pot did not fall back to top up from full drum");

            // Refill drum and test PortableTankHandler (drum_bronze item) partial fallback in Creative.
            drum.fill(FluidAmount.of(Fluids.WATER, fullCap), GTFluidHandler.FluidAction.EXECUTE);
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            player.getInventory().clearContent();
            player.getInventory().setItem(0, containerWithFluid(new ItemStack(portableTankItem), Fluids.WATER, 500));
            var portableTankCreatRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, drumHit);
            helper.assertTrue(
                    portableTankCreatRes.consumesAction()
                            && containedFluid(player.getMainHandItem()).amount() == fullCap
                            && drum.getFluidInTank(0).amount() == 500
                            && countFilledContainerAmount(player, portableTankItem, fullCap) == 1,
                    "Creative partial PortableTankHandler did not swap hand container to full via full drum");

            // 3. Nearly-full drum (200 mB space left): filled-first pours 200 mB before any fallback.
            drum.drain(Integer.MAX_VALUE, GTFluidHandler.FluidAction.EXECUTE);
            drum.fill(FluidAmount.of(Fluids.WATER, fullCap - 200), GTFluidHandler.FluidAction.EXECUTE);
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.getInventory().clearContent();
            player.getInventory().setItem(0, containerWithFluid(new ItemStack(measuringPot), Fluids.WATER, 500));
            var nearlyFullRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, drumHit);
            helper.assertTrue(
                    nearlyFullRes.consumesAction()
                            && drum.getFluidInTank(0).amount() == fullCap
                            && containedFluid(player.getMainHandItem()).amount() == 300,
                    "Nearly-full bidirectional drum did not pour partial 200 mB first");

            // 4. A pipe accepts only what reaches its downstream drum; a full receiver cannot be tapped back.
            sink.fill(FluidAmount.of(Fluids.WATER, fullCap - 200), GTFluidHandler.FluidAction.EXECUTE);
            var pipeHit = new net.minecraft.world.phys.BlockHitResult(pipePos.getCenter(), Direction.UP, pipePos, false);
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            player.getInventory().clearContent();
            player.getInventory().setItem(0, containerWithFluid(new ItemStack(measuringPot), Fluids.WATER, 400));
            var pipeCreatRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, pipeHit);
            helper.assertTrue(
                    pipeCreatRes.consumesAction()
                            && containedFluid(player.getMainHandItem()).amount() == 200
                            && pipe.getFluidInTank(0).isEmpty() && sink.getFluidInTank(0).amount() == fullCap
                            && countFilledContainerAmount(player, measuringPot, 200) == 1,
                    "the measuring pot must pay only the 200 mB delivered through the pipe");
            var blocked = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, pipeHit);
            helper.assertTrue(blocked.consumesAction() && containedFluid(player.getMainHandItem()).amount() == 200
                            && sink.getFluidInTank(0).amount() == fullCap && pipe.progressValue(null) == 200,
                    "a blocked pour must neither consume the rest nor top the measuring pot up from the network");
        } finally {
            gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(null);
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void woodenBucketUnifiesCreativeSurvivalAndMoldExclusion(GameTestHelper helper) {
        var level = helper.getLevel();
        var drumPos = helper.absolutePos(new BlockPos(2, 1, 2));
        var tapPos = drumPos.north();
        var moldPos = helper.absolutePos(new BlockPos(4, 2, 2));

        Block drumBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_bronze"));
        Block tapBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "tap_ceramic"));
        Block moldBlock = BuiltInRegistries.BLOCK.stream()
                .filter(candidate -> candidate instanceof gregtech.content.block.machine.MoldBlock)
                .findFirst()
                .orElseThrow();
        level.setBlockAndUpdate(drumPos, drumBlock.defaultBlockState());
        level.setBlockAndUpdate(tapPos, tapBlock.defaultBlockState().setValue(FluidAttachmentBlock.FACING, Direction.SOUTH));
        level.setBlockAndUpdate(moldPos, moldBlock.defaultBlockState());

        var drum = (TankBlockEntity) level.getBlockEntity(drumPos);
        var mold = (gregtech.content.blockentity.machine.MoldBlockEntity) level.getBlockEntity(moldPos);
        helper.assertTrue(drum != null && mold != null, "Drum or mold fixture missing");
        drum.fill(FluidAmount.of(Fluids.WATER, 2000), GTFluidHandler.FluidAction.EXECUTE);

        var band = gregtech.content.tool.WoodenBucketCatalog.BANDS.get(0);
        var emptyWoodItem = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(
                "gt6ce",
                gregtech.content.tool.WoodenBucketCatalog.itemId(band, gregtech.content.tool.WoodenBucketCatalog.empty())));
        var waterWoodItem = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(
                "gt6ce",
                gregtech.content.tool.WoodenBucketCatalog.itemId(band, gregtech.content.tool.WoodenBucketCatalog.water())));

        var player = GameTestPlayers.menuPlayer(helper);
        try {
            player.initInventoryMenu();
            var tapHit = new net.minecraft.world.phys.BlockHitResult(tapPos.getCenter(), Direction.NORTH, tapPos, false);

            // Creative empty wooden bucket on tap swaps directly to water wooden bucket (no cloning).
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            player.getInventory().setItem(0, new ItemStack(emptyWoodItem));
            var creativeTapRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tapHit);
            helper.assertTrue(
                    creativeTapRes.consumesAction()
                            && player.getMainHandItem().is(waterWoodItem)
                            && countItem(player, emptyWoodItem) == 0
                            && drum.getFluidInTank(0).amount() == 1000,
                    "Creative wooden bucket tap extract did not swap directly to water wooden bucket");

            // Survival empty wooden bucket swaps to water wooden bucket.
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.getInventory().clearContent();
            player.getInventory().setItem(0, new ItemStack(emptyWoodItem));
            var survivalTapRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tapHit);
            helper.assertTrue(
                    survivalTapRes.consumesAction()
                            && player.getMainHandItem().is(waterWoodItem)
                            && drum.getFluidInTank(0).isEmpty(),
                    "Survival wooden bucket did not swap to water bucket via tap");

            // Mold bottom face must ignore wooden bucket fluid transfer.
            var moldBottomHit = new net.minecraft.world.phys.BlockHitResult(
                    moldPos.getCenter(), Direction.DOWN, moldPos, false);
            var moldRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, moldBottomHit);
            helper.assertTrue(
                    !moldRes.consumesAction() && player.getMainHandItem().is(waterWoodItem),
                    "Wooden bucket unexpectedly poured into mold bottom face");
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void migratedHandlersAndMachinesKeepCreativeStackedAndOneWayPour(GameTestHelper helper) {
        var level = helper.getLevel();
        var burningPos = helper.absolutePos(new BlockPos(1, 1, 2));
        var boilerPos = helper.absolutePos(new BlockPos(2, 1, 2));
        var potPos = helper.absolutePos(new BlockPos(3, 1, 2));
        var mixerPos = helper.absolutePos(new BlockPos(4, 1, 2));
        var secondMixerPos = helper.absolutePos(new BlockPos(5, 1, 2));

        Block burningBlock = BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "burning_box_liquid_tungsten"));
        Block boilerBlock = BuiltInRegistries.BLOCK.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "large_boiler_bronze"));
        Block potBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_measuring_pot"));
        Block mixerBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "mixer_bronze"));
        level.setBlockAndUpdate(burningPos, burningBlock.defaultBlockState());
        level.setBlockAndUpdate(boilerPos, boilerBlock.defaultBlockState());
        level.setBlockAndUpdate(potPos, potBlock.defaultBlockState());
        level.setBlockAndUpdate(mixerPos, mixerBlock.defaultBlockState());
        level.setBlockAndUpdate(secondMixerPos, mixerBlock.defaultBlockState());

        var burning = (gregtech.content.blockentity.machine.BurningBoxBlockEntity) level.getBlockEntity(burningPos);
        var mixer = (BasicMachineBlockEntity) level.getBlockEntity(mixerPos);
        var secondMixer = (BasicMachineBlockEntity) level.getBlockEntity(secondMixerPos);
        helper.assertTrue(burning != null && mixer != null && secondMixer != null, "Machine fixtures incomplete");

        var burningCap = fluidCapability(level, burningPos, Direction.UP);
        var potCap = fluidCapability(level, potPos, Direction.UP);
        helper.assertTrue(burningCap != null && potCap != null, "Missing burning box or pot capability");
        burningCap.fill(FluidAmount.of(Fluids.WATER, 1000), GTFluidHandler.FluidAction.EXECUTE);
        potCap.fill(FluidAmount.of(Fluids.WATER, 1000), GTFluidHandler.FluidAction.EXECUTE);

        var measuringPot = BuiltInRegistries.ITEM.get(
                ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_measuring_pot"));

        var player = GameTestPlayers.menuPlayer(helper);
        try {
            player.initInventoryMenu();
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);

            // 1. Migrated BurningBoxBlockEntity + PortableContainerBlockEntity: creative external bucket
            //    preserves empty stack and delivers one deduplicated water bucket.
            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.BUCKET, 2));
            var burningHit = new net.minecraft.world.phys.BlockHitResult(
                    burningPos.getCenter(), Direction.UP, burningPos, false);
            var burningRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, burningHit);
            helper.assertTrue(
                    burningRes.consumesAction()
                            && burningCap.getFluidInTank(0).isEmpty()
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.BUCKET)
                            && player.getMainHandItem().getCount() == 2
                            && countItem(player, net.minecraft.world.item.Items.WATER_BUCKET) == 1,
                    "Migrated BurningBox did not preserve creative bucket stack and deliver one water bucket");

            var potHit = new net.minecraft.world.phys.BlockHitResult(potPos.getCenter(), Direction.UP, potPos, false);
            var potRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, potHit);
            helper.assertTrue(
                    potRes.consumesAction()
                            && potCap.getFluidInTank(0).isEmpty()
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.BUCKET)
                            && player.getMainHandItem().getCount() == 2
                            && countItem(player, net.minecraft.world.item.Items.WATER_BUCKET) == 1,
                    "Migrated PortableContainer did not keep creative bucket stack and deduplicate water bucket");

            // Unformed LargeBoiler passes cleanly without eating held bucket.
            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.WATER_BUCKET));
            var boilerHit = new net.minecraft.world.phys.BlockHitResult(
                    boilerPos.getCenter(), Direction.UP, boilerPos, false);
            var boilerRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, boilerHit);
            helper.assertTrue(
                    !boilerRes.consumesAction()
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.WATER_BUCKET),
                    "Unformed LargeBoiler unexpectedly consumed bucket");

            // 2. Creative external bucket pour preserves held water bucket; stacked survival pours exchange normally.
            var secondMixerHit = new net.minecraft.world.phys.BlockHitResult(
                    secondMixerPos.getCenter(), Direction.UP, secondMixerPos, false);
            player.getInventory().clearContent();
            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.WATER_BUCKET));
            var creativePour = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, secondMixerHit);
            helper.assertTrue(
                    creativePour.consumesAction()
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.WATER_BUCKET)
                            && countItem(player, net.minecraft.world.item.Items.BUCKET) == 0
                            && secondMixer.getTanksInput()[0].getAmount() == 1000,
                    "Creative mixer pour did not preserve external water bucket while filling 1000 mB");

            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.getInventory().clearContent();
            player.getInventory().setItem(0, containerWithFluid(new ItemStack(measuringPot, 3), Fluids.WATER, 400));
            var mixerHit = new net.minecraft.world.phys.BlockHitResult(mixerPos.getCenter(), Direction.UP, mixerPos, false);
            var mixerRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, mixerHit);
            helper.assertTrue(
                    mixerRes.consumesAction()
                            && player.getMainHandItem().getCount() == 2
                            && containedFluid(player.getMainHandItem()).amount() == 400
                            && mixer.getTanksInput()[0].getAmount() == 400
                            && countEmptyContainers(player, measuringPot) == 1,
                    "BasicMachineBlock stacked survival pour did not consume only one item and keep remaining stack intact");

            var secondPour = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, mixerHit);
            helper.assertTrue(
                    secondPour.consumesAction()
                            && player.getMainHandItem().getCount() == 1
                            && containedFluid(player.getMainHandItem()).amount() == 400
                            && mixer.getTanksInput()[0].getAmount() == 800
                            && countEmptyContainers(player, measuringPot) == 2,
                    "Stacked survival pour into a partially filled mixer did not consume only one item");

            // Empty buckets open the GUI even when enough water is available to fill one.
            player.getInventory().clearContent();
            player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.BUCKET));
            player.closeContainer();
            var mixerGuiRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, mixerHit);
            helper.assertTrue(
                    mixerGuiRes.consumesAction()
                            && mixer.getTanksInput()[0].getAmount() == 800
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.BUCKET)
                            && player.containerMenu != player.inventoryMenu,
                    "Empty bucket on BasicMachineBlock drained input or failed to open GUI");
            player.closeContainer();
            var secondMixerGuiRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, secondMixerHit);
            helper.assertTrue(
                    secondMixerGuiRes.consumesAction()
                            && secondMixer.getTanksInput()[0].getAmount() == 1000
                            && player.getMainHandItem().is(net.minecraft.world.item.Items.BUCKET)
                            && player.containerMenu != player.inventoryMenu,
                    "Empty bucket drained a full bucket of mixer input or failed to open GUI");
        } finally {
            player.closeContainer();
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void refusedFluidInteractionsDoNotPlacePortableTanks(GameTestHelper helper) {
        var level = helper.getLevel();
        var barrelPos = helper.absolutePos(new BlockPos(2, 1, 2));
        var funnelPos = barrelPos.west();
        var tapPos = barrelPos.east();
        var barrelBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "wood_barrel"));
        var funnelBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_funnel"));
        var tapBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "tap_ceramic"));
        var adamantiumDrumItem =
                BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "drum_adamantium"));
        var rainbowSap = GTFluids.amount("Sap_Rainbow", 1000);
        helper.assertTrue(!rainbowSap.isEmpty(), "Rainbow Sap must be registered");

        level.setBlockAndUpdate(barrelPos, barrelBlock.defaultBlockState());
        level.setBlockAndUpdate(
                funnelPos, funnelBlock.defaultBlockState().setValue(FluidAttachmentBlock.FACING, Direction.EAST));
        level.setBlockAndUpdate(
                tapPos, tapBlock.defaultBlockState().setValue(FluidAttachmentBlock.FACING, Direction.WEST));
        var barrel = (TankBlockEntity) level.getBlockEntity(barrelPos);
        helper.assertTrue(barrel != null, "Barrel fixture failed to initialize");
        // Pre-fill with water so pouring a different fluid is refused by tank identity mismatch.
        helper.assertTrue(
                barrel.fill(FluidAmount.of(Fluids.WATER, 1000), GTFluidHandler.FluidAction.EXECUTE) == 1000,
                "Barrel fixture must hold water");

        var player = GameTestPlayers.menuPlayer(helper);
        gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(false);
        try {
            player.initInventoryMenu();
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.getInventory().selected = 0;

            var filledDrum = containerWithFluid(new ItemStack(adamantiumDrumItem), rainbowSap.fluid(), 1000);

            // 1. Refused pour into funnel must consume the click and never place the handheld drum.
            player.getInventory().setItem(0, filledDrum.copy());
            var funnelHit = new net.minecraft.world.phys.BlockHitResult(
                    funnelPos.getCenter(), Direction.UP, funnelPos, false);
            var funnelRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, funnelHit);
            helper.assertTrue(
                    funnelRes.consumesAction()
                            && barrel.getFluidInTank(0).amount() == 1000
                            && barrel.getFluidInTank(0).fluid() == Fluids.WATER
                            && level.isEmptyBlock(funnelPos.above())
                            && player.getMainHandItem().is(adamantiumDrumItem)
                            && containedFluid(player.getMainHandItem()).amount() == 1000,
                    "Refused fluid funnel click must consume without placing the portable tank");

            // 2. Refused click on tap with filled drum must also consume and never place the handheld drum.
            var tapHit = new net.minecraft.world.phys.BlockHitResult(
                    tapPos.getCenter(), Direction.UP, tapPos, false);
            var tapRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tapHit);
            helper.assertTrue(
                    tapRes.consumesAction()
                            && level.isEmptyBlock(tapPos.above())
                            && player.getMainHandItem().is(adamantiumDrumItem),
                    "Refused tap click must consume without placing the portable tank");

            // 3. Refused direct click on TankBlock (when TANKS_REQUIRE_FLUID_TOOLS=false) must not place the drum.
            var barrelHit = new net.minecraft.world.phys.BlockHitResult(
                    barrelPos.getCenter(), Direction.UP, barrelPos, false);
            var barrelRes = player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, barrelHit);
            helper.assertTrue(
                    barrelRes.consumesAction()
                            && barrel.getFluidInTank(0).amount() == 1000
                            && barrel.getFluidInTank(0).fluid() == Fluids.WATER
                            && level.isEmptyBlock(barrelPos.above())
                            && player.getMainHandItem().is(adamantiumDrumItem),
                    "Refused direct tank click must consume without placing the portable tank");

            // 4. Non-fluid-container block item (e.g. a fluid funnel) still attaches to TankBlock without sneaking.
            player.getInventory().setItem(0, new ItemStack(funnelBlock.asItem()));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, barrelHit);
            helper.assertTrue(
                    level.getBlockState(barrelPos.above()).is(funnelBlock),
                    "Attaching a fluid funnel to a tank without sneaking must still work");

            // 5. Sneaking with a portable tank still places it normally against a tap.
            player.setShiftKeyDown(true);
            player.getInventory().setItem(0, new ItemStack(adamantiumDrumItem));
            player.gameMode.useItemOn(
                    player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, tapHit);
            helper.assertTrue(
                    level.getBlockState(tapPos.above()).getBlock() instanceof gregtech.content.block.machine.TankBlock,
                    "Sneaking with a portable tank against a tap must still place the tank");
        } finally {
            player.setShiftKeyDown(false);
            gregtech.GregTechConfig.overrideTanksRequireFluidToolsForTesting(null);
            player.discard();
        }
        helper.succeed();
    }

    private static int countFilledContainerAmount(
            net.minecraft.world.entity.player.Player player, net.minecraft.world.item.Item item, int amount) {
        int count = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            var stack = player.getInventory().getItem(i);
            if (stack.is(item) && containedFluid(stack).amount() == amount) count += stack.getCount();
        }
        return count;
    }

    private static int countEmptyContainers(
            net.minecraft.world.entity.player.Player player, net.minecraft.world.item.Item item) {
        int count = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            var stack = player.getInventory().getItem(i);
            if (stack.is(item) && containedFluid(stack).isEmpty()) count += stack.getCount();
        }
        return count;
    }

    private static int countWaterBottles(net.minecraft.world.entity.player.Player player) {
        int count = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            var stack = player.getInventory().getItem(i);
            if (!gregtech.engine.fluid.PotionBottleHandler.contents(stack).isEmpty()) count += stack.getCount();
        }
        return count;
    }

    private static net.minecraft.world.entity.player.Player mockCreativePlayer(GameTestHelper helper) {
        return TestGameCompat.mockPlayer(helper, net.minecraft.world.level.GameType.CREATIVE);
    }
}
