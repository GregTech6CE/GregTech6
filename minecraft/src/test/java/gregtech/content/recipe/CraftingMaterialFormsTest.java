package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonArray;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** Unit tests for cross-source item/tag deduplication in {@link CraftingMaterialForms#buildChoices}. */
class CraftingMaterialFormsTest {
    private static ResourceLocation id(String raw) {
        return ResourceLocation.tryParse(raw);
    }

    private static List<String> entries(JsonArray choices) {
        var result = new ArrayList<String>(choices.size());
        for (var element : choices) {
            var obj = element.getAsJsonObject();
            if (obj.has("tag")) result.add("#" + obj.get("tag").getAsString());
            else if (obj.has("item")) result.add(obj.get("item").getAsString());
        }
        return result;
    }

    @Test
    void omitsExplicitWireItemWhenCoveredByGtFormTag() {
        var wire = id("gt6ce:wire_03_aluminium");
        var tags = Map.of("gt6ce:wire_gt03/aluminium", List.of(wire));

        var choices = CraftingMaterialForms.buildChoices(
                List.of(wire), List.of("gt6ce:wire_gt03/aluminium"), tag -> tags.getOrDefault(tag, List.of()));

        assertEquals(List.of("#gt6ce:wire_gt03/aluminium"), entries(choices));
    }

    @Test
    void collapsesIdenticalOverlappingTagsToFirstPriorityTag() {
        var plate = id("gt6ce:plate_steel");
        var tags = Map.of(
                "gt6ce:plate/steel", List.of(plate),
                "forge:plates/steel", List.of(plate),
                "c:plates/steel", List.of(plate));

        var choices = CraftingMaterialForms.buildChoices(
                List.of(plate),
                List.of("gt6ce:plate/steel", "forge:plates/steel", "c:plates/steel"),
                tag -> tags.getOrDefault(tag, List.of()));

        assertEquals(List.of("#gt6ce:plate/steel"), entries(choices));
    }

    @Test
    void prefersSupersetCommonTagWhenExternalModAddsItem() {
        var gtPlate = id("gt6ce:plate_steel");
        var extPlate = id("othermod:steel_plate");
        var tags = Map.of(
                "gt6ce:plate/steel", List.of(gtPlate),
                "forge:plates/steel", List.of(gtPlate, extPlate),
                "c:plates/steel", List.of(gtPlate, extPlate));

        var choices = CraftingMaterialForms.buildChoices(
                List.of(gtPlate),
                List.of("gt6ce:plate/steel", "forge:plates/steel", "c:plates/steel"),
                tag -> tags.getOrDefault(tag, List.of()));

        assertEquals(List.of("#forge:plates/steel"), entries(choices));
    }

    @Test
    void splitsPartiallyOverlappingTagsWithoutDuplicatingSharedMember() {
        var itemA = id("gt6ce:plate_steel");
        var itemB = id("mod_a:steel_plate");
        var itemC = id("mod_b:steel_plate");
        var tags = Map.of(
                "gt6ce:plate/steel", List.of(itemA, itemB),
                "forge:plates/steel", List.of(itemB, itemC));

        var choices = CraftingMaterialForms.buildChoices(
                List.of(itemA),
                List.of("gt6ce:plate/steel", "forge:plates/steel"),
                tag -> tags.getOrDefault(tag, List.of()));

        assertEquals(List.of("#gt6ce:plate/steel", "mod_b:steel_plate"), entries(choices));
    }

    @Test
    void keepsUncoveredExplicitItemsAndSkipsEmptyTags() {
        var wire = id("gt6ce:wire_03_aluminium");
        var extra = id("othermod:custom_wire");
        var tags = Map.of("gt6ce:wire_gt03/aluminium", List.of(wire));

        var choices = CraftingMaterialForms.buildChoices(
                List.of(wire, extra, extra),
                List.of("gt6ce:wire_gt03/aluminium", "forge:wires/aluminium"),
                tag -> tags.getOrDefault(tag, List.of()));

        assertEquals(List.of("#gt6ce:wire_gt03/aluminium", "othermod:custom_wire"), entries(choices));
    }

    @Test
    void fallsBackToExplicitItemWhenNoTagsAreBound() {
        var wire = id("gt6ce:wire_03_aluminium");

        var choices = CraftingMaterialForms.buildChoices(
                List.of(wire, wire), List.of("gt6ce:wire_gt03/aluminium"), tag -> List.of());

        assertEquals(List.of("gt6ce:wire_03_aluminium"), entries(choices));
    }
}
