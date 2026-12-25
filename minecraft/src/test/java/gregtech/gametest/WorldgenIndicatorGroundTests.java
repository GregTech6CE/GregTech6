package gregtech.gametest;

import com.mojang.brigadier.tree.ArgumentCommandNode;
import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.content.block.RockBlock;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import gregtech.content.worldgen.GTOreVeins.OreVein;
import gregtech.content.worldgen.GTRocksFeature;
import gregtech.content.worldgen.GTWorldgenBiomes;
import gregtech.content.worldgen.OreSourceCatalog;
import gregtech.content.worldgen.VeinTerrain;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.bridge.platform.Mc;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.synchronization.ArgumentTypeInfos;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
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

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void locateCommandsExposeVeinAndVeinOreOnBothEntrypoints(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var dispatcher = server.getCommands().getDispatcher();
        var gt6ceLocate = dispatcher.getRoot().getChild("gt6ce").getChild("worldgen").getChild("locate");
        var vanillaLocate = dispatcher.getRoot().getChild("locate").getChild("gt6ce");
        helper.assertTrue(gt6ceLocate != null, "Expected /gt6ce worldgen locate to be registered");
        helper.assertTrue(vanillaLocate != null, "Expected /locate gt6ce to be registered");

        var expectedKinds = Set.of("ore", "vein", "vein_ore", "bedrock_ore");
        for (var root : List.of(gt6ceLocate, vanillaLocate)) {
            var actualKinds = root.getChildren().stream()
                    .map(node -> node.getName())
                    .collect(Collectors.toSet());
            helper.assertTrue(
                    expectedKinds.equals(actualKinds),
                    "Expected locate kinds " + expectedKinds + " but got " + actualKinds);
            helper.assertTrue(
                    root.getChild("vein").getChild("vein_id") != null
                            && root.getChild("vein").getChild("vein_id").getChild("radius_chunks") != null,
                    "Expected vein <vein_id> [radius_chunks] nodes");
            helper.assertTrue(
                    root.getChild("vein_ore").getChild("material") != null
                            && root.getChild("vein_ore").getChild("material").getChild("radius_chunks") != null,
                    "Expected vein_ore <material> [radius_chunks] nodes");
        }

        // Verify custom vein_id argument type is registered for command-tree network synchronization.
        helper.assertTrue(
                BuiltInRegistries.COMMAND_ARGUMENT_TYPE.containsKey(Mc.gregtechId("vein_id")),
                "Expected gt6ce:vein_id argument type to be registered");
        var veinIdArgNode = (ArgumentCommandNode<?, ?>) vanillaLocate.getChild("vein").getChild("vein_id");
        helper.assertTrue(
                ArgumentTypeInfos.unpack(veinIdArgNode.getType()) != null,
                "Expected vein_id argument type to serialize via ArgumentTypeInfos");

        var source = server.createCommandSourceStack().withLevel(helper.getLevel());
        for (String command : List.of(
                "locate gt6ce vein coal",
                "locate gt6ce vein Coal",
                "locate gt6ce vein gt6ce:coal 128",
                "locate gt6ce vein GT6CE:Coal 128",
                "locate gt6ce vein Galena_Sphalerite",
                "gt6ce worldgen locate vein Coal",
                "gt6ce worldgen locate vein GT6CE:Coal 128",
                "gt6ce worldgen locate vein Galena_Sphalerite 64",
                "gt6ce worldgen locate vein_ore Galena 64",
                "locate gt6ce vein other:galena")) {
            var parsed = dispatcher.parse(command, source);
            helper.assertTrue(parsed.getExceptions().isEmpty(), "Expected valid syntax for: " + command);
            helper.assertTrue(parsed.getContext().getCommand() != null, "Expected executable command for: " + command);
        }

        var nether = server.getLevel(Level.NETHER);
        helper.assertTrue(nether != null, "Expected Nether dimension to be loaded for live locate test");
        var netherSource = server.createCommandSourceStack().withLevel(nether);
        var prefixedSuggestions = dispatcher
                .getCompletionSuggestions(dispatcher.parse("locate gt6ce vein GT6CE:", netherSource))
                .join()
                .getList()
                .stream()
                .map(s -> s.getText())
                .toList();
        helper.assertTrue(!prefixedSuggestions.isEmpty(), "Expected live Tab suggestions for GT6CE: prefix in Nether");
        helper.assertTrue(
                prefixedSuggestions.stream().allMatch(s -> s.startsWith("gt6ce:")),
                "Expected all GT6CE: suggestions to carry gt6ce: prefix, got " + prefixedSuggestions);
        helper.assertTrue(
                prefixedSuggestions.contains("gt6ce:nether_sulfur"),
                "Expected Nether suggestions to contain gt6ce:nether_sulfur, got " + prefixedSuggestions);

        try {
            int unknownNamespace = dispatcher.execute("locate gt6ce vein other:galena", source);
            helper.assertTrue(unknownNamespace == 0, "Unknown namespace vein query should return 0");
            int explicitMinecraftNamespace = dispatcher.execute("locate gt6ce vein minecraft:galena", source);
            helper.assertTrue(
                    explicitMinecraftNamespace == 0, "Explicit minecraft: namespace vein query should return 0");
        } catch (Exception ex) {
            helper.fail("Unexpected command syntax exception: " + ex.getMessage());
            return;
        }

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void preliminarySurfaceEstimatorCompilesCachesAndMatchesOverworldRouter(GameTestHelper helper) {
        var probe = new VeinTerrain.SurfaceProbe();

        // 1. Exact integer surface Y across step boundaries (minY, maxY, negative Y, non-multiples of cellHeight=8)
        //    plus zero / sub-threshold / empty-range fallback signaling (Integer.MIN_VALUE).
        int[] expectedHeights = {-64, -63, -57, -56, -1, 0, 23, 24, 25, 59, 64, 140, 318, 319};
        for (int targetY : expectedHeights) {
            int estimated =
                    VeinTerrain.estimatePreliminarySurfaceY(probe, linearTerrain(targetY), -64, 319, 8, 17, -29);
            helper.assertTrue(
                    estimated == targetY,
                    "Expected preliminary surface Y=" + targetY + ", got " + estimated);
        }
        helper.assertTrue(
                VeinTerrain.estimatePreliminarySurfaceY(probe, DensityFunctions.zero(), -64, 319, 8, 0, 0)
                        == Integer.MIN_VALUE,
                "Expected Integer.MIN_VALUE for zero density");
        helper.assertTrue(
                VeinTerrain.estimatePreliminarySurfaceY(
                                probe,
                                DensityFunctions.constant(VeinTerrain.PRELIMINARY_SURFACE_THRESHOLD),
                                -64,
                                319,
                                8,
                                0,
                                0)
                        == Integer.MIN_VALUE,
                "Expected Integer.MIN_VALUE at exact threshold");
        helper.assertTrue(
                VeinTerrain.estimatePreliminarySurfaceY(probe, linearTerrain(-65), -64, 319, 8, 0, 0)
                        == Integer.MIN_VALUE,
                "Expected Integer.MIN_VALUE when solid rock lies below minY");
        helper.assertTrue(
                VeinTerrain.estimatePreliminarySurfaceY(probe, linearTerrain(64), 100, 50, 8, 0, 0)
                        == Integer.MIN_VALUE,
                "Expected Integer.MIN_VALUE for empty height range");

        // 2. Shared FlatCache / Cache2D / HolderHolder DAG must evaluate the 2D leaf once per quart column.
        var evals = new AtomicInteger();
        DensityFunction raw2D = new DensityFunction.SimpleFunction() {
            @Override
            public double compute(FunctionContext context) {
                evals.incrementAndGet();
                return (context.blockX() & 31) * 0.05 + (context.blockZ() & 31) * 0.02;
            }

            @Override
            public double minValue() {
                return -2.0;
            }

            @Override
            public double maxValue() {
                return 2.0;
            }

            @Override
            public KeyDispatchDataCodec<? extends DensityFunction> codec() {
                return DensityFunctions.zero().codec();
            }
        };
        DensityFunction sharedFlat = DensityFunctions.flatCache(raw2D);
        DensityFunction branchA = DensityFunctions.flatCache(DensityFunctions.cache2d(sharedFlat));
        DensityFunction branchB =
                new DensityFunctions.HolderHolder(Holder.direct(DensityFunctions.cache2d(sharedFlat)));
        DensityFunction root = DensityFunctions.add(
                DensityFunctions.yClampedGradient(-64, 320, 1.5, -1.5), DensityFunctions.add(branchA, branchB));

        int y1 = VeinTerrain.estimatePreliminarySurfaceY(probe, root, -64, 319, 8, 13, 22);
        helper.assertTrue(evals.get() == 1, "Expected 1 shared 2D evaluation per column, got " + evals.get());
        evals.set(0);
        int y2 = VeinTerrain.estimatePreliminarySurfaceY(probe, root, -64, 319, 8, 15, 23);
        helper.assertTrue(y1 == y2, "Same 4x4 quart must produce identical surface Y");
        helper.assertTrue(evals.get() == 0, "Expected 0 re-evaluations in same quart, got " + evals.get());
        int y3 = VeinTerrain.estimatePreliminarySurfaceY(probe, root, -64, 319, 8, 16, 20);
        helper.assertTrue(evals.get() == 1, "Expected 1 evaluation on new quart column, got " + evals.get());
        helper.assertTrue(y3 >= -64 && y3 <= 319, "Expected valid surface Y on new quart column, got " + y3);

        // 3. Live Overworld NoiseRouter initialDensityWithoutJaggedness must match brute-force scan exactly.
        var registries = helper.getLevel().registryAccess();
        var overworldSettings = registries
                .registryOrThrow(Registries.NOISE_SETTINGS)
                .getHolderOrThrow(NoiseGeneratorSettings.OVERWORLD)
                .value();
        var randomState = RandomState.create(
                overworldSettings, registries.lookupOrThrow(Registries.NOISE), 0x5EED1234L);
        var initialDensity = randomState.router().initialDensityWithoutJaggedness();
        var noiseSettings = overworldSettings.noiseSettings();
        int minY = noiseSettings.minY();
        int maxY = minY + noiseSettings.height() - 1;
        int cellHeight = noiseSettings.getCellHeight();

        var owProbe = new VeinTerrain.SurfaceProbe();
        int[] xs = {-1024, -311, 0, 17, 256, 777, 1532, -2045};
        int[] zs = {-512, 89, 0, -29, 512, -913, 404, 1811};
        for (int i = 0; i < xs.length; i++) {
            int x = xs[i];
            int z = zs[i];
            int qx = QuartPos.toBlock(QuartPos.fromBlock(x));
            int qz = QuartPos.toBlock(QuartPos.fromBlock(z));
            int fastY = VeinTerrain.estimatePreliminarySurfaceY(owProbe, initialDensity, minY, maxY, cellHeight, x, z);
            int bruteY = Integer.MIN_VALUE;
            for (int y = maxY; y >= minY; y--) {
                if (initialDensity.compute(new DensityFunction.SinglePointContext(qx, y, qz))
                        > VeinTerrain.PRELIMINARY_SURFACE_THRESHOLD) {
                    bruteY = y;
                    break;
                }
            }
            helper.assertTrue(
                    fastY == bruteY,
                    "Overworld preliminary surface mismatch at (" + x + "," + z + "): fast=" + fastY + " brute="
                            + bruteY);
            helper.assertTrue(
                    fastY >= minY && fastY <= maxY,
                    "Expected realistic Overworld preliminary surface Y at (" + x + "," + z + "), got " + fastY);
        }

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void preliminarySurfaceFallbackSamplesAndCachesExactColumnCoordinates(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var registries = level.registryAccess();
        var overworldHolder = registries
                .registryOrThrow(Registries.NOISE_SETTINGS)
                .getHolderOrThrow(NoiseGeneratorSettings.OVERWORLD);
        var biomeSource = level.getChunkSource().getGenerator().getBiomeSource();

        var queriedColumns = new ArrayList<String>();
        var customGenerator = new NoiseBasedChunkGenerator(biomeSource, overworldHolder) {
            @Override
            public NoiseColumn getBaseColumn(
                    int x, int z, LevelHeightAccessor heightAccessor, RandomState randomState) {
                queriedColumns.add(x + "," + z);
                int topY = (x == -1 && z == 3) ? 56 : (x == -4 && z == 0) ? 55 : 60;
                int minY = -64;
                BlockState[] states = new BlockState[192];
                for (int i = 0; i < states.length; i++) {
                    int y = minY + i;
                    if (y <= topY) {
                        states[i] = Blocks.STONE.defaultBlockState();
                    } else if (x == -1 && z == 3 && y == topY + 1) {
                        states[i] = Blocks.SAND.defaultBlockState();
                    } else {
                        states[i] = Blocks.AIR.defaultBlockState();
                    }
                }
                return new NoiseColumn(minY, states);
            }
        };

        var densityEvals = new AtomicInteger();
        DensityFunction belowThreshold = new DensityFunction.SimpleFunction() {
            @Override
            public double compute(FunctionContext ctx) {
                densityEvals.incrementAndGet();
                return 0.0;
            }

            @Override
            public double minValue() {
                return 0.0;
            }

            @Override
            public double maxValue() {
                return 1.0;
            }

            @Override
            public KeyDispatchDataCodec<? extends DensityFunction> codec() {
                return DensityFunctions.zero().codec();
            }
        };

        // Use a dedicated HeightRange key to avoid colliding with other tests' column cache entries.
        var fallbackHeights = new HeightRange(-64, 125);
        var bandsNeg1_3 = VeinTerrain.resolveColumnRockBands(
                level, customGenerator, fallbackHeights, -1, 3, true, belowThreshold, -64, 125, 8);
        helper.assertTrue(
                bandsNeg1_3.size() == 1 && bandsNeg1_3.get(0).max() == 56,
                "Expected exact fallback top 56 at (-1,3), got " + bandsNeg1_3);
        helper.assertTrue(
                queriedColumns.equals(List.of("-1,3")),
                "Expected fallback getBaseColumn at exact (-1,3), got " + queriedColumns);
        int evalsAfterFirst = densityEvals.get();
        helper.assertTrue(evalsAfterFirst > 0, "Expected preliminary surface probe to run once for quart (-4,0)");

        // Re-querying (-1,3) with naturalIntrusionOnly=false must hit COLUMNS cache (including SAND at Y=57) without re-sampling.
        var allHostableNeg1_3 = VeinTerrain.resolveColumnRockBands(
                level, customGenerator, fallbackHeights, -1, 3, false, belowThreshold, -64, 125, 8);
        helper.assertTrue(
                allHostableNeg1_3.size() == 1 && allHostableNeg1_3.get(0).max() == 57,
                "Expected cached allHostable top 57 (including sand cap) at (-1,3), got " + allHostableNeg1_3);
        helper.assertTrue(
                queriedColumns.equals(List.of("-1,3")),
                "Expected cached (-1,3) column lookup without second getBaseColumn call, got " + queriedColumns);
        helper.assertTrue(
                densityEvals.get() == evalsAfterFirst,
                "Expected negative preliminary result for quart (-4,0) to stay cached");

        // Same 4x4 quart (-4,0) must fall back to exact (-4,0) without being polluted by (-1,3) or re-probing density.
        var bandsNeg4_0 = VeinTerrain.resolveColumnRockBands(
                level, customGenerator, fallbackHeights, -4, 0, true, belowThreshold, -64, 125, 8);
        helper.assertTrue(
                bandsNeg4_0.size() == 1 && bandsNeg4_0.get(0).max() == 55,
                "Expected exact fallback top 55 at (-4,0), got " + bandsNeg4_0);
        helper.assertTrue(
                queriedColumns.equals(List.of("-1,3", "-4,0")),
                "Expected fallback getBaseColumn at exact (-4,0), got " + queriedColumns);
        helper.assertTrue(
                densityEvals.get() == evalsAfterFirst,
                "Expected negative preliminary result for quart (-4,0) to stay cached");

        // Another coordinate (-2,1) in the same quart must also sample its own exact column.
        var bandsNeg2_1 = VeinTerrain.resolveColumnRockBands(
                level, customGenerator, fallbackHeights, -2, 1, true, belowThreshold, -64, 125, 8);
        helper.assertTrue(
                bandsNeg2_1.size() == 1 && bandsNeg2_1.get(0).max() == 60,
                "Expected exact fallback top 60 at (-2,1), got " + bandsNeg2_1);
        helper.assertTrue(
                queriedColumns.equals(List.of("-1,3", "-4,0", "-2,1")),
                "Expected fallback getBaseColumn at exact (-2,1), got " + queriedColumns);

        // When preliminary surface succeeds, same 4x4 quart shares fast estimate and never invokes getBaseColumn.
        queriedColumns.clear();
        DensityFunction aboveThreshold = DensityFunctions.yClampedGradient(-64, 125, 1.5, -1.5);
        var fastA = VeinTerrain.resolveColumnRockBands(
                level, customGenerator, fallbackHeights, 13, 22, true, aboveThreshold, -64, 125, 8);
        var fastB = VeinTerrain.resolveColumnRockBands(
                level, customGenerator, fallbackHeights, 15, 23, true, aboveThreshold, -64, 125, 8);
        helper.assertTrue(
                !fastA.isEmpty() && fastA.equals(fastB),
                "Expected same-quart preliminary surface hit to match across (13,22) and (15,23)");
        helper.assertTrue(
                queriedColumns.isEmpty(),
                "Expected 0 getBaseColumn calls when preliminary surface crosses threshold, got " + queriedColumns);

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void locateVeinAndVeinOreExecuteEndToEndInNether(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var nether = server.getLevel(Level.NETHER);
        helper.assertTrue(nether != null, "Expected Nether dimension to be loaded for live locate test");

        var dispatcher = server.getCommands().getDispatcher();
        var veinMessages = new CopyOnWriteArrayList<Component>();
        var veinOreMessages = new CopyOnWriteArrayList<Component>();
        var veinSource = capturingCommandSource(nether, veinMessages);
        var veinOreSource = capturingCommandSource(nether, veinOreMessages);

        try {
            int veinStart = dispatcher.execute("locate gt6ce vein GT6CE:Nether_Sulfur 128", veinSource);
            helper.assertTrue(veinStart == 1, "Expected uppercase/prefixed vein query to launch search");
        } catch (Exception ex) {
            helper.fail("Failed to execute live vein locate command: " + ex.getMessage());
            return;
        }

        var sulfur = GTMaterialRegistry.get("Sulfur").resolve();
        var activeNetherSulfurKeys = OreSourceCatalog.current().veins(OreVeinDeclaration.NETHER).stream()
                .filter(v -> v.allMaterials().stream().anyMatch(m -> m.resolve() == sulfur))
                .map(OreVein::name)
                .map(id -> "gt6ce.jei.vein." + id)
                .collect(Collectors.toSet());
        var validTiers = Set.of(
                "commands.gt6ce.worldgen.locate.tier.small",
                "commands.gt6ce.worldgen.locate.tier.medium",
                "commands.gt6ce.worldgen.locate.tier.large");

        var phase2Started = new AtomicBoolean(false);
        helper.succeedWhen(() -> {
            Component veinFinal = finalLocateMessage(veinMessages);
            if (veinFinal == null) {
                LockSupport.parkNanos(25_000_000L);
                helper.fail("Waiting for async vein locate result");
            }
            assertVeinLocateResult(
                    helper,
                    veinFinal,
                    "gt6ce.jei.vein.nether_sulfur",
                    Set.of("gt6ce.jei.vein.nether_sulfur"),
                    validTiers);

            if (phase2Started.compareAndSet(false, true)) {
                try {
                    int veinOreStart = dispatcher.execute("gt6ce worldgen locate vein_ore Sulfur 128", veinOreSource);
                    helper.assertTrue(veinOreStart == 1, "Expected vein_ore Sulfur query to launch search");
                } catch (Exception ex) {
                    helper.fail("Failed to execute live vein_ore locate command: " + ex.getMessage());
                }
            }

            Component veinOreFinal = finalLocateMessage(veinOreMessages);
            if (veinOreFinal == null) {
                LockSupport.parkNanos(25_000_000L);
                helper.fail("Waiting for async vein_ore locate result");
            }
            assertVeinLocateResult(helper, veinOreFinal, null, activeNetherSulfurKeys, validTiers);
        });
    }

    private static CommandSourceStack capturingCommandSource(ServerLevel level, List<Component> sink) {
        CommandSource collector = new CommandSource() {
            @Override
            public void sendSystemMessage(Component component) {
                sink.add(component);
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return false;
            }
        };
        return new CommandSourceStack(
                collector, new Vec3(0.5, 64.0, 0.5), Vec2.ZERO, level, 2, "locate_test", Component.empty(), level.getServer(), null);
    }

    private static Component finalLocateMessage(List<Component> messages) {
        for (var msg : messages) {
            if (msg.getContents() instanceof TranslatableContents tc
                    && "commands.gt6ce.worldgen.locate.searching".equals(tc.getKey())) {
                continue;
            }
            return msg;
        }
        return null;
    }

    private static void assertVeinLocateResult(
            GameTestHelper helper,
            Component message,
            String expectedHeadlineTargetKey,
            Set<String> allowedDetailVeinKeys,
            Set<String> validTiers) {
        helper.assertTrue(
                message.getContents() instanceof TranslatableContents,
                "Expected translatable locate result, got: " + message.getString());
        var headline = (TranslatableContents) message.getContents();
        helper.assertTrue(
                "commands.gt6ce.worldgen.locate.result".equals(headline.getKey()),
                "Expected locate result key, got: " + headline.getKey() + " (" + message.getString() + ")");
        if (expectedHeadlineTargetKey != null) {
            var targetArg = (Component) headline.getArgs()[0];
            helper.assertTrue(
                    targetArg.getContents() instanceof TranslatableContents tc
                            && expectedHeadlineTargetKey.equals(tc.getKey()),
                    "Expected headline target key " + expectedHeadlineTargetKey + ", got: " + targetArg);
        }
        helper.assertTrue(
                headline.getArgs()[2] instanceof Integer dist && dist >= 0,
                "Expected non-negative horizontal distance arg, got: " + headline.getArgs()[2]);

        helper.assertTrue(
                message.getSiblings().size() >= 2,
                "Expected newline and detail line siblings, got: " + message.getSiblings());
        var detail = (TranslatableContents) message.getSiblings().get(1).getContents();
        helper.assertTrue(
                "commands.gt6ce.worldgen.locate.detail.planned_vein".equals(detail.getKey()),
                "Expected planned_vein detail key, got: " + detail.getKey());
        var tierArg = (TranslatableContents) ((Component) detail.getArgs()[0]).getContents();
        helper.assertTrue(
                validTiers.contains(tierArg.getKey()),
                "Expected valid vein tier key, got: " + tierArg.getKey());
        var detailVeinArg = (TranslatableContents) ((Component) detail.getArgs()[1]).getContents();
        helper.assertTrue(
                allowedDetailVeinKeys.contains(detailVeinArg.getKey()),
                "Expected detail vein key in " + allowedDetailVeinKeys + ", got: " + detailVeinArg.getKey());
    }

    private static DensityFunction linearTerrain(int highestSolidY) {
        return new DensityFunction.SimpleFunction() {
            @Override
            public double compute(FunctionContext context) {
                return VeinTerrain.PRELIMINARY_SURFACE_THRESHOLD + 0.05 + (highestSolidY - context.blockY()) * 0.1;
            }

            @Override
            public double minValue() {
                return -100.0;
            }

            @Override
            public double maxValue() {
                return 100.0;
            }

            @Override
            public KeyDispatchDataCodec<? extends DensityFunction> codec() {
                return DensityFunctions.zero().codec();
            }
        };
    }
}
