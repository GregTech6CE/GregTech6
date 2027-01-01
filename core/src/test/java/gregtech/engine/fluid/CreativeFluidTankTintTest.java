package gregtech.engine.fluid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

final class CreativeFluidTankTintTest {
    @Test
    void emptyTintMatchesFinalSpec() {
        assertEquals(0x7C629C, CreativeFluidTankTint.EMPTY_TINT);
    }

    @Test
    void recognizesRainbowSapFluidIds() {
        assertTrue(CreativeFluidTankTint.isRainbowFluidId("gt6ce:rainbowsap"));
        assertTrue(CreativeFluidTankTint.isRainbowFluidId("gt6ce:flowing_rainbowsap"));
        assertFalse(CreativeFluidTankTint.isRainbowFluidId("gt6ce:fuel"));
        assertFalse(CreativeFluidTankTint.isRainbowFluidId("minecraft:water"));
        assertFalse(CreativeFluidTankTint.isRainbowFluidId(null));
    }

    @Test
    void rainbowSapFluidTextureTilesSeamlesslyAcrossAllFrames() throws IOException {
        try (InputStream stream =
                getClass().getResourceAsStream("/assets/gt6ce/textures/block/fluids/rainbowsap.png")) {
            assertNotNull(stream, "rainbowsap.png must exist in core resources");
            BufferedImage image = ImageIO.read(stream);
            assertNotNull(image, "rainbowsap.png must be readable");
            assertEquals(16, image.getWidth(), "rainbowsap.png must be 16px wide");
            assertEquals(512, image.getHeight(), "rainbowsap.png must contain 32 frames of 16x16");

            int frames = image.getHeight() / 16;
            for (int f = 0; f < frames; f++) {
                int yOff = f * 16;
                for (int y = 0; y < 16; y++) {
                    int left = image.getRGB(0, yOff + y);
                    int right = image.getRGB(15, yOff + y);
                    assertEquals(0xFF, (left >>> 24) & 0xFF);
                    assertEquals(0xFF, (right >>> 24) & 0xFF);
                    assertTrue(
                            maxChannelDiff(left, right) <= 64,
                            "Horizontal tiling seam at frame " + f + " row " + y + ": diff="
                                    + maxChannelDiff(left, right));
                }
                for (int x = 0; x < 16; x++) {
                    int top = image.getRGB(x, yOff);
                    int bottom = image.getRGB(x, yOff + 15);
                    assertTrue(
                            maxChannelDiff(top, bottom) <= 64,
                            "Vertical tiling seam at frame " + f + " col " + x + ": diff="
                                    + maxChannelDiff(top, bottom));
                }
            }
            // Frame 31 wraps smoothly back to frame 0.
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    int first = image.getRGB(x, y);
                    int last = image.getRGB(x, 31 * 16 + y);
                    assertTrue(
                            maxChannelDiff(first, last) <= 32,
                            "Animation loop seam at (" + x + "," + y + "): diff=" + maxChannelDiff(first, last));
                }
            }
        }
    }

    private static int maxChannelDiff(int a, int b) {
        int dr = Math.abs(((a >> 16) & 0xFF) - ((b >> 16) & 0xFF));
        int dg = Math.abs(((a >> 8) & 0xFF) - ((b >> 8) & 0xFF));
        int db = Math.abs((a & 0xFF) - (b & 0xFF));
        return Math.max(dr, Math.max(dg, db));
    }

    @Test
    void clampsBrightAndLiftsDarkFluidsWithinContractBounds() {
        // Pure white (Steam): clamped down to 236 per channel to retain hull shading.
        assertEquals(0xECECEC, CreativeFluidTankTint.normalizeFluidTint(0xFFFFFFFF));

        // Pure black & Crude Oil: lifted to minimum luma 56 so dark fluids stay legible.
        int black = CreativeFluidTankTint.normalizeFluidTint(0xFF000000);
        assertEquals(0x383838, black);
        assertInRange(black);

        int crudeOil = CreativeFluidTankTint.normalizeFluidTint(0xFF222222);
        assertEquals(0x383838, crudeOil);
        assertInRange(crudeOil);

        // Mid-tone Water: unchanged within [42, 236] and luma >= 56.
        assertEquals(0x3F76E4, CreativeFluidTankTint.normalizeFluidTint(0xFF3F76E4));

        // Saturated Lava: high red clamped to 236, low blue clamped to 42.
        assertEquals(0xEC6A2A, CreativeFluidTankTint.normalizeFluidTint(0xFFFF6A18));

        // Fuel yellow (#FFFF00) and Lava orange-red (#FF4000) stay vividly tinted rather than gray.
        assertEquals(0xECEC2A, CreativeFluidTankTint.normalizeFluidTint(0xFFFFFF00));
        assertEquals(0xEC402A, CreativeFluidTankTint.normalizeFluidTint(0xFFFF4000));
    }

    @Test
    void averagesAbgrSpritePixelsIgnoringTransparentEntries() {
        // NativeImage#getPixelRGBA returns little-endian ABGR (0xAABBGGRR).
        int opaqueYellow = 0xFF00FFFF; // R=255, G=255, B=0
        int opaqueRed = 0xFF0000FF; // R=255, G=0, B=0
        int opaqueBlue = 0xFFFF0000; // R=0, G=0, B=255
        int transparentNoise = 0x05123456; // alpha < 16 ignored

        assertEquals(0xFFFF00, CreativeFluidTankTint.averageAbgrPixels(new int[] {opaqueYellow, transparentNoise}));
        assertEquals(0xFF0000, CreativeFluidTankTint.averageAbgrPixels(new int[] {opaqueRed}));
        assertEquals(0x0000FF, CreativeFluidTankTint.averageAbgrPixels(new int[] {opaqueBlue}));
        assertEquals(0x7F007F, CreativeFluidTankTint.averageAbgrPixels(new int[] {opaqueRed, opaqueBlue}));
        assertEquals(-1, CreativeFluidTankTint.averageAbgrPixels(new int[] {0x00FFFFFF, transparentNoise}));
        assertEquals(-1, CreativeFluidTankTint.averageAbgrPixels(new int[0]));
    }

    private static void assertInRange(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        assertTrue(r >= CreativeFluidTankTint.MIN_CHANNEL && r <= CreativeFluidTankTint.MAX_CHANNEL);
        assertTrue(g >= CreativeFluidTankTint.MIN_CHANNEL && g <= CreativeFluidTankTint.MAX_CHANNEL);
        assertTrue(b >= CreativeFluidTankTint.MIN_CHANNEL && b <= CreativeFluidTankTint.MAX_CHANNEL);
        int luma = (299 * r + 587 * g + 114 * b) / 1000;
        assertTrue(luma >= CreativeFluidTankTint.MIN_LUMA, "Expected luma >= 56, got " + luma);
    }
}
