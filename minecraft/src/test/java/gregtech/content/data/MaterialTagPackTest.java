package gregtech.content.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.engine.material.MaterialTagAliases;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Unit tests for acyclic {@link MaterialTagPack} hierarchy and pure consumer input tags. */
class MaterialTagPackTest {
    private static final String TAG_ITEM_DIR =
//? if >=1.21.1 {
            /*"tags/item/";
*///?} else {
            "tags/items/";
//?}

    @Test
    void keepsGtFormTagsLeafOnlyWithoutCommonTagCycles() {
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
    void bridgesLeafGtCommonAndOneWaySpellingAliasesIntoForgeTags() {
        var canonicalPath = "forge:" + TAG_ITEM_DIR + "plates/aluminium.json";
        var canonicalValues = MaterialTagPack.compatibleValues(
                canonicalPath, Set.of("gt6ce:plate_aluminium"), MaterialTagAliases.ALTERNATE_SPELLINGS);

        assertEquals("gt6ce:plate_aluminium", canonicalValues.get(0));
        assertTrue(canonicalValues.contains(Map.of("id", "#gt6ce:plate/aluminium", "required", false)));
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

        // Export-only broad groups do not back-reference #gt6ce: via equivalentPrefixForCommonGroup.
        var oreRawPath = "forge:" + TAG_ITEM_DIR + "raw_materials/iron.json";
        var oreRawValues = MaterialTagPack.compatibleValues(
                oreRawPath, Set.of("gt6ce:ore_raw_iron"), MaterialTagAliases.ALTERNATE_SPELLINGS);
        assertFalse(oreRawValues.contains(Map.of("id", "#gt6ce:ore_raw/iron", "required", false)));
    }

    @Test
    void consumerInputTagsUniteGtForgeAndCWithoutLosingExternalMembersOnCycles() {
        // Pure consumer tags have in-degree 0 and pull #gt6ce:, #forge:, #c:, and spelling aliases.
        var copperPlateInput =
                MaterialTagPack.craftingInputValues("plates", "copper", MaterialTagAliases.ALTERNATE_SPELLINGS);
        assertTrue(copperPlateInput.contains(Map.of("id", "#gt6ce:plate/copper", "required", false)));
        assertTrue(copperPlateInput.contains(Map.of("id", "#forge:plates/copper", "required", false)));
        assertTrue(copperPlateInput.contains(Map.of("id", "#c:plates/copper", "required", false)));

        var alumPlateInput =
                MaterialTagPack.craftingInputValues("plates", "aluminium", MaterialTagAliases.ALTERNATE_SPELLINGS);
        assertTrue(alumPlateInput.contains(Map.of("id", "#forge:plates/aluminum", "required", false)));
        assertTrue(alumPlateInput.contains(Map.of("id", "#c:plates/aluminum", "required", false)));

        var copperWireInput =
                MaterialTagPack.craftingInputValues("wires", "copper", MaterialTagAliases.ALTERNATE_SPELLINGS);
        assertTrue(copperWireInput.contains(Map.of("id", "#gt6ce:wire_gt01/copper", "required", false)));
        assertTrue(copperWireInput.contains(Map.of("id", "#gt6ce:wire_01/copper", "required", false)));

        // Simulate TagLoader cycle resolution for all three external-pack scenarios:
        // 1) Copper plate external item added ONLY to #gt6ce:plate/copper.
        // 2) Steel rod external pack adds required #gt6ce:stick/steel + external item to #forge:rods/steel.
        // 3) Steel rod external pack adds required #forge:rods/steel + external item to #c:rods/steel
        //    (forcing TagLoader to skip #forge:rods/steel's optional #c:rods/steel cycle edge).
        Map<String, List<Object>> graph = new LinkedHashMap<>();
        graph.put(
                "gt6ce:plate/copper",
                List.of("gt6ce:plate_copper", "minecraft:heart_of_the_sea"));
        graph.put(
                "forge:plates/copper",
                MaterialTagPack.compatibleValues(
                        "forge:" + TAG_ITEM_DIR + "plates/copper.json",
                        Set.of("gt6ce:plate_copper"),
                        MaterialTagAliases.ALTERNATE_SPELLINGS));
        graph.put("c:plates/copper", List.of("gt6ce:plate_copper"));
        graph.put("gt6ce:crafting_inputs/plates/copper", copperPlateInput);

        graph.put("gt6ce:stick/steel", List.of("gt6ce:stick_steel"));
        var forgeSteel = new java.util.ArrayList<>(MaterialTagPack.compatibleValues(
                "forge:" + TAG_ITEM_DIR + "rods/steel.json",
                Set.of("gt6ce:stick_steel"),
                MaterialTagAliases.ALTERNATE_SPELLINGS));
        forgeSteel.add("#gt6ce:stick/steel");
        forgeSteel.add("minecraft:amethyst_shard");
        graph.put("forge:rods/steel", forgeSteel);
        graph.put("c:rods/steel", List.of("gt6ce:stick_steel", "#forge:rods/steel", "minecraft:echo_shard"));
        graph.put(
                "gt6ce:crafting_inputs/rods/steel",
                MaterialTagPack.craftingInputValues("rods", "steel", MaterialTagAliases.ALTERNATE_SPELLINGS));

        Set<String> resolvedCopper = resolveTag("gt6ce:crafting_inputs/plates/copper", graph, new LinkedHashSet<>());
        assertEquals(Set.of("gt6ce:plate_copper", "minecraft:heart_of_the_sea"), resolvedCopper);

        Set<String> resolvedForgeCopper = resolveTag("forge:plates/copper", graph, new LinkedHashSet<>());
        assertEquals(Set.of("gt6ce:plate_copper", "minecraft:heart_of_the_sea"), resolvedForgeCopper);

        Set<String> resolvedSteel = resolveTag("gt6ce:crafting_inputs/rods/steel", graph, new LinkedHashSet<>());
        assertEquals(
                Set.of("gt6ce:stick_steel", "minecraft:amethyst_shard", "minecraft:echo_shard"), resolvedSteel);
    }

    private static Set<String> resolveTag(String tagId, Map<String, List<Object>> graph, Set<String> visiting) {
        if (!visiting.add(tagId)) return Set.of();
        var result = new LinkedHashSet<String>();
        for (Object entry : graph.getOrDefault(tagId, List.of())) {
            String raw = entry instanceof Map<?, ?> map ? String.valueOf(map.get("id")) : String.valueOf(entry);
            if (raw.startsWith("#")) {
                result.addAll(resolveTag(raw.substring(1), graph, visiting));
            } else {
                result.add(raw);
            }
        }
        visiting.remove(tagId);
        return result;
    }
}
