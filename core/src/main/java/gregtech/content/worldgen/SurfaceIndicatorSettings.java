package gregtech.content.worldgen;

import java.util.SplittableRandom;

/**
 * Tunable surface and cave indicator policy across surface litter, rock layers, ore veins,
 * bedrock ores and fluid springs.
 */
public record SurfaceIndicatorSettings(
        boolean enabled,
        boolean surfaceEnabled,
        int surfaceDensityPercent,
        boolean layerEnabled,
        int layerDensityPercent,
        int layerMaxHeightAbove,
        boolean veinEnabled,
        int veinDensityPercent,
        int veinMaxHeightAbove,
        int veinMaxDepthBelow,
        boolean bedrockEnabled,
        int bedrockDensityPercent,
        int bedrockFlowerChancePercent,
        boolean fluidSpringEnabled,
        int fluidSpringDensityPercent) {
    public static final int MAX_DENSITY_PERCENT = 400;
    /** Default upper search cap for compact {@code SMALL} veins on open lowland terrain so deep pockets stay in caves. */
    public static final int SMALL_VEIN_MAX_HEIGHT_ABOVE = 25;

    /**
     * Defaults: all five channels enabled at 100% density; medium/large vein upward search and downward
     * fallback have no vertical cap ({@code 0} = unlimited, preferring upward first and falling back downward
     * so markers signal ore along the X-Z column), compact {@code SMALL} veins cap upward search at 25 blocks
     * on open lowlands (while wooded and high-elevation Overworld columns use the configured vein cap directly),
     * and geological layer pebbles search within 25 blocks of the deposit.
     */
    public static final SurfaceIndicatorSettings DEFAULTS =
            new SurfaceIndicatorSettings(true, true, 100, true, 100, 25, true, 100, 0, 0, true, 100, 75, true, 100);

    public SurfaceIndicatorSettings {
        surfaceDensityPercent = clampDensity(surfaceDensityPercent);
        layerDensityPercent = clampDensity(layerDensityPercent);
        layerMaxHeightAbove = Math.max(0, layerMaxHeightAbove);
        veinDensityPercent = clampDensity(veinDensityPercent);
        veinMaxHeightAbove = Math.max(0, veinMaxHeightAbove);
        veinMaxDepthBelow = Math.max(0, veinMaxDepthBelow);
        bedrockDensityPercent = clampDensity(bedrockDensityPercent);
        bedrockFlowerChancePercent = Math.max(0, Math.min(100, bedrockFlowerChancePercent));
        fluidSpringDensityPercent = clampDensity(fluidSpringDensityPercent);
    }

    private static int clampDensity(int percent) {
        return Math.max(0, Math.min(MAX_DENSITY_PERCENT, percent));
    }

    public int effectiveSurfaceDensity() {
        return enabled && surfaceEnabled ? surfaceDensityPercent : 0;
    }

    public int effectiveLayerDensity() {
        return enabled && layerEnabled ? layerDensityPercent : 0;
    }

    public int effectiveVeinDensity() {
        return enabled && veinEnabled ? veinDensityPercent : 0;
    }

    public int effectiveBedrockDensity() {
        return enabled && bedrockEnabled ? bedrockDensityPercent : 0;
    }

    public int effectiveFluidSpringDensity() {
        return enabled && fluidSpringEnabled ? fluidSpringDensityPercent : 0;
    }

    /** Scales a non-negative base count by {@code densityPercent}% using deterministic stochastic rounding. */
    public static int scaleCount(int baseCount, int densityPercent, SplittableRandom rng) {
        if (baseCount <= 0 || densityPercent <= 0) return 0;
        if (densityPercent == 100) return baseCount;
        int scaled = Math.multiplyExact(baseCount, densityPercent);
        int whole = scaled / 100;
        int rem = scaled % 100;
        return rem > 0 && rng.nextInt(100) < rem ? whole + 1 : whole;
    }

    /** Upper search cap for a vein marker of the given scale ({@code 0} = unlimited). */
    public int veinMaxHeightAbove(OreVeinLayout.Scale scale) {
        return veinMaxHeightAbove(scale, false);
    }

    /**
     * Upper search cap for a vein marker of the given scale ({@code 0} = unlimited). When
     * {@code uncappedSmall} is true (wooded or high-elevation Overworld columns), compact
     * {@code SMALL} veins use {@link #veinMaxHeightAbove()} directly instead of clamping at
     * {@link #SMALL_VEIN_MAX_HEIGHT_ABOVE}.
     */
    public int veinMaxHeightAbove(OreVeinLayout.Scale scale, boolean uncappedSmall) {
        if (scale == OreVeinLayout.Scale.SMALL && !uncappedSmall) {
            return veinMaxHeightAbove > 0
                    ? Math.min(veinMaxHeightAbove, SMALL_VEIN_MAX_HEIGHT_ABOVE)
                    : SMALL_VEIN_MAX_HEIGHT_ABOVE;
        }
        return veinMaxHeightAbove;
    }

    /** Inclusive vertical window for a medium/large vein marker; {@code veinMaxHeightAbove == 0} disables the upper cap. */
    public boolean allowsVeinMarkerAt(int groundY, int minY, int maxY) {
        return allowsVeinMarkerAt(groundY, minY, maxY, OreVeinLayout.Scale.MEDIUM, false);
    }

    /** Inclusive vertical window for a vein marker of the given scale ({@code 0} disables the respective vertical bound). */
    public boolean allowsVeinMarkerAt(int groundY, int minY, int maxY, OreVeinLayout.Scale scale) {
        return allowsVeinMarkerAt(groundY, minY, maxY, scale, false);
    }

    /** Inclusive vertical window for a vein marker of the given scale with optional uncapped {@code SMALL} search. */
    public boolean allowsVeinMarkerAt(
            int groundY, int minY, int maxY, OreVeinLayout.Scale scale, boolean uncappedSmall) {
        return allowsAt(groundY, minY, maxY, veinMaxHeightAbove(scale, uncappedSmall), veinMaxDepthBelow);
    }

    /** Inclusive vertical window for a wall-rock or pure-rock-pocket pebble; {@code layerMaxHeightAbove == 0} disables the cap. */
    public boolean allowsLayerPebbleAt(int groundY, int minY, int maxY) {
        return allowsAt(groundY, minY, maxY, layerMaxHeightAbove, layerMaxHeightAbove);
    }

    private boolean allowsAt(int groundY, int minY, int maxY, int maxHeightAbove, int maxDepthBelow) {
        boolean withinTop = maxHeightAbove == 0 || groundY <= maxY + maxHeightAbove;
        boolean withinBottom = maxDepthBelow == 0 || groundY >= minY - maxDepthBelow;
        return withinTop && withinBottom;
    }
}
