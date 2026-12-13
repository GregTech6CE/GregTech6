package gregtech.content.worldgen;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.content.block.stone.StoneType;
import gregtech.content.material.MaterialTestFixture;
import gregtech.content.worldgen.GTOreVeins.Distribution;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import gregtech.content.worldgen.OreVeinLayout.HostMatch;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Equivalence and zero-false-negative regression tests for {@link StratumShape.ColumnScanner} and OBB pre-culling. */
class StratumShapeScannerTest {
    @BeforeAll
    static void initMaterials() {
        MaterialTestFixture.ensureInitialized();
    }

    @Test
    void columnScannerMatchesRibbonBitForBitAcrossAllFormsAndNegativeCoords() {
        var rng = new SplittableRandom(20261213L);
        var scanner = new StratumShape.ColumnScanner();
        int checkedVoxels = 0;
        int interiorVoxels = 0;

        for (var form : StratumShape.Form.values()) {
            for (int trial = 0; trial < 4; trial++) {
                double cx = rng.nextInt(-200, 200) + 0.5;
                double cy = rng.nextInt(-48, 64);
                double cz = rng.nextInt(-200, 200) + 0.5;
                double yaw = Math.toRadians(rng.nextInt(360));
                double l = rng.nextDouble(12.0, 28.0);
                double w = rng.nextDouble(5.0, 11.0);
                double h = rng.nextDouble(4.0, 9.0);
                double dip = (rng.nextDouble() * 2.0 - 1.0) * 0.34;
                double crossDip = (rng.nextDouble() * 2.0 - 1.0) * 0.14;
                var ribbon = StratumShape.Ribbon.of(
                        form,
                        cx,
                        cy,
                        cz,
                        Math.cos(yaw),
                        Math.sin(yaw),
                        l,
                        w,
                        h,
                        dip,
                        crossDip,
                        rng.nextLong(),
                        rng.nextLong());

                int loY = ribbon.minY() - 2;
                int hiY = ribbon.maxY() + 2;
                for (int x = ribbon.minBlockX() - 1; x <= ribbon.maxBlockX() + 1; x += 2) {
                    for (int z = ribbon.minBlockZ() - 1; z <= ribbon.maxBlockZ() + 1; z += 2) {
                        final int fx = x;
                        final int fz = z;
                        final int ftrial = trial;
                        boolean nonEmpty = scanner.reset(ribbon, x, z, loY, hiY);
                        for (int y = loY; y <= hiY; y++) {
                            final int fy = y;
                            double expectedDist = ribbon.normalizedDistance(x, y, z);
                            boolean expectedHit = expectedDist <= 1.0;
                            boolean actualHit = nonEmpty && scanner.contains(y);
                            assertEquals(
                                    expectedHit,
                                    actualHit,
                                    () -> form + " trial=" + ftrial + " mismatch at (" + fx + "," + fy + "," + fz
                                            + ") expectedDist=" + expectedDist + " colRange=[" + scanner.minY() + ".."
                                            + scanner.maxY() + "]");
                            if (expectedHit) {
                                interiorVoxels++;
                                double actualDist = scanner.normalizedDistance(y);
                                assertEquals(
                                        Double.doubleToLongBits(expectedDist),
                                        Double.doubleToLongBits(actualDist),
                                        () -> form + " normalizedDistance bit mismatch at (" + fx + "," + fy + "," + fz
                                                + "): expected=" + expectedDist + " actual=" + actualDist);
                            }
                            checkedVoxels++;
                        }
                        // Exercise descending and jump access on the same column to verify gy - 1 and jump plane loads.
                        if (nonEmpty) {
                            for (int y = scanner.maxY(); y >= scanner.minY(); y -= 3) {
                                final int fy = y;
                                assertEquals(
                                        ribbon.contains(x, y, z),
                                        scanner.contains(y),
                                        () -> form + " descending mismatch at (" + fx + "," + fy + "," + fz + ")");
                            }
                        }
                    }
                }
            }
        }
        assertTrue(checkedVoxels > 200_000, "Expected exhaustive voxel coverage, checked=" + checkedVoxels);
        assertTrue(interiorVoxels > 5_000, "Expected substantial interior voxel coverage, interior=" + interiorVoxels);
    }

    @Test
    void layerAndIntrusionFastPathsMatchOriginalVoxelByVoxel() {
        var scanner = new StratumShape.ColumnScanner();
        // 1. Whole-rock ore layer single-pass sampler vs Body.column(x, z).sample(y)
        var coal = GTOreVeins.OVERWORLD_VEINS.stream()
                .filter(v -> "coal".equals(v.name()))
                .findFirst()
                .orElseThrow();
        var layerCenter = new OreVeinLayout.Center(coal, -37, 53, 987654321L, true, OreVeinLayout.Scale.MEDIUM);
        var layerBody = layerCenter.body(new HeightRange(4, 92));
        assertNotNull(layerBody);
        int layerHits = 0;
        for (int x = layerBody.minBlockX(); x <= layerBody.maxBlockX(); x += 2) {
            for (int z = layerBody.minBlockZ(); z <= layerBody.maxBlockZ(); z += 2) {
                final int fx = x;
                final int fz = z;
                var col = layerBody.column(x, z);
                var core = layerBody.guaranteedCoreRole(x, z);
                boolean inRibbon = scanner.reset(layerBody.layerRibbon(), x, z, layerBody.minY(), layerBody.maxY());
                long colSeed = WorldgenRandom.at(layerCenter.seed(), x, z);
                for (int y = layerBody.minY(); y <= layerBody.maxY(); y++) {
                    final int fy = y;
                    var expected = col != null ? col.sample(y) : null;
                    var actual = layerBody.sampleLayer(y, colSeed, core, inRibbon, scanner);
                    assertEquals(expected, actual, () -> "Layer sample mismatch at (" + fx + "," + fy + "," + fz + ")");
                    if (expected != null) {
                        assertEquals(col.material(y, expected), layerBody.materialAt(colSeed, y, actual));
                        layerHits++;
                    }
                }
            }
        }
        assertTrue(layerHits > 100, "Expected whole-rock layer hits");

        // 2. Intrusive wall-rock halo fast path vs Body.containsIntrusion(x, y, z) across forms and shapes
        var hosts = List.of("Limestone", "Marble", "Kimberlite");
        var veinNames = List.of("iron", "tetrahedrite", "chromite", "diamond");
        int intrusionHits = 0;
        for (int i = 0; i < veinNames.size(); i++) {
            String veinName = veinNames.get(i);
            String host = hosts.get(i % hosts.size());
            var vein = GTOreVeins.OVERWORLD_VEINS.stream()
                    .filter(v -> veinName.equals(v.name()))
                    .findFirst()
                    .orElseThrow();
            var center = new OreVeinLayout.Center(vein, 19 - i * 31, -41 + i * 23, 11111L + i * 777L, true);
            var body = center.body(new HeightRange(-48, 32)).withHostMatch(HostMatch.INTRUSION, host, 3);
            int wrapR = body.intrusionWrapRadius();
            int wrapRSq = wrapR * wrapR;
            for (int x = body.minBlockX(); x <= body.maxBlockX(); x += 3) {
                for (int z = body.minBlockZ(); z <= body.maxBlockZ(); z += 3) {
                    final int fx = x;
                    final int fz = z;
                    boolean inRibbon = scanner.reset(body.hostRibbon(), x, z, body.haloMinY(), body.haloMaxY());
                    int dx = x - center.x();
                    int dz = z - center.z();
                    boolean inWrap = dx * dx + dz * dz <= wrapRSq;
                    for (int y = body.haloMinY(); y <= body.haloMaxY(); y += 2) {
                        final int fy = y;
                        boolean expected = body.containsIntrusion(x, y, z);
                        boolean actual = body.containsIntrusion(x, y, z, inRibbon, scanner, inWrap);
                        assertEquals(
                                expected,
                                actual,
                                () -> veinName + "/" + host + " intrusion mismatch at (" + fx + "," + fy + "," + fz
                                        + ")");
                        if (expected) intrusionHits++;
                    }
                }
            }
        }
        assertTrue(intrusionHits > 500, "Expected intrusion halo hits");
    }

    @Test
    void statelessHorizontalObbPreCullingHasZeroFalseNegativesAndDecouplesFromTerrainY() {
        long seed = 42424242L;
        var terrain = new HeightRange(-64, 128);
        var settings = OreVeinSettings.DEFAULTS;

        // 1. RockPocketLayout: verify horizontal orientation is independent of surfaceY and OBB never misses a chunk.
        var broadPockets = RockPocketLayout.centersInArea(seed, -192, -192, 191, 191);
        assertFalse(broadPockets.isEmpty());
        for (var center : broadPockets) {
            var lowBody = RockPocketLayout.fit(center, terrain, 24);
            var highBody = RockPocketLayout.fit(center, terrain, 112);
            if (lowBody != null && highBody != null) {
                assertEquals(lowBody.cos(), highBody.cos());
                assertEquals(lowBody.sin(), highBody.sin());
                assertEquals(lowBody.radius(), highBody.radius());
                assertEquals(lowBody.ribbon().halfWidth(), highBody.ribbon().halfWidth());
            }
        }
        for (int cx = -3; cx <= 3; cx++) {
            for (int cz = -3; cz <= 3; cz++) {
                int minX = cx << 4;
                int minZ = cz << 4;
                int maxX = minX + 15;
                int maxZ = minZ + 15;
                var chunkCenters = new HashSet<>(RockPocketLayout.centersInArea(seed, minX, minZ, maxX, maxZ));
                for (var center : broadPockets) {
                    var body = RockPocketLayout.fit(center, terrain, 84);
                    if (body != null && body.intersectsArea(minX, minZ, maxX, maxZ)) {
                        assertTrue(
                                RockPocketLayout.intersectsHorizontal(center, minX, minZ, maxX, maxZ),
                                () -> "RockPocket intersectsHorizontal false negative for " + center);
                        assertTrue(
                                chunkCenters.contains(center),
                                () -> "RockPocket centersInArea missed touching center " + center);
                    }
                }
            }
        }

        // 2. OreVeinLayout: verify horizontal orientation/eccentricity is independent of rock bands and OBB never
        // misses.
        var veins = GTOreVeins.OVERWORLD_VEINS;
        var broadVeins = OreVeinLayout.stratifiedCentersInArea(
                seed, OreVeinDeclaration.OVERWORLD, veins, settings, -192, -192, 191, 191);
        assertFalse(broadVeins.isEmpty());
        for (int i = 0; i < Math.min(40, broadVeins.size()); i++) {
            var center = broadVeins.get(i);
            String host = center.vein().isLayer() ? null : OreVeinLayout.chooseHostRock(center);
            int halo = host != null ? settings.intrusionHaloThickness() : 0;
            var match = halo > 0 ? HostMatch.INTRUSION : HostMatch.UNRESTRICTED;
            var range = center.vein()
                    .heights(OreVeinDeclaration.OVERWORLD, settings)
                    .intersect(terrain);
            var lowBody = center.fit(
                    center.x(), center.z(), range, List.of(new HeightRange(-64, 30)), 30, false, match, host, halo);
            var highBody = center.fit(
                    center.x(), center.z(), range, List.of(new HeightRange(-64, 110)), 110, false, match, host, halo);
            if (lowBody != null && highBody != null) {
                assertEquals(lowBody.cos(), highBody.cos());
                assertEquals(lowBody.sin(), highBody.sin());
                assertEquals(lowBody.haloEccX(), highBody.haloEccX());
                assertEquals(lowBody.haloEccZ(), highBody.haloEccZ());
            }
        }
        var fullBand = List.of(new HeightRange(-64, 110));
        var settingVariants = List.of(
                settings,
                new OreVeinSettings(false, 0, OreVeinSettings.DEFAULT_SPACING_SCALE),
                new OreVeinSettings(true, OreVeinSettings.MAX_INTRUSION_HALO, OreVeinSettings.DEFAULT_SPACING_SCALE));
        for (var variant : settingVariants) {
            var variantBroad = OreVeinLayout.stratifiedCentersInArea(
                    seed, OreVeinDeclaration.OVERWORLD, veins, variant, -192, -192, 191, 191);
            for (int cx = -2; cx <= 2; cx++) {
                for (int cz = -2; cz <= 2; cz++) {
                    int minX = cx << 4;
                    int minZ = cz << 4;
                    int maxX = minX + 15;
                    int maxZ = minZ + 15;
                    var chunkCenters = new HashSet<>(OreVeinLayout.stratifiedCentersInArea(
                            seed, OreVeinDeclaration.OVERWORLD, veins, variant, minX, minZ, maxX, maxZ));
                    for (var center : variantBroad) {
                        String host = center.vein().isLayer() || !variant.hostMatchingEnabled()
                                ? null
                                : OreVeinLayout.chooseHostRock(center);
                        int halo = host != null ? variant.intrusionHaloThickness() : 0;
                        var match = halo > 0 ? HostMatch.INTRUSION : HostMatch.UNRESTRICTED;
                        var range = center.vein()
                                .heights(OreVeinDeclaration.OVERWORLD, variant)
                                .intersect(terrain);
                        var body = center.fit(
                                center.x(),
                                center.z(),
                                range,
                                fullBand,
                                110,
                                false,
                                match,
                                host,
                                halo,
                                center.vein().isLayer()
                                        ? variant.layerSpec(
                                                OreVeinDeclaration.OVERWORLD,
                                                center.vein().name())
                                        : null);
                        if (body != null && body.intersectsArea(minX, minZ, maxX, maxZ)) {
                            assertTrue(
                                    OreVeinLayout.intersectsHorizontal(center, variant, minX, minZ, maxX, maxZ),
                                    () -> "OreVein intersectsHorizontal false negative for " + center);
                            assertTrue(
                                    chunkCenters.contains(center),
                                    () -> "OreVein stratifiedCentersInArea missed touching center " + center);
                        }
                    }
                }
            }
        }
    }

    @Test
    void stratumSpecClampsOversizedDatapackDimensionsConsistently() {
        var oversizedEntry = new WorldgenDatapackConfig.StratumEntry(
                "limestone",
                "LIMESTONE",
                StratumShape.Form.SLAB,
                32,
                -12,
                88,
                Distribution.TRIANGLE,
                42,
                1024,
                10,
                256,
                5,
                99);
        assertEquals(42, oversizedEntry.minHalfLength());
        assertEquals(72, oversizedEntry.maxHalfLength());
        assertEquals(10, oversizedEntry.minHalfWidth());
        assertEquals(32, oversizedEntry.maxHalfWidth());
        assertEquals(5, oversizedEntry.minHalfHeight());
        assertEquals(18, oversizedEntry.maxHalfHeight());

        var directSpec = new RockPocketLayout.Spec(
                "limestone",
                StoneType.LIMESTONE,
                RockPocketLayout.Form.SLAB,
                16,
                -12,
                88,
                Distribution.TRIANGLE,
                42,
                1024,
                10,
                16,
                5,
                99);
        assertEquals(32, directSpec.spacing());
        assertEquals(72, directSpec.maxHalfLength());
        assertEquals(16, directSpec.maxHalfWidth());
        assertEquals(18, directSpec.maxHalfHeight());

        var reversedEntry = new WorldgenDatapackConfig.StratumEntry(
                "slate", "SLATE", StratumShape.Form.BAND, 999, 88, -12, Distribution.UNIFORM, 2, 1, 1, 0, 0, -5);
        assertEquals(512, reversedEntry.spacing());
        assertEquals(88, reversedEntry.maxY());
        assertEquals(8, reversedEntry.minHalfLength());
        assertEquals(8, reversedEntry.maxHalfLength());
        assertEquals(4, reversedEntry.minHalfWidth());
        assertEquals(4, reversedEntry.maxHalfWidth());
        assertEquals(2, reversedEntry.minHalfHeight());
        assertEquals(2, reversedEntry.maxHalfHeight());

        var reversedSpec = new RockPocketLayout.Spec(
                "slate",
                StoneType.SLATE,
                RockPocketLayout.Form.BAND,
                999,
                88,
                -12,
                Distribution.UNIFORM,
                100,
                50,
                40,
                10,
                25,
                3);
        assertEquals(512, reversedSpec.spacing());
        assertEquals(88, reversedSpec.maxY());
        assertEquals(72, reversedSpec.minHalfLength());
        assertEquals(72, reversedSpec.maxHalfLength());
        assertEquals(32, reversedSpec.minHalfWidth());
        assertEquals(32, reversedSpec.maxHalfWidth());
        assertEquals(18, reversedSpec.minHalfHeight());
        assertEquals(18, reversedSpec.maxHalfHeight());

        String json = """
                {
                  "shallow_percent": 100,
                  "deep_percent": 100,
                  "strata": [
                    {
                      "id": "limestone",
                      "stone": "LIMESTONE",
                      "form": "SLAB",
                      "spacing": 32,
                      "min_y": -12,
                      "max_y": 88,
                      "distribution": "TRIANGLE",
                      "half_length": [42, 1024],
                      "half_width": [10, 16],
                      "half_height": [5, 8]
                    }
                  ]
                }
                """;
        var warnings = new java.util.ArrayList<String>();
        var cfg = WorldgenDatapackConfig.merge(
                Map.of(WorldgenDatapackConfig.ROCK_STRATA_DOC, json), List.of(), warnings::add);
        assertTrue(warnings.isEmpty(), () -> "Unexpected warnings: " + warnings);
        var loadedSpec = cfg.strata().specs().get(0);
        assertEquals(42, loadedSpec.minHalfLength());
        assertEquals(72, loadedSpec.maxHalfLength());
        assertEquals(10, loadedSpec.minHalfWidth());
        assertEquals(16, loadedSpec.maxHalfWidth());

        long seed = 42424242L;
        var terrain = new HeightRange(-64, 128);
        var chunkCenters = new HashSet<>(RockPocketLayout.centersInArea(seed, cfg.strata(), 0, 0, 15, 15));
        var broadCenters = RockPocketLayout.centersInArea(seed, cfg.strata(), -160, -160, 175, 175);
        int touching = 0;
        for (var center : broadCenters) {
            var body = RockPocketLayout.fit(center, terrain, 96);
            if (body != null && body.intersectsArea(0, 0, 15, 15)) {
                touching++;
                assertTrue(
                        chunkCenters.contains(center),
                        () -> "Clamped spec centersInArea missed touching pocket " + center);
            }
        }
        assertTrue(touching > 0, "Expected at least one touching clamped pocket in chunk (0,0)");
    }
}
