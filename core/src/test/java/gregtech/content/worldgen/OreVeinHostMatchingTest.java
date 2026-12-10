package gregtech.content.worldgen;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

import gregtech.api.addon.worldgen.HeightCoordinates;
import gregtech.api.material.GTMaterial;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import gregtech.content.worldgen.GTOreVeins.OreVein;
import gregtech.content.worldgen.OreVeinLayout.HostMatch;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Unit tests for eccentric wall-rock envelopes, host selection, fitting and pure rock pockets. */
class OreVeinHostMatchingTest {
    private static final GTMaterial DUMMY_MATERIAL = mock(GTMaterial.class);

    @Test
    void subBandsSplitsContiguousMatchingHeightIntervals() {
        var rockBands = List.of(new HeightRange(0, 80));
        var exact = OreVeinLayout.subBands(rockBands, 0, y -> (y >= 10 && y <= 24) || (y >= 50 && y <= 55));
        assertEquals(List.of(new HeightRange(10, 24), new HeightRange(50, 55)), exact);
    }

    @Test
    void centerFitClipsBodyToRockBandAndSurfaceMargin() {
        var center = new OreVeinLayout.Center(sampleVein("diamond"), 0, 0, 1234L, true);
        var body = center.fit(
                0,
                0,
                new HeightRange(-56, -12),
                List.of(new HeightRange(-64, 60)),
                60,
                false,
                HostMatch.INTRUSION,
                "Kimberlite",
                3);
        assertNotNull(body);
        assertEquals(HostMatch.INTRUSION, body.hostMatch());
        assertTrue(body.isIntrusive());
        assertEquals("Kimberlite", body.intrusionHost());
        assertTrue(body.minY() >= -56 && body.maxY() <= -12);
    }

    @Test
    void centerFitUnrestrictedClipsToRockBandAndSkipsOpenAir() {
        var deepOcean = new OreVeinLayout.Center(sampleVein("iron"), 0, 0, 1234L, true);
        var seabed = List.of(new HeightRange(-64, 20));
        var fitted = deepOcean.fit(0, 0, new HeightRange(-40, 48), seabed, 20, false, HostMatch.UNRESTRICTED, null, 0);
        assertNotNull(fitted);
        assertEquals(HostMatch.UNRESTRICTED, fitted.hostMatch());
        assertTrue(fitted.maxY() <= 20 - GTOreVeins.SURFACE_MARGIN);

        var sky = new OreVeinLayout.Center(sampleVein("tetrahedrite"), 0, 0, 1234L, true);
        assertNull(sky.fit(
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
        assertTrue(clamped.reach() <= OreVeinLayout.MAX_REACH);

        var noHalo = base.withHostMatch(HostMatch.INTRUSION, "Basalt", 0);
        assertFalse(noHalo.isIntrusive());
        assertEquals(base.radius(), noHalo.reach());
        assertFalse(noHalo.containsIntrusion(32, noHalo.centerY(), -48));
    }

    @Test
    void eccentricIntrusionEnvelopeWrapsCoreAndStaysWithinReachForEveryShape() {
        for (String shapeVein : List.of("iron", "bauxite", "gt6ce:chromite", "diamond")) {
            var base =
                    new OreVeinLayout.Center(sampleVein(shapeVein), 32, -48, 555L, true).body(new HeightRange(-20, 20));
            var intrusive = base.withHostMatch(HostMatch.INTRUSION, "Basalt", 3);
            assertTrue(intrusive.reach() <= OreVeinLayout.MAX_REACH);
            assertTrue(Math.hypot(intrusive.haloEccX(), intrusive.haloEccZ()) > 1.0, "Expected non-zero eccentricity");
            assertTrue(intrusive.containsIntrusion(32, intrusive.centerY(), -48));
            assertTrue(intrusive.containsIntrusion(34, intrusive.centerY(), -48));
            assertFalse(intrusive.containsIntrusion(32 + intrusive.reach() + 1, intrusive.centerY(), -48));
            assertFalse(intrusive.containsIntrusion(32, intrusive.haloMaxY() + 1, -48));
        }
    }

    @Test
    void chooseHostRockDistributesAcrossAllDeclaredCandidates() {
        var vein = new OreVein(
                "iodinesalt",
                28,
                72,
                30,
                3,
                24,
                DUMMY_MATERIAL,
                DUMMY_MATERIAL,
                DUMMY_MATERIAL,
                DUMMY_MATERIAL,
                HeightCoordinates.ABSOLUTE,
                List.of("Salt", "Limestone", "Shale"));
        var seen = new HashSet<String>();
        for (int i = 0; i < 60; i++) {
            var center = new OreVeinLayout.Center(vein, i * 16, i * 16, WorldgenRandom.step(12345L, i), true);
            seen.add(OreVeinLayout.chooseHostRock(center));
        }
        assertEquals(Set.of("Salt", "Limestone", "Shale"), seen);
    }

    @Test
    void rockPocketLayoutCoversAll13StonesAcrossAllThreeGeologicalForms() {
        assertEquals(13, RockPocketLayout.SPECS.size());
        var forms = new HashSet<RockPocketLayout.Form>();
        for (var spec : RockPocketLayout.SPECS) forms.add(spec.form());
        assertEquals(
                Set.of(RockPocketLayout.Form.SLAB, RockPocketLayout.Form.BAND, RockPocketLayout.Form.DIKE), forms);

        var centers = RockPocketLayout.centersInArea(2026L, -256, -256, 256, 256);
        assertFalse(centers.isEmpty());
        for (var center : centers) {
            var body = RockPocketLayout.fit(center, new HeightRange(-63, 72), 72);
            if (body == null) continue;
            assertTrue(body.contains(center.x(), body.centerY(), center.z()));
            assertFalse(body.contains(center.x() + body.reach() + 2, body.centerY(), center.z()));
            var pebbles = body.surfacePebbles();
            assertTrue(pebbles.size() >= 2 && pebbles.size() <= 4);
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
                List.of("Basalt"));
    }
}
