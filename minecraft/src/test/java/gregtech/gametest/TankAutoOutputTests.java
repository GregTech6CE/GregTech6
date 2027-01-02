package gregtech.gametest;

import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.SIMULATE;

import gregtech.content.block.energy.PumpBlock;
import gregtech.content.block.machine.CreativeFluidTankBlock;
import gregtech.content.block.machine.TankBlock;
import gregtech.content.blockentity.energy.PumpBlockEntity;
import gregtech.content.blockentity.machine.CreativeFluidTankBlockEntity;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.cover.CoverStackData;
import gregtech.content.cover.ComponentCoverRuntime;
import gregtech.content.cover.CoverUtilityBehaviors;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTTanks;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.stack.BlockEntityData;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.bridge.platform.Mc;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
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
public final class TankAutoOutputTests {
    private TankAutoOutputTests() {}

    @GameTest(template = "test_empty", batch = "tank_auto_output")
    public static void twoAutoOutputDrumsTransferGasWithoutReturningIt(GameTestHelper helper) {
        assertPairTransfer(helper, "Hydrogen", new BlockPos(1, 1, 2), Direction.UP, 125);
        // Neutral-density air follows the downward tie-break, including when the receiver is empty.
        assertPairTransfer(helper, "Air", new BlockPos(3, 2, 2), Direction.DOWN, 0);
        helper.succeed();
    }

    private static void assertPairTransfer(
            GameTestHelper helper, String gas, BlockPos relative, Direction direction, int receiverAmount) {
        var source = placeDrum(helper, relative);
        var receiver = placeDrum(helper, relative.relative(direction));
        fill(helper, source, gas, 500);
        if (receiverAmount > 0) fill(helper, receiver, gas, receiverAmount);
        source.toggleAutoOutput();
        receiver.toggleAutoOutput();

        var level = helper.getLevel();
        var probe = GTFluids.amount(gas, 50);
        for (var side : new Direction[] {Direction.UP, Direction.DOWN}) {
            var port = capability(level, source, side);
            helper.assertTrue(port != null && port.fill(probe, SIMULATE) == 50
                            && port.drain(50, SIMULATE).amount() == 50,
                    "the filled gas drum exposes fill and drain on " + side);
        }

        tick(source);
        tick(receiver);
        tick(source);
        helper.assertTrue(amount(source) == 0 && amount(receiver) == 500 + receiverAmount,
                gas + " transfers to the auto-output receiver without returning");
    }

    @GameTest(template = "test_empty", batch = "tank_auto_output")
    public static void oneAutoOutputGasDrumStillSuppliesBothNeighbours(GameTestHelper helper) {
        var source = placeDrum(helper, new BlockPos(2, 2, 2));
        var upper = placeDrum(helper, new BlockPos(2, 3, 2));
        var lower = placeDrum(helper, new BlockPos(2, 1, 2));
        int capacity = upper.getTankCapacity(0);
        fill(helper, source, "Hydrogen", 500);
        fill(helper, upper, "Hydrogen", capacity - 100);
        fill(helper, lower, "Hydrogen", capacity - 200);
        source.toggleAutoOutput();
        lower.toggleAutoOutput();

        tick(source);
        helper.assertTrue(amount(upper) == capacity && amount(lower) == capacity - 200 && amount(source) == 400,
                "an auto-output neighbour below does not pull lighter gas into a return path");
        lower.toggleAutoOutput();

        tick(source);
        helper.assertTrue(amount(upper) == capacity && amount(lower) == capacity && amount(source) == 200,
                "both inactive neighbours accept gas up to capacity");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "tank_auto_output")
    public static void automaticGasTransferRespectsReceivingCoverAndSeal(GameTestHelper helper) {
        var source = placeDrum(helper, new BlockPos(2, 1, 2));
        var receiver = placeDrum(helper, new BlockPos(2, 2, 2));
        fill(helper, source, "Hydrogen", 500);
        fill(helper, receiver, "Hydrogen", 125);
        source.toggleAutoOutput();
        receiver.toggleAutoOutput();

        var shutter = new ItemStack(BuiltInRegistries.ITEM.get(Mc.gregtechId("shutter_cover")));
        CoverStackData.putBoolean(shutter, "gt.cover.inverted", true);
        helper.assertTrue(receiver.attachCover(Direction.DOWN, shutter) && receiver.panels().shuttered(Direction.DOWN),
                "shutter closes the receiving face");
        tick(source);
        helper.assertTrue(amount(source) == 500 && amount(receiver) == 125, "closed shutter stops the push");
        receiver.removeCover(Direction.DOWN);

        receiver.toggleSoftHammerState();
        tick(source);
        helper.assertTrue(amount(source) == 500 && amount(receiver) == 125, "sealed receiver stops the push");
        receiver.toggleSoftHammerState();

        source.toggleSoftHammerState();
        tick(source);
        helper.assertTrue(amount(source) == 500 && amount(receiver) == 125, "sealed source does not push");
        source.toggleSoftHammerState();

        tick(source);
        helper.assertTrue(amount(source) == 0 && amount(receiver) == 625, "opening both drums allows the push");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "tank_auto_output")
    public static void gasOutputAndExternalDrainUseTheSameSourceFilter(GameTestHelper helper) {
        var source = placeDrum(helper, new BlockPos(2, 1, 2));
        var sink = placeDrum(helper, new BlockPos(2, 2, 2));
        fill(helper, source, "Hydrogen", 500);
        fill(helper, sink, "Hydrogen", sink.getTankCapacity(0) - 125);
        source.toggleAutoOutput();
        var up = capability(helper.getLevel(), source, Direction.UP);
        var filter = new ItemStack(BuiltInRegistries.ITEM.get(Mc.gregtechId("fluid_filter")));
        var lookup = helper.getLevel().registryAccess();
        helper.assertTrue(CoverUtilityBehaviors.setFluidFilter(filter, GTFluids.amount("Water", 1), lookup)
                        && source.attachCover(Direction.UP, filter), "water-only filter on hydrogen outlet");
        helper.assertTrue(up != null && up.drain(500, SIMULATE).isEmpty() && up.drain(500, EXECUTE).isEmpty(),
                "both external drains reject hydrogen");
        int before = amount(sink);
        tick(source);
        helper.assertTrue(amount(source) == 500 && amount(sink) == before, "denied gas stayed in source drum");
        helper.assertTrue(CoverUtilityBehaviors.setFluidFilter(source.getCover(Direction.UP),
                        GTFluids.amount("Hydrogen", 1), lookup) && up.drain(500, SIMULATE).amount() == 500,
                "retained capability sees matching sample");
        tick(source);
        helper.assertTrue(amount(source) == 375 && amount(sink) == before + 125, "only 125 mB fit in receiver");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "tank_auto_output")
    public static void simulatedFillCanCloseThePumpOutlet(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId("rotational_pump_bronze")).defaultBlockState()
                .setValue(PumpBlock.FACING, Direction.EAST));
        var pump = (PumpBlockEntity) level.getBlockEntity(pos);
        pump.tankForInspection().setFluid(GTFluids.amount("Water", 500));
        var shutter = new ItemStack(BuiltInRegistries.ITEM.get(Mc.gregtechId("shutter_cover")));
        helper.assertTrue(pump.attachCover(Direction.DOWN, shutter) && !pump.isCoverShuttered(Direction.DOWN),
                "open pump outlet");
        var state = GTTanks.DRUM_BRONZE.get().defaultBlockState();
        var receiver = MachineDefinition.finish(new TankBlockEntity(pos.below(), state) {
            @Override
            public int fill(FluidAmount resource, FluidAction action) {
                int accepted = super.fill(resource, action);
                if (action.simulate() && accepted > 0) pump.panels().configure(Direction.DOWN, false, false);
                return accepted;
            }
        });
        level.setBlockAndUpdate(pos.below(), state);
        level.setBlockEntity(receiver);
        pump.tick();
        helper.assertTrue(pump.isCoverShuttered(Direction.DOWN) && pump.tankForInspection().getAmount() == 500
                        && amount(receiver) == 0, "the receiver closed the shutter before the pump committed");
        pump.removeCover(Direction.DOWN);
        pump.tick();
        helper.assertTrue(pump.tankForInspection().isEmpty() && amount(receiver) == 500, "uncovered pump can deliver");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "tank_auto_output")
    public static void nativePumpRechecksDirectionAfterAReceiverProbe(GameTestHelper helper) {
        var level = helper.getLevel();
        var source = placeDrum(helper, new BlockPos(2, 2, 2));
        fill(helper, source, "Water", 500);
        var pump = new ItemStack(BuiltInRegistries.ITEM.get(Mc.gregtechId("compact_electric_pump_lv")));
        helper.assertTrue(source.attachCover(Direction.DOWN, pump), "outward pump on drum");
        var below = source.getBlockPos().below();
        var state = GTTanks.DRUM_BRONZE.get().defaultBlockState();
        var receiver = MachineDefinition.finish(new TankBlockEntity(below, state) {
            @Override
            public int fill(FluidAmount resource, FluidAction action) {
                if (action.simulate())
                    CoverStackData.putInt(source.getCover(Direction.DOWN), ComponentCoverRuntime.VISUAL, 1);
                return super.fill(resource, action);
            }
        });
        level.setBlockAndUpdate(below, state);
        level.setBlockEntity(receiver);
        ComponentCoverRuntime.tick(source, Direction.DOWN, 5);
        helper.assertTrue(ComponentCoverRuntime.visual(source.getCover(Direction.DOWN)) == 1
                        && amount(source) == 500 && amount(receiver) == 0, "reversing the pump withdrew permission");
        source.toggleAutoOutput();
        tick(source);
        helper.assertTrue(amount(source) == 500 && amount(receiver) == 0, "inward pump also blocks drum auto-output");
        source.removeCover(Direction.DOWN);
        tick(source);
        helper.assertTrue(amount(source) == 0 && amount(receiver) == 500, "open drum outlet restores transfer");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "tank_auto_output")
    public static void drumCannotBeDrainedAgainFromItsOwnReceiver(GameTestHelper helper) {
        var source = placeDrum(helper, new BlockPos(2, 2, 2));
        fill(helper, source, "Water", 500);
        source.toggleAutoOutput();
        checkPartialDelivery(helper, source, source.fluidToolHandler(Direction.NORTH, false));
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "tank_auto_output")
    public static void aDrumHarvestedByItsReceiverOnlyCarriesTheUndeliveredFluid(GameTestHelper helper) {
        var level = helper.getLevel();
        checkHarvestDuringDelivery(helper, 1, source -> {
            // A loot preview must not turn a subsequent no-drop removal into a harvest.
            Block.getDrops(source.getBlockState(), level, source.getBlockPos(), source);
            level.destroyBlock(source.getBlockPos(), false);
        }, false);
        checkHarvestDuringDelivery(helper, 2, source -> level.destroyBlock(source.getBlockPos(), true), true);
        checkHarvestDuringDelivery(helper, 3, source -> {
            Block.dropResources(source.getBlockState(), level, source.getBlockPos(), source);
            level.removeBlock(source.getBlockPos(), false);
        }, true);
        helper.succeed();
    }

//? if >=1.21.1 {
    /*@GameTest(template = "test_empty", batch = "tank_auto_output")
    public static void deferredDrumHarvestHonorsDropCancellation(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        var amounts = new java.util.ArrayList<Long>();
        Consumer<BlockDropsEvent> cancel = event -> {
            if (event.getLevel() == level && event.getPos().equals(pos)) {
                for (var drop : event.getDrops()) {
                    var data = BlockEntityData.read(drop.getItem());
                    if (data != null) amounts.add(data.getCompound("gt.tank").getLong("Amount"));
                }
                event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(BlockDropsEvent.class, cancel);
        try {
            checkHarvestDuringDelivery(helper, 2, source -> level.destroyBlock(source.getBlockPos(), true), false);
        } finally {
            NeoForge.EVENT_BUS.unregister(cancel);
        }
        helper.assertTrue(amounts.equals(java.util.List.of(375L)), "Wrong fluid in the final drop event: " + amounts);
        helper.succeed();
    }
*///?}

    private static void checkHarvestDuringDelivery(
            GameTestHelper helper, int x, Consumer<TankBlockEntity> breakSource, boolean expectDrop) {
        var level = helper.getLevel();
        var source = placeDrum(helper, new BlockPos(x, 2, 2));
        fill(helper, source, "Water", 500);
        source.toggleAutoOutput();
        var sourcePos = source.getBlockPos();
        var state = source.getBlockState();
        var receiver = MachineDefinition.finish(new TankBlockEntity(sourcePos.below(), state) {
            @Override
            public int fill(FluidAmount resource, FluidAction action) {
                int accepted = super.fill(resource.withAmount(Math.min(125, resource.amountInt())), action);
                if (action.execute()) breakSource.accept(source);
                return accepted;
            }
        });
        level.setBlockAndUpdate(sourcePos.below(), state);
        level.setBlockEntity(receiver);
        source.tick();
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(sourcePos),
                entity -> entity.getItem().is(state.getBlock().asItem()));
        helper.assertTrue(amount(receiver) == 125 && drops.size() == (expectDrop ? 1 : 0),
                "The drum must only drop on harvest, with the receiver keeping its partial receipt");
        if (!expectDrop) return;
        var data = BlockEntityData.read(drops.get(0).getItem());
        long left = data == null ? 0 : data.getCompound("gt.tank").getLong("Amount");
        helper.assertTrue(left == 375, "The harvested drum retained " + left + " mB instead of 375");
    }

    @GameTest(template = "test_empty", batch = "tank_auto_output")
    public static void pumpCannotBeDrainedAgainFromItsOwnReceiver(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId("rotational_pump_bronze")).defaultBlockState()
                .setValue(PumpBlock.FACING, Direction.EAST));
        var pump = (PumpBlockEntity) level.getBlockEntity(pos);
        pump.tankForInspection().setFluid(GTFluids.amount("Water", 500));
        checkPartialDelivery(helper, pump, null);
        helper.succeed();
    }

    private static void checkPartialDelivery(GameTestHelper helper, MachineBlockEntity source, GTFluidHandler tap) {
        var level = helper.getLevel();
        var pos = source.getBlockPos().below();
        var state = GTTanks.DRUM_BRONZE.get().defaultBlockState();
        var pipe = BlockCapabilities.fluidHandler(source, Direction.NORTH);
        helper.assertTrue(pipe != null && pipe.drain(500, SIMULATE).amount() == 500, "Missing source fluid");
        var receiver = MachineDefinition.finish(new TankBlockEntity(pos, state) {
            @Override
            public int fill(FluidAmount resource, FluidAction action) {
                if (action.execute()) {
                    helper.assertTrue(pipe.drain(500, EXECUTE).isEmpty(), "Receiver drained the same offer by pipe");
                    if (tap != null)
                        helper.assertTrue(tap.drain(resource, EXECUTE).isEmpty(), "Receiver drained the same offer by tap");
                }
                return super.fill(resource.withAmount(Math.min(125, resource.amountInt())), action);
            }
        });
        level.setBlockAndUpdate(pos, state);
        level.setBlockEntity(receiver);
        source.tick();
        helper.assertTrue(amount(receiver) == 125 && pipe.drain(500, SIMULATE).amount() == 375,
                "Delivery must debit exactly the accepted amount and reopen the pipe");
    }

    @GameTest(template = "test_empty", batch = "tank_auto_output")
    public static void liquidAutoOutputKeepsItsDirectionAndCapabilityMask(GameTestHelper helper) {
        var level = helper.getLevel();
        var upper = placeDrum(helper, new BlockPos(2, 3, 2));
        var source = placeDrum(helper, new BlockPos(2, 2, 2));
        var lower = placeDrum(helper, new BlockPos(2, 1, 2));
        fill(helper, source, "Water", 500);
//? if >=1.21.1 {
        /*var cache = BlockCapabilityCache.create(Capabilities.FluidHandler.BLOCK, level, source.getBlockPos(),
                Direction.DOWN);
        helper.assertTrue(cache.getCapability() != null, "the cache sees the open bottom");
*///?}
        source.toggleAutoOutput();
        helper.assertTrue(capability(level, source, Direction.UP) != null
                        && capability(level, source, Direction.DOWN) == null,
                "liquid auto-output closes the bottom capability only");
//? if >=1.21.1 {
        /*helper.assertTrue(cache.getCapability() == null, "the cache sees the closed bottom");
*///?}
        tick(source);
        helper.assertTrue(amount(upper) == 0 && amount(source) == 0 && amount(lower) == 500,
                "liquid still falls to the lower drum");
//? if >=1.21.1 {
        /*helper.assertTrue(cache.getCapability() != null, "the cache sees the bottom reopen when empty");
*///?}
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "tank_auto_output")
    public static void creativeTankAndAutoOutputDrumsTransferGasWithoutVoiding(GameTestHelper helper) {
        // Air flows downward: [CreativeTank(Air, auto)] -> [BronzeDrum(auto)] -> [EmptyBronzeDrum].
        var airCreative = placeCreativeTank(helper, new BlockPos(1, 3, 2), "Air");
        var airMiddle = placeDrum(helper, new BlockPos(1, 2, 2));
        var airBottom = placeDrum(helper, new BlockPos(1, 1, 2));
        airCreative.toggleAutoOutput();
        airMiddle.toggleAutoOutput();

        tick(airCreative);
        tick(airMiddle);
        helper.assertTrue(
                amount(airBottom) == airBottom.getTankCapacity(0),
                "auto-output middle drum must forward Air downward instead of voiding it back into the creative tank");

        // Hydrogen rises upward: [EmptyBronzeDrum] <- [BronzeDrum(auto)] <- [CreativeTank(Hydrogen, auto)].
        var h2Creative = placeCreativeTank(helper, new BlockPos(3, 1, 2), "Hydrogen");
        var h2Middle = placeDrum(helper, new BlockPos(3, 2, 2));
        var h2Top = placeDrum(helper, new BlockPos(3, 3, 2));
        h2Creative.toggleAutoOutput();
        h2Middle.toggleAutoOutput();

        tick(h2Creative);
        tick(h2Middle);
        helper.assertTrue(
                amount(h2Top) == h2Top.getTankCapacity(0),
                "auto-output middle drum must forward Hydrogen upward instead of voiding it back into the creative tank");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "tank_auto_output")
    public static void placedTanksResolveMeltdownCorrosionAndThermometerLikeOriginal(GameTestHelper helper) {
        var level = helper.getLevel();
        var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        var fire = net.minecraft.world.level.block.Blocks.FIRE;

        // 1. >= 1,000 mB vanilla lava turns a melting wooden barrel into a lava source and ignites neighbors.
        var lavaBarrelPos = helper.absolutePos(new BlockPos(1, 2, 1));
        level.setBlockAndUpdate(lavaBarrelPos.below(), stone);
        level.setBlockAndUpdate(lavaBarrelPos.north().below(), stone);
        level.setBlockAndUpdate(lavaBarrelPos.east().below(), stone);
        var lavaBarrel = placeTank(helper, lavaBarrelPos, "wood_barrel_treated");
        level.setBlockAndUpdate(
                lavaBarrelPos.east(), net.minecraft.world.level.block.Blocks.WHITE_CARPET.defaultBlockState());
        level.setBlockAndUpdate(lavaBarrelPos.west(), Mc.block(Mc.gregtechId("pipe_medium_steel")).defaultBlockState());
        helper.assertTrue(
                lavaBarrel.fill(FluidAmount.of(net.minecraft.world.level.material.Fluids.LAVA, 1000), EXECUTE) == 1000,
                "placed treated wood barrel must accept 1,000 mB lava");
        tick(lavaBarrel);
        var lavaState = level.getBlockState(lavaBarrelPos);
        helper.assertTrue(
                lavaState.is(net.minecraft.world.level.block.Blocks.LAVA) && lavaState.getFluidState().isSource(),
                "barrel melting with >= 1,000 mB lava must become a lava source");
        helper.assertTrue(
                level.getBlockState(lavaBarrelPos.north()).is(fire)
                        && level.getBlockState(lavaBarrelPos.east()).is(fire),
                "melting barrel must ignite adjacent air and carpet via PipeIgnition");
        helper.assertTrue(
                level.getBlockState(lavaBarrelPos.west()).is(Mc.block(Mc.gregtechId("pipe_medium_steel"))),
                "non-flammable GT pipe adjacent to melting barrel must not be replaced by fire");

        // 2. < 1,000 mB lava sets the melting vessel to fire instead of lava.
        var fireCanisterPos = helper.absolutePos(new BlockPos(4, 2, 1));
        level.setBlockAndUpdate(fireCanisterPos.below(), stone);
        level.setBlockAndUpdate(fireCanisterPos.north().below(), stone);
        var canister = placeTank(helper, fireCanisterPos, "plastic_canister");
        helper.assertTrue(
                canister.fill(FluidAmount.of(net.minecraft.world.level.material.Fluids.LAVA, 500), EXECUTE) == 500,
                "placed plastic canister must accept 500 mB lava");
        tick(canister);
        helper.assertTrue(
                level.getBlockState(fireCanisterPos).is(fire)
                        && level.getBlockState(fireCanisterPos.north()).is(fire),
                "barrel melting with < 1,000 mB lava must turn into fire and ignite neighbors");

        // 3. Unprotected acid dissolves a drum (tungstensteel is not acid-proof in GT6).
        var acidDrumPos = helper.absolutePos(new BlockPos(1, 2, 4));
        var acidDrum = placeTank(helper, acidDrumPos, "drum_tungsten_steel");
        var nitricAcid = GTFluids.amount("GenLiquid_NitricAcid", 100);
        helper.assertTrue(
                acidDrum.fill(nitricAcid, EXECUTE) == 100, "placed tungstensteel drum must accept nitric acid");
        tick(acidDrum);
        helper.assertTrue(
                acidDrum.isRemoved() && level.getBlockState(acidDrumPos).isAir(),
                "unprotected tungstensteel drum must dissolve when holding acid");

        // 4. Non-gas-proof barrel fizzes away gas without breaking.
        var gasBarrelPos = helper.absolutePos(new BlockPos(4, 2, 4));
        var gasBarrel = placeTank(helper, gasBarrelPos, "wood_barrel");
        helper.assertTrue(
                gasBarrel.fill(GTFluids.amount("Nitrogen", 200), EXECUTE) == 200,
                "placed wooden barrel must accept nitrogen before tick fizz");
        tick(gasBarrel);
        helper.assertTrue(
                !gasBarrel.isRemoved() && amount(gasBarrel) == 0,
                "unprotected wooden barrel must fizz gas without destroying itself");

        // 5. Thermometer reads stored fluid temperature on TankBlockEntity, and sealed drum blocks fill/drain.
        var hotDrumPos = helper.absolutePos(new BlockPos(2, 2, 4));
        var hotDrum = placeTank(helper, hotDrumPos, "drum_bronze");
        helper.assertTrue(
                hotDrum.fill(FluidAmount.of(net.minecraft.world.level.material.Fluids.LAVA, 1000), EXECUTE) == 1000,
                "bronze drum (1487 K) must hold 1300 K lava");
        tick(hotDrum);
        helper.assertTrue(!hotDrum.isRemoved() && amount(hotDrum) == 1000, "bronze drum must survive 1300 K lava");
        var messages = new java.util.ArrayList<String>();
        var player = new net.minecraft.server.level.ServerPlayer(
                level.getServer(), level, new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "thermo")
//? if >=1.21.1 {
                /*, net.minecraft.server.level.ClientInformation.createDefault()*/
//?}
        ) {
            @Override
            public void displayClientMessage(net.minecraft.network.chat.Component msg, boolean actionBar) {
                messages.add(msg.getString());
            }
        };
        var thermometer = new ItemStack(BuiltInRegistries.ITEM.get(Mc.gregtechId("thermometer")));
        var outcome = gregtech.content.item.behavior.BehaviorThermometer.useOn(level, hotDrumPos, player, thermometer);
        helper.assertTrue(
                outcome.acted() && messages.stream().anyMatch(m -> m.contains("1300")),
                "thermometer on lava-filled bronze drum must report 1300 K, got: " + messages);

        hotDrum.toggleSoftHammerState();
        helper.assertTrue(
                hotDrum.fill(FluidAmount.of(net.minecraft.world.level.material.Fluids.LAVA, 100), EXECUTE) == 0
                        && hotDrum.drain(100, EXECUTE).isEmpty(),
                "sealed drum must reject fill and drain");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "tank_auto_output", timeoutTicks = 40)
    public static void multiblockTankMeltdownUsesPipeIgnitionAndCorrodesShell(GameTestHelper helper) {
        var level = helper.getLevel();
        var centre = helper.absolutePos(new BlockPos(2, 2, 2));
        var valvePos = centre.north();
        var first = new gregtech.content.blockentity.machine.MultiblockTankControllerBlockEntity[] {
            placeWoodTank(helper, centre, valvePos)
        };
        var second = new gregtech.content.blockentity.machine.MultiblockTankControllerBlockEntity[1];
        var carpetPos = centre.east(2);
        var pipePos = centre.west(2);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(first[0].isStructureOk(), "first 3x3x3 wood tank must form"))
                .thenExecute(() -> {
                    // 1. Non-simple fluid fizzes away without breaking the formed tank.
                    var cfoam = GTFluids.amount("CFoam", 500);
                    helper.assertTrue(
                            first[0].fluidHandler().fill(cfoam, EXECUTE) == 500, "formed wood tank accepts CFoam");
                    first[0].tick();
                    helper.assertTrue(
                            !first[0].isRemoved() && first[0].fluidAmountForInspection() == 0,
                            "formed wood tank must fizz non-simple fluid without breaking");

                    // 2. Unprotected acid removes the valve and empties the tank.
                    var nitricAcid = GTFluids.amount("GenLiquid_NitricAcid", 500);
                    helper.assertTrue(
                            first[0].fluidHandler().fill(nitricAcid, EXECUTE) == 500, "formed wood tank accepts acid");
                    first[0].tick();
                    helper.assertTrue(
                            first[0].isRemoved() && level.getBlockState(valvePos).isAir(),
                            "unprotected wood multiblock tank must dissolve valve on acid");

                    // 3. Rebuild 3x3x3 wood tank for lava meltdown verification.
                    second[0] = placeWoodTank(helper, centre, valvePos);
                    // Keep flammable support outside the valve so fire at valvePos can always survive
                    // even when random shell burnout turns all adjacent wall cells into fire.
                    level.setBlockAndUpdate(
                            valvePos.north(), net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState());
                    level.setBlockAndUpdate(
                            carpetPos.below(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
                    level.setBlockAndUpdate(
                            carpetPos, net.minecraft.world.level.block.Blocks.WHITE_CARPET.defaultBlockState());
                    level.setBlockAndUpdate(pipePos, Mc.block(Mc.gregtechId("pipe_medium_steel")).defaultBlockState());
                })
                .thenWaitUntil(() -> helper.assertTrue(second[0].isStructureOk(), "rebuilt 3x3x3 wood tank must form"))
                .thenExecute(() -> {
                    helper.assertTrue(
                            second[0]
                                            .fluidHandler()
                                            .fill(
                                                    FluidAmount.of(
                                                            net.minecraft.world.level.material.Fluids.LAVA, 1000),
                                                    EXECUTE)
                                    == 1000,
                            "formed wood tank accepts 1,000 mB lava");
                    second[0].tick();
                    helper.assertTrue(
                            level.getBlockState(valvePos).is(net.minecraft.world.level.block.Blocks.FIRE)
                                    && level.getBlockState(centre).is(net.minecraft.world.level.block.Blocks.LAVA)
                                    && level.getBlockState(centre).getFluidState().isSource(),
                            "3x3x3 wood tank meltdown must turn valve to fire and centre to lava source");
                    helper.assertTrue(
                            level.getBlockState(carpetPos).is(net.minecraft.world.level.block.Blocks.FIRE),
                            "multiblock tank meltdown must ignite adjacent carpet via PipeIgnition");
                    helper.assertTrue(
                            level.getBlockState(pipePos).is(Mc.block(Mc.gregtechId("pipe_medium_steel"))),
                            "multiblock tank meltdown must not overwrite non-flammable GT pipe");
                })
                .thenSucceed();
    }

    private static gregtech.content.blockentity.machine.MultiblockTankControllerBlockEntity placeWoodTank(
            GameTestHelper helper, BlockPos centre, BlockPos valvePos) {
        var level = helper.getLevel();
        var wall = gregtech.content.multiblock.LargeMachineParts.block(18001);
        for (int dx = -1; dx <= 1; dx++)
            for (int dy = -1; dy <= 1; dy++)
                for (int dz = -1; dz <= 1; dz++) {
                    var cell = centre.offset(dx, dy, dz);
                    if (dx == 0 && dy == 0 && dz == 0) {
                        level.setBlockAndUpdate(cell, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                    } else if (cell.equals(valvePos)) {
                        level.setBlockAndUpdate(
                                cell,
                                Mc.block(Mc.gregtechId("wood_tank_main_valve"))
                                        .defaultBlockState()
                                        .setValue(
                                                net.minecraft.world.level.block.DirectionalBlock.FACING,
                                                Direction.NORTH));
                    } else {
                        level.setBlockAndUpdate(cell, wall.defaultBlockState());
                    }
                }
        var controller = (gregtech.content.blockentity.machine.MultiblockTankControllerBlockEntity)
                level.getBlockEntity(valvePos);
        helper.assertTrue(controller != null, "wood tank valve entity missing");
        return controller;
    }

    private static TankBlockEntity placeTank(GameTestHelper helper, BlockPos pos, String id) {
        helper.getLevel().setBlockAndUpdate(pos, Mc.block(Mc.gregtechId(id)).defaultBlockState());
        var tank = (TankBlockEntity) helper.getLevel().getBlockEntity(pos);
        helper.assertTrue(tank != null, "tank fixture for " + id);
        return tank;
    }

    private static CreativeFluidTankBlockEntity placeCreativeTank(
            GameTestHelper helper, BlockPos relative, String fluidName) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(relative);
        level.setBlockAndUpdate(pos, GTTanks.CREATIVE_FLUID_TANK.get().defaultBlockState());
        var tank = (CreativeFluidTankBlockEntity) level.getBlockEntity(pos);
        FluidAmount fluid = GTFluids.amount(fluidName, 1000);
        helper.assertTrue(tank != null && !fluid.isEmpty(), "creative tank fixture for " + fluidName);
        tank.setLockedFluid(fluid);
        return tank;
    }

    private static void tick(CreativeFluidTankBlockEntity tank) {
        var level = tank.getLevel();
        var state = tank.getBlockState();
        var block = (CreativeFluidTankBlock) state.getBlock();
        block.getTicker(level, state, GTBlockEntities.CREATIVE_FLUID_TANK.get())
                .tick(level, tank.getBlockPos(), state, tank);
    }

    private static TankBlockEntity placeDrum(GameTestHelper helper, BlockPos relative) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(relative);
        level.setBlockAndUpdate(pos, GTTanks.DRUM_BRONZE.get().defaultBlockState());
        return (TankBlockEntity) level.getBlockEntity(pos);
    }

    private static void fill(GameTestHelper helper, TankBlockEntity drum, String name, int amount) {
        FluidAmount fluid = GTFluids.amount(name, amount);
        helper.assertTrue(!fluid.isEmpty() && drum.fill(fluid, EXECUTE) == amount, "drum accepts " + name);
    }

    private static int amount(TankBlockEntity drum) {
        return drum.getFluidInTank(0).amountInt();
    }

    private static void tick(TankBlockEntity drum) {
        var level = drum.getLevel();
        var state = drum.getBlockState();
        var block = (TankBlock) state.getBlock();
        block.getTicker(level, state, GTBlockEntities.TANK.get()).tick(level, drum.getBlockPos(), state, drum);
    }

    private static GTFluidHandler capability(ServerLevel level, TankBlockEntity drum, Direction side) {
        return BlockCapabilities.fluidHandler(drum, side);
    }
}
