package gregtech.gametest;

import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.SIMULATE;
import static gregtech.gametest.FluidNetworkTests.BATCH;
import static gregtech.gametest.FluidNetworkTests.amount;
import static gregtech.gametest.FluidNetworkTests.ingotMold;
import static gregtech.gametest.FluidNetworkTests.pipe;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.UP;
import static net.minecraft.core.Direction.WEST;

import gregtech.api.material.GTValues;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.platform.Mc;
import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.registry.GTFluids;
import net.minecraft.core.BlockPos;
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
public final class FluidNetworkCastingTests {
    private FluidNetworkCastingTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void protectedThaumiumCastingChargesExactlyOneIngot(GameTestHelper helper) {
        var inlet = pipe(helper, 1, "pipe_medium_tungsten_steel", UP, EAST);
        var outlet = pipe(helper, 2, "pipe_medium_tungsten_steel", WEST, EAST);
        var mold = ingotMold(helper, outlet.getBlockPos().east());
        var source = tungstenSteelDrum(helper, inlet.getBlockPos().above());
        source.toggleAutoOutput();
        var molten = GTFluids.amount("GenMolten_Thaumium", 1000);
        helper.runAfterDelay(3, () -> {
            var face = BlockCapabilities.fluidHandler(inlet, UP);
            helper.assertTrue(face.fill(molten.withAmount(143), EXECUTE) == 0,
                    "a short offer cannot complete the casting");
            helper.assertTrue(face.fill(molten, SIMULATE) == 144 && mold.getMoldContentAmount() == 0
                            && inlet.progressValue(null) == 0,
                    "simulating a whole ingot must not fill the mold or spend bandwidth");
            helper.assertTrue(source.fill(molten, EXECUTE) == 1000, "the protected drum accepts molten thaumium");
        });
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(amount(source) == 856 && mold.getMoldContentAmount() == GTValues.U,
                    "the drum must pay exactly one ingot");
            helper.assertTrue(inlet.progressValue(null) == 144 && outlet.progressValue(null) == 144,
                    "both protected pipes carry the full charge");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void unprotectedThaumiumCastingBreaksBeforeWithdrawal(GameTestHelper helper) {
        var inlet = pipe(helper, 1, "pipe_medium_tungsten_steel", UP, EAST);
        var outlet = pipe(helper, 2, "pipe_medium_steel", WEST, EAST);
        var mold = ingotMold(helper, outlet.getBlockPos().east());
        var source = tungstenSteelDrum(helper, inlet.getBlockPos().above());
        source.toggleAutoOutput();
        var molten = GTFluids.amount("GenMolten_Thaumium", 144);
        helper.runAfterDelay(3, () -> {
            var face = BlockCapabilities.fluidHandler(inlet, UP);
            helper.assertTrue(face.fill(molten.withAmount(143), EXECUTE) == 0 && !outlet.isRemoved(),
                    "an incomplete casting cannot start transit or destroy a pipe");
            helper.assertTrue(source.fill(molten, EXECUTE) == 144, "the drum holds exactly one ingot");
        });
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(!inlet.isRemoved() && outlet.isRemoved(), "only the unprotected pipe must break");
            helper.assertTrue(amount(source) == 144 && mold.getMoldContentAmount() == 0 && inlet.progressValue(null) == 0,
                    "a failed casting must not debit the source, credit the mold or report flow");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void moltenSteelBurnsOnlyTheFirstOverheatedPipeOnExecution(GameTestHelper helper) {
        var inlet = pipe(helper, 0, "pipe_medium_steel", EAST);
        var first = pipe(helper, 1, "pipe_medium_wood", WEST, EAST);
        var second = pipe(helper, 2, "pipe_medium_wood", WEST, EAST);
        var molten = GTFluids.amount("GenMolten_Steel", 100);
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(inlet.fill(molten, EXECUTE) == 0 && !first.isRemoved() && !second.isRemoved(),
                    "no demand means no overheating");
            var sink = tungstenSteelDrum(helper, second.getBlockPos().east());
            helper.assertTrue(inlet.fill(molten, SIMULATE) == 0 && !first.isRemoved() && !second.isRemoved(),
                    "a probe rejects the unsafe route without burning it");
            helper.assertTrue(inlet.fill(molten, EXECUTE) == 0 && amount(sink) == 0,
                    "a burned route cannot deliver or charge the caller");
            helper.assertTrue(!inlet.isRemoved() && first.isRemoved() && !second.isRemoved(),
                    "only the first overheated pipe in flow order must burn");
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void evenOneMillibucketOfAcidBreaksUnprotectedSteel(GameTestHelper helper) {
        var inlet = pipe(helper, 1, "pipe_medium_steel", WEST, EAST);
        var sink = drum(helper, inlet.getBlockPos().east(), "drum_tungsten");
        var acid = GTFluids.amount("GenLiquid_NitricAcid", 1);
        helper.runAfterDelay(3, () -> {
            var face = BlockCapabilities.fluidHandler(inlet, WEST);
            helper.assertTrue(face.fill(acid, SIMULATE) == 0 && !inlet.isRemoved(),
                    "simulating acid must not corrode the pipe");
            helper.assertTrue(face.fill(acid, EXECUTE) == 0 && inlet.isRemoved() && amount(sink) == 0,
                    "acid must destroy the pipe before charging even a partial leak");
            helper.succeed();
        });
    }

    private static TankBlockEntity tungstenSteelDrum(GameTestHelper helper, BlockPos pos) {
        return drum(helper, pos, "drum_tungsten_steel");
    }

    private static TankBlockEntity drum(GameTestHelper helper, BlockPos pos, String id) {
        var drum = BuiltInRegistries.BLOCK.get(Mc.id("gt6ce", id));
        helper.getLevel().setBlockAndUpdate(pos, drum.defaultBlockState());
        return (TankBlockEntity) helper.getLevel().getBlockEntity(pos);
    }
}
