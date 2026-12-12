package gregtech.content.worldgen;

import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.content.worldgen.GTBedrockOres.BedrockOre;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Deterministic ownership mapping from bedrock deposits to their controlling ore vein or whole-rock
 * ore layer so the 4th entry of a vein's {@code [small, medium, large, bedrock]} weight tuple (or
 * an ore layer's {@code bedrock_weight}) scales or disables the expected bedrock deposits.
 *
 * <p>Explicit ownership declarations come from {@code data/gt6ce/gt6ce_worldgen/bedrock_ores.json}
 * (inline {@code owners} on per-deposit specs or the {@code explicit_owners} map); remaining
 * Overworld deposits fall back to Overworld veins/layers whose primary ({@code top}/{@code bottom})
 * material matches the bedrock ore material.
 */
public final class BedrockVeinMapping {
    private BedrockVeinMapping() {}

    private static Map<String, List<String>> primaryOwners(String dimension, WorldgenDatapackConfig config) {
        var map = new LinkedHashMap<String, LinkedHashSet<String>>();
        var source = config != null ? config : WorldgenDatapackConfig.defaults();
        var layers = source.layersByDimension().get(dimension);
        if (layers != null) {
            layers.forEach((name, spec) -> {
                addPrimaryName(map, spec.top(), name);
                addPrimaryName(map, spec.bottom(), name);
            });
        }
        var veins = source.veinSpecsByDimension().get(dimension);
        if (veins != null) {
            veins.forEach((name, spec) -> {
                addPrimaryName(map, spec.top(), name);
                addPrimaryName(map, spec.bottom(), name);
            });
        }
        for (var addonVein : OreSourceCatalog.publishedAddonVeins(dimension)) {
            addPrimaryName(map, addonVein.top().resolve().getName(), addonVein.name());
            addPrimaryName(map, addonVein.bottom().resolve().getName(), addonVein.name());
        }
        var frozen = new LinkedHashMap<String, List<String>>(map.size());
        map.forEach((k, v) -> frozen.put(k, List.copyOf(v)));
        return Map.copyOf(frozen);
    }

    private static void addPrimaryName(Map<String, LinkedHashSet<String>> map, String materialName, String veinName) {
        if (materialName == null || materialName.isBlank()) return;
        var resolved =
                gregtech.engine.material.GTMaterialRegistry.get(materialName).resolve();
        String key = resolved.isValid() && resolved.getName() != null ? resolved.getName() : materialName;
        map.computeIfAbsent(key.toLowerCase(Locale.ROOT), ignored -> new LinkedHashSet<>())
                .add(veinName);
    }

    /** Returns the controlling Overworld deposit names for {@code ore} under the active datapack config. */
    public static List<String> ownersOf(BedrockOre ore) {
        return ownersOf(OreVeinDeclaration.OVERWORLD, ore, WorldgenDatapackConfig.current());
    }

    /** Returns the controlling Overworld deposit names for {@code ore}, or empty for orphan ores. */
    public static List<String> ownersOf(BedrockOre ore, WorldgenDatapackConfig config) {
        return ownersOf(OreVeinDeclaration.OVERWORLD, ore, config);
    }

    /** Returns the controlling deposit names for {@code ore} in {@code dimension}, or empty when unmapped. */
    public static List<String> ownersOf(String dimension, BedrockOre ore, WorldgenDatapackConfig config) {
        if (ore == null) return List.of();
        var source = config != null ? config : WorldgenDatapackConfig.defaults();
        String name = ore.name().toLowerCase(Locale.ROOT);
        String material = ore.material().resolve().getName().toLowerCase(Locale.ROOT);
        var declared = source.bedrock().ownersFor(dimension, name, material);
        if (declared != null) return declared;
        if (!OreVeinDeclaration.OVERWORLD.equals(dimension)) return List.of();
        return primaryOwners(dimension, source).getOrDefault(material, List.of());
    }

    /**
     * Resolves the effective integer-percent bedrock weight ({@code 100 = 1x}, {@code 0 = disabled}) for
     * an Overworld bedrock deposit from {@code config}.
     */
    public static int weightPercent(BedrockOre ore, WorldgenDatapackConfig config) {
        return weightPercent(OreVeinDeclaration.OVERWORLD, ore, config);
    }

    /**
     * Resolves the effective integer-percent bedrock weight ({@code 100 = 1x}, {@code 0 = disabled}) for
     * a bedrock deposit in {@code dimension} from {@code config}.
     *
     * <p>When a deposit has multiple owners (for example {@code pyrite} shared by {@code chalcopyrite}
     * and {@code gold}), any non-zero owner keeps it enabled and the maximum active owner weight wins;
     * setting all owners to {@code 0} disables it.
     */
    public static int weightPercent(String dimension, BedrockOre ore, WorldgenDatapackConfig config) {
        if (config == null) return WorldgenDatapackConfig.BASE_WEIGHT;
        List<String> owners = ownersOf(dimension, ore, config);
        if (owners.isEmpty()) return WorldgenDatapackConfig.BASE_WEIGHT;
        int best = 0;
        for (String owner : owners) {
            var layer = config.layer(dimension, owner);
            int w = layer != null
                    ? layer.bedrockWeight()
                    : config.veinWeights(dimension, owner).bedrock();
            if (w > best) best = w;
        }
        return best;
    }
}
