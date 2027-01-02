package gregtech.content.tool;

import gregtech.api.material.GTMaterial;
import gregtech.content.book.GTMaterialEnchants;
import gregtech.content.recipe.generated.GTEnchantmentTable;
import gregtech.engine.tool.ToolDefinition;
import java.util.LinkedHashMap;
import java.util.Map;

/** Original MultiItemTool material enchantments and ButcheryKnife's intrinsic looting. */
public final class MaterialToolEnchantments {
    private MaterialToolEnchantments() {}

    public static Map<String, Integer> of(ToolDefinition type, GTMaterial material) {
        Map<String, Integer> result = of(
                type.isMiningTool(),
                type.isWeapon(),
                OriginalToolFlags.of(type.name()).ranged(),
                material);
        if (type == ToolDefinition.BUTCHERY_KNIFE) {
            int looting = material.getToolQuality() / 2 + 1;
            result.compute("looting", (key, existing) -> existing == null ? looting : 1 + Math.max(existing, looting));
        }
        return result;
    }

    public static Map<String, Integer> of(boolean mining, boolean weapon, boolean ranged, GTMaterial material) {
        Map<String, Integer> result = new LinkedHashMap<>();
        for (var row : GTEnchantmentTable.MATERIALS) {
            var resolved = GTMaterialEnchants.resolve(row.material());
            if (resolved == null || resolved.resolve() != material.resolve()) continue;
            for (var entry : row.entries()) {
                boolean applies = entry.kind().equals("Tools") && mining
                        || (entry.kind().equals("Damage") || entry.kind().equals("Weapons")) && weapon
                        || entry.kind().equals("Ranged") && ranged;
                if (applies) result.merge(entry.enchantment(), entry.level(), Math::max);
            }
        }
        return result;
    }
    /** Original ammo receives Damage and Ammo enchants, not the Weapons looting row. */
    public static Map<String, Integer> ammunition(GTMaterial material) {
        var result = new LinkedHashMap<String, Integer>();
        for (var row : GTEnchantmentTable.MATERIALS) {
            var resolved = GTMaterialEnchants.resolve(row.material());
            if (resolved == null || resolved.resolve() != material.resolve()) continue;
            for (var entry : row.entries())
                if (entry.kind().equals("Damage") || entry.kind().equals("Ammo"))
                    result.merge(entry.enchantment(), entry.level(), Math::max);
        }
        return result;
    }

    /** Original GT6 caliber looting multiplier: arrows/small bullets = 1, medium = 2, large = 3. */
    public static int ammoCaliberMultiplier(String prefixName) {
        if ("bulletGtLarge".equals(prefixName)) return 3;
        if ("bulletGtMedium".equals(prefixName)) return 2;
        return 1;
    }

    /** Effective ammunition enchantments for one form prefix, applying the caliber looting multiplier. */
    public static Map<String, Integer> ammunition(GTMaterial material, String prefixName) {
        int multiplier = ammoCaliberMultiplier(prefixName);
        var result = new LinkedHashMap<String, Integer>();
        for (var entry : ammunition(material).entrySet()) {
            int level = entry.getValue() * ("looting".equals(entry.getKey()) ? multiplier : 1);
            result.merge(entry.getKey(), level, Math::max);
        }
        return result;
    }

    public static String id(String name) {
        return switch (name) {
            case "disjunction", "dissolving", "werebane", "radioactivity" -> "gt6ce:" + name;
            case "butchery", "gt6ce:butchery" -> "minecraft:looting";
            case "haste", "gt_haste", "gt6ce:gt_haste" -> "minecraft:efficiency";
            case "sharpness_multi", "gt6ce:sharpness_multi" -> "minecraft:sharpness";
            case "smite_multi", "gt6ce:smite_multi" -> "minecraft:smite";
            default -> name.contains(":") ? name : "minecraft:" + name;
        };
    }
}
