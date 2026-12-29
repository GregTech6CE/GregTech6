package gregtech.engine.fluid;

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

    private CreativeFluidTankTint() {}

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
}
