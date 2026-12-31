package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.material.GTMaterial;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.MaterialPrefixes;
import gregtech.engine.material.FormIdentity;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.engine.material.MaterialTagAliases;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** Unit tests for single-tag ingredient resolution and {@link MaterialEquivalence} tag boundaries. */
class CraftingMaterialFormsTest {

    private static ResourceLocation id(String raw) {
        return ResourceLocation.tryParse(raw);
    }

    @Test
    void usesATagOnlyForTheEntireResolvedSet() {
        var rod = id("gt6ce:stick_iron");
        var external = id("othermod:iron_rod");
        var tag = id("gt6ce:crafting_inputs/rods/iron");
        var aliases = List.of(rod, external, external);

        var full = CraftingMaterialForms.resolveChoice(aliases, tag, Set.of(rod, external), item -> true);
        assertEquals(tag, full.tag());
        assertEquals(2, full.items().size());

        for (var members :
                List.of(Set.<ResourceLocation>of(), Set.of(rod), Set.of(rod, external, id("minecraft:stick")))) {
            var choice = CraftingMaterialForms.resolveChoice(aliases, tag, members, item -> true);
            assertNull(choice.tag());
            assertEquals(List.of(rod, external), choice.items());
        }
    }

    @Test
    void restrictionsOnTheSameTagAreIndependentAndEmptyIsNotABlankSlot() {
        var clay = id("gt6ce:dust_clay");
        var red = id("gt6ce:dust_clayred");
        var tag = id("gt6ce:crafting_inputs/dusts/clay");
        var aliases = List.of(clay, red);
        var members = Set.of(clay, red);

        for (var expected : aliases) {
            var choice = CraftingMaterialForms.resolveChoice(aliases, tag, members, expected::equals);
            assertNull(choice.tag());
            assertEquals(List.of(expected), choice.items());
        }
        var empty = CraftingMaterialForms.resolveChoice(aliases, tag, members, item -> false);
        assertNull(empty.tag());
        assertTrue(empty.items().isEmpty());
    }

    @Test
    void materialEquivalenceSeparatesEquivalentGroupsFromExportOnlyBroadGroups() {
        MaterialPrefixes.bootstrap();
        var iron = new GTMaterial(1, "Iron", "Iron", 0xFFFFFF);

        assertEquals("plates", MaterialEquivalence.commonGroup("plate"));
        assertEquals("plates", MaterialEquivalence.equivalentCommonGroup("plate"));
        assertEquals("plate", MaterialEquivalence.equivalentPrefixForCommonGroup("plates"));
        assertEquals(
                "plates/iron", MaterialEquivalence.equivalentTagPath(FormIdentity.item(MaterialPrefix.plate, iron)));
        assertEquals("gt6ce:crafting_inputs/plates/iron", MaterialEquivalence.canonicalRecipeTag("plate", "iron"));
        assertEquals("gt6ce:crafting_inputs/rods/steel", MaterialEquivalence.canonicalRecipeTag("stick", "steel"));
        assertEquals(
                "gt6ce:crafting_inputs/long_rods/steel", MaterialEquivalence.canonicalRecipeTag("stick_long", "steel"));

        assertEquals("ores", MaterialEquivalence.commonGroup("ore"));
        assertEquals("raw_materials", MaterialEquivalence.commonGroup("oreRaw"));
        assertEquals("raw_materials/iron", MaterialEquivalence.tagPath(FormIdentity.item(MaterialPrefix.oreRaw, iron)));
        assertNull(MaterialEquivalence.equivalentCommonGroup("ore"));
        assertNull(MaterialEquivalence.equivalentCommonGroup("oreRaw"));
        assertNull(MaterialEquivalence.equivalentPrefixForCommonGroup("ores"));
        assertNull(MaterialEquivalence.equivalentPrefixForCommonGroup("raw_materials"));
        assertNull(MaterialEquivalence.equivalentTagPath(FormIdentity.item(MaterialPrefix.oreRaw, iron)));
        assertEquals("gt6ce:ore_raw/iron", MaterialEquivalence.canonicalRecipeTag("oreRaw", "iron"));
        assertEquals("gt6ce:ore_raw/iron", MaterialEquivalence.canonicalRecipeTag("ore_raw", "iron"));
        assertEquals("gt6ce:ore/iron", MaterialEquivalence.canonicalRecipeTag("ore", "iron"));
        assertEquals("gt6ce:plate_curved/iron", MaterialEquivalence.canonicalRecipeTag("plateCurved", "iron"));
        assertEquals("itemCasing", MaterialPrefix.itemCasing.getName());
        assertEquals("gt6ce:item_casing/iron", MaterialEquivalence.canonicalRecipeTag("casingSmall", "iron"));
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
