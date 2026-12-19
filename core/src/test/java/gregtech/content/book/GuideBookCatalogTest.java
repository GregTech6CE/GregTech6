package gregtech.content.book;

import static org.junit.jupiter.api.Assertions.*;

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
    void catalogHasSixteenUniqueManualsAndMatchesLootTable() {
        List<GuideBookCatalog.ManualEntry> all = GuideBookCatalog.all();
        assertEquals(16, all.size());

        Set<String> legacyKeys = new HashSet<>();
        Set<String> slugs = new HashSet<>();
        Set<String> paths = new HashSet<>();
        Set<String> langKeys = new HashSet<>();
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
        }

        Set<String> dynamicKeys = all.stream()
                .filter(GuideBookCatalog.ManualEntry::dynamic)
                .map(GuideBookCatalog.ManualEntry::legacyKey)
                .collect(Collectors.toSet());
        assertEquals(Set.of("Manual_Alloys"), dynamicKeys);

        for (String dropped :
                List.of("Manual_Punch_Cards", "Manual_Microwave", "Manual_Portal_TF", "Manual_Elements")) {
            assertTrue(GuideBookCatalog.byLegacyKey(dropped).isEmpty(), "Dropped manual still present: " + dropped);
        }
        assertTrue(GuideBookCatalog.byLegacyKey(null).isEmpty());
        assertTrue(GuideBookCatalog.byPagePath(null).isEmpty());
        assertTrue(GuideBookCatalog.byPagePath("manuals/missing.md").isEmpty());

        Set<String> lootKeys = Arrays.stream(GTLootGen.rows())
                .map(row -> row.split("\\|"))
                .filter(parts -> parts.length == 5 && parts[0].equals("gt.books"))
                .map(parts -> parts[4].substring("book:".length()))
                .collect(Collectors.toSet());
        assertEquals(legacyKeys, lootKeys);
    }

    @Test
    void shelfAcceptsGuideBookAndRejectsRemovedBooks() {
        assertTrue(BookShelfRules.canPlace("gt6ce:guide_book"));
        assertTrue(BookShelfRules.canPlace("gt6ce:dusty_guide_book"));
        assertEquals(1, BookShelfRules.enchantPower("gt6ce:guide_book"));
        assertFalse(BookShelfRules.canPlace("gt6ce:book_black"));
        assertFalse(BookShelfRules.canPlace("gt6ce:dusty_material_dictionary"));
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
    }
}
