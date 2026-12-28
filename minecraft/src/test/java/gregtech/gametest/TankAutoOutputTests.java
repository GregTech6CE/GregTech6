package gregtech.gametest;

import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.SIMULATE;

import gregtech.content.block.machine.CreativeFluidTankBlock;
import gregtech.content.block.machine.TankBlock;
import gregtech.content.blockentity.machine.CreativeFluidTankBlockEntity;
import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.cover.CoverStackData;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTTanks;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.bridge.platform.Mc;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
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
