package gregtech.content.worldgen;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.content.material.MaterialTestFixture;
import java.util.EnumMap;
import java.util.HashSet;
import org.junit.jupiter.api.Test;

/** Verifies chunk-order-independent marker planning for both bedrock deposits and large veins. */
class SurfaceIndicatorPlannerTest {
    @Test
    void bedrockMarkersClipToTargetChunkRegardlessOfExplorationOrder() {
        long seed = BedrockDepositLayout.indicatorSeed(41891L);
        var planner = new BedrockIndicatorPlanner(-1, 0, seed, SurfaceIndicatorSettings.DEFAULTS);
        var planned = new HashSet<>(planner.plan());
        assertEquals(28, planner.plan().size());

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

        var disabled = new SurfaceIndicatorSettings(128, 16, true, 1, 3, 25, 10, 0, 75);
        assertTrue(new BedrockIndicatorPlanner(0, 0, seed, disabled).plan().isEmpty());
        var allFlowers = new SurfaceIndicatorSettings(128, 16, true, 1, 3, 25, 10, 100, 100);
        assertTrue(new BedrockIndicatorPlanner(0, 0, seed, allFlowers)
                .plan().stream().allMatch(BedrockIndicatorPlanner.BedrockMarker::preferFlower));
    }

    @Test
    void veinIndicatorsStayWithinBudgetRolePoolAndChunkOrderInvariance() {
        MaterialTestFixture.ensureInitialized();
        var vein = GTOreVeins.OVERWORLD_VEINS.get(0);
        var roleCounts = new EnumMap<OreVeinLayout.Role, Integer>(OreVeinLayout.Role.class);
        for (int i = 0; i < 120; i++) {
            var center = new OreVeinLayout.Center(vein, i * 17, -i * 13, WorldgenRandom.step(99L, i), true);
            var body = center.body(new GTOreVeins.HeightRange(20, 60));
            var planner = new VeinIndicatorPlanner(body, SurfaceIndicatorSettings.DEFAULTS);
            var markers = planner.plan();
            assertTrue(markers.size() >= 1 && markers.size() <= 3, () -> "unexpected marker count: " + markers.size());
            for (var marker : markers) {
                assertNotNull(body.column(marker.x(), marker.z()));
                roleCounts.merge(marker.role(), 1, Integer::sum);
            }
        }
        assertEquals(4, roleCounts.size(), "all four roles should appear across the GT6 role pool");
        assertTrue(
                roleCounts.get(OreVeinLayout.Role.TOP) > roleCounts.get(OreVeinLayout.Role.BOTTOM),
                "GT6 {TOP, TOP, BOTTOM, BETWEEN, SPREAD} pool weights TOP higher than BOTTOM");

        var body = new OreVeinLayout.Center(vein, 100, -50, 777L, true).body(new GTOreVeins.HeightRange(10, 50));
        var disabled = new SurfaceIndicatorSettings(128, 16, true, 0, 0, 25, 10, 100, 75);
        assertTrue(new VeinIndicatorPlanner(body, disabled).plan().isEmpty());

        var defaults = SurfaceIndicatorSettings.DEFAULTS;
        assertTrue(defaults.allowsVeinMarkerAt(75, 10, 50));
        assertFalse(defaults.allowsVeinMarkerAt(76, 10, 50));
        assertTrue(defaults.allowsVeinMarkerAt(0, 10, 50));
        assertFalse(defaults.allowsVeinMarkerAt(-1, 10, 50));
    }
}
