package gregtech.content.worldgen;

import gregtech.api.addon.worldgen.OreVeinDeclaration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Tunable large-vein, whole-rock ore layer and wall-rock envelope settings, partitioned by dimension. */
public record OreVeinSettings(
        boolean hostMatchingEnabled,
        int intrusionHaloThickness,
        int spacingScalePercent,
        Map<String, Map<String, WorldgenDatapackConfig.LayerSpec>> layerSpecsByDimension,
        Map<String, Map<String, WorldgenDatapackConfig.VeinWeights>> veinWeightsByDimension) {
    public static final int MAX_INTRUSION_HALO = 6;
    public static final int MIN_SPACING_SCALE = 50;
    public static final int MAX_SPACING_SCALE = 200;
    public static final int DEFAULT_SPACING_SCALE = 100;
    public static final OreVeinSettings DEFAULTS =
            WorldgenDatapackConfig.defaults().oreVeinSettings(true);

    public OreVeinSettings(boolean hostMatchingEnabled, int intrusionHaloThickness, int spacingScalePercent) {
        this(
                hostMatchingEnabled,
                intrusionHaloThickness,
                spacingScalePercent,
                WorldgenDatapackConfig.current().layersByDimension(),
                WorldgenDatapackConfig.current().veinsByDimension());
    }

    public OreVeinSettings {
        intrusionHaloThickness = Math.max(0, Math.min(MAX_INTRUSION_HALO, intrusionHaloThickness));
        spacingScalePercent = Math.max(MIN_SPACING_SCALE, Math.min(MAX_SPACING_SCALE, spacingScalePercent));
        layerSpecsByDimension = freeze(layerSpecsByDimension);
        veinWeightsByDimension = freeze(veinWeightsByDimension);
    }

    private static <T> Map<String, Map<String, T>> freeze(Map<String, Map<String, T>> source) {
        if (source == null || source.isEmpty()) return Map.of();
        var outer = new LinkedHashMap<String, Map<String, T>>(source.size());
        source.forEach((dim, inner) -> outer.put(dim, Collections.unmodifiableMap(new LinkedHashMap<>(inner))));
        return Collections.unmodifiableMap(outer);
    }

    public WorldgenDatapackConfig.LayerSpec layerSpec(String name) {
        return layerSpec(OreVeinDeclaration.OVERWORLD, name);
    }

    public WorldgenDatapackConfig.LayerSpec layerSpec(String dimension, String name) {
        var dimMap = layerSpecsByDimension.get(dimension);
        return dimMap == null ? null : dimMap.get(WorldgenDatapackConfig.canonicalDepositName(name));
    }

    public WorldgenDatapackConfig.VeinWeights veinWeight(String dimension, String name) {
        var dimMap = veinWeightsByDimension.get(dimension);
        if (dimMap == null) return WorldgenDatapackConfig.VeinWeights.BASE;
        var weights = dimMap.get(WorldgenDatapackConfig.canonicalDepositName(name));
        return weights != null ? weights : WorldgenDatapackConfig.VeinWeights.BASE;
    }
}
