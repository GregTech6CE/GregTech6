package gregtech.gametest;

import gregtech.content.block.RockBlock;
import gregtech.content.worldgen.GTRocksFeature;
import gregtech.content.worldgen.GTWorldgenBiomes;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** Verifies modern natural terrain ground recognition and wooded-biome classification against live vanilla tags. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class WorldgenIndicatorGroundTests {
    private static final String BATCH = "worldgen_indicator_ground";

    private WorldgenIndicatorGroundTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void rockGroundCoversModernTerrainBlocksAndRejectsFluidsAndWood(GameTestHelper helper) {
        List<Block> accepted = List.of(
                Blocks.GRASS_BLOCK,
                Blocks.DIRT,
                Blocks.COARSE_DIRT,
                Blocks.PODZOL,
                Blocks.ROOTED_DIRT,
                Blocks.MOSS_BLOCK,
                Blocks.MUD,
                Blocks.MUDDY_MANGROVE_ROOTS,
                Blocks.SAND,
                Blocks.RED_SAND,
                Blocks.GRAVEL,
                Blocks.CLAY,
                Blocks.TERRACOTTA,
                Blocks.ORANGE_TERRACOTTA,
                Blocks.WHITE_TERRACOTTA,
                Blocks.SANDSTONE,
                Blocks.RED_SANDSTONE,
                Blocks.STONE,
                Blocks.DEEPSLATE,
                Blocks.TUFF,
                Blocks.CALCITE,
                Blocks.DRIPSTONE_BLOCK,
                Blocks.SMOOTH_BASALT,
                Blocks.SNOW_BLOCK,
                Blocks.PACKED_ICE,
                Blocks.BLUE_ICE,
                Blocks.SCULK);
        for (Block block : accepted) {
            helper.assertTrue(
                    GTRocksFeature.rockGround(block.defaultBlockState()),
                    "Expected natural rockGround=true for " + block);
        }

        List<Block> rejected = List.of(
                Blocks.WATER,
                Blocks.LAVA,
                Blocks.FARMLAND,
                Blocks.OAK_LOG,
                Blocks.OAK_LEAVES,
                Blocks.OAK_PLANKS,
                Blocks.NETHER_WART_BLOCK,
                Blocks.WARPED_WART_BLOCK);
        for (Block block : rejected) {
            helper.assertFalse(
                    GTRocksFeature.rockGround(block.defaultBlockState()),
                    "Expected natural rockGround=false for " + block);
        }

        ServerLevel level = helper.getLevel();
        RandomSource rng = RandomSource.create(12345L);
        BlockPos terracottaPos = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos coarseDirtPos = helper.absolutePos(new BlockPos(3, 1, 1));
        level.setBlockAndUpdate(terracottaPos, Blocks.ORANGE_TERRACOTTA.defaultBlockState());
        level.setBlockAndUpdate(terracottaPos.above(), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(coarseDirtPos, Blocks.COARSE_DIRT.defaultBlockState());
        level.setBlockAndUpdate(coarseDirtPos.above(), Blocks.AIR.defaultBlockState());

        helper.assertTrue(
                GTRocksFeature.castRay(
                        level, terracottaPos.getX(), terracottaPos.getZ(), terracottaPos.getY() + 2, terracottaPos.getY(), rng),
                "Surface rock ray should place on orange terracotta");
        helper.assertTrue(
                level.getBlockState(terracottaPos.above()).getBlock() instanceof RockBlock,
                "Expected RockBlock above orange terracotta");

        helper.assertTrue(
                GTRocksFeature.castRay(
                        level, coarseDirtPos.getX(), coarseDirtPos.getZ(), coarseDirtPos.getY() + 2, coarseDirtPos.getY(), rng),
                "Surface rock ray should place on coarse dirt");
        helper.assertTrue(
                level.getBlockState(coarseDirtPos.above()).getBlock() instanceof RockBlock,
                "Expected RockBlock above coarse dirt");

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void woodedBiomeClassifierMatchesForestVariantsAndExcludesOpenBiomes(GameTestHelper helper) {
        var biomes = helper.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        var wooded = List.of(
                Biomes.FOREST,
                Biomes.FLOWER_FOREST,
                Biomes.BIRCH_FOREST,
                Biomes.OLD_GROWTH_BIRCH_FOREST,
                Biomes.DARK_FOREST,
                Biomes.GROVE,
                Biomes.TAIGA,
                Biomes.SNOWY_TAIGA,
                Biomes.OLD_GROWTH_PINE_TAIGA,
                Biomes.OLD_GROWTH_SPRUCE_TAIGA,
                Biomes.JUNGLE,
                Biomes.SPARSE_JUNGLE,
                Biomes.BAMBOO_JUNGLE,
                Biomes.WINDSWEPT_FOREST,
                Biomes.CHERRY_GROVE,
                Biomes.MANGROVE_SWAMP,
                Biomes.WOODED_BADLANDS);
        for (var key : wooded) {
            helper.assertTrue(
                    GTWorldgenBiomes.isWooded(biomes.getHolderOrThrow(key)),
                    "Expected isWooded=true for " + key.location());
        }

        var open = List.of(
                Biomes.PLAINS,
                Biomes.SUNFLOWER_PLAINS,
                Biomes.SNOWY_PLAINS,
                Biomes.DESERT,
                Biomes.SAVANNA,
                Biomes.BADLANDS,
                Biomes.STONY_PEAKS,
                Biomes.OCEAN,
                Biomes.NETHER_WASTES,
                Biomes.CRIMSON_FOREST,
                Biomes.WARPED_FOREST,
                Biomes.THE_END);
        for (var key : open) {
            helper.assertFalse(
                    GTWorldgenBiomes.isWooded(biomes.getHolderOrThrow(key)),
                    "Expected isWooded=false for " + key.location());
        }

        // Highland biomes and high-elevation columns lift the SMALL-vein upward cap, while lowland Plains/Desert stay capped.
        for (var key : List.of(Biomes.STONY_PEAKS, Biomes.JAGGED_PEAKS, Biomes.BADLANDS, Biomes.WINDSWEPT_HILLS)) {
            helper.assertTrue(
                    GTWorldgenBiomes.isHighland(biomes.getHolderOrThrow(key)),
                    "Expected isHighland=true for " + key.location());
            helper.assertTrue(
                    GTWorldgenBiomes.isWoodedOrHighland(biomes.getHolderOrThrow(key), 70, 63),
                    "Expected isWoodedOrHighland=true for " + key.location());
        }
        var plains = biomes.getHolderOrThrow(Biomes.PLAINS);
        helper.assertFalse(
                GTWorldgenBiomes.isWoodedOrHighland(plains, 72, 63),
                "Expected lowland Plains (Y=72) to keep SMALL upward cap");
        helper.assertTrue(
                GTWorldgenBiomes.isWoodedOrHighland(plains, 90, 63),
                "Expected high-elevation column (Y=90) to lift SMALL upward cap");

        helper.succeed();
    }
}
