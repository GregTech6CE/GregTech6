package gregtech.content.recipe;

import com.google.gson.JsonParser;
import gregtech.content.data.OriginalHandCraftingRows;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.*;

/** Forge reload adapter for the shared original hand-crafting rows. */
public final class HandToolCraftingRecipeInjector {
    private HandToolCraftingRecipeInjector() {}

    private static final List<String> REGISTERED = new ArrayList<>();

    public static List<String> registeredIds() {
        return List.copyOf(REGISTERED);
    }

    public static void apply(RecipeManager manager, net.minecraft.core.RegistryAccess access) {
        List<Recipe<?>> recipes = new ArrayList<>(manager.getRecipes());
        apply(recipes, access);
        if (!REGISTERED.isEmpty()) gregtech.content.recipe.RuntimeRecipeLifecycle.replaceGenerated(manager, recipes);
    }

    static void apply(List<Recipe<?>> recipes, net.minecraft.core.RegistryAccess access) {
        Map<ResourceLocation, byte[]> rows = new LinkedHashMap<>();
        OriginalHandCraftingRows.add(rows);
        REGISTERED.clear();
        for (var entry : rows.entrySet()) {
            var path = entry.getKey().getPath();
            if (!path.startsWith("recipe/") || !path.endsWith(".json"))
                throw new IllegalStateException("Invalid hand recipe resource " + entry.getKey());
            var id = ResourceLocation.fromNamespaceAndPath(
                    entry.getKey().getNamespace(), path.substring(7, path.length() - 5));
            var json = JsonParser.parseString(new String(entry.getValue(), StandardCharsets.UTF_8))
                    .getAsJsonObject();
            var type = ResourceLocation.parse(json.get("type").getAsString());
            var serializer = BuiltInRegistries.RECIPE_SERIALIZER.get(type);
            if (serializer == null) throw new IllegalStateException("Unknown hand recipe serializer " + type);
            recipes.add(serializer.fromJson(id, json));
            REGISTERED.add(id.toString());
        }
        com.mojang.logging.LogUtils.getLogger().info("[gregtech] Shared original hand recipes: {}", REGISTERED.size());
    }
}
