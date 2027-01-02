package gregtech.content.book;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.material.MaterialProperty;
import gregtech.content.material.MaterialTestFixture;
import gregtech.content.recipe.generated.GTLootGen;
import gregtech.engine.machine.crucible.CrucibleReactions;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class GuideBookCatalogTest {

    @BeforeAll
    static void initMaterials() {
        MaterialTestFixture.ensureInitialized();
    }

    @Test
    void catalogManualsAreUniqueConsistentAndMatchLootTable() {
        List<GuideBookCatalog.ManualEntry> all = GuideBookCatalog.all();
        assertFalse(all.isEmpty(), "GuideBookCatalog must declare manuals");

        Set<String> legacyKeys = new HashSet<>();
        Set<String> slugs = new HashSet<>();
        Set<String> paths = new HashSet<>();
        Set<String> langKeys = new HashSet<>();
        boolean hasStaticManual = false;
        for (GuideBookCatalog.ManualEntry entry : all) {
            assertTrue(legacyKeys.add(entry.legacyKey()), "Duplicate legacyKey: " + entry.legacyKey());
            assertTrue(slugs.add(entry.slug()), "Duplicate slug: " + entry.slug());
            assertTrue(paths.add(entry.pagePath()), "Duplicate pagePath: " + entry.pagePath());
            assertTrue(langKeys.add(entry.langKey()), "Duplicate langKey: " + entry.langKey());
            assertEquals("manuals/" + entry.slug() + ".md", entry.pagePath());
            assertEquals("book.gt6ce." + entry.slug() + ".title", entry.langKey());
            assertFalse(entry.defaultTitle().isBlank(), entry.legacyKey());
            assertEquals(Optional.of(entry), GuideBookCatalog.byLegacyKey(entry.legacyKey()));
            assertEquals(Optional.of(entry), GuideBookCatalog.byPagePath(entry.pagePath()));
            if (!entry.dynamic()) {
                hasStaticManual = true;
            }
        }
        assertTrue(hasStaticManual, "GuideBookCatalog must contain static Markdown manuals");
        assertTrue(
                GuideBookCatalog.byLegacyKey("Manual_Alloys")
                        .map(GuideBookCatalog.ManualEntry::dynamic)
                        .orElse(false),
                "Manual_Alloys must remain a dynamic manual");

        assertTrue(GuideBookCatalog.byLegacyKey(null).isEmpty());
        assertTrue(GuideBookCatalog.byLegacyKey("Manual_Unknown_Key").isEmpty());
        assertTrue(GuideBookCatalog.byPagePath(null).isEmpty());
        assertTrue(GuideBookCatalog.byPagePath("manuals/missing.md").isEmpty());

        Set<String> lootKeys = Arrays.stream(GTLootGen.rows())
                .map(row -> row.split("\\|"))
                .filter(parts -> parts.length == 5 && parts[0].equals("gt.books"))
                .map(parts -> parts[4].substring("book:".length()))
                .collect(Collectors.toSet());
        assertEquals(legacyKeys, lootKeys, "gt.books loot table must stay in 1:1 correspondence with GuideBookCatalog");
    }

    @Test
    void shelfAcceptsGuideBooksAndRejectsUnrelatedItems() {
        assertTrue(BookShelfRules.canPlace("gt6ce:guide_book"));
        assertTrue(BookShelfRules.canPlace("gt6ce:dusty_guide_book"));
        assertTrue(BookShelfRules.canPlace("minecraft:book"));
        assertTrue(BookShelfRules.canPlace("minecraft:enchanted_book"));
        assertTrue(BookShelfRules.canPlace("minecraft:paper"));
        assertEquals(1, BookShelfRules.enchantPower("gt6ce:guide_book"));
        assertEquals(1, BookShelfRules.enchantPower("gt6ce:dusty_guide_book"));
        assertEquals(2, BookShelfRules.enchantPower("minecraft:enchanted_book"));
        assertEquals(0, BookShelfRules.enchantPower("minecraft:paper"));
        assertTrue(BookShelfRules.canAutoExtract("gt6ce:guide_book"));
        assertFalse(BookShelfRules.canAutoExtract("minecraft:lever"));

        assertFalse(BookShelfRules.canPlace("minecraft:iron_ingot"));
        assertFalse(BookShelfRules.canPlace("gt6ce:unknown_non_book"));
        assertEquals(0, BookShelfRules.enchantPower("minecraft:iron_ingot"));
    }

    @Test
    void dynamicAlloyReactionsPopulateSortedFromLiveData() {
        List<CrucibleReactions.Reaction> alloys = GuideBookCatalog.alloyReactions();
        assertFalse(alloys.isEmpty());
        assertTrue(alloys.stream()
                .allMatch(r ->
                        r.output().has(MaterialProperty.ALLOY) && !r.parts().isEmpty()));
        assertTrue(alloys.stream().anyMatch(r -> r.output().getName().equals("Bronze")));
        for (int i = 1; i < alloys.size(); i++) {
            assertTrue(
                    alloys.get(i - 1).output().getId() <= alloys.get(i).output().getId());
        }

        List<GuideBookCatalog.AlloyGroup> grouped = GuideBookCatalog.groupedAlloyReactions();
        assertFalse(grouped.isEmpty());
        Set<Integer> seenIds = new HashSet<>();
        int totalRoutes = 0;
        for (GuideBookCatalog.AlloyGroup group : grouped) {
            assertTrue(
                    seenIds.add(group.alloy().getId()),
                    "Duplicate alloy group: " + group.alloy().getName());
            assertFalse(
                    group.routes().isEmpty(),
                    "Empty alloy group: " + group.alloy().getName());
            totalRoutes += group.routes().size();
        }
        assertEquals(alloys.size(), totalRoutes, "Grouping must preserve every alloy reaction route");
    }
}
