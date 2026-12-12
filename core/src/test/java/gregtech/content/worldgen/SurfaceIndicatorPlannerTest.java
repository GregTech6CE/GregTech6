package gregtech.content.worldgen;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

import gregtech.api.addon.worldgen.HeightCoordinates;
import gregtech.api.material.GTMaterial;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import gregtech.content.worldgen.GTOreVeins.OreVein;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Per-function unit tests for {@link SurfaceIndicatorSettings}, {@link BedrockIndicatorPlanner}, and {@link VeinIndicatorPlanner}. */
class SurfaceIndicatorPlannerTest {
    private static final GTMaterial DUMMY_MATERIAL = mock(GTMaterial.class);
    private static final OreVein SAMPLE_VEIN = new OreVein(
            "iron",
            10,
            60,
            40,
            4,
            24,
            DUMMY_MATERIAL,
            DUMMY_MATERIAL,
            DUMMY_MATERIAL,
            DUMMY_MATERIAL,
            HeightCoordinates.ABSOLUTE,
            List.of("Marble"));

    private static SurfaceIndicatorSettings settings(
            boolean enabled,
            boolean layerEnabled,
            int layerDensity,
            int layerMaxHeightAbove,
            boolean veinEnabled,
            int veinDensity,
            int veinMaxHeightAbove,
            boolean bedrockEnabled,
            int bedrockDensity,
            int flowerChance) {
        return new SurfaceIndicatorSettings(
                enabled,
                true,
                100,
                layerEnabled,
                layerDensity,
                layerMaxHeightAbove,
                veinEnabled,
                veinDensity,
                veinMaxHeightAbove,
                10,
                bedrockEnabled,
                bedrockDensity,
                flowerChance,
                true,
                100);
    }

    @Test
    void settingsMasterAndChannelSwitchesGateEffectiveDensitiesAndClampBounds() {
        var masterOff = settings(false, true, 100, 25, true, 100, 0, true, 100, 75);
        assertEquals(0, masterOff.effectiveSurfaceDensity());
        assertEquals(0, masterOff.effectiveLayerDensity());
        assertEquals(0, masterOff.effectiveVeinDensity());
        assertEquals(0, masterOff.effectiveBedrockDensity());
        assertEquals(0, masterOff.effectiveFluidSpringDensity());

        var clamped = new SurfaceIndicatorSettings(
                true, true, -10, true, 999, -5, true, 500, -1, -2, true, 450, 150, true, -20);
        assertEquals(0, clamped.surfaceDensityPercent());
        assertEquals(SurfaceIndicatorSettings.MAX_DENSITY_PERCENT, clamped.layerDensityPercent());
        assertEquals(0, clamped.layerMaxHeightAbove());
        assertEquals(SurfaceIndicatorSettings.MAX_DENSITY_PERCENT, clamped.veinDensityPercent());
        assertEquals(0, clamped.veinMaxHeightAbove());
        assertEquals(0, clamped.veinMaxDepthBelow());
        assertEquals(SurfaceIndicatorSettings.MAX_DENSITY_PERCENT, clamped.bedrockDensityPercent());
        assertEquals(100, clamped.bedrockFlowerChancePercent());
        assertEquals(0, clamped.fluidSpringDensityPercent());
    }

    @Test
    void allowsVeinMarkerAndLayerPebbleRespectVerticalWindows() {
        var defaults = SurfaceIndicatorSettings.DEFAULTS;
        // Default vein indicators have no upper cap (0 = unlimited) for MEDIUM/LARGE veins and no lower cap
        // (0 = unlimited downward fallback), while compact SMALL veins cap upward search at 25 blocks on open
        // lowlands and lift that cap when uncappedSmall is true (wooded or high-elevation Overworld columns).
        assertEquals(0, defaults.veinMaxHeightAbove());
        assertEquals(0, defaults.veinMaxDepthBelow());
        assertEquals(0, defaults.veinMaxHeightAbove(OreVeinLayout.Scale.MEDIUM));
        assertEquals(0, defaults.veinMaxHeightAbove(OreVeinLayout.Scale.LARGE));
        assertEquals(25, defaults.veinMaxHeightAbove(OreVeinLayout.Scale.SMALL));
        assertEquals(0, defaults.veinMaxHeightAbove(OreVeinLayout.Scale.SMALL, true));
        assertTrue(defaults.allowsVeinMarkerAt(200, -50, -30));
        assertTrue(defaults.allowsVeinMarkerAt(-64, 40, 60));
        assertTrue(defaults.allowsVeinMarkerAt(-5, -50, -30, OreVeinLayout.Scale.SMALL));
        assertFalse(defaults.allowsVeinMarkerAt(-4, -50, -30, OreVeinLayout.Scale.SMALL));
        assertTrue(defaults.allowsVeinMarkerAt(110, -50, -30, OreVeinLayout.Scale.SMALL, true));

        // Default layer pebbles search within 25 blocks above and below the rock envelope or pure rock pocket.
        assertEquals(25, defaults.layerMaxHeightAbove());
        assertTrue(defaults.allowsLayerPebbleAt(75, 10, 50));
        assertFalse(defaults.allowsLayerPebbleAt(76, 10, 50));
        assertTrue(defaults.allowsLayerPebbleAt(-15, 10, 50));
        assertFalse(defaults.allowsLayerPebbleAt(-16, 10, 50));

        // Explicit positive veinMaxHeightAbove and veinMaxDepthBelow cap vein markers; 0 layerMaxHeightAbove removes
        // the layer cap.
        var flipped = settings(true, true, 100, 0, true, 100, 25, true, 100, 75);
        assertEquals(25, flipped.veinMaxHeightAbove(OreVeinLayout.Scale.SMALL, true));
        assertTrue(flipped.allowsVeinMarkerAt(75, 10, 50));
        assertFalse(flipped.allowsVeinMarkerAt(76, 10, 50));
        assertTrue(flipped.allowsVeinMarkerAt(0, 10, 50));
        assertFalse(flipped.allowsVeinMarkerAt(-1, 10, 50));
        assertTrue(flipped.allowsLayerPebbleAt(200, -50, -30));
    }

    @Test
    void bedrockPlannerPlanRespectsDensitySwitchAndFlowerChance() {
        long seed = BedrockDepositLayout.indicatorSeed(41891L);
        assertEquals(
                28,
                new BedrockIndicatorPlanner(-1, 0, seed, SurfaceIndicatorSettings.DEFAULTS)
                        .plan()
                        .size());

        var disabledByDensity = settings(true, true, 100, 25, true, 100, 0, true, 0, 75);
        assertTrue(new BedrockIndicatorPlanner(0, 0, seed, disabledByDensity)
                .plan()
                .isEmpty());

        var disabledByFlag = settings(true, true, 100, 25, true, 100, 0, false, 100, 75);
        assertTrue(
                new BedrockIndicatorPlanner(0, 0, seed, disabledByFlag).plan().isEmpty());

        var halfDensity = settings(true, true, 100, 25, true, 100, 0, true, 50, 75);
        assertEquals(
                14, new BedrockIndicatorPlanner(-1, 0, seed, halfDensity).plan().size());

        var allFlowers = settings(true, true, 100, 25, true, 100, 0, true, 100, 100);
        assertTrue(new BedrockIndicatorPlanner(0, 0, seed, allFlowers)
                .plan().stream().allMatch(BedrockIndicatorPlanner.BedrockMarker::preferFlower));
    }

    @Test
    void bedrockPlannerPlaceInChunkIsChunkOrderIndependent() {
        long seed = BedrockDepositLayout.indicatorSeed(41891L);
        var planner = new BedrockIndicatorPlanner(-1, 0, seed, SurfaceIndicatorSettings.DEFAULTS);
        var planned = new HashSet<>(planner.plan());

        for (int direction : new int[] {-1, 1}) {
            var collected = new HashSet<BedrockIndicatorPlanner.BedrockMarker>();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int cx = -1 + direction * dx;
                    int cz = direction * dz;
                    planner.placeInChunk(cx, cz, marker -> {
                        assertEquals(cx, marker.x() >> 4);
                        assertEquals(cz, marker.z() >> 4);
                        return collected.add(marker);
                    });
                }
            }
            assertEquals(planned, collected);
        }
    }

    @Test
    void veinPlannerPlanRespectsMarkerBudgetAndWeightedRolePool() {
        var roleCounts = new EnumMap<OreVeinLayout.Role, Integer>(OreVeinLayout.Role.class);
        for (int i = 0; i < 120; i++) {
            var center = new OreVeinLayout.Center(SAMPLE_VEIN, i * 17, -i * 13, WorldgenRandom.step(99L, i), true);
            var body = center.body(new HeightRange(20, 60));
            var markers = new VeinIndicatorPlanner(body, SurfaceIndicatorSettings.DEFAULTS).plan();
            assertTrue(markers.size() >= 2 && markers.size() <= 3, () -> "unexpected marker count: " + markers.size());
            for (var marker : markers) {
                assertNotNull(body.column(marker.x(), marker.z()));
                roleCounts.merge(marker.role(), 1, Integer::sum);
            }
        }
        assertEquals(4, roleCounts.size(), "all four roles should appear across the GT6 role pool");
        assertTrue(roleCounts.get(OreVeinLayout.Role.TOP) > roleCounts.get(OreVeinLayout.Role.BOTTOM));
    }

    @Test
    void veinPlannerGeneratesHostPebblesOnlyForIntrusiveBodiesAndRespectsLayerSwitch() {
        var center = new OreVeinLayout.Center(SAMPLE_VEIN, 100, -50, 777L, true);
        var unrestricted = center.body(new HeightRange(10, 50));
        assertTrue(new VeinIndicatorPlanner(unrestricted).planHostPebbles().isEmpty());

        var intrusive = unrestricted.withHostMatch(OreVeinLayout.HostMatch.INTRUSION, "Marble", 3);
        var pebbles = new VeinIndicatorPlanner(intrusive).planHostPebbles();
        assertEquals(1, pebbles.size());
        assertEquals("Marble", pebbles.get(0).hostRock());

        var layerOff = settings(true, false, 100, 25, true, 100, 0, true, 100, 75);
        assertTrue(
                new VeinIndicatorPlanner(intrusive, layerOff).planHostPebbles().isEmpty());

        var smallIntrusive = new OreVeinLayout.Center(SAMPLE_VEIN, 100, -50, 777L, true, OreVeinLayout.Scale.SMALL)
                .body(new HeightRange(10, 50))
                .withHostMatch(OreVeinLayout.HostMatch.INTRUSION, "Marble", 2);
        var smallPebbles = new VeinIndicatorPlanner(smallIntrusive).planHostPebbles();
        assertEquals(1, smallPebbles.size());
        assertEquals("Marble", smallPebbles.get(0).hostRock());

        var largeIntrusive = new OreVeinLayout.Center(SAMPLE_VEIN, 100, -50, 777L, true, OreVeinLayout.Scale.LARGE)
                .body(new HeightRange(10, 50))
                .withHostMatch(OreVeinLayout.HostMatch.INTRUSION, "Marble", 4);
        var largePebbles = new VeinIndicatorPlanner(largeIntrusive).planHostPebbles();
        assertEquals(1, largePebbles.size());
        assertEquals("Marble", largePebbles.get(0).hostRock());
    }

    @Test
    void veinPlannerScalesMarkerBudgetsAcrossSmallMediumAndLargeTiers() {
        for (int i = 0; i < 60; i++) {
            long seed = WorldgenRandom.step(5150L, i);
            var smallBody = new OreVeinLayout.Center(SAMPLE_VEIN, i * 11, -i * 7, seed, true, OreVeinLayout.Scale.SMALL)
                    .body(new HeightRange(20, 60));
            var medBody = new OreVeinLayout.Center(SAMPLE_VEIN, i * 11, -i * 7, seed, true, OreVeinLayout.Scale.MEDIUM)
                    .body(new HeightRange(20, 60));
            var largeBody = new OreVeinLayout.Center(SAMPLE_VEIN, i * 11, -i * 7, seed, true, OreVeinLayout.Scale.LARGE)
                    .body(new HeightRange(20, 60));
            int smallCount = new VeinIndicatorPlanner(smallBody, SurfaceIndicatorSettings.DEFAULTS)
                    .plan()
                    .size();
            int medCount = new VeinIndicatorPlanner(medBody, SurfaceIndicatorSettings.DEFAULTS)
                    .plan()
                    .size();
            int largeCount = new VeinIndicatorPlanner(largeBody, SurfaceIndicatorSettings.DEFAULTS)
                    .plan()
                    .size();
            assertEquals(1, smallCount, () -> "unexpected small count: " + smallCount);
            assertTrue(medCount >= 2 && medCount <= 3, () -> "unexpected medium count: " + medCount);
            assertTrue(largeCount >= 3 && largeCount <= 5, () -> "unexpected large count: " + largeCount);
        }
    }

    @Test
    void veinPlannerScalesSmoothlyWithDensityPercentAcrossAllScales() {
        int[] densities = {25, 50, 150, 200, 400};
        for (int density : densities) {
            var cfg = settings(true, true, density, 25, true, density, 0, true, 100, 75);
            for (int i = 0; i < 20; i++) {
                long seed = WorldgenRandom.step(8080L, i);
                var smallBody = new OreVeinLayout.Center(
                                SAMPLE_VEIN, i * 5, i * 3, seed, true, OreVeinLayout.Scale.SMALL)
                        .body(new HeightRange(20, 60));
                var medBody = new OreVeinLayout.Center(
                                SAMPLE_VEIN, i * 5, i * 3, seed, true, OreVeinLayout.Scale.MEDIUM)
                        .body(new HeightRange(20, 60));
                var largeBody = new OreVeinLayout.Center(
                                SAMPLE_VEIN, i * 5, i * 3, seed, true, OreVeinLayout.Scale.LARGE)
                        .body(new HeightRange(20, 60));
                int sc = new VeinIndicatorPlanner(smallBody, cfg).plan().size();
                int mc = new VeinIndicatorPlanner(medBody, cfg).plan().size();
                int lc = new VeinIndicatorPlanner(largeBody, cfg).plan().size();
                assertTrue(sc >= (1 * density) / 100 && sc <= (1 * density + 99) / 100);
                assertTrue(mc >= (2 * density) / 100 && mc <= (3 * density + 99) / 100);
                assertTrue(lc >= (3 * density) / 100 && lc <= (5 * density + 99) / 100);
            }
        }
    }

    @Test
    void smallVeinMarkersAndHostPebblesAreChunkOrderIndependent() {
        var smallBody = new OreVeinLayout.Center(SAMPLE_VEIN, 15, 15, 4242L, true, OreVeinLayout.Scale.SMALL)
                .body(new HeightRange(20, 60))
                .withHostMatch(OreVeinLayout.HostMatch.INTRUSION, "Marble", 2);
        var planner = new VeinIndicatorPlanner(smallBody, SurfaceIndicatorSettings.DEFAULTS);
        var expectedMarkers = new HashSet<>(planner.plan());
        var expectedPebbles = new HashSet<>(planner.planHostPebbles());
        assertFalse(expectedMarkers.isEmpty());
        assertEquals(1, expectedPebbles.size());

        for (int dir : new int[] {-1, 1}) {
            var collectedMarkers = new HashSet<VeinIndicatorPlanner.VeinMarker>();
            var collectedPebbles = new HashSet<VeinIndicatorPlanner.HostPebble>();
            for (int dx = 0; dx <= 2; dx++) {
                for (int dz = 0; dz <= 2; dz++) {
                    int cx = dir == 1 ? dx : 2 - dx;
                    int cz = dir == 1 ? dz : 2 - dz;
                    planner.placeInChunk(cx, cz, m -> {
                        assertEquals(cx, m.x() >> 4);
                        assertEquals(cz, m.z() >> 4);
                        return collectedMarkers.add(m);
                    });
                    planner.placeHostPebblesInChunk(cx, cz, p -> {
                        assertEquals(cx, p.x() >> 4);
                        assertEquals(cz, p.z() >> 4);
                        return collectedPebbles.add(p);
                    });
                }
            }
            assertEquals(expectedMarkers, collectedMarkers);
            assertEquals(expectedPebbles, collectedPebbles);
        }
    }

    @Test
    void veinPlannerPlanReturnsEmptyWhenDisabledByDensityOrSwitch() {
        var disabledByDensity = settings(true, true, 100, 25, true, 0, 0, true, 100, 75);
        var disabledBySwitch = settings(true, true, 100, 25, false, 100, 0, true, 100, 75);
        var disabledByMaster = settings(false, true, 100, 25, true, 100, 0, true, 100, 75);
        for (var scale : OreVeinLayout.Scale.values()) {
            var body = new OreVeinLayout.Center(SAMPLE_VEIN, 100, -50, 777L, true, scale).body(new HeightRange(10, 50));
            assertTrue(new VeinIndicatorPlanner(body, disabledByDensity).plan().isEmpty());
            assertTrue(new VeinIndicatorPlanner(body, disabledBySwitch).plan().isEmpty());
            assertTrue(new VeinIndicatorPlanner(body, disabledByMaster).plan().isEmpty());
        }
    }

    @Test
    void layerMarkersHostPebblesAndRockPocketPebblesStayInsideRotatedRibbonAndChunkBounds() {
        var coalLayer = WorldgenDatapackConfig.defaults().veins("minecraft:overworld").stream()
                .filter(v -> "coal".equals(v.name()))
                .findFirst()
                .orElseThrow();
        var coalSpec = WorldgenDatapackConfig.defaults().layer("minecraft:overworld", "coal");
        for (int i = 0; i < 300; i++) {
            long seed = WorldgenRandom.step(202601L, i);
            var body = new OreVeinLayout.Center(coalLayer, i * 19, -i * 23, seed, true, OreVeinLayout.Scale.LARGE)
                    .body(new HeightRange(16, 80), coalSpec);
            assertNotNull(body);
            var markers = new VeinIndicatorPlanner(body, SurfaceIndicatorSettings.DEFAULTS).plan();
            assertFalse(markers.isEmpty());
            for (var m : markers) {
                var col = body.column(m.x(), m.z());
                assertNotNull(col, "Layer marker must fall on a live rotated ribbon column");
                boolean hasOre = false;
                for (int y = body.minY(); y <= body.maxY(); y++) {
                    if (col.sample(y) != null) {
                        hasOre = true;
                        break;
                    }
                }
                assertTrue(hasOre, "Layer marker column must contain at least one ore voxel");
                int chunkMinX = (m.x() >> 4) << 4;
                int chunkMinZ = (m.z() >> 4) << 4;
                assertTrue(
                        body.intersectsArea(chunkMinX, chunkMinZ, chunkMinX + 15, chunkMinZ + 15),
                        "Layer marker chunk must pass body.intersectsArea");
            }
        }

        // Narrow DIKE intrusive vein host pebbles must sit on actual hostRibbon columns and intersecting chunks.
        for (int i = 0; i < 300; i++) {
            long seed = WorldgenRandom.step(202602L, i);
            var body = new OreVeinLayout.Center(SAMPLE_VEIN, i * 17, i * 29, seed, true, OreVeinLayout.Scale.LARGE)
                    .body(new HeightRange(-40, 20))
                    .withHostMatch(OreVeinLayout.HostMatch.INTRUSION, "GraniteBlack", 3);
            assertNotNull(body);
            var pebbles = new VeinIndicatorPlanner(body, SurfaceIndicatorSettings.DEFAULTS).planHostPebbles();
            for (var p : pebbles) {
                assertTrue(
                        body.hostRibbon().containsColumn(p.x(), p.z()),
                        "Host pebble must sit directly above a rotated hostRibbon column");
                int chunkMinX = (p.x() >> 4) << 4;
                int chunkMinZ = (p.z() >> 4) << 4;
                assertTrue(
                        body.intersectsArea(chunkMinX, chunkMinZ, chunkMinX + 15, chunkMinZ + 15),
                        "Host pebble chunk must pass body.intersectsArea");
            }
        }

        // Pure rock pocket pebbles across SLAB/BAND/DIKE must sit on real ribbon columns and intersecting chunks.
        for (var spec : RockPocketLayout.SPECS) {
            for (int i = 0; i < 40; i++) {
                long seed = WorldgenRandom.step(202603L + spec.id().hashCode(), i);
                var center = new RockPocketLayout.Center(spec, i * 31, -i * 17, seed);
                var body = RockPocketLayout.fit(center, new HeightRange(-64, 120), 96);
                if (body == null) continue;
                for (var p : body.surfacePebbles(SurfaceIndicatorSettings.DEFAULTS)) {
                    assertTrue(
                            body.ribbon().containsColumn(p.x(), p.z()),
                            "Rock pocket pebble must sit directly above a rotated ribbon column");
                    int chunkMinX = (p.x() >> 4) << 4;
                    int chunkMinZ = (p.z() >> 4) << 4;
                    assertTrue(
                            body.intersectsArea(chunkMinX, chunkMinZ, chunkMinX + 15, chunkMinZ + 15),
                            "Rock pocket pebble chunk must pass body.intersectsArea");
                }
            }
        }
    }
}
