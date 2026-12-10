package gregtech.content.block;

import java.util.List;
import java.util.Map;

/** Original GT6 rock-ore and crystal-ore descriptors; platform blocks only construct and read these data. */
public final class SpecialOreDefinitions {
    public record RockSpec(String material, int harvestLevel, float hardnessMultiplier, boolean flammable) {}

    private static final Map<String, RockSpec> ROCKS = Map.ofEntries(
            Map.entry("ore_anthracite", new RockSpec("Coal", 0, 0.5F, true)),
            Map.entry("ore_lignite", new RockSpec("Lignite", 0, 0.5F, true)),
            Map.entry("ore_salt", new RockSpec("NaCl", 1, 1.0F, false)),
            Map.entry("ore_rocksalt", new RockSpec("KCl", 1, 1.0F, false)),
            Map.entry("ore_bauxite", new RockSpec("Bauxite", 2, 2.0F, false)),
            Map.entry("ore_oil", new RockSpec("Oilshale", 1, 0.5F, true)),
            Map.entry("ore_gypsum", new RockSpec("Gypsum", 0, 0.5F, false)),
            Map.entry("ore_milkyquartz", new RockSpec("MilkyQuartz", 1, 1.0F, false)),
            Map.entry("ore_netherquartz", new RockSpec("NetherQuartz", 1, 1.0F, false)));
    public static final List<String> ORDERED_ICONS = List.of(
            "crystal_ore_arsenopyrite",
            "crystal_ore_chalcopyrite",
            "crystal_ore_cinnabar",
            "crystal_ore_cobaltite",
            "crystal_ore_galena",
            "crystal_ore_kesterite",
            "crystal_ore_molybdenite",
            "crystal_ore_pyrite",
            "crystal_ore_sphalerite",
            "crystal_ore_stannite",
            "crystal_ore_stibnite",
            "crystal_ore_tetrahedrite",
            "ore_anthracite",
            "ore_bauxite",
            "ore_gypsum",
            "ore_lignite",
            "ore_milkyquartz",
            "ore_netherquartz",
            "ore_oil",
            "ore_rocksalt",
            "ore_salt");

    private SpecialOreDefinitions() {}

    public static Map<String, RockSpec> rocks() {
        return ROCKS;
    }

    /**
     * Registry id of the Overworld whole-rock ore block ({@code block_ore_*}) for a GT material
     * name, or {@code null} when the material generates as an embedded {@code OreBlock}.
     */
    public static String overworldRockOreBlockId(String materialName) {
        if (materialName == null) return null;
        return switch (materialName) {
            case "Coal" -> "block_ore_anthracite";
            case "Lignite" -> "block_ore_lignite";
            case "Salt", "NaCl" -> "block_ore_salt";
            case "Sylvite", "KCl" -> "block_ore_rocksalt";
            case "Bauxite" -> "block_ore_bauxite";
            case "OilShale", "Oilshale" -> "block_ore_oil";
            case "Gypsum" -> "block_ore_gypsum";
            case "MilkyQuartz" -> "block_ore_milkyquartz";
            default -> null;
        };
    }
}
