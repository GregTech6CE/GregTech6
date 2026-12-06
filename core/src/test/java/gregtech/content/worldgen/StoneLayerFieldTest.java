package gregtech.content.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class StoneLayerFieldTest {
    @Test
    void maxScanYIncludesSectionBoundarySurfaceAndClampsToBuildHeight() {
        // Empty chunk (-1) scans nothing.
        assertEquals(-65, StoneLayerField.maxScanY(-64, 320, -1));
        // Section 7 covers [48..63]; maxScanY reaches 64 so a rock sitting on y=63 is placed.
        assertEquals(64, StoneLayerField.maxScanY(-64, 320, 7));
        // Section 12 covers [128..143]; maxScanY reaches 144 instead of cutting off at 143.
        assertEquals(144, StoneLayerField.maxScanY(-64, 320, 12));
        // Mountain section 20 covers [256..271]; high-altitude terrain above Y=144 is included.
        assertEquals(272, StoneLayerField.maxScanY(-64, 320, 20));
        // Top-most section clamps at maxBuildHeight - 1.
        assertEquals(319, StoneLayerField.maxScanY(-64, 320, 23));
    }

    @Test
    void columnFillMatchesPointwiseLayerAndProvinceSampling() {
        var field = new StoneLayerField(2026L);
        var column = field.column(123, -456);
        int firstY = -64;
        int length = 160;
        int[] layers = new int[length];
        var provinces = new StoneLayerField.Province[length];
        column.fill(firstY, layers, provinces, length);
        for (int i = 0; i < length; i++) {
            int y = firstY + i;
            assertEquals(column.layerIndex(y), layers[i], () -> "layer mismatch at y=" + y);
            assertEquals(column.provinceAt(y), provinces[i], () -> "province mismatch at y=" + y);
        }
    }

    @Test
    void batchedSamplesMatchPointwiseAcrossRegionBoundariesAndBoundaryCheckMatchesContacts() {
        var field = new StoneLayerField(73L);
        var fresh = new StoneLayerField(73L);
        // Straddle 40/112/192 noise cells and the 384-block Voronoi cell boundary.
        int minX = 376;
        int minZ = 376;
        var samples = field.sample(minX, minZ, 16, 16, -64, 64);
        var contacts = new StoneLayerField.Contacts();
        for (int x = minX; x < minX + 16; x++) {
            for (int z = minZ; z < minZ + 16; z++) {
                var point = fresh.column(x, z);
                for (int y = -64; y <= 64; y++) {
                    assertEquals(point.layerIndex(y), samples.layerIndex(x, y, z));
                    samples.contacts(x, y, z, contacts);
                    boolean boundary = contacts.atBoundary();
                    assertEquals(contacts.nearest() == 1, boundary);
                    assertEquals(contacts.nearest() == 1, contacts.atBoundary());
                }
            }
        }
    }
}
