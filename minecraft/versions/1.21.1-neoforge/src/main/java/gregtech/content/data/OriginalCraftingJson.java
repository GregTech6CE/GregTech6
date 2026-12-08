package gregtech.content.data;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;

/** JSON boundary for original grid recipes, owned by the existing Native reloadable pack. */
public final class OriginalCraftingJson {
    private OriginalCraftingJson() {}

    private static JsonObject recipe(
            ResourceLocation id, String type, String group, CraftingBookCategory category, ItemStack output) {
        var json = new JsonObject();
        json.addProperty("type", type);
        json.addProperty("group", group);
        json.addProperty("category", category.name().toLowerCase(Locale.ROOT));
        json.add("result", result(id, output));
        return json;
    }

    /** Preserve serializable components, including those attached by other mods when stacks are constructed. */
    public static JsonObject result(ResourceLocation id, ItemStack output) {
        try {
            var lookup = gregtech.engine.stack.RegistryContext.current();
            var result = ItemStack.CODEC
                    .encodeStart(lookup.createSerializationContext(JsonOps.INSTANCE), output)
                    .getOrThrow()
                    .getAsJsonObject();
            var customData = output.getComponentsPatch().get(DataComponents.CUSTOM_DATA);
            // JSON numbers lose NBT widths and array types; the vanilla codec also accepts SNBT.
            if (customData != null && customData.isPresent())
                result.getAsJsonObject("components")
                        .addProperty(
                                "minecraft:custom_data",
                                customData.get().copyTag().toString());
            return result;
        } catch (RuntimeException failure) {
            throw new IllegalArgumentException(
                    "Cannot encode crafting output for " + id + ": "
                            + BuiltInRegistries.ITEM.getKey(output.getItem()) + " x" + output.getCount()
                            + ", component types="
                            + output.getComponentsPatch().entrySet().stream()
                                    .map(entry -> BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(entry.getKey()))
                                    .toList(),
                    failure);
        }
    }

    public static void shapeless(
            Map<ResourceLocation, byte[]> data,
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            List<Ingredient> ingredients) {
        shapeless(data, id, group, category, output, ingredients, true, false);
    }
    /** Source AdvancedCrafting1ToY/XToY permissions survive the reloadable data boundary. */
    public static void shapeless(
            Map<ResourceLocation, byte[]> data,
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            List<Ingredient> ingredients,
            boolean autocraftable) {
        shapeless(data, id, group, category, output, ingredients, autocraftable, true);
    }
    /** Original single-input variants retain their grid position through JSON and network sync. */
    public static void formConversion(
            Map<ResourceLocation, byte[]> data,
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            List<Ingredient> ingredients,
            gregtech.content.recipe.FormConversionSelector selector,
            String input,
            String material) {
        shapeless(data, id, group, category, output, ingredients, false, true, selector, input, material, "fixed");
    }
    /** Explicit alias for own ordered conversions; all form conversions now use fixed slots. */
    public static void orderedFormConversion(
            Map<ResourceLocation, byte[]> data,
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            List<Ingredient> ingredients,
            gregtech.content.recipe.FormConversionSelector selector,
            String input,
            String material) {
        shapeless(data, id, group, category, output, ingredients, false, true, selector, input, material, "fixed");
    }

    private static void shapeless(
            Map<ResourceLocation, byte[]> data,
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            List<Ingredient> ingredients,
            boolean autocraftable,
            boolean sourcePermission) {
        shapeless(
                data,
                id,
                group,
                category,
                output,
                ingredients,
                autocraftable,
                sourcePermission,
                gregtech.content.recipe.FormConversionSelector.NONE,
                "",
                "",
                "fixed");
    }

    private static void shapeless(
            Map<ResourceLocation, byte[]> data,
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            List<Ingredient> ingredients,
            boolean autocraftable,
            boolean sourcePermission,
            gregtech.content.recipe.FormConversionSelector selector,
            String input,
            String material,
            String placement) {
        var json = recipe(
                id,
                sourcePermission ? "gt6ce:tool_shapeless" : "minecraft:crafting_shapeless",
                group,
                category,
                output);
        var values = new JsonArray();
        if (sourcePermission) json.addProperty("gregtech_autocraftable", autocraftable);
        if (!input.isEmpty()) {
            json.addProperty("gregtech_form_input", input);
            json.addProperty("gregtech_form_material", material);
        }
        if (selector.variants() > 0) json.addProperty("gregtech_form_placement", placement);
        if (selector.variants() > 0) {
            json.addProperty("gregtech_form_variants", selector.variants());
            json.addProperty("gregtech_form_offset", selector.offset());
        }
        for (var ingredient : ingredients)
            values.add(
                    Ingredient.CODEC.encodeStart(JsonOps.INSTANCE, ingredient).getOrThrow());
        json.add("ingredients", values);
        put(data, id, json);
    }

    public static void shaped(
            Map<ResourceLocation, byte[]> data,
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            String[] pattern,
            Map<Character, Ingredient> ingredients,
            boolean mirror) {
        var json = recipe(id, "gt6ce:tool_shaped", group, category, output);
        var rows = new JsonArray();
        var keys = new JsonObject();
        var used = new LinkedHashSet<Character>();
        for (String row : pattern) {
            rows.add(row);
            for (char c : row.toCharArray()) if (c != ' ') used.add(c);
        }
        for (char c : used)
            keys.add(
                    String.valueOf(c),
                    Ingredient.CODEC
                            .encodeStart(JsonOps.INSTANCE, ingredients.get(c))
                            .getOrThrow());
        json.add("pattern", rows);
        json.add("key", keys);
        json.addProperty("allow_mirror", mirror);
        put(data, id, json);
    }

    public static void stonecutting(
            Map<ResourceLocation, byte[]> data,
            ResourceLocation id,
            String group,
            Ingredient ingredient,
            ItemStack output) {
        var json = new JsonObject();
        json.addProperty("type", "minecraft:stonecutting");
        json.addProperty("group", group);
        json.add(
                "ingredient",
                Ingredient.CODEC.encodeStart(JsonOps.INSTANCE, ingredient).getOrThrow());
        json.add("result", result(id, output));
        put(data, id, json);
    }

    private static void put(Map<ResourceLocation, byte[]> data, ResourceLocation recipeId, JsonObject json) {
        var location = ResourceLocation.fromNamespaceAndPath(
                recipeId.getNamespace(), "recipe/" + recipeId.getPath() + ".json");
        // Original RuntimeRecipeLifecycle replaces generated ids with first-entry precedence.
        data.putIfAbsent(location, json.toString().getBytes(StandardCharsets.UTF_8));
    }
}
