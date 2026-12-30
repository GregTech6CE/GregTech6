package gregtech.gametest;

import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.gametest.FluidNetworkTests.BATCH;
import static gregtech.gametest.FluidNetworkTests.pipe;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.WEST;

import gregtech.bridge.platform.Mc;
import gregtech.content.registry.GTFluids;
import gregtech.content.transport.pipe.fluid.FluidPipeBlock;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class FluidNetworkContactTests {
    private FluidNetworkContactTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void residualHeatHurtsInsideThinPipesAndOnTopOfFullPipes(GameTestHelper helper) {
        var level = helper.getLevel();
        var inlet = pipe(helper, 1, "pipe_medium_steel", WEST, EAST);
        var huge = pipe(helper, 2, "pipe_huge_steel", WEST, EAST);
        var quad = pipe(helper, 3, "pipe_quadruple_steel", WEST, EAST);
        var nine = pipe(helper, 4, "pipe_nonuple_steel", WEST, EAST);
        var drum = BuiltInRegistries.BLOCK.get(Mc.id("gt6ce", "drum_tungsten_steel"));
        level.setBlockAndUpdate(nine.getBlockPos().east(), drum.defaultBlockState());
        helper.runAfterDelay(3, () -> helper.assertTrue(
                inlet.fill(GTFluids.amount("GenMolten_Steel", 100), EXECUTE) == 100, "heat all four pipe walls"));
        helper.runAfterDelay(5, () -> {
            var pig = EntityType.PIG.create(level);
            float health = pig.getHealth();
            var state = inlet.getBlockState();
            var block = (FluidPipeBlock) state.getBlock();
            block.stepOn(level, inlet.getBlockPos(), state, pig);
            helper.assertTrue(pig.getHealth() == health, "thin pipes do not also damage in stepOn");
            block.entityInside(state, level, inlet.getBlockPos(), pig);
            helper.assertTrue(pig.getHealth() < health, "touching the empty thin pipe still burns");

            for (var full : java.util.List.of(huge, quad, nine)) {
                var walker = EntityType.PIG.create(level);
                var top = full.getBlockState();
                walker.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 100));
                top.getBlock().stepOn(level, full.getBlockPos(), top, walker);
                helper.assertTrue(walker.getHealth() == health, "fire resistance protects against pipe heat");
                walker.removeEffect(MobEffects.FIRE_RESISTANCE);
                top.getBlock().stepOn(level, full.getBlockPos(), top, walker);
                helper.assertTrue(walker.getHealth() < health, "stepping on the hot full pipe burns: " + top);
            }
            helper.succeed();
        });
    }
}
