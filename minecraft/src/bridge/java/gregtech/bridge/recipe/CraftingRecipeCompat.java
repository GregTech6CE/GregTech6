package gregtech.bridge.recipe;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import gregtech.bridge.stack.StackData;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.recipebook.PlaceRecipe;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.Stream;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.crafting.RecipeHolder;
*///?} else {
import com.google.gson.JsonSyntaxException;
//?}

/** Version-compatibility helpers for custom crafting recipe serializers, ingredients, and placement. */
public final class CraftingRecipeCompat {
    private CraftingRecipeCompat() {}

    /** Classification of a plain vanilla {@link Ingredient} for tool-placeholder expansion. */
    public sealed interface PlainIngredientKind
            permits PlainIngredientKind.None, PlainIngredientKind.SingleTag, PlainIngredientKind.Items {
        record None() implements PlainIngredientKind {}

        record SingleTag(ResourceLocation tagId) implements PlainIngredientKind {}

        record Items(boolean singleValue) implements PlainIngredientKind {}
    }

    /** Resolves fixed-slot recipe-book placement offsets for a crafting recipe. */
    @FunctionalInterface
    public interface FixedSlotResolver {
        /** {@code >= 0} for fixed slot offset, {@code -1} for vanilla placement, {@code -2} to abort. */
        int resolveOffset(Recipe<?> recipe, int width, int height);
    }

    /** Distinguish a blank slot from an unresolved tag or a predicate that item ids cannot express. */
    public static @Nullable Set<Item> plainCandidates(Ingredient ingredient) {
        if (ingredient == Ingredient.EMPTY) return Set.of();
        // NeoForge decodes JSON arrays as CompoundIngredient. Simple unions still enumerate every item.
        if (!ingredient.isSimple()) return null;
        var items = new LinkedHashSet<Item>();
        for (var stack : ingredient.getItems()) {
            if (stack.isEmpty() || stack.is(Items.BARRIER) || StackData.hasAnyData(stack)) return null;
            items.add(stack.getItem());
        }
        return items.isEmpty() ? null : items;
    }

    /** Restrict only the selected tag branches of an expanded vanilla ingredient, preserving OR semantics. */
    public static @Nullable Predicate<ItemStack> tagCandidateFilter(
            Ingredient ingredient, Function<ResourceLocation, Predicate<ItemStack>> filterFor) {
        if (isCustomIngredient(ingredient)) return null;
//? if >=1.21.1 {
        /*var values = ingredient.getValues();
*///?} else {
        if (!(ingredient instanceof gregtech.mixin.IngredientValuesAccessor accessor)) return null;
        var values = accessor.gt6ce$values();
//?}
        // Most unions are unrelated to forms. Don't expand their item values or allocate predicates.
        for (int i = 0; i < values.length; i++) {
            if (!(values[i] instanceof Ingredient.TagValue tagged)) continue;
            var tag = ingredientTag(tagged);
            if (tag == null) return null;
            var filter = filterFor.apply(tag.location());
            if (filter == null) continue;
            if (values.length == 1) return filter;
            return unionFilter(values, i, filter, filterFor);
        }
        return null;
    }

    private static @Nullable TagKey<Item> ingredientTag(Ingredient.TagValue tagged) {
//? if >=1.21.1 {
        /*return tagged.tag();
*///?} else {
        return tagged instanceof gregtech.mixin.IngredientTagValueAccessor accessor ? accessor.gt6ce$tag() : null;
//?}
    }

    private static @Nullable Predicate<ItemStack> unionFilter(
            Ingredient.Value[] values, int firstRestricted, Predicate<ItemStack> firstFilter,
            Function<ResourceLocation, Predicate<ItemStack>> filterFor) {
        var branches = new ArrayList<Predicate<ItemStack>>(values.length);
        for (int i = 0; i < values.length; i++) {
            var value = values[i];
            if (value instanceof Ingredient.TagValue tagged) {
                var tag = ingredientTag(tagged);
                if (tag == null) return null;
                var filter = i < firstRestricted ? null : i == firstRestricted ? firstFilter : filterFor.apply(tag.location());
                branches.add(stack -> stack.is(tag) && (filter == null || filter.test(stack)));
            } else {
                for (var stack : value.getItems()) branches.add(candidate -> candidate.is(stack.getItem()));
            }
        }
        return candidate -> {
            for (var branch : branches) if (branch.test(candidate)) return true;
            return false;
        };
    }

    private static int adjustedSlot(int offset, int resultSlot) {
        return offset + (resultSlot >= 0 && resultSlot <= offset ? 1 : 0);
    }

//? if >=1.21.1 {
    /*public static <T extends ShapelessRecipe> RecipeSerializer<T> wrapShapelessSerializer(
            Function<ShapelessRecipe, T> wrap, Function<T, ShapelessRecipe> unwrap) {
        MapCodec<T> codec = RecipeSerializer.SHAPELESS_RECIPE.codec().xmap(wrap, unwrap);
        StreamCodec<RegistryFriendlyByteBuf, T> stream =
                ShapelessRecipe.Serializer.STREAM_CODEC.map(wrap::apply, unwrap::apply);
        return new RecipeSerializer<>() {
            @Override
            public MapCodec<T> codec() {
                return codec;
            }

            @Override
            public StreamCodec<RegistryFriendlyByteBuf, T> streamCodec() {
                return stream;
            }
        };
    }

    public static <T extends ShapedRecipe> RecipeSerializer<T> wrapShapedSerializer(
            Function<ShapedRecipe, T> wrap, Function<T, ShapedRecipe> unwrap) {
        MapCodec<T> codec = RecipeSerializer.SHAPED_RECIPE.codec().xmap(wrap, unwrap);
        StreamCodec<RegistryFriendlyByteBuf, T> stream =
                ShapedRecipe.Serializer.STREAM_CODEC.map(wrap::apply, unwrap::apply);
        return new RecipeSerializer<>() {
            @Override
            public MapCodec<T> codec() {
                return codec;
            }

            @Override
            public StreamCodec<RegistryFriendlyByteBuf, T> streamCodec() {
                return stream;
            }
        };
    }

    public static <T extends ShapedRecipe, E> RecipeSerializer<T> shapedSerializer(
            MapCodec<E> extraCodec,
            Function<T, E> extraGetter,
            BiFunction<ShapedRecipe, E, T> fromJson,
            BiConsumer<FriendlyByteBuf, E> extraWriter,
            Function<FriendlyByteBuf, E> extraReader,
            BiFunction<ShapedRecipe, E, T> fromNetwork) {
        MapCodec<T> codec = RecordCodecBuilder.mapCodec(instance -> instance.group(
                        RecipeSerializer.SHAPED_RECIPE.codec().forGetter((T recipe) -> recipe),
                        extraCodec.forGetter(extraGetter))
                .apply(instance, fromJson));
        StreamCodec<RegistryFriendlyByteBuf, T> stream = StreamCodec.of(
                (buffer, recipe) -> {
                    ShapedRecipe.Serializer.STREAM_CODEC.encode(buffer, recipe);
                    extraWriter.accept(buffer, extraGetter.apply(recipe));
                },
                buffer -> fromNetwork.apply(
                        ShapedRecipe.Serializer.STREAM_CODEC.decode(buffer), extraReader.apply(buffer)));
        return new RecipeSerializer<>() {
            @Override
            public MapCodec<T> codec() {
                return codec;
            }

            @Override
            public StreamCodec<RegistryFriendlyByteBuf, T> streamCodec() {
                return stream;
            }
        };
    }

    public static <T extends ShapelessRecipe, E> RecipeSerializer<T> shapelessSerializer(
            MapCodec<E> extraCodec,
            Function<T, E> extraGetter,
            BiFunction<ShapelessRecipe, E, T> fromJson,
            BiConsumer<FriendlyByteBuf, E> extraWriter,
            Function<FriendlyByteBuf, E> extraReader,
            BiFunction<ShapelessRecipe, E, T> fromNetwork) {
        MapCodec<T> codec = RecordCodecBuilder.mapCodec(instance -> instance.group(
                        RecipeSerializer.SHAPELESS_RECIPE.codec().forGetter((T recipe) -> recipe),
                        extraCodec.forGetter(extraGetter))
                .apply(instance, fromJson));
        StreamCodec<RegistryFriendlyByteBuf, T> stream = StreamCodec.of(
                (buffer, recipe) -> {
                    ShapelessRecipe.Serializer.STREAM_CODEC.encode(buffer, recipe);
                    extraWriter.accept(buffer, extraGetter.apply(recipe));
                },
                buffer -> fromNetwork.apply(
                        ShapelessRecipe.Serializer.STREAM_CODEC.decode(buffer), extraReader.apply(buffer)));
        return new RecipeSerializer<>() {
            @Override
            public MapCodec<T> codec() {
                return codec;
            }

            @Override
            public StreamCodec<RegistryFriendlyByteBuf, T> streamCodec() {
                return stream;
            }
        };
    }

    public static <T extends Recipe<?>, P> RecipeSerializer<T> codecSerializer(
            ResourceLocation fallbackId,
            MapCodec<P> payloadCodec,
            Function<T, P> payloadGetter,
            BiFunction<ResourceLocation, P, T> factory,
            BiConsumer<FriendlyByteBuf, P> networkWriter,
            Function<FriendlyByteBuf, P> networkReader) {
        MapCodec<T> codec = payloadCodec.xmap(payload -> factory.apply(fallbackId, payload), payloadGetter);
        StreamCodec<RegistryFriendlyByteBuf, T> stream = StreamCodec.of(
                (buffer, recipe) -> networkWriter.accept(buffer, payloadGetter.apply(recipe)),
                buffer -> factory.apply(fallbackId, networkReader.apply(buffer)));
        return new RecipeSerializer<>() {
            @Override
            public MapCodec<T> codec() {
                return codec;
            }

            @Override
            public StreamCodec<RegistryFriendlyByteBuf, T> streamCodec() {
                return stream;
            }
        };
    }

    public static <T extends Recipe<?>> RecipeSerializer<T> jsonObjectSerializer(
            List<String> keys,
            BiFunction<@Nullable ResourceLocation, JsonObject, T> fromJson,
            Function<T, String> toCanonicalJson) {
        List<String> keyList = List.copyOf(keys);
        MapCodec<T> codec = new MapCodec<>() {
            @Override
            public <D> Stream<D> keys(DynamicOps<D> ops) {
                return keyList.stream().distinct().map(ops::createString);
            }

            @Override
            public <D> DataResult<T> decode(DynamicOps<D> ops, MapLike<D> input) {
                try {
                    JsonObject object = new JsonObject();
                    input.entries().forEach(pair -> {
                        String key = ops.getStringValue(pair.getFirst()).result().orElseThrow();
                        D encoded = pair.getSecond();
                        // JsonOps conversion can round JSON decimals before recipe fields are validated.
                        JsonElement element = encoded instanceof JsonElement json
                                ? json
                                : ops.convertTo(JsonOps.INSTANCE, encoded);
                        object.add(key, element);
                    });
                    return DataResult.success(fromJson.apply(null, object));
                } catch (RuntimeException failure) {
                    return DataResult.error(
                            () -> failure.getMessage() == null ? failure.toString() : failure.getMessage());
                }
            }

            @Override
            public <D> RecordBuilder<D> encode(T recipe, DynamicOps<D> ops, RecordBuilder<D> prefix) {
                JsonObject object = JsonParser.parseString(toCanonicalJson.apply(recipe)).getAsJsonObject();
                for (var entry : object.entrySet()) {
                    prefix.add(
                            ops.createString(entry.getKey()),
                            JsonOps.INSTANCE.convertTo(ops, entry.getValue()));
                }
                return prefix;
            }
        };
        StreamCodec<RegistryFriendlyByteBuf, T> stream = StreamCodec.of(
                (buffer, recipe) -> buffer.writeUtf(toCanonicalJson.apply(recipe)),
                buffer -> fromJson.apply(null, JsonParser.parseString(buffer.readUtf()).getAsJsonObject()));
        return new RecipeSerializer<>() {
            @Override
            public MapCodec<T> codec() {
                return codec;
            }

            @Override
            public StreamCodec<RegistryFriendlyByteBuf, T> streamCodec() {
                return stream;
            }
        };
    }

    public static <T extends CustomRecipe> RecipeSerializer<T> simpleCustomSerializer(
            BiFunction<@Nullable ResourceLocation, CraftingBookCategory, T> factory) {
        return new SimpleCraftingRecipeSerializer<>(category -> factory.apply(null, category));
    }

    public static @Nullable Object customIngredientOf(Ingredient ingredient) {
        return ingredient.getCustomIngredient();
    }

    public static boolean isCustomIngredient(Ingredient ingredient) {
        return ingredient.isCustom();
    }

    public static JsonElement ingredientToJson(Ingredient ingredient) {
        return Ingredient.CODEC.encodeStart(JsonOps.INSTANCE, ingredient).getOrThrow();
    }

    public static PlainIngredientKind inspectPlainIngredient(
            Ingredient ingredient, Predicate<ResourceLocation> itemIdMatches) {
        if (ingredient == null || ingredient == Ingredient.EMPTY || ingredient.isCustom()) {
            return new PlainIngredientKind.None();
        }
        var values = ingredient.getValues();
        if (values.length == 0) return new PlainIngredientKind.None();
        if (values.length == 1 && values[0] instanceof Ingredient.TagValue tagValue) {
            return new PlainIngredientKind.SingleTag(tagValue.tag().location());
        }
        for (var value : values) {
            if (value instanceof Ingredient.ItemValue itemValue) {
                for (var stack : itemValue.getItems()) {
                    var key = BuiltInRegistries.ITEM.getKey(stack.getItem());
                    if (key != null && itemIdMatches.test(key)) {
                        return new PlainIngredientKind.Items(values.length == 1);
                    }
                }
            }
        }
        return new PlainIngredientKind.None();
    }

    public static <T> void placeRecipeWithFixedOffset(
            PlaceRecipe<T> target,
            int width,
            int height,
            int resultSlot,
            RecipeHolder<?> holder,
            Iterator<T> inputs,
            int count,
            FixedSlotResolver resolver) {
        int offset = resolver.resolveOffset(holder.value(), width, height);
        if (offset == -2) return;
        if (offset >= 0) {
            if (!inputs.hasNext()) return;
            target.addItemToSlot(inputs.next(), adjustedSlot(offset, resultSlot), count, offset % width, offset / width);
            return;
        }
        target.placeRecipe(width, height, resultSlot, holder, inputs, count);
    }

    public static RecipeManager newScratchRecipeManager(RegistryAccess access) {
        return new RecipeManager(access);
    }

    public static ItemStack remainingItemAt(CraftingRecipe recipe, CraftingContainer grid, int slot) {
        var positioned = grid.asPositionedCraftInput();
        var cropped = positioned.input();
        int croppedSlot = croppedSlotIndex(
                slot, grid.getWidth(), positioned.left(), positioned.top(), cropped.width(), cropped.height());
        if (croppedSlot < 0) return ItemStack.EMPTY;
        var remaining = recipe.getRemainingItems(cropped);
        return croppedSlot < remaining.size() ? remaining.get(croppedSlot) : ItemStack.EMPTY;
    }
*///?} else {
    public static <T extends ShapelessRecipe> RecipeSerializer<T> wrapShapelessSerializer(
            Function<ShapelessRecipe, T> wrap, Function<T, ShapelessRecipe> unwrap) {
        return new RecipeSerializer<>() {
            private final ShapelessRecipe.Serializer vanilla = new ShapelessRecipe.Serializer();

            @Override
            public T fromJson(ResourceLocation id, JsonObject json) {
                return wrap.apply(vanilla.fromJson(id, json));
            }

            @Override
            public T fromNetwork(ResourceLocation id, FriendlyByteBuf buffer) {
                return wrap.apply(vanilla.fromNetwork(id, buffer));
            }

            @Override
            public void toNetwork(FriendlyByteBuf buffer, T recipe) {
                vanilla.toNetwork(buffer, unwrap.apply(recipe));
            }
        };
    }

    public static <T extends ShapedRecipe> RecipeSerializer<T> wrapShapedSerializer(
            Function<ShapedRecipe, T> wrap, Function<T, ShapedRecipe> unwrap) {
        return new RecipeSerializer<>() {
            private final ShapedRecipe.Serializer vanilla = new ShapedRecipe.Serializer();

            @Override
            public T fromJson(ResourceLocation id, JsonObject json) {
                return wrap.apply(vanilla.fromJson(id, json));
            }

            @Override
            public T fromNetwork(ResourceLocation id, FriendlyByteBuf buffer) {
                return wrap.apply(vanilla.fromNetwork(id, buffer));
            }

            @Override
            public void toNetwork(FriendlyByteBuf buffer, T recipe) {
                vanilla.toNetwork(buffer, unwrap.apply(recipe));
            }
        };
    }

    public static <T extends ShapedRecipe, E> RecipeSerializer<T> shapedSerializer(
            MapCodec<E> extraCodec,
            Function<T, E> extraGetter,
            BiFunction<ShapedRecipe, E, T> fromJson,
            BiConsumer<FriendlyByteBuf, E> extraWriter,
            Function<FriendlyByteBuf, E> extraReader,
            BiFunction<ShapedRecipe, E, T> fromNetwork) {
        return new RecipeSerializer<>() {
            private final ShapedRecipe.Serializer vanilla = new ShapedRecipe.Serializer();

            @Override
            public T fromJson(ResourceLocation id, JsonObject json) {
                return fromJson.apply(vanilla.fromJson(id, json), decodeMapCodec(extraCodec, json, id));
            }

            @Override
            public T fromNetwork(ResourceLocation id, FriendlyByteBuf buffer) {
                return fromNetwork.apply(vanilla.fromNetwork(id, buffer), extraReader.apply(buffer));
            }

            @Override
            public void toNetwork(FriendlyByteBuf buffer, T recipe) {
                vanilla.toNetwork(buffer, recipe);
                extraWriter.accept(buffer, extraGetter.apply(recipe));
            }
        };
    }

    public static <T extends ShapelessRecipe, E> RecipeSerializer<T> shapelessSerializer(
            MapCodec<E> extraCodec,
            Function<T, E> extraGetter,
            BiFunction<ShapelessRecipe, E, T> fromJson,
            BiConsumer<FriendlyByteBuf, E> extraWriter,
            Function<FriendlyByteBuf, E> extraReader,
            BiFunction<ShapelessRecipe, E, T> fromNetwork) {
        return new RecipeSerializer<>() {
            private final ShapelessRecipe.Serializer vanilla = new ShapelessRecipe.Serializer();

            @Override
            public T fromJson(ResourceLocation id, JsonObject json) {
                return fromJson.apply(vanilla.fromJson(id, json), decodeMapCodec(extraCodec, json, id));
            }

            @Override
            public T fromNetwork(ResourceLocation id, FriendlyByteBuf buffer) {
                return fromNetwork.apply(vanilla.fromNetwork(id, buffer), extraReader.apply(buffer));
            }

            @Override
            public void toNetwork(FriendlyByteBuf buffer, T recipe) {
                vanilla.toNetwork(buffer, recipe);
                extraWriter.accept(buffer, extraGetter.apply(recipe));
            }
        };
    }

    public static <T extends Recipe<?>, P> RecipeSerializer<T> codecSerializer(
            ResourceLocation fallbackId,
            MapCodec<P> payloadCodec,
            Function<T, P> payloadGetter,
            BiFunction<ResourceLocation, P, T> factory,
            BiConsumer<FriendlyByteBuf, P> networkWriter,
            Function<FriendlyByteBuf, P> networkReader) {
        return new RecipeSerializer<>() {
            @Override
            public T fromJson(ResourceLocation id, JsonObject json) {
                return factory.apply(id, decodeMapCodec(payloadCodec, json, id));
            }

            @Override
            public T fromNetwork(ResourceLocation id, FriendlyByteBuf buffer) {
                return factory.apply(id, networkReader.apply(buffer));
            }

            @Override
            public void toNetwork(FriendlyByteBuf buffer, T recipe) {
                networkWriter.accept(buffer, payloadGetter.apply(recipe));
            }
        };
    }

    public static <T extends Recipe<?>> RecipeSerializer<T> jsonObjectSerializer(
            List<String> keys,
            BiFunction<@Nullable ResourceLocation, JsonObject, T> fromJson,
            Function<T, String> toCanonicalJson) {
        return new RecipeSerializer<>() {
            @Override
            public T fromJson(ResourceLocation id, JsonObject json) {
                try {
                    return fromJson.apply(id, json);
                } catch (RuntimeException failure) {
                    throw new JsonSyntaxException(failure.getMessage(), failure);
                }
            }

            @Override
            public T fromNetwork(ResourceLocation id, FriendlyByteBuf buffer) {
                return fromJson.apply(id, JsonParser.parseString(buffer.readUtf()).getAsJsonObject());
            }

            @Override
            public void toNetwork(FriendlyByteBuf buffer, T recipe) {
                buffer.writeUtf(toCanonicalJson.apply(recipe));
            }
        };
    }

    private static <E> E decodeMapCodec(MapCodec<E> codec, JsonObject json, ResourceLocation id) {
        var parsed = codec.codec().parse(JsonOps.INSTANCE, json);
        var error = parsed.error();
        if (error.isPresent()) {
            throw new JsonSyntaxException("Invalid recipe " + id + ": " + error.get().message());
        }
        return parsed.result().orElseThrow(() -> new JsonSyntaxException("Invalid recipe " + id));
    }

    public static <T extends CustomRecipe> RecipeSerializer<T> simpleCustomSerializer(
            BiFunction<@Nullable ResourceLocation, CraftingBookCategory, T> factory) {
        return new SimpleCraftingRecipeSerializer<>(factory::apply);
    }

    public static @Nullable Object customIngredientOf(Ingredient ingredient) {
        return ingredient;
    }

    public static boolean isCustomIngredient(Ingredient ingredient) {
        return !ingredient.isVanilla();
    }

    public static JsonElement ingredientToJson(Ingredient ingredient) {
        return ingredient.toJson();
    }

    public static PlainIngredientKind inspectPlainIngredient(
            Ingredient ingredient, Predicate<ResourceLocation> itemIdMatches) {
        if (ingredient == null
                || ingredient == Ingredient.EMPTY
                || ingredient.getClass() != Ingredient.class
                || ingredient.isEmpty()) {
            return new PlainIngredientKind.None();
        }
        if (ingredient instanceof gregtech.mixin.IngredientValuesAccessor accessor) {
            var values = accessor.gt6ce$values();
            if (values != null) {
                if (values.length == 0) return new PlainIngredientKind.None();
                if (values.length == 1 && values[0] instanceof Ingredient.TagValue tagValue) {
                    var tag = ingredientTag(tagValue);
                    return tag != null ? new PlainIngredientKind.SingleTag(tag.location()) : new PlainIngredientKind.None();
                }
                for (var value : values) {
                    if (value instanceof Ingredient.ItemValue itemValue) {
                        for (var stack : itemValue.getItems()) {
                            var key = BuiltInRegistries.ITEM.getKey(stack.getItem());
                            if (key != null && itemIdMatches.test(key)) {
                                return new PlainIngredientKind.Items(values.length == 1);
                            }
                        }
                    }
                }
                return new PlainIngredientKind.None();
            }
        }
        var json = ingredient.toJson();
        if (json.isJsonObject() && json.getAsJsonObject().has("tag")) {
            var tagId = ResourceLocation.tryParse(json.getAsJsonObject().get("tag").getAsString());
            return tagId != null ? new PlainIngredientKind.SingleTag(tagId) : new PlainIngredientKind.None();
        }
        if (hasMatchingJsonItem(json, itemIdMatches)) {
            return new PlainIngredientKind.Items(!json.isJsonArray());
        }
        return new PlainIngredientKind.None();
    }

    private static boolean hasMatchingJsonItem(JsonElement json, Predicate<ResourceLocation> itemIdMatches) {
        if (json.isJsonArray()) {
            for (var child : json.getAsJsonArray()) {
                if (hasMatchingJsonItem(child, itemIdMatches)) return true;
            }
        } else if (json.isJsonObject()) {
            var object = json.getAsJsonObject();
            if (object.has("item")) {
                var id = ResourceLocation.tryParse(object.get("item").getAsString());
                return id != null && itemIdMatches.test(id);
            }
        }
        return false;
    }

    public static <T> void placeRecipeWithFixedOffset(
            PlaceRecipe<T> target,
            int width,
            int height,
            int resultSlot,
            Recipe<?> recipe,
            Iterator<T> inputs,
            int count,
            FixedSlotResolver resolver) {
        int offset = resolver.resolveOffset(recipe, width, height);
        if (offset == -2) return;
        if (offset >= 0) {
            if (!inputs.hasNext()) return;
            target.addItemToSlot(inputs, adjustedSlot(offset, resultSlot), count, offset / width, offset % width);
            return;
        }
        target.placeRecipe(width, height, resultSlot, recipe, inputs, count);
    }

    public static RecipeManager newScratchRecipeManager(RegistryAccess access) {
        return new RecipeManager();
    }

    public static ItemStack remainingItemAt(CraftingRecipe recipe, CraftingContainer grid, int slot) {
        if (slot < 0) return ItemStack.EMPTY;
        var remaining = recipe.getRemainingItems(grid);
        return slot < remaining.size() ? remaining.get(slot) : ItemStack.EMPTY;
    }
//?}

    public static int croppedSlotIndex(
            int slot, int gridWidth, int left, int top, int croppedWidth, int croppedHeight) {
        int x = slot % gridWidth - left;
        int y = slot / gridWidth - top;
        if (x < 0 || x >= croppedWidth || y < 0 || y >= croppedHeight) return -1;
        return x + y * croppedWidth;
    }
}
