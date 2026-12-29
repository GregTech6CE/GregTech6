package gregtech.engine.fluid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class CreativeFluidTankTintTest {
    @Test
    void emptyTintMatchesFinalSpec() {
        assertEquals(0x7C629C, CreativeFluidTankTint.EMPTY_TINT);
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
