package gregtech.content.recipe;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import gregtech.api.addon.recipe.MachineRecipeDocument;
import gregtech.api.addon.recipe.MachineRecipeDocuments;
import gregtech.api.addon.recipe.MachineRecipeFields;
import gregtech.api.addon.recipe.MachineRecipeRemovalDocument;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import java.util.stream.Stream;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
*///?} else {
import com.google.gson.JsonSyntaxException;
import net.minecraft.network.FriendlyByteBuf;
//?}

/** A datapack marker. It is never crafted; the overlay copies it onto a machine recipe map. */
public final class MachineDatapackRecipe extends RecipeLookupCompat.MarkerRecipe {
    public static final RecipeType<MachineDatapackRecipe> ADDITION_TYPE = named(MachineRecipeFields.TYPE_ADDITION);
    public static final RecipeType<MachineDatapackRecipe> REMOVAL_TYPE = named(MachineRecipeFields.TYPE_REMOVAL);

    public static final RecipeSerializer<MachineDatapackRecipe> ADDITION = serializer(true);
    public static final RecipeSerializer<MachineDatapackRecipe> REMOVAL = serializer(false);

    private final MachineRecipeDocument addition;
    private final MachineRecipeRemovalDocument removal;

    private MachineDatapackRecipe(
            @Nullable ResourceLocation id,
            MachineRecipeDocument addition,
            MachineRecipeRemovalDocument removal) {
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

//? if >=1.21.1 {
    /*private static RecipeSerializer<MachineDatapackRecipe> serializer(boolean addition) {
        MapCodec<MachineDatapackRecipe> codec = new MapCodec<>() {
            @Override
            public <T> Stream<T> keys(DynamicOps<T> ops) {
                return Stream.of(
                                MachineRecipeFields.MAP,
                                MachineRecipeFields.ITEM_INPUTS,
                                MachineRecipeFields.FLUID_INPUTS,
                                MachineRecipeFields.ITEM_OUTPUTS,
                                MachineRecipeFields.FLUID_OUTPUTS,
                                addition ? MachineRecipeFields.EU_PER_TICK : MachineRecipeFields.CLEAR,
                                addition ? MachineRecipeFields.DURATION : MachineRecipeFields.CLEAR,
                                addition ? MachineRecipeFields.SPECIAL : MachineRecipeFields.CLEAR,
                                addition ? MachineRecipeFields.PRIORITY : MachineRecipeFields.CLEAR,
                                addition ? MachineRecipeFields.MATERIAL_INPUT : MachineRecipeFields.CLEAR)
                        .distinct()
                        .map(ops::createString);
            }

            @Override
            public <T> DataResult<MachineDatapackRecipe> decode(DynamicOps<T> ops, MapLike<T> input) {
                try {
                    var values = values(ops, input);
                    return DataResult.success(
                            addition
                                    ? MachineDatapackRecipe.addition(MachineRecipeDocuments.addition(values))
                                    : MachineDatapackRecipe.removal(MachineRecipeDocuments.removal(values)));
                } catch (RuntimeException failure) {
                    return DataResult.error(
                            () -> failure.getMessage() == null ? failure.toString() : failure.getMessage());
                }
            }

            @Override
            public <T> RecordBuilder<T> encode(
                    MachineDatapackRecipe recipe, DynamicOps<T> ops, RecordBuilder<T> prefix) {
                String json = addition
                        ? MachineRecipeDocuments.canonical(recipe.addition)
                        : MachineRecipeDocuments.canonical(recipe.removal);
                JsonObject object = JsonParser.parseString(json).getAsJsonObject();
                for (var entry : object.entrySet()) {
                    prefix.add(
                            ops.createString(entry.getKey()),
                            JsonOps.INSTANCE.convertTo(ops, entry.getValue()));
                }
                return prefix;
            }
        };
        StreamCodec<RegistryFriendlyByteBuf, MachineDatapackRecipe> stream = StreamCodec.of(
                (buffer, recipe) -> buffer.writeUtf(
                        addition
                                ? MachineRecipeDocuments.canonical(recipe.addition)
                                : MachineRecipeDocuments.canonical(recipe.removal)),
                buffer -> addition
                        ? MachineDatapackRecipe.addition(MachineRecipeDocuments.addition(parse(buffer.readUtf())))
                        : MachineDatapackRecipe.removal(MachineRecipeDocuments.removal(parse(buffer.readUtf()))));
        return new RecipeSerializer<>() {
            @Override
            public MapCodec<MachineDatapackRecipe> codec() {
                return codec;
            }

            @Override
            public StreamCodec<RegistryFriendlyByteBuf, MachineDatapackRecipe> streamCodec() {
                return stream;
            }
        };
    }

    private static <T> Map<String, Object> values(DynamicOps<T> ops, MapLike<T> input) {
        var map = new LinkedHashMap<String, Object>();
        input.entries().forEach(pair -> {
            String key = ops.getStringValue(pair.getFirst()).result().orElseThrow();
            T encoded = pair.getSecond();
            // JsonOps conversion can round JSON decimals before recipe fields are validated.
            JsonElement json =
                    encoded instanceof JsonElement element ? element : ops.convertTo(JsonOps.INSTANCE, encoded);
            map.put(key, value(json));
        });
        return map;
    }
*///?} else {
    private static RecipeSerializer<MachineDatapackRecipe> serializer(boolean addition) {
        return new RecipeSerializer<>() {
            @Override
            public MachineDatapackRecipe fromJson(ResourceLocation id, JsonObject json) {
                try {
                    // Forge's RecipeManager evaluates top-level conditions before calling this serializer.
                    var fields = values(json);
                    fields.remove("conditions");
                    return addition
                            ? MachineDatapackRecipe.addition(id, MachineRecipeDocuments.addition(fields))
                            : MachineDatapackRecipe.removal(id, MachineRecipeDocuments.removal(fields));
                } catch (RuntimeException failure) {
                    throw new JsonSyntaxException(failure.getMessage(), failure);
                }
            }

            @Override
            public MachineDatapackRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buffer) {
                return addition
                        ? MachineDatapackRecipe.addition(id, MachineRecipeDocuments.addition(parse(buffer.readUtf())))
                        : MachineDatapackRecipe.removal(id, MachineRecipeDocuments.removal(parse(buffer.readUtf())));
            }

            @Override
            public void toNetwork(FriendlyByteBuf buffer, MachineDatapackRecipe recipe) {
                buffer.writeUtf(
                        addition
                                ? MachineRecipeDocuments.canonical(recipe.addition)
                                : MachineRecipeDocuments.canonical(recipe.removal));
            }
        };
    }
//?}

    static Map<String, Object> values(JsonObject json) {
        var map = new LinkedHashMap<String, Object>();
        for (var entry : json.entrySet()) map.put(entry.getKey(), value(entry.getValue()));
        return map;
    }

    private static Map<String, Object> parse(String json) {
        return values(JsonParser.parseString(json).getAsJsonObject());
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
