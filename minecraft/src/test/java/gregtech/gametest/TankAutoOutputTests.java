package gregtech.gametest;

import static gregtech.engine.fluid.FluidCompat.EXECUTE;
import static gregtech.engine.fluid.FluidCompat.SIMULATE;

import gregtech.content.block.machine.TankBlock;
import gregtech.content.blockentity.SapBagBlockEntity;
import gregtech.content.blockentity.energy.ReactorCoreBlockEntity;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.cover.CoverStackData;
import gregtech.content.cover.CoverUtilityBehaviors;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTTanks;
import gregtech.engine.machine.MachineAutoIO;
import gregtech.platform.Mc;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class TankAutoOutputTests {
    private TankAutoOutputTests() {}

    @GameTest(template = "test_empty", batch = "tank_auto_output")
    public static void reactorKeepsFluidWhenReceiverIsReplacedDuringSimulation(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.get(Mc.gregtechId("reactor_core")).defaultBlockState());
        var reactor = (ReactorCoreBlockEntity) level.getBlockEntity(pos);
        var target = pos.relative(reactor.outputSide());
        var oldBag = placeReplacingBag(level, target, SIMULATE);
        reactor.output.setFluid(new FluidStack(Fluids.WATER, 100));

        reactor.pushFluids();
        var newBag = (SapBagBlockEntity) level.getBlockEntity(target);
        helper.assertTrue(oldBag.isRemoved() && newBag != null && newBag != oldBag, "simulation replaces the bag");
        helper.assertTrue(oldBag.tank().isEmpty() && newBag.tank().isEmpty() && reactor.output.getAmount() == 100,
                "neither bag receives the simulated offer and the reactor keeps it");
        reactor.pushFluids();
        helper.assertTrue(reactor.output.isEmpty() && newBag.tank().getAmount() == 100,
                "the next push selects the new bag and pays exactly its receipt");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "tank_auto_output")
    public static void machineKeepsLaterOutputsWhenFirstOfferReplacesReceiver(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.get(Mc.gregtechId("centrifuge_bronze")).defaultBlockState());
        var machine = (BasicMachineBlockEntity) level.getBlockEntity(pos);
        var side = machine.faceConfig().fluidAutoOutput();
        var target = pos.relative(machine.autoIORelativeToAbsolute(side));
        var oldBag = placeReplacingBag(level, target, EXECUTE);
        var outputs = machine.getTanksOutput();
        outputs[0].setFluid(new FluidStack(Fluids.WATER, 30));
        outputs[1].setFluid(new FluidStack(Fluids.LAVA, 70));

        new MachineAutoIO(machine).outputFluids(level, pos, side);
        var newBag = (SapBagBlockEntity) level.getBlockEntity(target);
        helper.assertTrue(oldBag.isRemoved() && newBag != null && newBag != oldBag, "the first offer replaces the bag");
        helper.assertTrue(outputs[0].getAmount() == 30 && outputs[1].getAmount() == 70
                        && oldBag.tank().isEmpty() && newBag.tank().isEmpty(),
                "both offers remain in their original output tanks");
        helper.succeed();
    }

    private static SapBagBlockEntity placeReplacingBag(ServerLevel level, BlockPos pos, IFluidHandler.FluidAction replaceOn) {
        var state = BuiltInRegistries.BLOCK.get(Mc.gregtechId("sap_bag")).defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        var bag = new SapBagBlockEntity(pos, state) {
            @Override public int fill(FluidStack stack, FluidAction action) {
                if (!isRemoved() && action == replaceOn) {
                    level.removeBlock(pos, false);
                    level.setBlockAndUpdate(pos, state);
                    return action.simulate() ? stack.getAmount() : 0;
                }
                return super.fill(stack, action);
            }
        };
        level.removeBlockEntity(pos);
        level.setBlockEntity(bag);
        return bag;
    }

    @GameTest(template = "test_empty", batch = "tank_auto_output")
    public static void twoAutoOutputDrumsTransferGasWithoutReturningIt(GameTestHelper helper) {
        assertPairTransfer(helper, "Steam", new BlockPos(1, 1, 2), Direction.UP, 125);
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
        var probe = GTFluids.stack(gas, 50);
        for (var side : new Direction[] {Direction.UP, Direction.DOWN}) {
            var port = capability(level, source, side);
            helper.assertTrue(port != null && port.fill(probe, SIMULATE) == 50
                            && port.drain(50, SIMULATE).getAmount() == 50,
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
        fill(helper, source, "Steam", 500);
        fill(helper, upper, "Steam", capacity - 100);
        fill(helper, lower, "Steam", capacity - 200);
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
        fill(helper, source, "Steam", 500);
        fill(helper, receiver, "Steam", 125);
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
*///?} else {
        var cachedBottom = source.getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.DOWN);
        var cachedTop = source.getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.UP);
        helper.assertTrue(cachedBottom.isPresent() && cachedTop.isPresent(), "both ports start open");
//?}
        IFluidHandler oldBottom = capability(level, source, Direction.DOWN);
        source.toggleAutoOutput();
        helper.assertTrue(capability(level, source, Direction.UP) != null
                        && capability(level, source, Direction.DOWN) == null,
                "liquid auto-output closes the bottom capability only");
//? if >=1.21.1 {
        /*helper.assertTrue(cache.getCapability() == null, "the cache sees the closed bottom");
*///?} else {
        helper.assertTrue(!cachedBottom.isPresent() && cachedTop.isPresent(), "only the changed port was invalidated");
//?}
        helper.assertTrue(oldBottom.drain(1, EXECUTE).isEmpty(), "a resolved handler honors the current mask");

        var shutter = new ItemStack(BuiltInRegistries.ITEM.get(Mc.gregtechId("shutter_cover")));
        CoverStackData.putBoolean(shutter, "gt.cover.inverted", true);
        helper.assertTrue(source.attachCover(Direction.DOWN, shutter), "the source accepts an outlet shutter");
        tick(source);
        helper.assertTrue(amount(source) == 500 && amount(lower) == 0, "the source shutter stops automatic output");
        source.removeCover(Direction.DOWN);

        var filter = new ItemStack(BuiltInRegistries.ITEM.get(Mc.gregtechId("fluid_filter")));
        helper.assertTrue(CoverUtilityBehaviors.setFluidFilter(filter, new FluidStack(Fluids.LAVA, 1), level.registryAccess())
                        && source.attachCover(Direction.DOWN, filter),
                "the source accepts an outlet filter");
        tick(source);
        helper.assertTrue(amount(source) == 500 && amount(lower) == 0, "the source filter stops an unmatched fluid");
        source.removeCover(Direction.DOWN);
        tick(source);
        helper.assertTrue(amount(upper) == 0 && amount(source) == 0 && amount(lower) == 500,
                "liquid still falls to the lower drum");
//? if >=1.21.1 {
        /*helper.assertTrue(cache.getCapability() != null, "the cache sees the bottom reopen when empty");
*///?} else {
        helper.assertTrue(capability(level, source, Direction.DOWN) != null && !cachedBottom.isPresent(),
                "a fresh lookup sees the reopened bottom");
//?}
        helper.succeed();
    }

    private static TankBlockEntity placeDrum(GameTestHelper helper, BlockPos relative) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(relative);
        level.setBlockAndUpdate(pos, GTTanks.DRUM_BRONZE.get().defaultBlockState());
        return (TankBlockEntity) level.getBlockEntity(pos);
    }

    private static void fill(GameTestHelper helper, TankBlockEntity drum, String name, int amount) {
        FluidStack fluid = GTFluids.stack(name, amount);
        helper.assertTrue(fluid != null && drum.fill(fluid, EXECUTE) == amount, "drum accepts " + name);
    }

    private static int amount(TankBlockEntity drum) {
        return drum.getFluidInTank(0).getAmount();
    }

    private static void tick(TankBlockEntity drum) {
        var level = drum.getLevel();
        var state = drum.getBlockState();
        var block = (TankBlock) state.getBlock();
        block.getTicker(level, state, GTBlockEntities.TANK.get()).tick(level, drum.getBlockPos(), state, drum);
    }

    private static IFluidHandler capability(ServerLevel level, TankBlockEntity drum, Direction side) {
//? if >=1.21.1 {
        /*return level.getCapability(Capabilities.FluidHandler.BLOCK, drum.getBlockPos(), side);
*///?} else {
        return drum.getCapability(ForgeCapabilities.FLUID_HANDLER, side).orElse(null);
//?}
    }
}
