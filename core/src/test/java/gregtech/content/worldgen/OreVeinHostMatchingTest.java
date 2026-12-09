package gregtech.content.worldgen;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

import gregtech.api.addon.worldgen.HeightCoordinates;
import gregtech.api.material.GTMaterial;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import gregtech.content.worldgen.GTOreVeins.OreVein;
import gregtech.content.worldgen.OreVeinLayout.HostMatch;
import gregtech.content.worldgen.StoneLayerField.Province;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Per-function unit tests for host-rock matching, band slicing, fitting and intrusion halo bounds. */
class OreVeinHostMatchingTest {
    private static final GTMaterial DUMMY_MATERIAL = mock(GTMaterial.class);

    @Test
    void layerMatchesHostRocksChecksLayerMaterialMembership() {
        int kimberlite = layerIndexOf("Kimberlite");
        int limestone = layerIndexOf("Limestone");
        assertTrue(StoneLayerField.layerMatchesHostRocks(kimberlite, List.of()));
        assertTrue(StoneLayerField.layerMatchesHostRocks(kimberlite, List.of("Kimberlite", "Basalt")));
        assertFalse(StoneLayerField.layerMatchesHostRocks(limestone, List.of("Kimberlite", "Basalt")));
    }

    @Test
    void provincesForHostRocksDerivesProvinceFromRockMaterials() {
        assertEquals(
                Set.of(Province.IGNEOUS), StoneLayerField.provincesForHostRocks(List.of("Kimberlite", "GraniteBlack")));
        for (String vanillaIgneous : List.of("Basalt", "Granite", "Diorite", "Andesite")) {
            assertEquals(
                    Set.of(Province.IGNEOUS),
                    StoneLayerField.provincesForHostRocks(List.of(vanillaIgneous)),
                    vanillaIgneous + " should belong exclusively to IGNEOUS");
        }
        assertEquals(
                Set.of(Province.SEDIMENTARY), StoneLayerField.provincesForHostRocks(List.of("Limestone", "Shale")));
        assertEquals(Set.of(Province.METAMORPHIC), StoneLayerField.provincesForHostRocks(List.of("Marble", "Slate")));
    }

    @Test
    void subBandsSplitsContiguousMatchingHeightIntervals() {
        var rockBands = List.of(new HeightRange(0, 80));
        var exact = OreVeinLayout.subBands(rockBands, 0, y -> (y >= 10 && y <= 24) || (y >= 50 && y <= 55));
        assertEquals(List.of(new HeightRange(10, 24), new HeightRange(50, 55)), exact);
    }

    @Test
    void centerFitClipsBodyToHostBandAndSurfaceMargin() {
        var center = new OreVeinLayout.Center(sampleVein("diamond"), 0, 0, 1234L, true);
        var body = center.fit(
                0, 0, new HeightRange(10, 24), List.of(new HeightRange(10, 24)), 80, false, HostMatch.EXACT, null, 0);
        assertNotNull(body);
        assertEquals(HostMatch.EXACT, body.hostMatch());
        assertFalse(body.isIntrusive());
        assertTrue(body.minY() >= 10 && body.maxY() <= 24);
    }

    @Test
    void centerFitUnrestrictedClipsToRockBandAndSkipsOpenAir() {
        var deepOceanBonus = new OreVeinLayout.Center(sampleVein("iron"), 0, 0, 1234L, false);
        var seabed = List.of(new HeightRange(-64, 20));
        var fitted =
                deepOceanBonus.fit(0, 0, new HeightRange(-37, 40), seabed, 20, false, HostMatch.UNRESTRICTED, null, 0);
        assertNotNull(fitted);
        assertEquals(HostMatch.UNRESTRICTED, fitted.hostMatch());
        assertTrue(fitted.maxY() <= 20 - GTOreVeins.SURFACE_MARGIN);

        var skyBonus = new OreVeinLayout.Center(sampleVein("tetrahedrite"), 0, 0, 1234L, false);
        assertNull(skyBonus.fit(
                0,
                0,
                new HeightRange(70, 120),
                List.of(new HeightRange(-64, 63)),
                63,
                false,
                HostMatch.UNRESTRICTED,
                null,
                0));
    }

    @Test
    void withHostMatchClampsThicknessAndDisablesHaloAtZero() {
        var base = new OreVeinLayout.Center(sampleVein("iron"), 32, -48, 555L, true).body(new HeightRange(-20, 20));
        var clamped = base.withHostMatch(HostMatch.INTRUSION, "Basalt", 99);
        assertTrue(clamped.isIntrusive());
        assertEquals(OreVeinSettings.MAX_INTRUSION_HALO, clamped.intrusionThickness());

        var noHalo = base.withHostMatch(HostMatch.INTRUSION, "Basalt", 0);
        assertFalse(noHalo.isIntrusive());
        assertEquals(base.radius(), noHalo.reach());
        assertFalse(noHalo.containsIntrusion(32, noHalo.centerY(), -48));
    }

    @Test
    void containsIntrusionWrapsCoreInsideReachForEveryShape() {
        for (String shapeVein : List.of("iron", "bauxite", "gt6ce:chromite", "diamond")) {
            var base =
                    new OreVeinLayout.Center(sampleVein(shapeVein), 32, -48, 555L, true).body(new HeightRange(-20, 20));
            var intrusive = base.withHostMatch(HostMatch.INTRUSION, "Basalt", 3);
            assertTrue(intrusive.reach() <= OreVeinLayout.MAX_REACH);
            assertTrue(intrusive.containsIntrusion(32, intrusive.centerY(), -48));
            assertTrue(intrusive.containsIntrusion(34, intrusive.centerY(), -48));
            assertFalse(intrusive.containsIntrusion(32 + intrusive.reach() + 1, intrusive.centerY(), -48));
            assertFalse(intrusive.containsIntrusion(32, intrusive.haloMaxY() + 1, -48));
        }
    }

    private static OreVein sampleVein(String name) {
        return new OreVein(
                name,
                -40,
                40,
                40,
                4,
                24,
                DUMMY_MATERIAL,
                DUMMY_MATERIAL,
                DUMMY_MATERIAL,
                DUMMY_MATERIAL,
                HeightCoordinates.ABSOLUTE,
                false,
                List.of("Basalt"));
    }

    private static int layerIndexOf(String material) {
        var layers = StoneLayerField.layers();
        for (int i = 0; i < layers.size(); i++) {
            if (layers.get(i).material().equals(material)) return i;
        }
        throw new AssertionError("Unknown stone layer material: " + material);
    }
}
