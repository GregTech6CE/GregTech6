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
            assertTrue(markers.size() >= 1 && markers.size() <= 3, () -> "unexpected marker count: " + markers.size());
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
