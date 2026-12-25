package gregtech.content.book;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.engine.machine.crucible.CrucibleReactions;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Catalog of the 16 reachable GT6 manuals migrated to GuideME Markdown, plus live alloy reaction
 * lookup for the dynamic alloy page.
 */
public final class GuideBookCatalog {

    public record ManualEntry(
            String legacyKey, String slug, String pagePath, String defaultTitle, String langKey, boolean dynamic) {}

    /** All crucible alloying routes that produce the same canonical alloy material. */
    public record AlloyGroup(GTMaterial alloy, List<CrucibleReactions.Reaction> routes) {}

    private static final List<ManualEntry> MANUALS = List.of(
            manual("Manual_Printer", "printer", "Scanner & Printer Manual", false),
            manual("Manual_Steam", "steam", "Steam Manual", false),
            manual("Manual_Random", "random", "Tips & Tricks with GregTech 6", false),
            manual("Manual_Enchantments", "enchantments", "The Vexing World of Enchantments", false),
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
            manual("Manual_Alloys", "alloys", "Book of Alloys", true));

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

    /** Live crucible alloy reactions filtered to {@link MaterialProperty#ALLOY}, ordered by output material ID. */
    public static List<CrucibleReactions.Reaction> alloyReactions() {
        GTMaterialRegistry.postInit();
        List<CrucibleReactions.Reaction> reactions = new ArrayList<>();
        for (CrucibleReactions.Reaction reaction : CrucibleReactions.allRecipes()) {
            if (reaction.output().has(MaterialProperty.ALLOY)) reactions.add(reaction);
        }
        reactions.sort(Comparator.comparingInt(reaction -> reaction.output().getId()));
        return List.copyOf(reactions);
    }

    /** Live crucible alloy reactions grouped by canonical output alloy, preserving ID and route order. */
    public static List<AlloyGroup> groupedAlloyReactions() {
        return groupAlloyReactions(alloyReactions());
    }

    /** Groups crucible alloy reactions by canonical output material without dropping or reordering routes. */
    public static List<AlloyGroup> groupAlloyReactions(List<CrucibleReactions.Reaction> reactions) {
        Map<GTMaterial, List<CrucibleReactions.Reaction>> grouped = new LinkedHashMap<>();
        for (CrucibleReactions.Reaction reaction : reactions) {
            GTMaterial alloy = reaction.output().resolve();
            grouped.computeIfAbsent(alloy, ignored -> new ArrayList<>()).add(reaction);
        }
        List<AlloyGroup> result = new ArrayList<>(grouped.size());
        for (var entry : grouped.entrySet()) {
            result.add(new AlloyGroup(entry.getKey(), List.copyOf(entry.getValue())));
        }
        return List.copyOf(result);
    }
}
