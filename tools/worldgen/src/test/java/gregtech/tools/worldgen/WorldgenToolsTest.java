package gregtech.tools.worldgen;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.content.material.Materials;
import gregtech.content.material.generated.OreMaterials;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import gregtech.content.worldgen.OreVeinLayout;
import gregtech.content.worldgen.RockPocketLayout;
import gregtech.tools.worldgen.WorldgenSampler.Area;
import gregtech.tools.worldgen.WorldgenSampler.Axis;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WorldgenToolsTest {
    @TempDir
    Path directory;

    @Test
    void spreadPoolOverlayUsesResolvedVoxelMaterial() {
        var catalog = WorldgenSampler.materialCatalog();
        var cassiterite = catalog.veins(OreVeinDeclaration.OVERWORLD).stream()
                .filter(v -> v.name().equals("cassiterite"))
                .findFirst()
                .orElseThrow();
        var dioptase = Materials.Dioptase.resolve();
        var primarySpread = OreMaterials.Cassiterite.resolve();
        assertNotEquals(
                OreWorldgenReport.oreColor(dioptase, false),
                OreWorldgenReport.oreColor(primarySpread, false),
                "Dioptase and Cassiterite should map to distinct HSB hues");

        var center = new OreVeinLayout.Center(cassiterite, 0, 0, 4242L, true);
        var body = center.body(new HeightRange(24, 92));
        assertNotNull(body);

        int r = body.radius();
        int width = 2 * r + 1;
        int foundHorizontal = 0;
        int foundVertical = 0;

        for (int y = body.minY(); y <= body.maxY() && foundHorizontal == 0; y++) {
            var area = new Area(0, 0, width, y);
            var horizontal = new BufferedImage(width, width, BufferedImage.TYPE_INT_RGB);
            OreWorldgenReport.overlayHorizontal(body, area, horizontal);
            for (int x = area.minX(); x <= area.maxX(); x++) {
                for (int z = area.minZ(); z <= area.maxZ(); z++) {
                    var column = body.column(x, z);
                    var sample = column == null ? null : column.sample(y);
                    if (sample != null
                            && sample.role() == OreVeinLayout.Role.SPREAD
                            && column.material(y, sample) == dioptase) {
                        int actual = horizontal.getRGB(x - area.minX(), z - area.minZ()) & 0xFFFFFF;
                        assertEquals(OreWorldgenReport.oreColor(dioptase, sample.small()), actual);
                        foundHorizontal++;
                    }
                }
            }
        }
        assertTrue(foundHorizontal > 0, "Expected at least one Dioptase SPREAD voxel in cassiterite horizontal slice");

        var verticalArea = new Area(0, 0, width, body.centerY());
        var vertical =
                new BufferedImage(width, WorldgenSampler.TOP - WorldgenSampler.BOTTOM + 1, BufferedImage.TYPE_INT_RGB);
        OreWorldgenReport.overlayVertical(body, verticalArea, Axis.X, vertical);
        for (int offset = 0; offset < width; offset++) {
            var column = body.column(Axis.X.x(verticalArea, offset), Axis.X.z(verticalArea, offset));
            if (column == null) continue;
            for (int y = body.minY(); y <= body.maxY(); y++) {
                var sample = column.sample(y);
                if (sample != null
                        && sample.role() == OreVeinLayout.Role.SPREAD
                        && column.material(y, sample) == dioptase) {
                    int actual = vertical.getRGB(offset, WorldgenSampler.TOP - y) & 0xFFFFFF;
                    assertEquals(OreWorldgenReport.oreColor(dioptase, sample.small()), actual);
                    foundVertical++;
                }
            }
        }
        assertTrue(foundVertical > 0, "Expected at least one Dioptase SPREAD voxel in cassiterite vertical slice");
    }

    @Test
    void depthBandLayersIntersectSampledHeightRange() throws IOException {
        assertEquals(0L, WorldgenSurvey.shallowBandLayers(-63));
        assertEquals(1L, WorldgenSurvey.deepBandLayers(-63));
        assertEquals(0L, WorldgenSurvey.shallowBandLayers(-32));
        assertEquals(32L, WorldgenSurvey.deepBandLayers(-32));
        assertEquals(0L, WorldgenSurvey.shallowBandLayers(-1));
        assertEquals(63L, WorldgenSurvey.deepBandLayers(-1));
        assertEquals(1L, WorldgenSurvey.shallowBandLayers(0));
        assertEquals(63L, WorldgenSurvey.deepBandLayers(0));
        assertEquals(73L, WorldgenSurvey.shallowBandLayers(72));
        assertEquals(63L, WorldgenSurvey.deepBandLayers(72));

        Path report = directory.resolve("neg-y");
        WorldgenSurvey.main(new String[] {"1001", report.toString(), "0", "0", "2", "-32"});
        List<String> lines = Files.readAllLines(report.resolve("depth-bands.csv"));
        assertEquals(3, lines.size());
        assertEquals("shallow_y>=0,0,0.000,0.000,0.000,0.000,0.0000", lines.get(1));

        String[] deep = lines.get(2).split(",");
        assertEquals("deep_y<0", deep[0]);
        assertEquals("32", deep[1]);
        double fullPerChunk = Double.parseDouble(deep[5]);
        double reportedPct = Double.parseDouble(deep[6]);
        double expectedPct = 100.0 * fullPerChunk / (256.0 * 32.0);
        assertEquals(expectedPct, reportedPct, 0.001);
    }

    @Test
    void boundingBoxPocketSlicesMatchFullPocketScan() {
        WorldgenSampler.materialCatalog();
        var area = new Area(0, 0, 128, -16);
        var pockets = WorldgenSampler.fitPockets(73L, area);
        assertFalse(pockets.isEmpty(), "Expected rock pockets in 128x128 sample area");

        int[] palette = new int[RockPocketLayout.SPECS.size() + 1];
        palette[0] = 0x818181;
        for (int i = 0; i < RockPocketLayout.SPECS.size(); i++) {
            palette[i + 1] = 0x101010 * (i + 1);
        }

        var horizontal = WorldgenSampler.horizontalPockets(area, pockets, palette);
        int[] expectedHCounts = new int[palette.length];
        for (int dx = 0; dx < area.width(); dx++) {
            int x = area.minX() + dx;
            for (int dz = 0; dz < area.width(); dz++) {
                int z = area.minZ() + dz;
                int expected = bruteForcePocket(pockets, x, area.sliceY(), z);
                expectedHCounts[expected + 1]++;
                assertEquals(palette[expected + 1], horizontal.image.getRGB(dx, dz) & 0xFFFFFF);
            }
        }
        assertArrayEquals(expectedHCounts, horizontal.counts);

        for (var axis : Axis.values()) {
            var vertical = WorldgenSampler.verticalPockets(area, axis, pockets, palette);
            int[] expectedVCounts = new int[palette.length];
            for (int offset = 0; offset < area.width(); offset++) {
                int x = axis.x(area, offset);
                int z = axis.z(area, offset);
                for (int y = WorldgenSampler.BOTTOM; y <= WorldgenSampler.TOP; y++) {
                    int expected = bruteForcePocket(pockets, x, y, z);
                    expectedVCounts[expected + 1]++;
                    assertEquals(
                            palette[expected + 1], vertical.image.getRGB(offset, WorldgenSampler.TOP - y) & 0xFFFFFF);
                }
            }
            assertArrayEquals(expectedVCounts, vertical.counts);
        }
    }

    private static int bruteForcePocket(List<RockPocketLayout.Body> pockets, int x, int y, int z) {
        for (var body : pockets) {
            if (body.contains(x, y, z)) {
                return WorldgenSampler.specLayerIndex(body.center().spec().stone());
            }
        }
        return -1;
    }
}
