package gregtech.gametest;

import gregtech.GregTechConfig;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockMatchTest;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class WorldRuleTests {
    @GameTest(template = "test_empty", batch = "world_rules", timeoutTicks = 20)
    public static void mixedOreFeatureKeepsEnabledTargets(GameTestHelper helper) {
        GregTechConfig.overrideDisableVanillaOresForTesting(true);
        try {
            verifyMixedOreFeature(helper);
        } finally {
            GregTechConfig.overrideDisableVanillaOresForTesting(null);
        }
        helper.succeed();
    }

    private static void verifyMixedOreFeature(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var stone = Blocks.STONE.defaultBlockState();
        var rule = new BlockMatchTest(Blocks.STONE);
        var disabled = OreConfiguration.target(rule, Blocks.IRON_ORE.defaultBlockState());
        var enabled = OreConfiguration.target(rule, Blocks.CALCITE.defaultBlockState());
        var config = new OreConfiguration(List.of(disabled, enabled), 1);
        var random = RandomSource.create(0);
        var generator = level.getChunkSource().getGenerator();
        var candidate = pos.mutable();
        helper.assertTrue(!OreFeature.canPlaceOre(stone, level::getBlockState, random, config, disabled, candidate)
                        && OreFeature.canPlaceOre(stone, level::getBlockState, random, config, enabled, candidate),
                "The shared ore placement check must reject only the disabled target");
        level.setBlockAndUpdate(pos, stone);
        Feature.SCATTERED_ORE.place(config, level, generator, RandomSource.create(0), pos);
        helper.assertTrue(level.getBlockState(pos).is(Blocks.CALCITE),
                "The first disabled target suppressed a valid fallback in the same feature");
        level.setBlockAndUpdate(pos, stone);
        var disabledOnly = new OreConfiguration(List.of(disabled), 1);
        helper.assertTrue(!Feature.SCATTERED_ORE.place(disabledOnly, level, generator, RandomSource.create(0), pos)
                        && level.getBlockState(pos).is(Blocks.STONE),
                "A feature containing only disabled outputs must leave the world unchanged");

        var hostBlocks = BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 2, 1));
        for (var host : hostBlocks) level.setBlockAndUpdate(host, stone);
        var vein = new OreConfiguration(List.of(disabled, enabled), 7);
        boolean placed = Feature.ORE.place(vein, level, generator, RandomSource.create(0), pos.above(2));
        boolean foundAllowed = false;
        for (var host : hostBlocks) {
            var state = level.getBlockState(host);
            helper.assertTrue(!state.is(Blocks.IRON_ORE), "Regular ore features must skip disabled targets");
            foundAllowed |= state.is(Blocks.CALCITE);
        }
        helper.assertTrue(placed && foundAllowed, "A mixed regular ore feature suppressed its enabled target");
    }
}
