package gregtech.engine.energy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.OptionalLong;
import org.junit.jupiter.api.Test;

class CreativeEnergyMathTest {
    @Test
    void allNineSpecsExposePracticalEightTierRangesAndPacketCapSixteen() {
        assertEquals(9, CreativeEnergySpec.values().length);
        for (CreativeEnergySpec spec : CreativeEnergySpec.values()) {
            assertEquals(8, spec.presetCount(), spec.id());
            assertTrue(spec.defaultRate() >= spec.minRate() && spec.defaultRate() <= spec.maxRate(), spec.id());
            assertTrue(spec.presetAt(7) <= spec.maxRate(), spec.id());
            assertEquals(spec.dualParam() ? 16 : 1, spec.maxPackets(), spec.id());
        }
        assertEquals(131072L, CreativeEnergySpec.EU.presetAt(7));
        assertEquals(2_097_152L, CreativeEnergySpec.EU.maxRate());
        assertEquals(65536L, CreativeEnergySpec.HU.presetAt(7));
        assertEquals(524288L, CreativeEnergySpec.RF.presetAt(7));
    }

    @Test
    void parseAmountHandlesPlainNumbersCommasAnd1024Suffixes() {
        assertEquals(OptionalLong.of(512L), CreativeEnergyMath.parseAmount("512", 1, 2_097_152));
        assertEquals(OptionalLong.of(2048L), CreativeEnergyMath.parseAmount("2,048", 1, 2_097_152));
        assertEquals(OptionalLong.of(16_384L), CreativeEnergyMath.parseAmount("16k", 1, 2_097_152));
        assertEquals(OptionalLong.of(1_536L), CreativeEnergyMath.parseAmount("1.5K", 1, 2_097_152));
        assertEquals(OptionalLong.of(2_097_152L), CreativeEnergyMath.parseAmount("2M", 1, 2_097_152));
        assertEquals(OptionalLong.of(2_097_152L), CreativeEnergyMath.parseAmount("9G", 1, 2_097_152));
        assertEquals(OptionalLong.of(16L), CreativeEnergyMath.parseAmount("64", 1, 16));
        assertTrue(CreativeEnergyMath.parseAmount("", 1, 16).isEmpty());
        assertTrue(CreativeEnergyMath.parseAmount("0", 1, 16).isEmpty());
        assertTrue(CreativeEnergyMath.parseAmount("-5", 1, 16).isEmpty());
        assertTrue(CreativeEnergyMath.parseAmount("abc", 1, 16).isEmpty());
        assertTrue(CreativeEnergyMath.parseAmount("512x", 1, 2_097_152).isEmpty());

        assertEquals("8", CreativeEnergyMath.formatTickLabel(8L));
        assertEquals("512", CreativeEnergyMath.formatTickLabel(512L));
        assertEquals("2K", CreativeEnergyMath.formatTickLabel(2_048L));
        assertEquals("32K", CreativeEnergyMath.formatTickLabel(32_768L));
        assertEquals("128K", CreativeEnergyMath.formatTickLabel(131_072L));
        assertEquals("512K", CreativeEnergyMath.formatTickLabel(524_288L));
        assertEquals("1M", CreativeEnergyMath.formatTickLabel(1_048_576L));
    }

    @Test
    void sliderRoundTripAndMagneticSnappingWorkAcrossPresets() {
        long[] eu = CreativeEnergySpec.EU.presets();
        for (int i = 0; i < eu.length; i++) {
            double r = CreativeEnergyMath.rateToRatio(eu, eu[i]);
            assertEquals((double) i / (eu.length - 1), r, 1e-6);
            assertEquals(eu[i], CreativeEnergyMath.ratioToRate(eu, r, true));
            assertEquals(i, CreativeEnergyMath.exactPresetIndex(eu, eu[i]));
        }
        // Gentle magnetic snap pulls close-to-preset ratios directly to the preset, while farther points stay smooth.
        double hvRatio = 3.0D / 7.0D;
        assertEquals(512L, CreativeEnergyMath.ratioToRate(eu, hvRatio + 0.012D, true));
        long beyondSnap = CreativeEnergyMath.ratioToRate(eu, hvRatio + 0.03D, true);
        assertTrue(beyondSnap > 512L && beyondSnap < 2048L);
        // Holding Shift (snap=false) allows intermediate values even close to a preset.
        long smooth = CreativeEnergyMath.ratioToRate(eu, hvRatio + 0.012D, false);
        assertTrue(smooth > 512L && smooth < 2048L);
        assertEquals(-1, CreativeEnergyMath.exactPresetIndex(eu, smooth));
    }

    @Test
    void stepPresetAndPacketMappingClampCleanly() {
        long[] hu = CreativeEnergySpec.HU.presets();
        assertEquals(16L, CreativeEnergyMath.stepPreset(hu, 4L, +1));
        assertEquals(256L, CreativeEnergyMath.stepPreset(hu, 100L, +1));
        assertEquals(64L, CreativeEnergyMath.stepPreset(hu, 100L, -1));
        assertEquals(4L, CreativeEnergyMath.stepPreset(hu, 4L, -1));
        assertEquals(65536L, CreativeEnergyMath.stepPreset(hu, 100_000L, -1));
        assertEquals(65536L, CreativeEnergyMath.stepPreset(hu, 65536L, +1));

        // Out-of-range manual values must not jump backwards when scrolling further out,
        // and must re-enter the preset ladder when scrolling back inward.
        long[] eu = CreativeEnergySpec.EU.presets();
        assertEquals(1L, CreativeEnergyMath.stepPreset(eu, 1L, -1));
        assertEquals(8L, CreativeEnergyMath.stepPreset(eu, 1L, +1));
        assertEquals(1_048_576L, CreativeEnergyMath.stepPreset(eu, 1_048_576L, +1));
        assertEquals(131_072L, CreativeEnergyMath.stepPreset(eu, 1_048_576L, -1));

        for (int p = 1; p <= 16; p++) {
            double r = CreativeEnergyMath.packetsToRatio(p, 16);
            assertEquals(p, CreativeEnergyMath.ratioToPackets(r, 16));
        }
        assertFalse(CreativeEnergySpec.HU.dualParam());
        assertEquals(1, CreativeEnergyMath.clampPackets(CreativeEnergySpec.HU, 8));
        assertEquals(16, CreativeEnergyMath.clampPackets(CreativeEnergySpec.EU, 99));

        // Overflow-safe total calculation
        assertEquals(33_554_432L, CreativeEnergyMath.safeTotal(2_097_152L, 16));
        assertEquals(Long.MAX_VALUE, CreativeEnergyMath.safeTotal(Long.MAX_VALUE, 16));
        assertEquals(0L, CreativeEnergyMath.safeTotal(-10L, 4));
    }
}
