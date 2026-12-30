package gregtech.gametest;

import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.gametest.FluidNetworkTests.BATCH;
import static gregtech.gametest.FluidNetworkTests.drum;
import static gregtech.gametest.FluidNetworkTests.pipe;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.UP;
import static net.minecraft.core.Direction.WEST;

import gregtech.bridge.platform.Mc;
import gregtech.content.block.machine.GTMachineBlockItem;
import gregtech.content.registry.GTFluids;
import gregtech.content.transport.pipe.fluid.FluidPipeBlock;
import gregtech.content.transport.pipe.fluid.FluidPipeBlockEntity;
import java.util.ArrayList;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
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
                helper.assertTrue(full.attachCover(UP, shutter()), "attach top cover");
                top.getBlock().stepOn(level, full.getBlockPos(), top, walker);
                helper.assertTrue(walker.getHealth() == health, "top cover insulates the hot walking surface");
                helper.assertTrue(full.attachCover(NORTH, full.removeCover(UP)), "move cover to the side");
                walker.tickCount = 3;
                top.getBlock().stepOn(level, full.getBlockPos(), top, walker);
                helper.assertTrue(walker.getHealth() < health, "an exposed top burns immediately: " + top);
            }
            helper.succeed();
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void insulationStopsContactNotTemperatureOrFlow(GameTestHelper helper) {
        var level = helper.getLevel();
        var aluminium = pipe(helper, 1, "pipe_medium_aluminium", WEST, EAST);
        var invar = pipe(helper, 2, "pipe_huge_invar", WEST, EAST);
        var steel = pipe(helper, 3, "pipe_medium_steel", WEST, EAST);
        drum(helper, steel.getBlockPos().east());
        helper.runAfterDelay(3, () -> helper.assertTrue(
                aluminium.fill(GTFluids.amount("Liquid_Oxygen", 100), EXECUTE) == 100, "deliver liquid oxygen"));
        helper.runAfterDelay(5, () -> {
            for (var pipe : java.util.List.of(aluminium, invar, steel)) {
                helper.assertTrue(pipe.temperatureK(null) == 87, "all three walls warm from 85 K at the same rate");
                checkWarning(helper, pipe, pipe == steel);
            }
            var pig = EntityType.PIG.create(level);
            float health = pig.getHealth();
            var state = aluminium.getBlockState();
            ((FluidPipeBlock) state.getBlock()).entityInside(state, level, aluminium.getBlockPos(), pig);
            var top = invar.getBlockState();
            top.getBlock().stepOn(level, invar.getBlockPos(), top, pig);
            helper.assertTrue(pig.getHealth() == health, "insulated thin and full pipes do not freeze on contact");

            var pos = steel.getBlockPos();
            var block = (FluidPipeBlock) steel.getBlockState().getBlock();
            helper.assertTrue(steel.attachCover(NORTH, shutter()), "attach north cover");
            var mob = EntityType.ZOMBIE.create(level);
            health = mob.getHealth();
            mob.setPos(pos.getX() + 0.5, pos.getY() + 0.4, pos.getZ() - 0.1);
            block.entityInside(steel.getBlockState(), level, pos, mob);
            helper.assertTrue(mob.getHealth() == health, "the covered side protects even a tall mob");
            mob.setPos(pos.getX() + 0.5, pos.getY() + 0.4, pos.getZ() + 1.1);
            block.entityInside(steel.getBlockState(), level, pos, mob);
            helper.assertTrue(mob.getHealth() < health, "the opposite side still freezes");
            helper.assertTrue(steel.temperatureK(null) == 87, "cover does not hide residual cold from sensors");
            helper.succeed();
        });
    }

    private static ItemStack shutter() {
        return new ItemStack(BuiltInRegistries.ITEM.get(Mc.id("gt6ce", "shutter_cover")));
    }

    private static void checkWarning(GameTestHelper helper, FluidPipeBlockEntity pipe, boolean expected) {
        var item = (GTMachineBlockItem) pipe.getBlockState().getBlock().asItem();
        var lines = new ArrayList<Component>();
        var level = helper.getLevel();
        item.appendTooltip(new ItemStack(item), level, level.registryAccess(), lines, TooltipFlag.NORMAL);
        var warnings = lines.stream()
                .filter(line -> line.getContents() instanceof TranslatableContents text
                        && text.getKey().equals("gt.lang.hazard.contact"))
                .toList();
        helper.assertTrue(warnings.size() == (expected ? 1 : 0), "contact warning for " + pipe.spec().id());
        if (expected) helper.assertTrue(
                TextColor.fromLegacyFormat(ChatFormatting.DARK_RED).equals(warnings.get(0).getStyle().getColor()),
                "the contact warning must be dark red");
    }
}
