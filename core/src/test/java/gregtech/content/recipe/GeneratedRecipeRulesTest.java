package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.content.loot.MobDropRules;
import gregtech.content.recipe.generated.GTLootGen;
import gregtech.engine.tool.ToolDefinition;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Structural invariants for the migrated RecipePublishing rule tables in core. */
final class GeneratedRecipeRulesTest {
    @Test
    void clayMoldRulesAreCompleteAndUnique() {
        var recipes = ClayMoldRecipeRules.recipes();
        assertEquals(415, recipes.size());
        assertTrue(recipes.stream()
                .noneMatch(row ->
                        row.path().contains("clay_arrow_mold") || row.result().equals("gt6ce:clay_arrow_mold")));
        assertEquals(
                269,
                recipes.stream().flatMap(row -> row.forms().stream()).distinct().count());
        Set<String> paths = new HashSet<>();
        for (var recipe : recipes) {
            assertTrue(paths.add(recipe.path()), "duplicate clay mold path " + recipe.path());
        }
    }

    @Test
    void vanillaArrowsKeepTheirRecipeAndLootWeights() {
        assertTrue(VanillaCraftingReplacements.rows().stream()
                .noneMatch(row -> row.id().equals("minecraft:arrow")));
        var loot = Arrays.asList(GTLootGen.rows());
        assertTrue(loot.contains("van.PYRAMID_JUNGLE_DISPENSER|21|8|16|v:arrow:1"));
        assertTrue(loot.contains("van.STRONGHOLD_CORRIDOR|6|16|48|v:arrow:1"));
        assertTrue(loot.contains("van.STRONGHOLD_CORRIDOR|6|8|24|v:arrow:1"));
        assertTrue(loot.stream().noneMatch(row -> row.contains(":arrowGt") || row.contains(":toolHeadArrow:")));
        assertEquals(4, Collections.frequency(MobDropRules.SKELETON_RARE, "v:arrow:1"));
        assertEquals(7, MobDropRules.SKELETON_RARE.size());
    }

    @Test
    void gunsAndCasingDiesAreNotBuiltinItems() {
        var guns = Set.of("pistol", "carbine", "rifle");
        assertTrue(Arrays.stream(ToolDefinition.values()).noneMatch(tool -> guns.contains(tool.id())));
        assertTrue(Arrays.stream(TechnologicalItemDefinitions.IDS)
                .noneMatch(id -> id.startsWith("press_bullet_casing_shape_")));
    }

    @Test
    void extruderShapeRulesAreCompleteAndUnique() {
        var recipes = ExtruderShapeRecipeRules.recipes();
        assertEquals(78, recipes.size());
        Set<String> paths = new HashSet<>();
        for (var recipe : recipes) {
            assertTrue(paths.add(recipe.path()), "duplicate extruder shape path " + recipe.path());
        }
    }

    @Test
    void energyEquipmentRulesAreCompleteAndUnique() {
        assertEquals(126, EnergyEquipmentRecipeRules.ROWS.size());
        Set<String> paths = new HashSet<>();
        for (var row : EnergyEquipmentRecipeRules.ROWS) {
            assertTrue(paths.add(row.jsonPath()), "duplicate energy equipment path " + row.jsonPath());
        }
    }

    @Test
    void componentAndSmelteryRulesAreCompleteAndUnique() {
        var rows = ComponentAndSmelteryRecipeRules.all();
        assertEquals(215, rows.size());
        Set<String> paths = new HashSet<>();
        for (var row : rows) {
            assertTrue(paths.add(row.path()), "duplicate component/smeltery path " + row.path());
        }
    }
}
