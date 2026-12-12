package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.mod.ModData;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.Materials;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialEquivalence;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests for single-tag ingredient resolution and {@link MaterialEquivalence} tag boundaries. */
class CraftingMaterialFormsTest {

    @BeforeAll
    static void initMaterials() {
        try {
            ModData.bindPresence(id -> false);
        } catch (IllegalStateException alreadyBound) {
            // Another test class in this JVM already bound loader presence.
        }
        GTMaterialRegistry.init();
        GTMaterialRegistry.postInit();
    }

    private static ResourceLocation id(String raw) {
        return ResourceLocation.tryParse(raw);
    }

    @Test
    void picksPrimaryCommonTagWhenTagsAreBound() {
        var gtPlate = id("gt6ce:plate_steel");
        var forgeTag = id("forge:plates/steel");
        var commonTag = id("c:plates/steel");
        var gtTag = id("gt6ce:plate/steel");

        var choice = CraftingMaterialForms.resolveChoice(
                List.of(gtPlate), List.of(forgeTag, commonTag, gtTag), true, tag -> Set.of(gtPlate));

        assertEquals(forgeTag, choice.tag());
        assertTrue(choice.items().isEmpty());
    }

    @Test
    void keepsPrimaryTagWhenTagsAreNotBoundYet() {
        var gtPlate = id("gt6ce:plate_steel");
        var forgeTag = id("forge:plates/steel");

        var choice = CraftingMaterialForms.resolveChoice(
                List.of(gtPlate), List.of(forgeTag, id("gt6ce:plate/steel")), false, tag -> Set.of());

        assertEquals(forgeTag, choice.tag());
        assertTrue(choice.items().isEmpty());
    }

    @Test
    void keepsExplicitItemNotCoveredByChosenTag() {
        var gtPlate = id("gt6ce:plate_steel");
        var untaggedAlias = id("othermod:untagged_steel_plate");
        var forgeTag = id("forge:plates/steel");

        var choice = CraftingMaterialForms.resolveChoice(
                List.of(gtPlate, untaggedAlias, untaggedAlias),
                List.of(forgeTag, id("gt6ce:plate/steel")),
                true,
                tag -> tag.equals(forgeTag) ? Set.of(gtPlate) : Set.of());

        assertEquals(forgeTag, choice.tag());
        assertEquals(List.of(untaggedAlias), choice.items());
    }

    @Test
    void fallsBackToGtTagWhenCommonTagsHaveNoBoundMembers() {
        var gtPlate = id("gt6ce:plate_custom");
        var forgeTag = id("forge:plates/custom");
        var gtTag = id("gt6ce:plate/custom");

        var choice = CraftingMaterialForms.resolveChoice(
                List.of(gtPlate),
                List.of(forgeTag, gtTag),
                true,
                tag -> tag.equals(gtTag) ? Set.of(gtPlate) : Set.of());

        assertEquals(gtTag, choice.tag());
        assertTrue(choice.items().isEmpty());
    }

    @Test
    void fallsBackToDeduplicatedExplicitItemsOnlyWhenBoundTagsHaveNoMatch() {
        var customItem = id("othermod:unique_form");

        var choice = CraftingMaterialForms.resolveChoice(
                List.of(customItem, customItem), List.of(id("gt6ce:plate/unique")), true, tag -> Set.of());

        assertNull(choice.tag());
        assertEquals(List.of(customItem), choice.items());
    }

    @Test
    void materialEquivalenceSeparatesEquivalentGroupsFromExportOnlyBroadGroups() {
        assertEquals("plates", MaterialEquivalence.commonGroup("plate"));
        assertEquals("plates", MaterialEquivalence.equivalentCommonGroup("plate"));
        assertEquals("plate", MaterialEquivalence.equivalentPrefixForCommonGroup("plates"));
        assertEquals(
                "plates/iron",
                MaterialEquivalence.equivalentTagPath(
                        new MaterialEquivalence.Form(MaterialPrefix.plate, Materials.Iron)));
        assertEquals("gt6ce:crafting_inputs/plates/iron", MaterialEquivalence.canonicalRecipeTag("plate", "iron"));
        assertEquals("gt6ce:crafting_inputs/rods/steel", MaterialEquivalence.canonicalRecipeTag("stick", "steel"));
        assertEquals(
                "gt6ce:crafting_inputs/long_rods/steel", MaterialEquivalence.canonicalRecipeTag("stick_long", "steel"));

        assertEquals("ores", MaterialEquivalence.commonGroup("ore"));
        assertEquals("raw_materials", MaterialEquivalence.commonGroup("oreRaw"));
        assertEquals(
                "raw_materials/iron",
                MaterialEquivalence.tagPath(new MaterialEquivalence.Form(MaterialPrefix.oreRaw, Materials.Iron)));
        assertNull(MaterialEquivalence.equivalentCommonGroup("ore"));
        assertNull(MaterialEquivalence.equivalentCommonGroup("oreRaw"));
        assertNull(MaterialEquivalence.equivalentPrefixForCommonGroup("ores"));
        assertNull(MaterialEquivalence.equivalentPrefixForCommonGroup("raw_materials"));
        assertNull(MaterialEquivalence.equivalentTagPath(
                new MaterialEquivalence.Form(MaterialPrefix.oreRaw, Materials.Iron)));
        assertEquals("gt6ce:ore/iron", MaterialEquivalence.canonicalRecipeTag("ore", "iron"));
        assertEquals("gt6ce:ore_raw/iron", MaterialEquivalence.canonicalRecipeTag("oreRaw", "iron"));
        assertEquals("gt6ce:ore_raw/iron", MaterialEquivalence.canonicalRecipeTag("ore_raw", "iron"));
        assertEquals("gt6ce:plate_curved/steel", MaterialEquivalence.canonicalRecipeTag("plateCurved", "steel"));
    }
}
