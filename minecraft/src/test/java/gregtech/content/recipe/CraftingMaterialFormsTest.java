package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.material.GTMaterial;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.MaterialPrefixes;
import gregtech.engine.material.FormIdentity;
import gregtech.engine.material.MaterialTagAliases;
import gregtech.engine.material.MaterialTagNames;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** Unit tests for single-tag ingredient resolution and {@link MaterialTagNames} tag boundaries. */
class CraftingMaterialFormsTest {

    private static ResourceLocation id(String raw) {
        return ResourceLocation.tryParse(raw);
    }

    @Test
    void picksCanonicalTagWhenTagsAreBound() {
        var gtPlate = id("gt6ce:plate_steel");
        var consumerTag = id("gt6ce:crafting_inputs/plates/steel");

        var choice = CraftingMaterialForms.resolveChoice(
                List.of(gtPlate),
                consumerTag,
                true,
                tag -> tag.equals(consumerTag) ? Set.of(gtPlate, id("minecraft:wooden_hoe")) : Set.of());

        assertEquals(consumerTag, choice.tag());
        assertTrue(choice.items().isEmpty());
    }

    @Test
    void keepsCanonicalTagWhenTagsAreNotBoundYet() {
        var gtPlate = id("gt6ce:plate_steel");
        var consumerTag = id("gt6ce:crafting_inputs/plates/steel");

        var choice = CraftingMaterialForms.resolveChoice(List.of(gtPlate), consumerTag, false, tag -> Set.of());

        assertEquals(consumerTag, choice.tag());
        assertTrue(choice.items().isEmpty());
    }

    @Test
    void keepsExplicitItemNotCoveredByCanonicalTag() {
        var gtOre = id("gt6ce:ore_iron");
        var externalOre = id("othermod:iron_ore");
        var gtOreTag = id("gt6ce:ore/iron");

        var choice = CraftingMaterialForms.resolveChoice(
                List.of(gtOre, externalOre, externalOre),
                gtOreTag,
                true,
                tag -> tag.equals(gtOreTag) ? Set.of(gtOre) : Set.of());

        assertEquals(gtOreTag, choice.tag());
        assertEquals(List.of(externalOre), choice.items());
    }

    @Test
    void fallsBackToDeduplicatedExplicitItemsWhenCanonicalTagHasNoBoundMembers() {
        var customItem = id("othermod:unique_form");

        var choice = CraftingMaterialForms.resolveChoice(
                List.of(customItem, customItem), id("gt6ce:crafting_inputs/plates/unique"), true, tag -> Set.of());

        assertNull(choice.tag());
        assertEquals(List.of(customItem), choice.items());
    }

    @Test
    void restrictedConversionKeepsValidTagMembersAndUncoveredAliasesWithoutWideningTheSlot() {
        var clay = id("gt6ce:dust_clay");
        var red = id("gt6ce:dust_clayred");
        var alias = id("other:clay_powder");
        var broad = id("gt6ce:crafting_inputs/dusts/clay");
        var choice = CraftingMaterialForms.conversionChoice(
                List.of(red, clay, alias, alias), broad, Set.of(clay, red), item -> !red.equals(item));

        assertNull(choice.tag());
        assertEquals(List.of(clay, alias), choice.items());
    }

    @Test
    void materialEquivalenceSeparatesEquivalentGroupsFromExportOnlyBroadGroups() {
        MaterialPrefixes.bootstrap();
        var iron = new GTMaterial(1, "Iron", "Iron", 0xFFFFFF);

        assertEquals("plates", MaterialTagNames.commonGroup("plate"));
        assertEquals("plates", MaterialTagNames.equivalentCommonGroup("plate"));
        assertEquals("plate", MaterialTagNames.equivalentPrefixForCommonGroup("plates"));
        assertEquals("plates/iron", MaterialTagNames.equivalentTagPath(FormIdentity.item(MaterialPrefix.plate, iron)));
        assertEquals("gt6ce:crafting_inputs/plates/iron", MaterialTagNames.canonicalRecipeTag("plate", "iron"));
        assertEquals("gt6ce:crafting_inputs/rods/steel", MaterialTagNames.canonicalRecipeTag("stick", "steel"));
        assertEquals(
                "gt6ce:crafting_inputs/long_rods/steel", MaterialTagNames.canonicalRecipeTag("stick_long", "steel"));

        assertEquals("ores", MaterialTagNames.commonGroup("ore"));
        assertEquals("raw_materials", MaterialTagNames.commonGroup("oreRaw"));
        assertEquals("raw_materials/iron", MaterialTagNames.tagPath(FormIdentity.item(MaterialPrefix.oreRaw, iron)));
        assertNull(MaterialTagNames.equivalentCommonGroup("ore"));
        assertNull(MaterialTagNames.equivalentCommonGroup("oreRaw"));
        assertNull(MaterialTagNames.equivalentPrefixForCommonGroup("ores"));
        assertNull(MaterialTagNames.equivalentPrefixForCommonGroup("raw_materials"));
        assertNull(MaterialTagNames.equivalentTagPath(FormIdentity.item(MaterialPrefix.oreRaw, iron)));
        assertEquals("gt6ce:ore_raw/iron", MaterialTagNames.canonicalRecipeTag("oreRaw", "iron"));
        assertEquals("gt6ce:ore_raw/iron", MaterialTagNames.canonicalRecipeTag("ore_raw", "iron"));
        assertEquals("gt6ce:ore/iron", MaterialTagNames.canonicalRecipeTag("ore", "iron"));
        assertEquals("gt6ce:plate_curved/iron", MaterialTagNames.canonicalRecipeTag("plateCurved", "iron"));
        assertEquals("itemCasing", MaterialPrefix.itemCasing.getName());
        assertEquals("gt6ce:item_casing/iron", MaterialTagNames.canonicalRecipeTag("casingSmall", "iron"));
    }

    @Test
    void spellingAliasLookupMatchesWholeMaterialNameOnlyAndRespectsCollisions() {
        assertEquals("dusts/nether_quartz", MaterialTagAliases.alternatePath("dusts/quartz"));
        assertEquals("long_rods/aluminum", MaterialTagAliases.alternatePath("long_rods/aluminium"));
        assertEquals("dusts/sulphur", MaterialTagAliases.alternatePath("dusts/sulfur"));
        assertEquals("rods/treated_wood", MaterialTagAliases.alternatePath("rods/wood_treated"));
        assertEquals("plates/treated_wood", MaterialTagAliases.alternatePath("plates/wood_treated"));

        // Prefix-substring material names must never be rewritten.
        assertNull(MaterialTagAliases.alternatePath("dusts/quartzite"));
        assertNull(MaterialTagAliases.alternatePath("dusts/aluminium_oxide"));
        assertNull(MaterialTagAliases.alternatePath("dusts/sulfur_dioxide"));

        // Distinct registered material colliding with an alternate spelling suppresses alias lookup.
        assertNull(MaterialTagAliases.nonCollidingAlternatePath(
                "long_rods/aluminium", Set.of("aluminium", "aluminum")::contains));
        assertEquals(
                "long_rods/aluminum",
                MaterialTagAliases.nonCollidingAlternatePath("long_rods/aluminium", Set.of("aluminium")::contains));
    }
}
