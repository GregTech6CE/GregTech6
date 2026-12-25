package gregtech.content.recipe;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import gregtech.api.addon.recipe.MachineRecipeDocument;
import gregtech.api.addon.recipe.MachineRecipeDocuments;
import gregtech.api.addon.recipe.MachineRecipeFields;
import gregtech.api.addon.recipe.MachineRecipeRemovalDocument;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.RecipeLookupCompat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import org.jetbrains.annotations.Nullable;

/** A datapack marker. It is never crafted; the overlay copies it onto a machine recipe map. */
public final class MachineDatapackRecipe extends RecipeLookupCompat.MarkerRecipe {
    public static final RecipeType<MachineDatapackRecipe> ADDITION_TYPE = named(MachineRecipeFields.TYPE_ADDITION);
    public static final RecipeType<MachineDatapackRecipe> REMOVAL_TYPE = named(MachineRecipeFields.TYPE_REMOVAL);

    public static final RecipeSerializer<MachineDatapackRecipe> ADDITION = serializer(true);
    public static final RecipeSerializer<MachineDatapackRecipe> REMOVAL = serializer(false);

    private final MachineRecipeDocument addition;
    private final MachineRecipeRemovalDocument removal;

    private MachineDatapackRecipe(
            @Nullable ResourceLocation id, MachineRecipeDocument addition, MachineRecipeRemovalDocument removal) {
        super(id);
        this.addition = addition;
        this.removal = removal;
    }

    public static MachineDatapackRecipe addition(MachineRecipeDocument spec) {
        return new MachineDatapackRecipe(null, spec, null);
    }

    public static MachineDatapackRecipe addition(@Nullable ResourceLocation id, MachineRecipeDocument spec) {
        return new MachineDatapackRecipe(id, spec, null);
    }

    public static MachineDatapackRecipe removal(MachineRecipeRemovalDocument spec) {
        return new MachineDatapackRecipe(null, null, spec);
    }

    public static MachineDatapackRecipe removal(@Nullable ResourceLocation id, MachineRecipeRemovalDocument spec) {
        return new MachineDatapackRecipe(id, null, spec);
    }

    public MachineRecipeDocument addition() {
        return addition;
    }

    public MachineRecipeRemovalDocument removal() {
        return removal;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return addition != null ? ADDITION : REMOVAL;
    }

    @Override
    public RecipeType<?> getType() {
        return addition != null ? ADDITION_TYPE : REMOVAL_TYPE;
    }

    private static RecipeType<MachineDatapackRecipe> named(String name) {
        return new RecipeType<>() {
            @Override
            public String toString() {
                return name;
            }
        };
    }

    private static RecipeSerializer<MachineDatapackRecipe> serializer(boolean addition) {
        List<String> keys = addition
                ? List.of(
                        MachineRecipeFields.MAP,
                        MachineRecipeFields.ITEM_INPUTS,
                        MachineRecipeFields.FLUID_INPUTS,
                        MachineRecipeFields.ITEM_OUTPUTS,
                        MachineRecipeFields.FLUID_OUTPUTS,
                        MachineRecipeFields.EU_PER_TICK,
                        MachineRecipeFields.DURATION,
                        MachineRecipeFields.SPECIAL,
                        MachineRecipeFields.PRIORITY,
                        MachineRecipeFields.MATERIAL_INPUT)
                : List.of(
                        MachineRecipeFields.MAP,
                        MachineRecipeFields.ITEM_INPUTS,
                        MachineRecipeFields.FLUID_INPUTS,
                        MachineRecipeFields.ITEM_OUTPUTS,
                        MachineRecipeFields.FLUID_OUTPUTS,
                        MachineRecipeFields.CLEAR);
        return CraftingRecipeCompat.jsonObjectSerializer(
                keys,
                (id, json) -> addition
                        ? MachineDatapackRecipe.addition(id, MachineRecipeDocuments.addition(values(json)))
                        : MachineDatapackRecipe.removal(id, MachineRecipeDocuments.removal(values(json))),
                recipe -> addition
                        ? MachineRecipeDocuments.canonical(recipe.addition)
                        : MachineRecipeDocuments.canonical(recipe.removal));
    }

    static Map<String, Object> values(JsonObject json) {
        var map = new LinkedHashMap<String, Object>();
        for (var entry : json.entrySet()) map.put(entry.getKey(), value(entry.getValue()));
        return map;
    }

    private static Object value(JsonElement element) {
        if (element == null || element.isJsonNull()) return null;
        if (element.isJsonObject()) return values(element.getAsJsonObject());
        if (element.isJsonArray()) {
            var list = new ArrayList<Object>();
            JsonArray array = element.getAsJsonArray();
            for (var child : array) list.add(value(child));
            return list;
        }
        if (!element.isJsonPrimitive()) throw new JsonParseException("Unsupported JSON value");
        JsonPrimitive primitive = element.getAsJsonPrimitive();
        if (primitive.isBoolean()) return primitive.getAsBoolean();
        if (primitive.isNumber()) return primitive.getAsNumber();
        return primitive.getAsString();
    }
}
