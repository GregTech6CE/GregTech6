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
