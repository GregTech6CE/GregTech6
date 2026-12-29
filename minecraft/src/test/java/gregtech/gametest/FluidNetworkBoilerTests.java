package gregtech.gametest;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.platform.Mc;
import gregtech.content.blockentity.machine.BoilerTankBlockEntity;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.Blocks;
import gregtech.content.registry.GTFluids;
import gregtech.content.transport.pipe.fluid.FluidPipeBlock;
import gregtech.engine.fluid.GTFluidHandler.FluidAction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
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
                            FluidAction.SIMULATE) == highPressureOutput, "the rear turbine inlet must accept the full batch");
            steam.setFluid(GTFluids.amount("Steam", capacity));
            helper.assertTrue(face == null || face.drain(1, FluidAction.SIMULATE).isEmpty(),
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
}
