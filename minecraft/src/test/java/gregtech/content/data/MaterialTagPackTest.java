package gregtech.content.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.engine.material.MaterialTagAliases;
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
    private static final String TAG_BLOCK_DIR =
//? if >=1.21.1 {
            /*"tags/block/";
*///?} else {
            "tags/blocks/";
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

        // Whole-material matching: dusts/quartzite must not bridge to #c:dusts/nether_quartzite.
        var quartzitePath = "forge:" + TAG_ITEM_DIR + "dusts/quartzite.json";
        var quartziteValues = MaterialTagPack.compatibleValues(
                quartzitePath,
                Set.of("gt6ce:dust_quartzite"),
                MaterialTagAliases.ALTERNATE_SPELLINGS,
                Set.of(quartzitePath));
        assertEquals(
                List.of("gt6ce:dust_quartzite", Map.of("id", "#c:dusts/quartzite", "required", false)),
                quartziteValues);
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
    }

    @Test
    void consumerInputTagsFilterNonItemAndExportOnlyGroupsAndIncludeWireAliases() {
        var registered = Set.of(
                "forge:" + TAG_ITEM_DIR + "plates/copper.json",
                "forge:" + TAG_ITEM_DIR + "wires/copper.json",
                "forge:" + TAG_ITEM_DIR + "plates/tungsten_steel.json",
                "forge:" + TAG_ITEM_DIR + "ores/iron.json",
                "forge:" + TAG_ITEM_DIR + "raw_materials/iron.json",
                "forge:" + TAG_BLOCK_DIR + "plates/copper.json");

        var consumers = MaterialTagPack.consumerInputTags(registered, MaterialTagAliases.ALTERNATE_SPELLINGS);
        ResourceLocation copperPlateId =
                ResourceLocation.parse("gt6ce:" + TAG_ITEM_DIR + "crafting_inputs/plates/copper.json");
        ResourceLocation copperWireId =
                ResourceLocation.parse("gt6ce:" + TAG_ITEM_DIR + "crafting_inputs/wires/copper.json");
        ResourceLocation tungstenSteelPlateId =
                ResourceLocation.parse("gt6ce:" + TAG_ITEM_DIR + "crafting_inputs/plates/tungsten_steel.json");

        assertEquals(Set.of(copperPlateId, copperWireId, tungstenSteelPlateId), consumers.keySet());

        var copperPlateValues = consumers.get(copperPlateId);
        assertEquals(
                List.of(
                        Map.of("id", "#gt6ce:plate/copper", "required", false),
                        Map.of("id", "#forge:plates/copper", "required", false),
                        Map.of("id", "#c:plates/copper", "required", false)),
                copperPlateValues);

        var copperWireValues = consumers.get(copperWireId);
        assertTrue(copperWireValues.contains(Map.of("id", "#gt6ce:wire_gt01/copper", "required", false)));
        assertTrue(copperWireValues.contains(Map.of("id", "#gt6ce:wire_01/copper", "required", false)));
        assertTrue(copperWireValues.contains(Map.of("id", "#forge:wires/copper", "required", false)));
        assertTrue(copperWireValues.contains(Map.of("id", "#c:wires/copper", "required", false)));

        var tungstenSteelValues = consumers.get(tungstenSteelPlateId);
        assertTrue(tungstenSteelValues.contains(Map.of("id", "#gt6ce:plate/tungsten_steel", "required", false)));
        assertTrue(tungstenSteelValues.contains(Map.of("id", "#forge:plates/tungsten_steel", "required", false)));
        assertTrue(tungstenSteelValues.contains(Map.of("id", "#c:plates/tungsten_steel", "required", false)));
        assertTrue(tungstenSteelValues.contains(Map.of("id", "#forge:plates/tungstensteel", "required", false)));
        assertTrue(tungstenSteelValues.contains(Map.of("id", "#c:plates/tungstensteel", "required", false)));
    }

    @Test
    void bridgesTreatedWoodInteropAndKeepsSiliconExportOneWay() {
        var forgeTreatedPlate = "forge:" + TAG_ITEM_DIR + "plates/wood_treated.json";
        var commonTreatedPlate = "c:" + TAG_ITEM_DIR + "plates/wood_treated.json";
        var forgeTreatedRod = "forge:" + TAG_ITEM_DIR + "rods/wood_treated.json";
        var forgeSiliconPlate = "forge:" + TAG_ITEM_DIR + "plates/silicon.json";
        var forgeSiliconIngot = "forge:" + TAG_ITEM_DIR + "ingots/silicon.json";
        var forgeSiliconBare = "forge:" + TAG_ITEM_DIR + "silicon.json";
        var registered = Set.of(
                forgeTreatedPlate, forgeTreatedRod, forgeSiliconPlate, forgeSiliconIngot, forgeSiliconBare);

        var forgePlateValues = MaterialTagPack.compatibleValues(
                forgeTreatedPlate,
                Set.of("gt6ce:planks_treated"),
                MaterialTagAliases.ALTERNATE_SPELLINGS,
                registered);
        assertTrue(forgePlateValues.contains(Map.of("id", "#immersiveengineering:treated_wood", "required", false)));
        assertTrue(forgePlateValues.contains(Map.of("id", "#forge:treated_wood", "required", false)));
        assertTrue(forgePlateValues.contains(Map.of("id", "#c:plates/treated_wood", "required", false)));

        var commonPlateValues = MaterialTagPack.compatibleValues(
                commonTreatedPlate,
                Set.of("gt6ce:planks_treated"),
                MaterialTagAliases.ALTERNATE_SPELLINGS,
                registered);
        assertTrue(commonPlateValues.contains(Map.of("id", "#immersiveengineering:treated_wood", "required", false)));
        assertTrue(commonPlateValues.contains(Map.of("id", "#forge:treated_wood", "required", false)));

        var consumers = MaterialTagPack.consumerInputTags(registered, MaterialTagAliases.ALTERNATE_SPELLINGS);
        var treatedPlateConsumer =
                ResourceLocation.parse("gt6ce:" + TAG_ITEM_DIR + "crafting_inputs/plates/wood_treated.json");
        var treatedRodConsumer =
                ResourceLocation.parse("gt6ce:" + TAG_ITEM_DIR + "crafting_inputs/rods/wood_treated.json");
        var siliconPlateConsumer =
                ResourceLocation.parse("gt6ce:" + TAG_ITEM_DIR + "crafting_inputs/plates/silicon.json");
        var siliconIngotConsumer =
                ResourceLocation.parse("gt6ce:" + TAG_ITEM_DIR + "crafting_inputs/ingots/silicon.json");

        assertTrue(consumers.get(treatedPlateConsumer)
                .contains(Map.of("id", "#forge:plates/treated_wood", "required", false)));
        assertTrue(consumers.get(treatedPlateConsumer)
                .contains(Map.of("id", "#c:plates/treated_wood", "required", false)));
        assertTrue(consumers.get(treatedRodConsumer)
                .contains(Map.of("id", "#forge:rods/treated_wood", "required", false)));
        assertTrue(consumers.get(treatedRodConsumer)
                .contains(Map.of("id", "#c:rods/treated_wood", "required", false)));

        // Bare #c:silicon / #forge:silicon is export-only and must not create or flow back into GT forms.
        assertFalse(consumers.containsKey(ResourceLocation.parse("gt6ce:" + TAG_ITEM_DIR + "crafting_inputs/silicon.json")));
        assertFalse(consumers.get(siliconPlateConsumer).contains(Map.of("id", "#c:silicon", "required", false)));
        assertFalse(consumers.get(siliconPlateConsumer).contains(Map.of("id", "#forge:silicon", "required", false)));
        assertFalse(consumers.get(siliconIngotConsumer).contains(Map.of("id", "#c:silicon", "required", false)));
        assertFalse(consumers.get(siliconIngotConsumer).contains(Map.of("id", "#forge:silicon", "required", false)));
    }
}
