package gregtech.content.worldgen;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.content.material.MaterialTestFixture;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Verifies #458 built-in vein host-rock declarations, band slicing and intrusion halo bounds. */
class OreVeinHostMatchingTest {
    @Test
    void builtInHostRocksResolveToRealStoneLayersAndDerivedProvinces() {
        MaterialTestFixture.ensureInitialized();
        var knownRocks = StoneLayerField.layers().stream()
                .map(GTStoneLayersGen.LayerDef::material)
                .collect(Collectors.toSet());
        long restricted = 0;
        for (var vein : GTOreVeins.OVERWORLD_VEINS) {
            for (String rock : vein.hostRocks()) {
                assertTrue(knownRocks.contains(rock), () -> vein.name() + " declares unknown rock " + rock);
            }
            if (!vein.hostRocks().isEmpty()) {
                restricted++;
                assertFalse(
                        StoneLayerField.provincesForHostRocks(vein.hostRocks()).isEmpty(),
                        () -> vein.name() + " has no derived geological province");
            }
        }
        assertTrue(restricted >= 25, "most built-in overworld veins should declare host rocks");
        assertEquals(
                Set.of(StoneLayerField.Province.IGNEOUS),
                StoneLayerField.provincesForHostRocks(List.of("Kimberlite", "GraniteBlack")));
        assertEquals(
                Set.of(StoneLayerField.Province.SEDIMENTARY),
                StoneLayerField.provincesForHostRocks(List.of("Limestone", "Shale")));
    }

    @Test
    void subBandsSliceMatchingLayersAndFitPreservesRealSurfaceMargin() {
        MaterialTestFixture.ensureInitialized();
        var rockBands = List.of(new GTOreVeins.HeightRange(0, 80));
        var exact = OreVeinLayout.subBands(rockBands, 0, y -> y >= 10 && y <= 24 || y >= 50 && y <= 55);
        assertEquals(List.of(new GTOreVeins.HeightRange(10, 24), new GTOreVeins.HeightRange(50, 55)), exact);

        var vein = GTOreVeins.OVERWORLD_VEINS.stream()
                .filter(v -> v.name().equals("diamond"))
                .findFirst()
                .orElseThrow();
        var center = new OreVeinLayout.Center(vein, 0, 0, 1234L, true);
        var body = center.fit(
                0,
                0,
                new GTOreVeins.HeightRange(10, 24),
                List.of(new GTOreVeins.HeightRange(10, 24)),
                80,
                false,
                OreVeinLayout.HostMatch.EXACT,
                null,
                0);
        assertNotNull(body);
        assertEquals(OreVeinLayout.HostMatch.EXACT, body.hostMatch());
        assertFalse(body.isIntrusive());
        assertTrue(body.maxY() <= 24 && body.minY() >= 10);
    }

    @Test
    void intrusionHaloWrapsEveryShapeInsideReachAndHonorsZeroThickness() {
        MaterialTestFixture.ensureInitialized();
        for (String veinName : List.of("iron", "bauxite", "gt6ce:chromite", "diamond")) {
            var vein = GTOreVeins.OVERWORLD_VEINS.stream()
                    .filter(v -> v.name().equals(veinName))
                    .findFirst()
                    .orElseThrow();
            var center = new OreVeinLayout.Center(vein, 32, -48, 555L, true);
            var base = center.body(new GTOreVeins.HeightRange(-20, 20));
            var intrusive = base.withHostMatch(OreVeinLayout.HostMatch.INTRUSION, "Basalt", 3);
            assertTrue(intrusive.isIntrusive());
            assertTrue(intrusive.reach() <= OreVeinLayout.MAX_REACH);
            assertTrue(intrusive.containsIntrusion(32, intrusive.centerY(), -48));
            assertFalse(intrusive.containsIntrusion(32 + intrusive.reach() + 1, intrusive.centerY(), -48));
            assertFalse(intrusive.containsIntrusion(32, intrusive.haloMaxY() + 1, -48));

            // Halo must strictly extend past the center core by 2..4 blocks.
            assertTrue(intrusive.containsIntrusion(34, intrusive.centerY(), -48));

            var noHalo = base.withHostMatch(OreVeinLayout.HostMatch.INTRUSION, "Basalt", 0);
            assertFalse(noHalo.isIntrusive());
            assertEquals(base.radius(), noHalo.reach());
            assertFalse(noHalo.containsIntrusion(32, noHalo.centerY(), -48));
        }
    }
}
