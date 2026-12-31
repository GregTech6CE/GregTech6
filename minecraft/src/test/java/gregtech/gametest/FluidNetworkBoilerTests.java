package gregtech.gametest;

import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.SIMULATE;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.blockentity.machine.BoilerTankBlockEntity;
import gregtech.content.blockentity.machine.OriginalLargeBoilerControllerBlockEntity;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTMultiblocks;
import gregtech.content.transport.pipe.fluid.FluidPipeBlock;
import gregtech.content.transport.pipe.fluid.FluidPipeTickPhases;
import gregtech.engine.energy.BoilerRules;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.multiblock.MultiblockLayout;
import gregtech.engine.multiblock.tracking.StructurePlan;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class FluidNetworkBoilerTests {
    private FluidNetworkBoilerTests() {}

    @GameTest(template = "test_empty", batch = "network_fluid_pipes", timeoutTicks = 20)
    public static void boilerVentsBeforeCheckingPressureAndKeepsItsReserve(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 2));
        var sink = pos.above().east();
        level.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.get(Mc.id("gt6ce", "steam_boiler_bronze")).defaultBlockState());
        var turbine = BuiltInRegistries.BLOCK.get(Mc.id("gt6ce", "steam_turbine_steel")).defaultBlockState()
                .setValue(DirectionalBlock.FACING, Direction.EAST);
        level.setBlockAndUpdate(sink, turbine);
        level.setBlockAndUpdate(pos.above(), BuiltInRegistries.BLOCK.get(Mc.id("gt6ce", "pipe_medium_steel"))
                .defaultBlockState()
                .setValue(FluidPipeBlock.propFor(Direction.DOWN), true)
                .setValue(FluidPipeBlock.propFor(Direction.EAST), true));
        var boiler = (BoilerTankBlockEntity) level.getBlockEntity(pos);
        var steam = boiler.steamTank();
        long capacity = steam.capacity();
        long highPressureOutput = boiler.spec().steamOutput() * 2;

        helper.runAfterDelay(3, () -> {
            var face = BlockCapabilities.fluidHandler(boiler, Direction.UP);
            var target = BlockCapabilities.fluidHandler(level, sink, Direction.WEST);
            helper.assertTrue(target != null && target.fill(GTFluids.amount("Steam", highPressureOutput),
                            SIMULATE) == highPressureOutput, "the rear turbine inlet must accept the full batch");
            steam.setFluid(GTFluids.amount("Steam", capacity));
            helper.assertTrue(face == null || face.drain(1, SIMULATE).isEmpty()
                            && face.drain(GTFluids.amount("Steam", 1), EXECUTE).isEmpty(),
                    "an active boiler offer must not expose steam to arbitrary adjacent machines");
        });
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(level.getBlockEntity(pos) == boiler && steam.getAmount() == capacity - highPressureOutput
                            && BlockCapabilities.fluidHandler(level, sink, Direction.WEST).getFluidInTank(0).equals(GTFluids.amount("Steam", highPressureOutput)),
                    "a full bronze boiler must deliver twice its rating before the pressure check");
            steam.setFluid(GTFluids.amount("Steam", capacity / 2 + 17));
            level.setBlockAndUpdate(sink, Blocks.STONE.defaultBlockState());
        });
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(steam.getAmount() == capacity / 2 + 17,
                    "a blocked outlet leaves all offered steam inside the boiler");
            level.setBlockAndUpdate(sink, turbine);
        });
        helper.runAfterDelay(6, () -> {
            helper.assertTrue(steam.getAmount() == capacity / 2
                            && BlockCapabilities.fluidHandler(level, sink, Direction.WEST).getFluidInTank(0).equals(GTFluids.amount("Steam", 17)),
                    "a newly open outlet may only spend the excess above half pressure");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = "network_fluid_pipes")
    public static void detachedLargeBoilerRejectsSteamDrains(GameTestHelper helper) {
        var state = GTMultiblocks.findPart(17202).get().defaultBlockState();
        var boiler = new OriginalLargeBoilerControllerBlockEntity(BlockPos.ZERO, state);
        long capacity = boiler.variant().steamCapacity();
        primeSteam(helper, boiler, capacity);
        helper.assertTrue(boiler.getLevel() == null && boiler.steamAmount() == capacity, "full detached boiler");
        var steam = GTFluids.amount("Steam", 1);
        var port = boiler.portFluids(MultiblockLayout.Role.FLUID_OUTPUT);
        for (var outlet : List.of(boiler.directFluidHandler(), port)) {
            for (var action : List.of(SIMULATE, EXECUTE)) {
                helper.assertTrue(outlet.drain(1, action).isEmpty() && outlet.drain(steam, action).isEmpty(),
                        "both drain overloads must reject an unattached controller before checking its allowance");
            }
        }
        helper.assertTrue(boiler.steamAmount() == capacity, "neither outlet may consume steam");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "network_fluid_pipes", timeoutTicks = 100)
    public static void largeBoilerDrainsRespectHalfPressureAndOnlyCommitOnWithdrawal(GameTestHelper helper) {
        var level = helper.getLevel();
        var boiler = largeBoiler(helper);
        var pos = boiler.getBlockPos();
        long capacity = boiler.variant().steamCapacity();
        int rated = (int) boiler.variant().steamOutput();
        var request = GTFluids.amount("Steam", rated * 3);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(boiler.isStructureOk(), "the titanium boiler must form"))
                .thenExecute(() -> {
                    primeSteam(helper, boiler, capacity / 2 + 17);
                    var top = BlockCapabilities.fluidHandler(level, pos.west().above(2), Direction.UP);
                    var front = BlockCapabilities.fluidHandler(level, pos.above(), Direction.EAST);
                    var controller = BlockCapabilities.fluidHandler(boiler, Direction.EAST);
                    helper.assertTrue(top != null && front != null && controller != null,
                            "both steam openings and the controller must expose their fluid capabilities");
                    helper.assertTrue(top.drain(request, SIMULATE).equals(request.withAmount(17))
                                    && front.drain(Integer.MAX_VALUE, SIMULATE).equals(request.withAmount(17))
                                    && boiler.steamAmount() == capacity / 2 + 17,
                            "neither drain probe may expose the half-tank reserve or spend steam");
                    helper.assertTrue(front.drain(7, EXECUTE).equals(request.withAmount(7))
                                    && top.drain(request, EXECUTE).equals(request.withAmount(10))
                                    && controller.drain(Integer.MAX_VALUE, EXECUTE).isEmpty()
                                    && boiler.steamAmount() == capacity / 2,
                            "all three outlets must stop at the same half-tank reserve");
                })
                .thenIdle(1)
                .thenExecute(() -> {
                    var top = BlockCapabilities.fluidHandler(level, pos.west().above(2), Direction.UP);
                    var controller = BlockCapabilities.fluidHandler(boiler, Direction.EAST);
                    helper.assertTrue(top.drain(1, EXECUTE).isEmpty() && controller.drain(request, EXECUTE).isEmpty(),
                            "a fresh tick must not make the reserve drainable");
                    long threshold = capacity / 4 * 3;
                    primeSteam(helper, boiler, threshold);
                    var water = GTFluids.amount("Water", 1);
                    helper.assertTrue(controller.drain(water, EXECUTE).isEmpty()
                                    && controller.drain(Integer.MAX_VALUE, SIMULATE).amount() == rated
                                    && top.drain(request, SIMULATE).amount() == rated
                                    && boiler.steamAmount() == threshold,
                            "at exactly 75% both outlets see one rating; probes and wrong fluids spend nothing");
                    fuelOneConversion(helper, boiler);
                    OriginalLargeBoilerControllerBlockEntity.serverTick(level, pos, boiler.getBlockState(), boiler);
                    helper.assertTrue(boiler.steamAmount() == threshold + BoilerRules.STEAM_PER_WATER
                                    && top.drain(request, SIMULATE).amount() == 2 * rated
                                    && controller.drain(request.withAmount(50), EXECUTE).amount() == 50
                                    && top.drain(Integer.MAX_VALUE, EXECUTE).amount() == 2 * rated - 50
                                    && boiler.steamAmount() == threshold + BoilerRules.STEAM_PER_WATER - 2 * rated,
                            "probes before generation must not lock in the lower pressure tier");
                })
                .thenSucceed();
    }

    // GameTest callbacks run after level POST. Isolate this test so it can settle a same-tick offer explicitly.
    @GameTest(template = "test_empty", batch = "large_boiler_output", timeoutTicks = 100)
    public static void largeBoilerSharesOneTickAcrossPortsAndActiveOutlets(GameTestHelper helper) {
        var level = helper.getLevel();
        var boiler = largeBoiler(helper);
        var pos = boiler.getBlockPos();
        int rated = (int) boiler.variant().steamOutput();
        long initial = boiler.variant().steamCapacity() / 2 + 4L * rated;
        long withProduction = initial + BoilerRules.STEAM_PER_WATER;
        var pipe = FluidNetworkTests.pipe(helper, 4, "pipe_medium_steel", Direction.WEST, Direction.EAST);
        var sink = pipe.getBlockPos().east();
        var turbine = BuiltInRegistries.BLOCK.get(Mc.id("gt6ce", "steam_turbine_steel")).defaultBlockState()
                .setValue(DirectionalBlock.FACING, Direction.EAST);
        level.setBlockAndUpdate(sink, turbine);
        var receiver = BlockCapabilities.fluidHandler(level, sink, Direction.WEST);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(boiler.isStructureOk(), "the titanium boiler must form"))
                .thenExecute(() -> {
                    primeSteam(helper, boiler, initial);
                    var controller = BlockCapabilities.fluidHandler(boiler, Direction.EAST);
                    var top = BlockCapabilities.fluidHandler(level, pos.west().above(2), Direction.UP);
                    int fromTop = rated - 300 - 73;
                    helper.assertTrue(controller.drain(300, EXECUTE).amount() == 300
                                    && top.drain(GTFluids.amount("Steam", fromTop), EXECUTE).amount() == fromTop
                                    && top.drain(Integer.MAX_VALUE, SIMULATE).amount() == 73
                                    && boiler.steamAmount() == initial - rated + 73,
                            "withdrawals before the boiler tick must leave only 73 mB for active output");
                    fuelOneConversion(helper, boiler);
                    OriginalLargeBoilerControllerBlockEntity.serverTick(level, pos, boiler.getBlockState(), boiler);
                    var front = BlockCapabilities.fluidHandler(level, pos.above(), Direction.EAST);
                    helper.assertTrue(boiler.steamAmount() == withProduction - rated + 73
                                    && front.drain(Integer.MAX_VALUE, SIMULATE).amount() == 73,
                            "boiling must not replenish the output allowance or spend an unfulfilled offer");
                    helper.assertTrue(front.drain(30, EXECUTE).amount() == 30, "withdraw after the pipe offer");
                    FluidPipeTickPhases.end(level);
                    helper.assertTrue(receiver.getFluidInTank(0).equals(GTFluids.amount("Steam", 43))
                                    && boiler.steamAmount() == withProduction - rated
                                    && controller.drain(1, EXECUTE).isEmpty(),
                            "the network may spend only the 43 mB left after both withdrawals");
                })
                .thenIdle(1)
                .thenExecute(() -> {
                    // The real world tick routed a fresh pipe allowance. 43 mB alone cannot run this turbine.
                    long routed = pipe.spec().bandwidthPerTank();
                    var controller = BlockCapabilities.fluidHandler(boiler, Direction.EAST);
                    helper.assertTrue(receiver.getFluidInTank(0).amount() == 43 + routed
                                    && controller.drain(Integer.MAX_VALUE, SIMULATE).amount() == rated - routed,
                            "the next tick must renew the budget and charge the network's delivery");
                    // Keep the front pipe connected and put a direct receiver on the opposite opening.
                    var rear = pos.west(3).above();
                    level.setBlockAndUpdate(rear, turbine.setValue(DirectionalBlock.FACING, Direction.WEST));
                    var direct = BlockCapabilities.fluidHandler(level, rear, Direction.EAST);
                    OriginalLargeBoilerControllerBlockEntity.serverTick(level, pos, boiler.getBlockState(), boiler);
                    long delivered = direct.getFluidInTank(0).amount();
                    helper.assertTrue(delivered == direct.getTankCapacity(0) && delivered > 0
                                    && controller.drain(Integer.MAX_VALUE, EXECUTE).amount() == rated - routed - delivered,
                            "the controller can spend only what the pipe and direct turbine left");
                    FluidPipeTickPhases.end(level);
                    helper.assertTrue(receiver.getFluidInTank(0).amount() == 43 + routed
                                    && boiler.steamAmount() == withProduction - 2L * rated,
                            "the second offer cannot spend the same steam twice");
                })
                .thenSucceed();
    }

    private static OriginalLargeBoilerControllerBlockEntity largeBoiler(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(3, 1, 2));
        var controller = GTMultiblocks.findPart(17202).get().defaultBlockState();
        level.setBlockAndUpdate(pos, controller.setValue(HorizontalDirectionalBlock.FACING, Direction.EAST));
        var boiler = (OriginalLargeBoilerControllerBlockEntity) level.getBlockEntity(pos);
        var pattern = boiler.createStructureDefinition().compile(Direction.EAST);
        for (var cell : StructurePlan.minimum(pattern))
            level.setBlockAndUpdate(pos.offset(cell.offset()), cell.specification().block().defaultBlockState());
        return boiler;
    }

    private static void fuelOneConversion(GameTestHelper helper, OriginalLargeBoilerControllerBlockEntity boiler) {
        var controller = BlockCapabilities.fluidHandler(boiler, Direction.EAST);
        helper.assertTrue(controller.fill(GTFluids.amount("Water", 1), EXECUTE) == 1
                        && boiler.insertHeat(BoilerRules.HU_PER_WATER, false) == BoilerRules.HU_PER_WATER,
                "prime one real boiling cycle");
    }

    /** Use the normal storage codec to start at a known pressure without thousands of warm-up ticks. */
    private static void primeSteam(GameTestHelper helper, OriginalLargeBoilerControllerBlockEntity boiler, long amount) {
        var lookup = helper.getLevel().registryAccess();
        var saved = NbtCompat.saveWithoutMetadata(boiler, lookup);
        var tank = new FluidTankGT(boiler.variant().steamCapacity());
        tank.setFluid(GTFluids.amount("Steam", amount));
        var contents = new CompoundTag();
        NbtCompat.writeTank(tank, contents, lookup);
        saved.put("gt.steam", contents);
        NbtCompat.loadBlockEntity(boiler, saved, lookup);
    }
}
