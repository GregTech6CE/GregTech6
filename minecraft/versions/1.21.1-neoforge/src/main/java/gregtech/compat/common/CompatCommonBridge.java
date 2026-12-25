package gregtech.compat.common;

import gregtech.engine.compat.CompatSpecs;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** NeoForge 1.21.1 compat datapack schema and item-tag lookup helper. */
final class CompatCommonBridge {
    private CompatCommonBridge() {}

    static String tagId(CompatSpecs.Stack.Tag tag) {
        return tag.neoTag();
    }

    static ResourceLocation recipeFile(String namespace, String path) {
        return ResourceLocation.fromNamespaceAndPath(namespace, "recipe/" + path + ".json");
    }

    static Map<String, Object> recipeResult(Object itemId, int count) {
        return Map.of("id", itemId, "count", count);
    }

    static void writeDisabledEntry(Map<String, Object> json) {
        json.put("neoforge:conditions", List.of(Map.of("type", "neoforge:false")));
        json.put("ingredients", List.of(Map.of("item", "minecraft:barrier")));
        json.put("result", Map.of("id", "minecraft:barrier", "count", 1));
    }

    static @Nullable List<Item> tagItems(ResourceLocation id) {
        var items = new ArrayList<Item>();
        var seen = Collections.newSetFromMap(new IdentityHashMap<Item, Boolean>());
        BuiltInRegistries.ITEM.getTagOrEmpty(TagKey.create(Registries.ITEM, id)).forEach(holder -> {
            var item = holder.value();
            if (item != Items.AIR && seen.add(item)) items.add(item);
        });
        return items;
    }
}
