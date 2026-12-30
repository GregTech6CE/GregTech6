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
    public static void manasteelCastingChargesTheDrumForTheSteelPipeLeak(GameTestHelper helper) {
        var inlet = pipe(helper, 1, "pipe_medium_steel", UP, EAST);
        var outlet = pipe(helper, 2, "pipe_medium_tungsten_steel", WEST, EAST);
        var mold = ingotMold(helper, outlet.getBlockPos().east());
        var pos = inlet.getBlockPos().above();
        var drum = BuiltInRegistries.BLOCK.get(Mc.id("gt6ce", "drum_tungsten_steel"));
        helper.getLevel().setBlockAndUpdate(pos, drum.defaultBlockState());
        var source = (TankBlockEntity) helper.getLevel().getBlockEntity(pos);
        source.toggleAutoOutput();
        var molten = GTFluids.amount("GenMolten_Manasteel", 1000);
        helper.runAfterDelay(3, () -> {
            var face = BlockCapabilities.fluidHandler(inlet, UP);
            helper.assertTrue(face.fill(molten.withAmount(147), EXECUTE) == 0,
                    "a short offer must not pay leakage without completing the casting");
            helper.assertTrue(face.fill(molten, SIMULATE) == 148 && mold.getMoldContentAmount() == 0
                            && inlet.progressValue(null) == 0,
                    "the simulated price includes 144 mB in the mold and 4 mB in the unprotected pipe");
            helper.assertTrue(source.fill(molten, EXECUTE) == 1000, "the protected drum accepts molten manasteel");
        });
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(amount(source) == 852 && mold.getMoldContentAmount() == GTValues.U,
                    "the drum must pay exactly one ingot plus the steel pipe's loss");
            helper.assertTrue(outlet.progressValue(null) == 144, "only the surviving metal reaches the protected pipe");
            helper.succeed();
        });
    }
}
