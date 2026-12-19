package gregtech.content.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import gregtech.api.mod.ModData;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.resource.VirtualAssetPackResources;
import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import org.junit.jupiter.api.Test;

class EmiTagExclusionsTest {
    @Test
    void clientCanDiscoverExactExclusionsBeforeWorldTagsLoad() throws IOException {
        if (ModData.MODS.isEmpty()) ModData.bindPresence(id -> false);
        MaterialPrefixes.bootstrap();
        GTMaterialRegistry.init();

        var pack = VirtualAssetPackResources.catalogOnly("test_virtual_catalog");
        var id = ResourceLocation.parse("emi:tag/exclusions/gt6ce.json");
        assertTrue(pack.getNamespaces(PackType.SERVER_DATA).isEmpty());
        try (var manager = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, List.of(pack))) {
            assertEquals(
                    Set.of(id),
                    manager.listResources("tag/exclusions", key -> true).keySet());
            var stack = manager.getResourceStack(id);
            assertEquals(1, stack.size());
            try (var reader = stack.get(0).openAsReader()) {
                var json = JsonParser.parseReader(reader).getAsJsonObject();
                assertEquals(Set.of("item", "fluid"), json.keySet());
                var items = ids(json.getAsJsonArray("item"));
                var fluids = ids(json.getAsJsonArray("fluid"));
                assertTrue(items.containsAll(List.of(
                        "gt6ce:material/astatine",
                        "gt6ce:material/quartz",
                        "gt6ce:crafting_inputs/plates/tungsten_steel",
                        "gt6ce:crafting_inputs/rods/wooden",
                        "gt6ce:crafting_inputs/wires/copper",
                        "gt6ce:special_process/aqua_regia_leaching/target",
                        "gt6ce:crates/screws")));
                assertTrue(fluids.contains("gt6ce:special_process/aqua_regia_leaching/reagent"));
                assertTrue(fluids.stream().allMatch(key -> key.endsWith("/reagent")));
                assertFalse(items.contains("gt6ce:crafting_inputs/ores/iron"));
                assertFalse(items.contains("gt6ce:plate/steel"));
                assertFalse(items.contains("gt6ce:ammunition/sticks_wood"));
                assertFalse(items.contains("gt6ce:technology/redstone"));
            }
        }
    }

    private static Set<String> ids(JsonArray entries) {
        var result = new HashSet<String>();
        for (var entry : entries) {
            var id = ResourceLocation.parse(entry.getAsString());
            assertEquals("gt6ce", id.getNamespace());
            assertTrue(result.add(id.toString()), id::toString);
        }
        return result;
    }
}
