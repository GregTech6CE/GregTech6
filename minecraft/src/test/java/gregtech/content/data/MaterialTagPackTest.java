package gregtech.content.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.engine.material.MaterialTagAliases;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** Unit tests for acyclic {@link MaterialTagPack} hierarchy, public tag boundaries, and alias isolation. */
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
                        stickPath, Set.of("gt6ce:stick_steel"), MaterialTagAliases.ALTERNATE_SPELLINGS, Set.of()));
        assertEquals(
                List.of("gt6ce:plate_aluminium"),
                MaterialTagPack.compatibleValues(
                        platePath, Set.of("gt6ce:plate_aluminium"), MaterialTagAliases.ALTERNATE_SPELLINGS, Set.of()));
        assertEquals(
                List.of("gt6ce:ore_raw_iron"),
                MaterialTagPack.compatibleValues(
                        oreRawPath, Set.of("gt6ce:ore_raw_iron"), MaterialTagAliases.ALTERNATE_SPELLINGS, Set.of()));
    }

    @Test
    void preservesPublicForgeTagsWithoutLeakingGtLeavesOrCrossForgeAliases() {
        var canonicalPath = "forge:" + TAG_ITEM_DIR + "plates/tungsten_steel.json";
        var registered = Set.of(canonicalPath);
        var canonicalValues = MaterialTagPack.compatibleValues(
                canonicalPath, Set.of("gt6ce:plate_tungsten_steel"), MaterialTagAliases.ALTERNATE_SPELLINGS, registered);

        assertEquals("gt6ce:plate_tungsten_steel", canonicalValues.get(0));
        assertFalse(canonicalValues.contains(Map.of("id", "#gt6ce:plate/tungsten_steel", "required", false)));
        assertFalse(canonicalValues.contains(Map.of("id", "#forge:plates/tungstensteel", "required", false)));
        assertTrue(canonicalValues.contains(Map.of("id", "#c:plates/tungsten_steel", "required", false)));
        assertTrue(canonicalValues.contains(Map.of("id", "#c:plates/tungstensteel", "required", false)));

        // Alternate Forge spelling never points back to canonical #forge: or #gt6ce:.
        var alternatePath = "forge:" + TAG_ITEM_DIR + "plates/tungstensteel.json";
        var alternateValues = MaterialTagPack.compatibleValues(
                alternatePath, Set.of("gt6ce:plate_tungsten_steel"), MaterialTagAliases.ALTERNATE_SPELLINGS, registered);
        assertTrue(alternateValues.contains(Map.of("id", "#c:plates/tungstensteel", "required", false)));
        assertTrue(alternateValues.contains(Map.of("id", "#c:plates/tungsten_steel", "required", false)));
        assertFalse(alternateValues.contains(Map.of("id", "#forge:plates/tungsten_steel", "required", false)));
        assertFalse(alternateValues.contains(Map.of("id", "#gt6ce:plate/tungstensteel", "required", false)));

        // Export-only broad groups do not back-reference #gt6ce:.
        var oreRawPath = "forge:" + TAG_ITEM_DIR + "raw_materials/iron.json";
        var oreRawValues = MaterialTagPack.compatibleValues(
                oreRawPath, Set.of("gt6ce:ore_raw_iron"), MaterialTagAliases.ALTERNATE_SPELLINGS, Set.of(oreRawPath));
        assertFalse(oreRawValues.contains(Map.of("id", "#gt6ce:ore_raw/iron", "required", false)));
    }

    @Test
    void isolatesDistinctRegisteredMaterialsCollidingWithSpellingAliases() {
        String aluminiumForge = "forge:" + TAG_ITEM_DIR + "plates/aluminium.json";
        String aluminumForge = "forge:" + TAG_ITEM_DIR + "plates/aluminum.json";
        ResourceLocation aluminiumConsumer =
                ResourceLocation.parse("gt6ce:" + TAG_ITEM_DIR + "crafting_inputs/plates/aluminium.json");
        ResourceLocation aluminumConsumer =
                ResourceLocation.parse("gt6ce:" + TAG_ITEM_DIR + "crafting_inputs/plates/aluminum.json");

        // Built-in Aluminium only: consumer tag includes alternate #forge:/#c: plates/aluminum for external mods.
        var builtinOnly =
                MaterialTagPack.consumerInputTags(Set.of(aluminiumForge), MaterialTagAliases.ALTERNATE_SPELLINGS);
        assertTrue(builtinOnly.containsKey(aluminiumConsumer));
        assertFalse(builtinOnly.containsKey(aluminumConsumer));
        assertTrue(builtinOnly.get(aluminiumConsumer).contains(Map.of("id", "#forge:plates/aluminum", "required", false)));
        assertTrue(builtinOnly.get(aluminiumConsumer).contains(Map.of("id", "#c:plates/aluminum", "required", false)));

        // When an addon independently registers material "Aluminum", both Forge paths exist pre-alias.
        // Neither material may pull the other's #forge:/#c: tags.
        var bothRegistered = Set.of(aluminiumForge, aluminumForge);
        var withAddonAluminum =
                MaterialTagPack.consumerInputTags(bothRegistered, MaterialTagAliases.ALTERNATE_SPELLINGS);
        assertTrue(withAddonAluminum.containsKey(aluminiumConsumer));
        assertTrue(withAddonAluminum.containsKey(aluminumConsumer));

        List<Object> aluminiumValues = withAddonAluminum.get(aluminiumConsumer);
        assertTrue(aluminiumValues.contains(Map.of("id", "#gt6ce:plate/aluminium", "required", false)));
        assertTrue(aluminiumValues.contains(Map.of("id", "#forge:plates/aluminium", "required", false)));
        assertTrue(aluminiumValues.contains(Map.of("id", "#c:plates/aluminium", "required", false)));
        assertFalse(aluminiumValues.contains(Map.of("id", "#forge:plates/aluminum", "required", false)));
        assertFalse(aluminiumValues.contains(Map.of("id", "#c:plates/aluminum", "required", false)));

        List<Object> aluminumValues = withAddonAluminum.get(aluminumConsumer);
        assertTrue(aluminumValues.contains(Map.of("id", "#gt6ce:plate/aluminum", "required", false)));
        assertTrue(aluminumValues.contains(Map.of("id", "#forge:plates/aluminum", "required", false)));
        assertTrue(aluminumValues.contains(Map.of("id", "#c:plates/aluminum", "required", false)));
        assertFalse(aluminumValues.contains(Map.of("id", "#forge:plates/aluminium", "required", false)));
        assertFalse(aluminumValues.contains(Map.of("id", "#c:plates/aluminium", "required", false)));

        var aluminiumForgeValues = MaterialTagPack.compatibleValues(
                aluminiumForge, Set.of("gt6ce:plate_aluminium"), MaterialTagAliases.ALTERNATE_SPELLINGS, bothRegistered);
        var aluminumForgeValues = MaterialTagPack.compatibleValues(
                aluminumForge,
                Set.of("gt6ce_form_test:plate_aluminum"),
                MaterialTagAliases.ALTERNATE_SPELLINGS,
                bothRegistered);
        assertFalse(aluminiumForgeValues.contains(Map.of("id", "#c:plates/aluminum", "required", false)));
        assertFalse(aluminumForgeValues.contains(Map.of("id", "#c:plates/aluminium", "required", false)));

        // End-to-end graph resolution confirms zero cross-matching between built-in and addon materials.
        Map<String, List<Object>> graph = new LinkedHashMap<>();
        graph.put("gt6ce:plate/aluminium", List.of("gt6ce:plate_aluminium"));
        graph.put("forge:plates/aluminium", aluminiumForgeValues);
        graph.put("c:plates/aluminium", List.of("gt6ce:plate_aluminium"));
        graph.put("gt6ce:crafting_inputs/plates/aluminium", aluminiumValues);

        graph.put("gt6ce:plate/aluminum", List.of("gt6ce_form_test:plate_aluminum"));
        graph.put("forge:plates/aluminum", aluminumForgeValues);
        graph.put("c:plates/aluminum", List.of("gt6ce_form_test:plate_aluminum"));
        graph.put("gt6ce:crafting_inputs/plates/aluminum", aluminumValues);

        assertEquals(
                Set.of("gt6ce:plate_aluminium"),
                resolveTag("gt6ce:crafting_inputs/plates/aluminium", graph, new LinkedHashSet<>()));
        assertEquals(
                Set.of("gt6ce_form_test:plate_aluminum"),
                resolveTag("gt6ce:crafting_inputs/plates/aluminum", graph, new LinkedHashSet<>()));
    }

    @Test
    void consumerInputTagsUniteGtForgeAndCWithoutLosingExternalMembersOrLeakingPublicTags() {
        var registered = Set.of(
                "forge:" + TAG_ITEM_DIR + "plates/copper.json",
                "forge:" + TAG_ITEM_DIR + "rods/steel.json",
                "forge:" + TAG_ITEM_DIR + "plates/tungsten_steel.json",
                "forge:" + TAG_ITEM_DIR + "wires/copper.json");

        var copperPlateInput = MaterialTagPack.craftingInputValues(
                "plates", "copper", MaterialTagAliases.ALTERNATE_SPELLINGS, registered);
        var copperWireInput = MaterialTagPack.craftingInputValues(
                "wires", "copper", MaterialTagAliases.ALTERNATE_SPELLINGS, registered);
        assertTrue(copperWireInput.contains(Map.of("id", "#gt6ce:wire_gt01/copper", "required", false)));
        assertTrue(copperWireInput.contains(Map.of("id", "#gt6ce:wire_01/copper", "required", false)));

        // Simulate TagLoader cycle resolution for all four external-pack scenarios:
        // 1) Copper plate external item added ONLY to #gt6ce:plate/copper (must not leak to #forge:plates/copper).
        // 2) Steel rod external pack adds required #gt6ce:stick/steel + external item to #forge:rods/steel.
        // 3) Steel rod external pack adds required #forge:rods/steel + external item to #c:rods/steel.
        // 4) External item added ONLY to #forge:plates/tungstensteel (accepted by GT consumer tag, must not leak to #forge:plates/tungsten_steel).
        Map<String, List<Object>> graph = new LinkedHashMap<>();
        graph.put("gt6ce:plate/copper", List.of("gt6ce:plate_copper", "minecraft:heart_of_the_sea"));
        graph.put(
                "forge:plates/copper",
                MaterialTagPack.compatibleValues(
                        "forge:" + TAG_ITEM_DIR + "plates/copper.json",
                        Set.of("gt6ce:plate_copper"),
                        MaterialTagAliases.ALTERNATE_SPELLINGS,
                        registered));
        graph.put("c:plates/copper", List.of("gt6ce:plate_copper"));
        graph.put("gt6ce:crafting_inputs/plates/copper", copperPlateInput);

        graph.put("gt6ce:stick/steel", List.of("gt6ce:stick_steel"));
        var forgeSteel = new ArrayList<>(MaterialTagPack.compatibleValues(
                "forge:" + TAG_ITEM_DIR + "rods/steel.json",
                Set.of("gt6ce:stick_steel"),
                MaterialTagAliases.ALTERNATE_SPELLINGS,
                registered));
        forgeSteel.add("#gt6ce:stick/steel");
        forgeSteel.add("minecraft:amethyst_shard");
        graph.put("forge:rods/steel", forgeSteel);
        graph.put("c:rods/steel", List.of("gt6ce:stick_steel", "#forge:rods/steel", "minecraft:echo_shard"));
        graph.put(
                "gt6ce:crafting_inputs/rods/steel",
                MaterialTagPack.craftingInputValues("rods", "steel", MaterialTagAliases.ALTERNATE_SPELLINGS, registered));

        graph.put("gt6ce:plate/tungsten_steel", List.of("gt6ce:plate_tungsten_steel"));
        graph.put(
                "forge:plates/tungsten_steel",
                MaterialTagPack.compatibleValues(
                        "forge:" + TAG_ITEM_DIR + "plates/tungsten_steel.json",
                        Set.of("gt6ce:plate_tungsten_steel"),
                        MaterialTagAliases.ALTERNATE_SPELLINGS,
                        registered));
        graph.put("c:plates/tungsten_steel", List.of("gt6ce:plate_tungsten_steel"));
        graph.put("forge:plates/tungstensteel", List.of("gt6ce:plate_tungsten_steel", "minecraft:netherite_scrap"));
        graph.put("c:plates/tungstensteel", List.of("gt6ce:plate_tungsten_steel"));
        graph.put(
                "gt6ce:crafting_inputs/plates/tungsten_steel",
                MaterialTagPack.craftingInputValues(
                        "plates", "tungsten_steel", MaterialTagAliases.ALTERNATE_SPELLINGS, registered));

        assertEquals(
                Set.of("gt6ce:plate_copper", "minecraft:heart_of_the_sea"),
                resolveTag("gt6ce:crafting_inputs/plates/copper", graph, new LinkedHashSet<>()));
        assertEquals(
                Set.of("gt6ce:plate_copper"), resolveTag("forge:plates/copper", graph, new LinkedHashSet<>()));

        assertEquals(
                Set.of("gt6ce:stick_steel", "minecraft:amethyst_shard", "minecraft:echo_shard"),
                resolveTag("gt6ce:crafting_inputs/rods/steel", graph, new LinkedHashSet<>()));

        assertEquals(
                Set.of("gt6ce:plate_tungsten_steel", "minecraft:netherite_scrap"),
                resolveTag("gt6ce:crafting_inputs/plates/tungsten_steel", graph, new LinkedHashSet<>()));
        assertEquals(
                Set.of("gt6ce:plate_tungsten_steel"),
                resolveTag("forge:plates/tungsten_steel", graph, new LinkedHashSet<>()));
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
