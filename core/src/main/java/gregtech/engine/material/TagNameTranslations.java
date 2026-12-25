package gregtech.engine.material;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Compose generated tag names from the active language without retaining a name per material/form pair. */
public final class TagNameTranslations {
    private final Map<String, String> language;
    private final Map<String, String> materials = new HashMap<>();
    private final Map<String, String> materialSlots = new HashMap<>();
    private final Map<String, String> forms = new HashMap<>();
    private final Map<String, String> terms = new HashMap<>();

    public TagNameTranslations(Map<String, String> language) {
        this.language = language;
        language.forEach((key, value) -> {
            if (key.startsWith("material.gt6ce.")) {
                String suffix = key.substring(15);
                int dot = suffix.indexOf('.');
                if (dot < 0) {
                    materials.put(normalize(suffix), value);
                } else {
                    String slot = suffix.substring(dot + 1);
                    if (MaterialNameResolver.ALLOWED_SLOTS.contains(slot)) {
                        materialSlots.put(normalize(suffix.substring(0, dot)) + "." + slot, value);
                    }
                }
            }
            if (key.startsWith("item.gt6ce.") || key.startsWith("block.gt6ce.")) {
                int start = key.startsWith("item.") ? 11 : 12;
                String suffix = key.substring(start);
                if (suffix.indexOf('.') < 0 && value.contains("%s") && value.indexOf('%') == value.lastIndexOf('%')) {
                    forms.put(normalize(suffix), value);
                }
            }
            for (String prefix :
                    new String[] {"itemGroup.gt6ce.", "emi.group.gt6ce.", "tool.gt6ce.", "gt6ce.tag.part."})
                if (key.startsWith(prefix)) terms.put(normalize(key.substring(prefix.length())), value);
        });
        // Explicit tag vocabulary takes precedence over creative-group and tool labels.
        language.forEach((key, value) -> {
            if (key.startsWith("gt6ce.tag.part.")) terms.put(normalize(key.substring(15)), value);
            if (key.startsWith("gt6ce.tag.form.")) forms.put(normalize(key.substring(15)), value);
        });
    }

    public String resolve(String key) {
        if (!key.startsWith("tag.")) return null;
        String path = key.substring(4);
        if (path.startsWith("item.")) path = path.substring(5);
        else if (path.startsWith("block.")) path = path.substring(6);
        else if (path.startsWith("fluid.")) path = path.substring(6);
        int dot = path.indexOf('.');
        if (dot < 0) return null;
        String namespace = path.substring(0, dot);
        if (!namespace.equals("gt6ce") && !namespace.equals("forge") && !namespace.equals("c")) return null;
        String exact = language.get("tag." + path);
        if (exact != null) return exact;
        path = path.substring(dot + 1);
        String[] parts = path.split("\\.");
        if (parts.length == 2) {
            boolean rawBlock = parts[0].equals("storage_blocks") && parts[1].startsWith("raw_");
            String formKey = rawBlock ? "block_raw" : alias(parts[0]);
            String matPart = rawBlock ? parts[1].substring(4) : parts[1];
            String template = forms.get(normalize(formKey));
            String material = material(matPart, slotForForm(formKey, matPart));
            if (template != null && material != null) return template.replace("%s", material);
        }
        StringBuilder result = new StringBuilder();
        for (String part : parts) {
            String translated = part(part);
            // Unknown addon/data-pack tags remain untranslated instead of masking missing entries.
            if (translated == null) return null;
            if (!result.isEmpty()) result.append(" · ");
            result.append(translated);
        }
        return result.toString();
    }

    private String material(String part) {
        return material(part, null);
    }

    private String material(String part, String slot) {
        String normalized = normalize(alias(part));
        if (slot != null) {
            String slotted = materialSlots.get(normalized + "." + slot);
            if (slotted != null) return slotted;
        }
        return materials.get(normalized);
    }

    private static String slotForForm(String formKey, String matPart) {
        return switch (normalize(formKey)) {
            case "ore", "oresmall", "oreraw", "blockraw" -> "ore";
            case "crushed",
                    "crushedtiny",
                    "crushedpurified",
                    "crushedpurifiedtiny",
                    "crushedcentrifuged",
                    "crushedcentrifugedtiny" -> "pyrite".equals(normalize(alias(matPart))) ? null : "ore";
            case "dust", "dustsmall", "dusttiny", "dustdiv72", "blockdust" -> "dust";
            case "rockgt" -> "rock";
            default -> null;
        };
    }

    private String part(String part) {
        String normalized = normalize(part);
        String value = terms.get(normalized);
        if (value != null) return value;
        value = material(part);
        if (value != null) return value;
        String aliased = alias(part);
        value = forms.get(normalize(aliased));
        if (value != null) return value.replace("%s", "").trim().replaceAll(" +", " ");
        for (String prefix : new String[] {"item.gt6ce.", "block.gt6ce.", "fluid_type.gt6ce."}) {
            value = language.get(prefix + aliased);
            if (value != null && !value.contains("%")) return value;
        }
        if (part.startsWith("raw_")) {
            value = material(part.substring(4), "ore");
            String template = language.get("block.gt6ce.block_raw");
            if (value != null && template != null) return template.replace("%s", value);
        }
        if (part.chars().allMatch(Character::isDigit)) return part;
        return null;
    }

    private static String alias(String part) {
        return switch (part) {
            case "aluminum" -> "aluminium";
            case "sulphur" -> "sulfur";
            case "elementium" -> "elven_elementium";
            case "osmium" -> "osmium_elemental";
            case "bolts" -> "bolt";
            case "dusts" -> "dust";
            case "small_dusts" -> "dust_small";
            case "tiny_dusts" -> "dust_tiny";
            case "foils" -> "foil";
            case "gears" -> "gear_gt";
            case "small_gears" -> "gear_gt_small";
            case "gems" -> "gem";
            case "ingots" -> "ingot";
            case "nuggets" -> "nugget";
            case "plates" -> "plate";
            case "raw_materials" -> "ore_raw";
            case "rings" -> "ring";
            case "rods" -> "stick";
            case "long_rods" -> "stick_long";
            case "screws" -> "screw";
            case "ores" -> "ore";
            case "casingSmall", "casingsmall" -> "item_casing";
            default -> part;
        };
    }

    private static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replace("_", "");
    }
}
