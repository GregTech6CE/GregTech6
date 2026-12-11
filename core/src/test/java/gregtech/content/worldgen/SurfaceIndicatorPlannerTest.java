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

    @Test
    void settingsClampVeinMinMarkersToVeinMaxMarkersIncludingZeroDisable() {
        var disabledByMax = new SurfaceIndicatorSettings(1, 0, 25, 10, 100, 75);
        assertEquals(0, disabledByMax.veinMaxMarkers());
        assertEquals(0, disabledByMax.veinMinMarkers());

        var clampedMin = new SurfaceIndicatorSettings(5, 2, 25, 10, 100, 75);
        assertEquals(2, clampedMin.veinMinMarkers());
        assertEquals(2, clampedMin.veinMaxMarkers());
    }

    @Test
    void allowsVeinMarkerAtChecksInclusiveVerticalWindow() {
        var defaults = SurfaceIndicatorSettings.DEFAULTS;
        assertTrue(defaults.allowsVeinMarkerAt(75, 10, 50));
        assertFalse(defaults.allowsVeinMarkerAt(76, 10, 50));
        assertTrue(defaults.allowsVeinMarkerAt(0, 10, 50));
        assertFalse(defaults.allowsVeinMarkerAt(-1, 10, 50));
    }

    @Test
    void bedrockPlannerPlanRespectsAttemptScaleAndFlowerChance() {
        long seed = BedrockDepositLayout.indicatorSeed(41891L);
        assertEquals(
                28,
                new BedrockIndicatorPlanner(-1, 0, seed, SurfaceIndicatorSettings.DEFAULTS)
                        .plan()
                        .size());

        var disabled = new SurfaceIndicatorSettings(1, 3, 25, 10, 0, 75);
        assertTrue(new BedrockIndicatorPlanner(0, 0, seed, disabled).plan().isEmpty());

        var allFlowers = new SurfaceIndicatorSettings(1, 3, 25, 10, 100, 100);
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
            assertTrue(markers.size() >= 3 && markers.size() <= 6, () -> "unexpected marker count: " + markers.size());
            for (var marker : markers) {
                assertNotNull(body.column(marker.x(), marker.z()));
                roleCounts.merge(marker.role(), 1, Integer::sum);
            }
        }
        assertEquals(4, roleCounts.size(), "all four roles should appear across the GT6 role pool");
        assertTrue(roleCounts.get(OreVeinLayout.Role.TOP) > roleCounts.get(OreVeinLayout.Role.BOTTOM));
    }

    @Test
    void veinPlannerGeneratesHostPebblesOnlyForIntrusiveBodies() {
        var center = new OreVeinLayout.Center(SAMPLE_VEIN, 100, -50, 777L, true);
        var unrestricted = center.body(new HeightRange(10, 50));
        assertTrue(new VeinIndicatorPlanner(unrestricted).planHostPebbles().isEmpty());

        var intrusive = unrestricted.withHostMatch(OreVeinLayout.HostMatch.INTRUSION, "Marble", 3);
        var pebbles = new VeinIndicatorPlanner(intrusive).planHostPebbles();
        assertTrue(pebbles.size() >= 2 && pebbles.size() <= 4);
        assertTrue(pebbles.stream().allMatch(p -> p.hostRock().equals("Marble")));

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
        assertTrue(largePebbles.size() >= 3 && largePebbles.size() <= 5);
        assertTrue(largePebbles.stream().allMatch(p -> p.hostRock().equals("Marble")));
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
            assertTrue(smallCount >= 1 && smallCount <= 2, () -> "unexpected small count: " + smallCount);
            assertTrue(medCount >= 3 && medCount <= 6, () -> "unexpected medium count: " + medCount);
            assertTrue(largeCount >= 5 && largeCount <= 9, () -> "unexpected large count: " + largeCount);
        }
    }

    @Test
    void veinPlannerHandlesExtremeMarkerBoundsAcrossAllScales() {
        int[][] cases = {{0, 1}, {0, 2}, {0, 3}, {0, 32}, {1, 1}, {1, 2}, {16, 32}};
        for (int[] bounds : cases) {
            int cfgMin = bounds[0];
            int cfgMax = bounds[1];
            var settings = new SurfaceIndicatorSettings(cfgMin, cfgMax, 25, 10, 100, 75);
            int smallMax = Math.max(1, cfgMax / 3);
            int smallMin = cfgMin == 0 ? 0 : Math.min(smallMax, Math.max(1, cfgMin / 3));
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
                int sc = new VeinIndicatorPlanner(smallBody, settings).plan().size();
                int mc = new VeinIndicatorPlanner(medBody, settings).plan().size();
                int lc = new VeinIndicatorPlanner(largeBody, settings).plan().size();
                assertTrue(sc >= smallMin && sc <= smallMax, () -> "small out of bounds: " + sc);
                assertTrue(mc >= cfgMin && mc <= cfgMax, () -> "medium out of bounds: " + mc);
                assertTrue(lc >= cfgMin + 2 && lc <= cfgMax + 3, () -> "large out of bounds: " + lc);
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
    void veinPlannerPlanReturnsEmptyWhenMaxMarkersZero() {
        var disabledByMaxOnly = new SurfaceIndicatorSettings(1, 0, 25, 10, 100, 75);
        for (var scale : OreVeinLayout.Scale.values()) {
            var body = new OreVeinLayout.Center(SAMPLE_VEIN, 100, -50, 777L, true, scale).body(new HeightRange(10, 50));
            assertTrue(
                    new VeinIndicatorPlanner(body, disabledByMaxOnly).plan().isEmpty(),
                    () -> "expected no markers when MaxMarkers=0 for scale " + scale);
        }
    }
}
