package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import gregtech.engine.material.ItemFormTags;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RecoveryOwnershipTest {
    @Test
    void onlyOneToOneCommonGroupsCanDeclareAForm() {
        var accepted = Map.ofEntries(
                Map.entry("ingots", "ingot"),
                Map.entry("nuggets", "nugget"),
                Map.entry("dusts", "dust"),
                Map.entry("small_dusts", "dustSmall"),
                Map.entry("tiny_dusts", "dustTiny"),
                Map.entry("gems", "gem"),
                Map.entry("plates", "plate"),
                Map.entry("rods", "stick"),
                Map.entry("long_rods", "stickLong"),
                Map.entry("gears", "gearGt"),
                Map.entry("rings", "ring"),
                Map.entry("bolts", "bolt"),
                Map.entry("screws", "screw"),
                Map.entry("small_gears", "gearGtSmall"),
                Map.entry("foils", "foil"),
                Map.entry("wires", "wireGt01"),
                Map.entry("raw_ore_chunks", "rawOreChunk"));
        accepted.forEach((group, prefix) -> {
            assertEquals(prefix, ItemFormTags.discover("c", group));
            assertEquals(prefix, ItemFormTags.discover("forge", group));
            assertNull(ItemFormTags.discover("gt6ce", group));
            assertNull(ItemFormTags.discover("another", group));
        });
        for (String namespace : List.of("c", "forge", "gt6ce")) {
            for (String group : List.of(
                    "ores",
                    "raw_materials",
                    "storage_blocks",
                    "cables",
                    "ores_in_ground",
                    "crafting_inputs/ingots",
                    "ingot",
                    "rock_gt",
                    "stick",
                    "tool_head_drill",
                    "crushed")) {
                assertNull(ItemFormTags.discover(namespace, group), namespace + ":" + group);
            }
        }
    }
}
