package gregtech.content.worldgen;

import gregtech.api.material.GTMaterial;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Bedrock-specific eligibility, indicator flowers and baseline rarity loaded from {@code bedrock_ores.json}. */
public final class GTBedrockOres {
    public static final int DEFAULT_DENSITY_PERCENT = 100;

    private GTBedrockOres() {}

    public enum Depth {
        SHALLOW,
        DEEP,
        NEUTRAL
    }

    public record BedrockOre(String name, GTMaterial material, int chance, String flowerId, Depth depth) {
        public BedrockOre(String name, GTMaterial material, int chance, String flowerId) {
            this(name, material, chance, flowerId, Depth.NEUTRAL);
        }

        public BedrockOre withChance(int divisor) {
            return new BedrockOre(name, material, divisor, flowerId, depth);
        }
    }

    /** Historical overrides keep rare deposits, flower pairs and existing per-ore configuration keys. */
    record DepositOverride(String name, int divisor, String flower) {}

    static Set<GTMaterial> historicalMaterials() {
        return WorldgenDatapackConfig.current().bedrock().historicalMaterials();
    }

    static List<DepositOverride> overworld(GTMaterial material, int primaryVeinWeight) {
        var bedrock = WorldgenDatapackConfig.current().bedrock();
        var overrides = bedrock.overridesForMaterial(material.getName());
        if (!overrides.isEmpty()) {
            return overrides.stream()
                    .map(spec -> new DepositOverride(spec.name(), spec.divisor(), spec.flowerId()))
                    .toList();
        }
        String name = material.getName().toLowerCase(Locale.ROOT);
        if (primaryVeinWeight == 0 || bedrock.historicalNames().contains(name)) return List.of();
        int divisor = Math.max(8000, 1_600_000 / primaryVeinWeight);
        return List.of(new DepositOverride(name, divisor, null));
    }

    static void registerFixedDimensions(OreSourceCatalog.Builder catalog) {
        var bedrock = WorldgenDatapackConfig.current().bedrock();
        for (String dimension : bedrock.fixedDimensions()) {
            for (BedrockOre ore : bedrock.dimensionOres(dimension)) {
                catalog.bedrock(dimension, ore.name(), ore.material(), ore.chance(), ore.flowerId());
            }
        }
    }
}
