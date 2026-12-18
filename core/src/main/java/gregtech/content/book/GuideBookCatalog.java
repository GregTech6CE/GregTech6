package gregtech.content.book;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialProperty;
import gregtech.engine.machine.crucible.CrucibleReactions;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialMass;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Catalog of the 17 reachable GT6 manuals migrated to GuideME Markdown, plus live section data for
 * the dynamic alloy and element pages.
 */
public final class GuideBookCatalog {

    public record ManualEntry(
            String legacyKey, String slug, String pagePath, String defaultTitle, String langKey, boolean dynamic) {}

    public record SectionEntry(String title, List<String> lines) {}

    private static final List<ManualEntry> MANUALS = List.of(
            manual("Manual_Printer", "printer", "Scanner & Printer Manual", false),
            manual("Manual_Steam", "steam", "Steam Manual", false),
            manual("Manual_Random", "random", "Tips & Tricks with GregTech Six", false),
            manual("Manual_Enchantments", "enchantments", "The vexing World of Enchantments", false),
            manual("Manual_Hunting_Creeper", "hunting_creeper", "Hunting Guide for Creepers", false),
            manual("Manual_Hunting_Skeleton", "hunting_skeleton", "Hunting Guide for Skeletons", false),
            manual("Manual_Hunting_Zombie", "hunting_zombie", "Hunting Guide for Zombies", false),
            manual("Manual_Hunting_Spider", "hunting_spider", "Hunting Guide for Spiders", false),
            manual("Manual_Hunting_End", "hunting_end", "Hunting Guide for the End", false),
            manual("Manual_Hunting_Blaze", "hunting_blaze", "Hunting Guide for Blazes and Ghasts", false),
            manual("Manual_Hunting_Witch", "hunting_witch", "Hunting Guide for Witches", false),
            manual("Manual_Tools", "tools", "Tool Index", false),
            manual("Manual_Smeltery", "smeltery", "Smelting Crucible Manual", false),
            manual("Manual_Extenders", "extenders", "Extenders & Filters", false),
            manual("Manual_Reactors", "reactors", "Fission Reactor Manual", false),
            manual("Manual_Alloys", "alloys", "Book of Alloys", true),
            manual("Manual_Elements", "elements", "Book of Periods", true));

    private static final Map<String, ManualEntry> BY_LEGACY_KEY;
    private static final Map<String, ManualEntry> BY_PAGE_PATH;

    static {
        Map<String, ManualEntry> byLegacy = new LinkedHashMap<>();
        Map<String, ManualEntry> byPath = new LinkedHashMap<>();
        for (ManualEntry entry : MANUALS) {
            byLegacy.put(entry.legacyKey(), entry);
            byPath.put(entry.pagePath(), entry);
        }
        BY_LEGACY_KEY = Collections.unmodifiableMap(byLegacy);
        BY_PAGE_PATH = Collections.unmodifiableMap(byPath);
    }

    private GuideBookCatalog() {}

    private static ManualEntry manual(String legacyKey, String slug, String defaultTitle, boolean dynamic) {
        return new ManualEntry(
                legacyKey, slug, "manuals/" + slug + ".md", defaultTitle, "book.gt6ce." + slug + ".title", dynamic);
    }

    public static List<ManualEntry> all() {
        return MANUALS;
    }

    public static Optional<ManualEntry> byLegacyKey(String legacyKey) {
        return legacyKey == null ? Optional.empty() : Optional.ofNullable(BY_LEGACY_KEY.get(legacyKey));
    }

    public static Optional<ManualEntry> byPagePath(String pagePath) {
        return pagePath == null ? Optional.empty() : Optional.ofNullable(BY_PAGE_PATH.get(pagePath));
    }

    /** Live crucible alloy entries ordered by output material ID. */
    public static List<SectionEntry> alloyEntries() {
        GTMaterialRegistry.postInit();
        List<CrucibleReactions.Reaction> reactions = new ArrayList<>(CrucibleReactions.allRecipes());
        reactions.sort(Comparator.comparingInt(reaction -> reaction.output().getId()));
        List<SectionEntry> entries = new ArrayList<>();
        for (CrucibleReactions.Reaction reaction : reactions) {
            GTMaterial alloy = reaction.output();
            if (!alloy.has(MaterialProperty.ALLOY)) continue;
            List<String> lines = new ArrayList<>();
            lines.add("Melting: " + alloy.getMeltingPoint() + " K");
            lines.add("Boiling: " + alloy.getBoilingPoint() + " K");
            lines.add("Components per " + reaction.yield() + ":");
            for (CrucibleReactions.Part part : reaction.parts()) {
                lines.add("  " + part.ratio() + " " + materialName(part.material()));
            }
            entries.add(new SectionEntry(materialName(alloy), List.copyOf(lines)));
        }
        return List.copyOf(entries);
    }

    /** Live visible non-antimatter element entries ordered by numeric material ID. */
    public static List<SectionEntry> elementEntries() {
        GTMaterialRegistry.postInit();
        List<GTMaterial> materials = new ArrayList<>(GTMaterialRegistry.allMaterials());
        materials.sort(Comparator.comparingInt(GTMaterial::getId));
        List<SectionEntry> entries = new ArrayList<>();
        for (GTMaterial material : materials) {
            if (!material.isValid()
                    || !material.has(MaterialProperty.ELEMENT)
                    || material.has(MaterialProperty.HIDDEN)
                    || material.has(MaterialProperty.ANTIMATTER)) continue;
            long plasma = (long) material.getBoilingPoint() * 100L;
            String density = material.getDensity() == 0 ? "???" : Float.toString(material.getDensity());
            List<String> lines = List.of(
                    "Protons / Neutrons: " + material.getProtons() + " / " + material.getNeutrons(),
                    "ID: " + material.getId(),
                    "Melting: " + material.getMeltingPoint() + " K",
                    "Boiling: " + material.getBoilingPoint() + " K",
                    "Plasma: " + plasma + " K",
                    "Density: " + density + " g/cm3",
                    "Mass: " + MaterialMass.kilograms(material, GTValues.U) + " kg/unit");
            entries.add(new SectionEntry(materialName(material), lines));
        }
        return List.copyOf(entries);
    }

    private static String materialName(GTMaterial material) {
        return material.has(MaterialProperty.ELEMENT) ? material.getName() : material.getDisplayNameFallback();
    }
}
