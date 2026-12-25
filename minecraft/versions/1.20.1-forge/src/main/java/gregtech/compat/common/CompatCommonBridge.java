package gregtech.compat.common;

import gregtech.engine.compat.CompatSpecs;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

/** Forge 1.20.1 compat datapack schema and item-tag lookup helper. */
final class CompatCommonBridge {
    private CompatCommonBridge() {}

    static String tagId(CompatSpecs.Stack.Tag tag) {
        return tag.forgeTag();
    }

    static ResourceLocation recipeFile(String namespace, String path) {
        return ResourceLocation.fromNamespaceAndPath(namespace, "recipes/" + path + ".json");
    }

    static Map<String, Object> recipeResult(Object itemId, int count) {
        return Map.of("item", itemId, "count", count);
    }

    static void writeDisabledEntry(Map<String, Object> json) {
        json.put("conditions", List.of(Map.of("type", "forge:false")));
        json.put("ingredients", List.of(Map.of("item", "minecraft:barrier")));
        json.put("result", Map.of("item", "minecraft:barrier"));
    }

    static @Nullable List<Item> tagItems(ResourceLocation id) {
        var manager = ForgeRegistries.ITEMS.tags();
        if (manager == null) return null;
        var items = new ArrayList<Item>();
        var seen = Collections.newSetFromMap(new IdentityHashMap<Item, Boolean>());
        manager.getTag(TagKey.create(Registries.ITEM, id)).forEach(item -> {
            if (item != Items.AIR && seen.add(item)) items.add(item);
        });
        return items;
    }
}
