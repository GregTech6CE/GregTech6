package gregtech.content.recipe;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import gregtech.content.registry.GTConstructionVariants;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;

/** Keep existing data packs' palette ingredients usable with the new registered color items. */
public final class ConstructionRecipeMigration {
    private final Map<String, Optional<String>> families = new HashMap<>();

    private ConstructionRecipeMigration() {}

    public static void migrate(JsonElement json) {
        new ConstructionRecipeMigration().migrateRecipe(json);
    }

    public static void migrateAll(Iterable<JsonElement> recipes) {
        var migration = new ConstructionRecipeMigration();
        for (var recipe : recipes) migration.migrateRecipe(recipe);
    }

    private void migrateRecipe(JsonElement json) {
        if (!(json instanceof JsonObject recipe)) return;
        var constructionColor = recipe.get("construction_color");
        String color = constructionColor == null ? "" : constructionColor.getAsString();
        for (var field : recipe.entrySet()) {
            switch (field.getKey()) {
                case "key", "ingredients", "ingredient", "base", "addition", "template" ->
                    ingredients(field.getValue(), color);
                default -> {}
            }
        }
        result(recipe.get("result"), color);
    }

    private String family(String id) {
        if (!id.startsWith("gt6ce:")) return null;
        return families.computeIfAbsent(id, ConstructionRecipeMigration::findFamily)
                .orElse(null);
    }

    private static Optional<String> findFamily(String id) {
        var block = BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse(id));
        return block != Blocks.AIR && GTConstructionVariants.legacy(block)
                ? Optional.of(id.substring("gt6ce:".length()))
                : Optional.empty();
    }

    private void ingredients(JsonElement element, String color) {
        if (element instanceof JsonArray array) {
            for (var child : array) ingredients(child, color);
        } else if (element instanceof JsonObject object) {
            var item = object.get("item");
            boolean hasItem = item != null && item.isJsonPrimitive();
            String family = hasItem ? family(item.getAsString()) : null;
            if (family != null) {
                if (color.isEmpty()) {
                    object.remove("item");
                    object.addProperty("tag", "gt6ce:construction/" + family);
                } else object.addProperty("item", "gt6ce:" + family + "_" + color);
            } else if (!hasItem || object.size() != 1) {
                for (var child : object.entrySet()) ingredients(child.getValue(), color);
            }
        }
    }

    private void result(JsonElement element, String color) {
        if (!(element instanceof JsonObject object)) return;
        String key = "id";
        var item = object.get(key);
        if (item == null) {
            key = "item";
            item = object.get(key);
        }
        if (item == null || !item.isJsonPrimitive()) return;
        String family = family(item.getAsString());
        if (family != null)
            object.addProperty(
                    key,
                    "gt6ce:" + (color.isEmpty() ? GTConstructionVariants.defaultId(family) : family + "_" + color));
    }
}
