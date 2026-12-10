package gregtech.content.worldgen;

/** Tunable surface indicator policy for veins, rock pockets and bedrock deposits. */
public record SurfaceIndicatorSettings(
        int veinMinMarkers,
        int veinMaxMarkers,
        int veinMaxHeightAbove,
        int veinMaxDepthBelow,
        int bedrockAttemptsScalePercent,
        int bedrockFlowerChancePercent) {
    public static final SurfaceIndicatorSettings DEFAULTS =
            new SurfaceIndicatorSettings(1, 3, 25, 10, 100, 75);

    public SurfaceIndicatorSettings {
        veinMaxMarkers = Math.max(0, veinMaxMarkers);
        veinMinMarkers = Math.min(Math.max(0, veinMinMarkers), veinMaxMarkers);
        veinMaxHeightAbove = Math.max(0, veinMaxHeightAbove);
        veinMaxDepthBelow = Math.max(0, veinMaxDepthBelow);
        bedrockAttemptsScalePercent = Math.max(0, bedrockAttemptsScalePercent);
        bedrockFlowerChancePercent = Math.max(0, Math.min(100, bedrockFlowerChancePercent));
    }

    /** Inclusive vertical proximity window for placing a marker associated with a deposit spanning {@code [minY, maxY]}. */
    public boolean allowsVeinMarkerAt(int groundY, int minY, int maxY) {
        return groundY <= maxY + veinMaxHeightAbove && groundY >= minY - veinMaxDepthBelow;
    }
}
