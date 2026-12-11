package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.mod.ModData;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.MaterialTagPack;
import gregtech.content.material.Materials;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.engine.material.MaterialTagAliases;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests for single-tag ingredient resolution and acyclic {@link MaterialTagPack} hierarchy. */
class CraftingMaterialFormsTest {
    private static final String TAG_ITEM_DIR =
//? if >=1.21.1 {
            /*"tags/item/";
*///?} else {
            "tags/items/";
//?}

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
                List.of(gtPlate),
                List.of(forgeTag, commonTag, gtTag),
                true,
                tag -> Set.of(gtPlate));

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
                List.of(customItem, customItem),
                List.of(id("gt6ce:plate/unique")),
                true,
                tag -> Set.of());

        assertNull(choice.tag());
        assertEquals(List.of(customItem), choice.items());
    }

    @Test
    void materialTagPackKeepsGtFormTagsLeafOnlyWithoutCommonTagCycles() {
        var stickPath = "gt6ce:" + TAG_ITEM_DIR + "stick/steel.json";
        var platePath = "gt6ce:" + TAG_ITEM_DIR + "plate/aluminium.json";
        var oreRawPath = "gt6ce:" + TAG_ITEM_DIR + "ore_raw/iron.json";

        assertEquals(
                List.of("gt6ce:stick_steel"),
                MaterialTagPack.compatibleValues(
                        stickPath, Set.of("gt6ce:stick_steel"), MaterialTagAliases.ALTERNATE_SPELLINGS));
        assertEquals(
                List.of("gt6ce:plate_aluminium"),
                MaterialTagPack.compatibleValues(
                        platePath, Set.of("gt6ce:plate_aluminium"), MaterialTagAliases.ALTERNATE_SPELLINGS));
        assertEquals(
                List.of("gt6ce:ore_raw_iron"),
                MaterialTagPack.compatibleValues(
                        oreRawPath, Set.of("gt6ce:ore_raw_iron"), MaterialTagAliases.ALTERNATE_SPELLINGS));
    }

    @Test
    void materialTagPackBridgesCommonAndOneWaySpellingAliasesIntoForgeTags() {
        var canonicalPath = "forge:" + TAG_ITEM_DIR + "plates/aluminium.json";
        var canonicalValues = MaterialTagPack.compatibleValues(
                canonicalPath, Set.of("gt6ce:plate_aluminium"), MaterialTagAliases.ALTERNATE_SPELLINGS);

        assertEquals("gt6ce:plate_aluminium", canonicalValues.get(0));
        assertTrue(canonicalValues.contains(Map.of("id", "#c:plates/aluminium", "required", false)));
        assertTrue(canonicalValues.contains(Map.of("id", "#forge:plates/aluminum", "required", false)));
        assertTrue(canonicalValues.contains(Map.of("id", "#c:plates/aluminum", "required", false)));

        // Alternate spelling never points back to canonical #forge: (strictly acyclic).
        var alternatePath = "forge:" + TAG_ITEM_DIR + "plates/aluminum.json";
        var alternateValues = MaterialTagPack.compatibleValues(
                alternatePath, Set.of("gt6ce:plate_aluminium"), MaterialTagAliases.ALTERNATE_SPELLINGS);
        assertTrue(alternateValues.contains(Map.of("id", "#c:plates/aluminum", "required", false)));
        assertTrue(alternateValues.contains(Map.of("id", "#c:plates/aluminium", "required", false)));
        assertFalse(alternateValues.contains(Map.of("id", "#forge:plates/aluminium", "required", false)));
    }

    @Test
    void materialEquivalenceSeparatesEquivalentGroupsFromExportOnlyBroadGroups() {
        assertEquals("plates", MaterialEquivalence.commonGroup("plate"));
        assertEquals("plates", MaterialEquivalence.equivalentCommonGroup("plate"));
        assertEquals(
                "plates/iron",
                MaterialEquivalence.equivalentTagPath(new MaterialEquivalence.Form(MaterialPrefix.plate, Materials.Iron)));
        assertEquals("forge:plates/iron", MaterialEquivalence.canonicalRecipeTag("plate", "iron"));
        assertEquals("forge:rods/steel", MaterialEquivalence.canonicalRecipeTag("stick", "steel"));
        assertEquals("forge:long_rods/steel", MaterialEquivalence.canonicalRecipeTag("stick_long", "steel"));

        assertEquals("ores", MaterialEquivalence.commonGroup("ore"));
        assertEquals("raw_materials", MaterialEquivalence.commonGroup("oreRaw"));
        assertEquals(
                "raw_materials/iron",
                MaterialEquivalence.tagPath(new MaterialEquivalence.Form(MaterialPrefix.oreRaw, Materials.Iron)));
        assertNull(MaterialEquivalence.equivalentCommonGroup("ore"));
        assertNull(MaterialEquivalence.equivalentCommonGroup("oreRaw"));
        assertNull(MaterialEquivalence.equivalentTagPath(
                new MaterialEquivalence.Form(MaterialPrefix.oreRaw, Materials.Iron)));
        assertEquals("gt6ce:ore/iron", MaterialEquivalence.canonicalRecipeTag("ore", "iron"));
        assertEquals("gt6ce:ore_raw/iron", MaterialEquivalence.canonicalRecipeTag("oreRaw", "iron"));
        assertEquals("gt6ce:ore_raw/iron", MaterialEquivalence.canonicalRecipeTag("ore_raw", "iron"));
        assertEquals("gt6ce:plate_curved/steel", MaterialEquivalence.canonicalRecipeTag("plateCurved", "steel"));
    }
}
