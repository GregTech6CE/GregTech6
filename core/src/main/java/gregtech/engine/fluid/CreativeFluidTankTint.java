package gregtech.engine.fluid;

import org.jspecify.annotations.Nullable;

/**
 * Tint normalization contract for {@code gt6ce:creative_fluid_tank}'s {@code tintIndex = 0} base hull.
 *
 * <p>Empty tanks render with the dark amethyst-steel default ({@link #EMPTY_TINT}); locked tanks clamp
 * each fluid RGB channel to {@code [42, 236]} and lift dark fluids to a minimum perceived luma of
 * {@code 56} so dark oils remain legible and bright gases retain metallic hull shading.</p>
 */
public final class CreativeFluidTankTint {
    public static final int EMPTY_TINT = 0x7C629C;
    public static final int MIN_CHANNEL = 42;
    public static final int MAX_CHANNEL = 236;
    public static final int MIN_LUMA = 56;
    public static final String RAINBOW_FLUID_ID = "gt6ce:rainbowsap";
    public static final String RAINBOW_FLOWING_FLUID_ID = "gt6ce:flowing_rainbowsap";

    private CreativeFluidTankTint() {}

    /** Returns whether the fluid registry id uses the animated rainbow creative tank variant. */
    public static boolean isRainbowFluidId(@Nullable String fluidId) {
        return RAINBOW_FLUID_ID.equals(fluidId) || RAINBOW_FLOWING_FLUID_ID.equals(fluidId);
    }

    /** Normalizes an ARGB or RGB fluid tint color into an RGB block/item tint value. */
    public static int normalizeFluidTint(int argb) {
        int r = clampChannel((argb >> 16) & 0xFF);
        int g = clampChannel((argb >> 8) & 0xFF);
        int b = clampChannel(argb & 0xFF);
        int luma = (299 * r + 587 * g + 114 * b) / 1000;
        if (luma < MIN_LUMA) {
            int boost = MIN_LUMA - luma;
            r = Math.min(MAX_CHANNEL, r + boost);
            g = Math.min(MAX_CHANNEL, g + boost);
            b = Math.min(MAX_CHANNEL, b + boost);
        }
        return (r << 16) | (g << 8) | b;
    }

    private static int clampChannel(int channel) {
        return Math.max(MIN_CHANNEL, Math.min(MAX_CHANNEL, channel));
    }

    /**
     * Computes the alpha-weighted mean RGB color from {@code NativeImage#getPixelRGBA} ABGR
     * ({@code 0xAABBGGRR}) samples, ignoring nearly transparent pixels ({@code alpha < 16}).
     * Returns {@code -1} when no opaque pixel is present.
     */
    public static int averageAbgrPixels(int[] abgrPixels) {
        if (abgrPixels == null || abgrPixels.length == 0) return -1;
        long rSum = 0;
        long gSum = 0;
        long bSum = 0;
        long weightSum = 0;
        for (int abgr : abgrPixels) {
            int alpha = (abgr >>> 24) & 0xFF;
            if (alpha < 16) continue;
            rSum += (long) (abgr & 0xFF) * alpha;
            gSum += (long) ((abgr >>> 8) & 0xFF) * alpha;
            bSum += (long) ((abgr >>> 16) & 0xFF) * alpha;
            weightSum += alpha;
        }
        if (weightSum <= 0) return -1;
        int r = (int) (rSum / weightSum);
        int g = (int) (gSum / weightSum);
        int b = (int) (bSum / weightSum);
        return ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
    }
}
