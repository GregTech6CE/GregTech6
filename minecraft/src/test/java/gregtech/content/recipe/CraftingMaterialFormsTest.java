package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.MaterialTagPack;
import gregtech.content.material.Materials;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.engine.material.MaterialTagAliases;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** Unit tests for single-tag ingredient resolution and {@link MaterialTagPack} common-tag bridging. */
class CraftingMaterialFormsTest {
    private static ResourceLocation id(String raw) {
        return ResourceLocation.tryParse(raw);
    }

    @Test
    void picksPrimaryGtTagWhenTagsAreBound() {
        var gtPlate = id("gt6ce:plate_steel");
        var gtTag = id("gt6ce:plate/steel");
        var forgeTag = id("forge:plates/steel");
        var commonTag = id("c:plates/steel");

        var choice = CraftingMaterialForms.resolveChoice(
                List.of(gtPlate),
                List.of(gtTag, forgeTag, commonTag),
                true,
                tag -> Set.of(gtPlate));

        assertEquals(gtTag, choice.tag());
        assertTrue(choice.items().isEmpty());
    }

    @Test
    void keepsPrimaryTagWhenTagsAreNotBoundYet() {
        var gtPlate = id("gt6ce:plate_steel");
        var gtTag = id("gt6ce:plate/steel");

        var choice = CraftingMaterialForms.resolveChoice(
                List.of(gtPlate), List.of(gtTag, id("forge:plates/steel")), false, tag -> Set.of());

        assertEquals(gtTag, choice.tag());
        assertTrue(choice.items().isEmpty());
    }

    @Test
    void keepsExplicitItemNotCoveredByChosenTag() {
        var gtPlate = id("gt6ce:plate_steel");
        var untaggedAlias = id("othermod:untagged_steel_plate");
        var gtTag = id("gt6ce:plate/steel");

        var choice = CraftingMaterialForms.resolveChoice(
                List.of(gtPlate, untaggedAlias, untaggedAlias),
                List.of(gtTag, id("forge:plates/steel")),
                true,
                tag -> tag.equals(gtTag) ? Set.of(gtPlate) : Set.of());

        assertEquals(gtTag, choice.tag());
        assertEquals(List.of(untaggedAlias), choice.items());
    }

    @Test
    void fallsBackToCommonTagWhenPrimaryGtTagHasNoBoundMembers() {
        var externalPlate = id("othermod:custom_plate");
        var gtTag = id("gt6ce:plate/custom");
        var forgeTag = id("forge:plates/custom");

        var choice = CraftingMaterialForms.resolveChoice(
                List.of(externalPlate),
                List.of(gtTag, forgeTag),
                true,
                tag -> tag.equals(forgeTag) ? Set.of(externalPlate) : Set.of());

        assertEquals(forgeTag, choice.tag());
        assertTrue(choice.items().isEmpty());
    }

    @Test
    void fallsBackToDeduplicatedExplicitItemsOnlyWhenBoundTagsHaveNoMatch() {
        var customItem = id("othermod:unique_form");

        var choice = CraftingMaterialForms.resolveChoice(
                List.of(customItem, customItem),
                List.of(id("gt6ce:plate/unique")),
                true,
                tag -> Set.of());

        assertNull(choice.tag());
        assertEquals(List.of(customItem), choice.items());
    }

    @Test
    void materialTagPackBridgesForgeCommonAndAliasesIntoGtFormTags() {
        var path =
//? if >=1.21.1 {
                /*"gt6ce:tags/item/plate/aluminium.json";
*///?} else {
                "gt6ce:tags/items/plate/aluminium.json";
//?}
        var values = MaterialTagPack.compatibleValues(
                path, Set.of("gt6ce:plate_aluminium"), MaterialTagAliases.ALTERNATE_SPELLINGS);

        assertEquals("gt6ce:plate_aluminium", values.get(0));
        assertTrue(values.contains(Map.of("id", "#forge:plates/aluminium", "required", false)));
        assertTrue(values.contains(Map.of("id", "#c:plates/aluminium", "required", false)));
        assertTrue(values.contains(Map.of("id", "#forge:plates/aluminum", "required", false)));
        assertTrue(values.contains(Map.of("id", "#c:plates/aluminum", "required", false)));
    }

    @Test
    void materialTagPackSkipsAggregateAnyTagsWhenBridgingCommonTags() {
        var path =
//? if >=1.21.1 {
                /*"gt6ce:tags/item/plate/any_iron_or_steel.json";
*///?} else {
                "gt6ce:tags/items/plate/any_iron_or_steel.json";
//?}
        var values = MaterialTagPack.compatibleValues(
                path, Set.of("#gt6ce:plate/iron"), MaterialTagAliases.ALTERNATE_SPELLINGS);

        assertEquals(List.of("#gt6ce:plate/iron"), values);
    }

    @Test
    void materialTagPackSkipsOreAndOreRawWhenBridgingCommonTags() {
        var orePath =
//? if >=1.21.1 {
                /*"gt6ce:tags/item/ore/iron.json";
*///?} else {
                "gt6ce:tags/items/ore/iron.json";
//?}
        var oreRawPath =
//? if >=1.21.1 {
                /*"gt6ce:tags/item/ore_raw/iron.json";
*///?} else {
                "gt6ce:tags/items/ore_raw/iron.json";
//?}

        assertEquals(
                List.of("gt6ce:ore_iron"),
                MaterialTagPack.compatibleValues(
                        orePath, Set.of("gt6ce:ore_iron"), MaterialTagAliases.ALTERNATE_SPELLINGS));
        assertEquals(
                List.of("gt6ce:ore_raw_iron"),
                MaterialTagPack.compatibleValues(
                        oreRawPath, Set.of("gt6ce:ore_raw_iron"), MaterialTagAliases.ALTERNATE_SPELLINGS));
    }

    @Test
    void materialEquivalenceSeparatesEquivalentGroupsFromExportOnlyBroadGroups() {
        assertEquals("plates", MaterialEquivalence.commonGroup("plate"));
        assertEquals("plates", MaterialEquivalence.equivalentCommonGroup("plate"));
        assertEquals("long_rods", MaterialEquivalence.equivalentCommonGroupForSnake("stick_long"));
        assertEquals("plates/iron", MaterialEquivalence.equivalentTagPath(
                new MaterialEquivalence.Form(MaterialPrefix.plate, Materials.Iron)));

        assertEquals("ores", MaterialEquivalence.commonGroup("ore"));
        assertEquals("raw_materials", MaterialEquivalence.commonGroup("oreRaw"));
        assertEquals("raw_materials/iron", MaterialEquivalence.tagPath(
                new MaterialEquivalence.Form(MaterialPrefix.oreRaw, Materials.Iron)));
        assertNull(MaterialEquivalence.equivalentCommonGroup("ore"));
        assertNull(MaterialEquivalence.equivalentCommonGroup("oreRaw"));
        assertNull(MaterialEquivalence.equivalentCommonGroupForSnake("ore"));
        assertNull(MaterialEquivalence.equivalentCommonGroupForSnake("ore_raw"));
        assertNull(MaterialEquivalence.equivalentTagPath(
                new MaterialEquivalence.Form(MaterialPrefix.oreRaw, Materials.Iron)));
    }
}
