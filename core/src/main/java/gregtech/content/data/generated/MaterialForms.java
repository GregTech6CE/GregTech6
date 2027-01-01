package gregtech.content.data.generated;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialSentinels;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialInfoRegistry;
import java.util.List;
import java.util.Set;

/** Compatibility query facade over canonical form facts, migrated from the GT6 MT/TD import. */
public final class MaterialForms {
    private MaterialForms() {}

    /** Form groups used by the catalog, including the imported GT6 groups. */
    public static final List<String> FLAGS = List.of(
            "ARMORS",
            "CONTAINERS",
            "CONTAINERS_FLUID",
            "CONTAINERS_GAS",
            "CONTAINERS_PLASMA",
            "CONTAINERS_SOLID",
            "DENSEPLATES",
            "DIRTY_DUSTS",
            "DUSTS",
            "EMPTY",
            "FOILS",
            "GASES",
            "GEMS",
            "INGOTS",
            "INGOTS_HOT",
            "LENSES",
            "LIQUID",
            "MACHINE_CASINGS",
            "MACHINE_TOOL_HEADS",
            "MOLTEN",
            "MULTIINGOTS",
            "MULTIPLATES",
            "ORE_PROCESSING",
            "ORES",
            "PARTS",
            "PIPES",
            "PLANTS",
            "PLASMA",
            "PLATES",
            "PROJECTILES",
            "RAILS",
            "STICKS",
            "TOOLS",
            "TOOL_HEADS",
            "VAPORS",
            "WEAPONS",
            "WIRES");

    private static final Set<String> PREFIX_FORMS = Set.of(
            "blockRaw",
            "bouleGt",
            "gem",
            "gemChipped",
            "gemFlawed",
            "ingot",
            "lens",
            "plateGem",
            "plateTiny",
            "rockGt",
            "round",
            "toolHeadArrow",
            "toolHeadHammer");

    /** Accepts only the group and individual prefix names implemented by the catalog. */
    public static void validate(String material, Set<String> forms) {
        for (String form : forms) {
            if (!FLAGS.contains(form) && !PREFIX_FORMS.contains(form))
                throw new IllegalArgumentException("Unknown form '" + form + "' for material " + material);
        }
    }

    /** Canonical per-material form facts from the published auxiliary snapshot. */
    public static Set<String> of(GTMaterial material) {
        if (material == null) return Set.of();
        if (material == MaterialSentinels.EMPTY) return Set.of("EMPTY");
        if (!material.isValid()) return Set.of();
        return MaterialInfoRegistry.formsForPublication(material.resolve().getName());
    }

    /** Whether the catalog declares this form group or individual prefix for a material. */
    public static boolean has(GTMaterial material, String flag) {
        return of(material).contains(flag);
    }

    /** How many published real materials have this form flag. */
    public static int count(String flag) {
        int total = 0;
        for (var material : GTMaterialRegistry.sortedMaterials())
            if (material.resolve() == material && material.isValid() && has(material, flag)) total++;
        return total;
    }

    public static String normalize(String name) {
        StringBuilder builder = new StringBuilder(name.length());
        for (int i = 0; i < name.length(); i++) {
            char c = Character.toLowerCase(name.charAt(i));
            if (c >= 'a' && c <= 'z' || c >= '0' && c <= '9') builder.append(c);
        }
        return builder.toString();
    }
}
