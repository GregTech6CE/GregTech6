package gregtech.content.worldgen;

/** Tunable large-vein wall-rock envelope and spacing settings. */
public record OreVeinSettings(boolean hostMatchingEnabled, int intrusionHaloThickness, int spacingScalePercent) {
    public static final int MAX_INTRUSION_HALO = 6;
    public static final int MIN_SPACING_SCALE = 50;
    public static final int MAX_SPACING_SCALE = 200;
    public static final int DEFAULT_SPACING_SCALE = 100;
    public static final OreVeinSettings DEFAULTS = new OreVeinSettings(true, 3, DEFAULT_SPACING_SCALE);

    public OreVeinSettings {
        intrusionHaloThickness = Math.max(0, Math.min(MAX_INTRUSION_HALO, intrusionHaloThickness));
        spacingScalePercent = Math.max(MIN_SPACING_SCALE, Math.min(MAX_SPACING_SCALE, spacingScalePercent));
    }
}
