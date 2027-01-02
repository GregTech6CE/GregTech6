package gregtech.content.recipe;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import gregtech.GregTechConfig;
import gregtech.engine.mod.GregTechIdentity;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/** Apply recipe switches before parsing, without modifying datapack files. */
public final class ConfiguredRecipeRules {
    private static final List<String> INGREDIENT_FIELDS =
            List.of("key", "ingredient", "ingredients", "base", "addition", "template");

    private ConfiguredRecipeRules() {}

    public static void apply(Map<ResourceLocation, JsonElement> recipes, ResourceManager resources) {
        var aliases = new HashMap<String, Optional<String>>();
        recipes.replaceAll((id, json) -> positionBoneDye(
                id, unifyIngredients(id, unifyOutput(id, restore(id, json, resources), aliases), aliases)));
        recipes.entrySet()
                .removeIf(entry -> !GregTechConfig.recipeEnabled(entry.getKey().toString())
                        || (!GregTechConfig.Rule.VANILLA_STORAGE_BLOCK_RECIPES.enabled()
                                && isVanillaStorageBlockRecipe(entry.getKey()))
                        || (!GregTechConfig.Rule.TOOL_MERGING.enabled()
                                && GTToolRepairRecipe.RECIPE_ID.equals(entry.getKey()))
                        || disabled(entry.getValue()));
    }

    /** Keep the modern dye route outside the two fixed dust slots, without changing its input or yield. */
    private static JsonElement positionBoneDye(ResourceLocation id, JsonElement json) {
        if (!id.toString().equals("minecraft:white_dye") || !json.isJsonObject()) return json;
        var recipe = json.getAsJsonObject();
        if (!recipe.has("type")
                || !recipe.get("type").isJsonPrimitive()
                || !recipe.get("type").getAsString().equals("minecraft:crafting_shapeless")
                || !recipe.has("ingredients")
                || !recipe.get("ingredients").isJsonArray()
                || recipe.getAsJsonArray("ingredients").size() != 1
                || !recipe.has("result")
                || !recipe.get("result").isJsonObject()) return json;
        var input = recipe.getAsJsonArray("ingredients").get(0);
        // A datapack's alternative ingredients, components, or output remain authoritative.
        if (!input.isJsonObject()
                || input.getAsJsonObject().size() != 1
                || !input.getAsJsonObject().has("item")
                || !input.getAsJsonObject().get("item").isJsonPrimitive()
                || !input.getAsJsonObject().get("item").getAsString().equals("minecraft:bone_meal")) return json;
        var result = recipe.getAsJsonObject("result");
        String key = result.has("id") ? "id" : "item";
        if (!result.has(key)
                || !result.get(key).isJsonPrimitive()
                || !result.get(key).getAsString().equals("minecraft:white_dye")
                || result.keySet().stream().anyMatch(k -> !k.equals(key) && !k.equals("count"))
                || (result.has("count")
                        && (!result.get("count").isJsonPrimitive()
                                || !result.get("count").getAsJsonPrimitive().isNumber()
                                || result.get("count").getAsInt() != 1))) return json;
        var positioned = recipe.deepCopy();
        positioned.addProperty("type", "gt6ce:tool_shapeless");
        positioned.addProperty("gregtech_form_variants", 3);
        positioned.addProperty("gregtech_form_offset", 2);
        positioned.addProperty("gregtech_form_placement", "remaining");
        return positioned;
    }

    public static boolean isVanillaStorageBlockRecipe(ResourceLocation id) {
        return id.getNamespace().equals("minecraft")
                && switch (id.getPath()) {
                    case "iron_block",
                            "gold_block",
                            "copper_block",
                            "netherite_block",
                            "diamond_block",
                            "coal_block",
                            "lapis_block",
                            "redstone_block" -> true;
                    default -> false;
                };
    }

    public static boolean keepVanillaStorageBlockRecipe(ResourceLocation id) {
        return GregTechConfig.Rule.VANILLA_STORAGE_BLOCK_RECIPES.enabled() && isVanillaStorageBlockRecipe(id);
    }

    private static JsonElement unifyOutput(
            ResourceLocation id, JsonElement json, Map<String, Optional<String>> aliases) {
        if (!id.getNamespace().equals(GregTechIdentity.REGISTRY_NAMESPACE) || !json.isJsonObject()) return json;
        var object = json.getAsJsonObject();
        if (!object.has("result")) return json;
        var result = object.get("result");
        if (result.isJsonPrimitive() && result.getAsJsonPrimitive().isString()) {
            String target = vanillaItem(result.getAsString(), aliases);
            if (target == null) return json;
            var copy = object.deepCopy();
            copy.addProperty("result", target);
            return copy;
        }
        if (!result.isJsonObject()) return json;
        var resultObject = result.getAsJsonObject();
        if (resultObject.has("nbt") || resultObject.has("components")) return json;
        String key = resultObject.has("item") ? "item" : resultObject.has("id") ? "id" : null;
        if (key == null || !resultObject.get(key).isJsonPrimitive()) return json;
        String target = vanillaItem(resultObject.get(key).getAsString(), aliases);
        if (target == null) return json;
        var copy = object.deepCopy();
        copy.getAsJsonObject("result").addProperty(key, target);
        return copy;
    }

    private static JsonElement unifyIngredients(
            ResourceLocation id, JsonElement json, Map<String, Optional<String>> aliases) {
        if (!id.getNamespace().equals(GregTechIdentity.REGISTRY_NAMESPACE) || !(json instanceof JsonObject recipe))
            return json;
        for (String field : INGREDIENT_FIELDS) {
            if (unifyIngredient(recipe.get(field), aliases, false)) {
                var copy = recipe.deepCopy();
                for (String key : INGREDIENT_FIELDS) unifyIngredient(copy.get(key), aliases, true);
                return copy;
            }
        }
        return json;
    }

    /** Checks for the first change before cloning the recipe, then visits every ingredient in the clone. */
    private static boolean unifyIngredient(JsonElement json, Map<String, Optional<String>> aliases, boolean rewrite) {
        if (json instanceof JsonArray array) {
            for (var child : array) {
                if (unifyIngredient(child, aliases, rewrite)) return true;
            }
        } else if (json instanceof JsonObject object && !object.has("nbt") && !object.has("components")) {
            var item = object.get("item");
            if (item != null && item.isJsonPrimitive()) {
                String target = vanillaItem(item.getAsString(), aliases);
                if (target == null) return false;
                if (!rewrite) return true;
                object.addProperty("item", target);
                return false;
            }
            for (var child : object.entrySet()) {
                if (unifyIngredient(child.getValue(), aliases, rewrite)) return true;
            }
        }
        return false;
    }

    private static String vanillaItem(String name, Map<String, Optional<String>> aliases) {
        if (!name.startsWith(GregTechIdentity.REGISTRY_NAMESPACE + ":")) return null;
        return aliases.computeIfAbsent(
                        name,
                        key -> gregtech.engine.material.MaterialGeneration.fromStatic(
                                () -> Optional.ofNullable(findVanillaItem(key))))
                .orElse(null);
    }

    private static String findVanillaItem(String name) {
        var id = ResourceLocation.tryParse(name);
        if (id == null) return null;
        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id);
        var stack = new net.minecraft.world.item.ItemStack(item);
        if (!gregtech.engine.material.MaterialUnification.hiddenDuplicate(stack)) return null;
        var target = gregtech.engine.material.MaterialUnification.canonical(stack);
        String targetName = net.minecraft.core.registries.BuiltInRegistries.ITEM
                .getKey(target.getItem())
                .toString();
        return targetName.equals(name) ? null : targetName;
    }

    private static JsonElement restore(ResourceLocation id, JsonElement current, ResourceManager resources) {
        if (!id.getNamespace().equals("minecraft") || GregTechConfig.Rule.REPLACE_VANILLA_RECIPES.enabled())
            return current;
        String directory = gregtech.content.data.GeneratedRecipeJson.recipeRoot() + "/";
        var path = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), directory + id.getPath() + ".json");
        var stack = resources.getResourceStack(path);
        if (stack.isEmpty()
                || !stack.get(stack.size() - 1)
                        .sourcePackId()
                        .toLowerCase(java.util.Locale.ROOT)
                        .contains("gt6ce")) return current; // A user datapack remains authoritative.
        for (int i = stack.size() - 2; i >= 0; i--) {
            var resource = stack.get(i);
            if (resource.sourcePackId().toLowerCase(java.util.Locale.ROOT).contains("gt6ce")) continue;
            try (var reader = resource.openAsReader()) {
                return JsonParser.parseReader(reader);
            } catch (java.io.IOException failure) {
                throw new java.io.UncheckedIOException("Cannot restore recipe " + id, failure);
            }
        }
        return current;
    }

    private static String stringValue(JsonElement value) {
        return value instanceof JsonPrimitive primitive && primitive.isString() ? primitive.getAsString() : "";
    }

    private static boolean disabled(JsonElement json) {
        if (!(json instanceof JsonObject object)) return false;
        var result = object.get("result");
        if (result instanceof JsonObject stack) result = stack.get(stack.has("id") ? "id" : "item");
        String output = stringValue(result);
        if (output.isEmpty()) return false;
        String type = stringValue(object.get("type"));
        if (type.isEmpty() && object.has("type")) return false;

        if (output.equals("minecraft:enchanting_table")) return GregTechConfig.Rule.DISABLE_ENCHANTMENT_TABLE.enabled();
        if (output.equals("minecraft:ender_chest")) return GregTechConfig.Rule.DISABLE_ENDER_CHEST.enabled();
        if (output.equals("minecraft:charcoal") && type.equals("minecraft:smelting"))
            return GregTechConfig.Rule.DISABLE_CHARCOAL.enabled();
        if (output.equals("minecraft:torch") && GregTechConfig.Rule.DISABLE_COAL_TORCHES.enabled()) {
            String ingredients = object.has("ingredients")
                    ? object.get("ingredients").toString()
                    : object.has("key") ? object.get("key").toString() : "";
            return ingredients.contains("minecraft:coal")
                    || ingredients.contains("minecraft:charcoal")
                    || ingredients.contains("minecraft:coals");
        }
        return false;
    }
}
