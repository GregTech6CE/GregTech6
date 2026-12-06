package gregtech.content.worldgen;

/** Tunable surface indicator policy with GT6-aligned defaults. */
public record SurfaceIndicatorSettings(
        int stratumChanceDivisor,
        int stratumMaxOreTraceDepth,
        boolean allowCaveRocks,
        int veinMinMarkers,
        int veinMaxMarkers,
        int veinMaxHeightAbove,
        int veinMaxDepthBelow,
        int bedrockAttemptsScalePercent,
        int bedrockFlowerChancePercent) {
    public static final SurfaceIndicatorSettings DEFAULTS =
            new SurfaceIndicatorSettings(128, 16, true, 1, 3, 25, 10, 100, 75);

    public SurfaceIndicatorSettings {
        stratumChanceDivisor = Math.max(0, stratumChanceDivisor);
        stratumMaxOreTraceDepth = Math.max(0, stratumMaxOreTraceDepth);
        veinMaxMarkers = Math.max(0, veinMaxMarkers);
        veinMinMarkers = Math.min(Math.max(0, veinMinMarkers), veinMaxMarkers);
        veinMaxHeightAbove = Math.max(0, veinMaxHeightAbove);
        veinMaxDepthBelow = Math.max(0, veinMaxDepthBelow);
        bedrockAttemptsScalePercent = Math.max(0, bedrockAttemptsScalePercent);
        bedrockFlowerChancePercent = Math.max(0, Math.min(100, bedrockFlowerChancePercent));
    }

    /** Inclusive vertical proximity window for placing a marker associated with a vein spanning {@code [veinMinY, veinMaxY]}. */
    public boolean allowsVeinMarkerAt(int groundY, int veinMinY, int veinMaxY) {
        return groundY <= veinMaxY + veinMaxHeightAbove && groundY >= veinMinY - veinMaxDepthBelow;
    }
}
