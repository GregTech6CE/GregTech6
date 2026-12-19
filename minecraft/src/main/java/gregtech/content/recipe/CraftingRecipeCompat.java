package gregtech.content.recipe;

import com.google.gson.JsonElement;
import gregtech.engine.stack.StackData;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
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
/*import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.crafting.RecipeHolder;
*///?} else {
import com.google.gson.JsonObject;
import net.minecraft.network.FriendlyByteBuf;
//?}

/** Version-compatibility helpers for custom crafting recipe serializers and ingredients. */
public final class CraftingRecipeCompat {
    private CraftingRecipeCompat() {}

    /** Distinguish a blank slot from an unresolved tag or a predicate that item ids cannot express. */
    static @Nullable Set<Item> plainCandidates(Ingredient ingredient) {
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

    public static RecipeManager newScratchRecipeManager(RegistryAccess access) {
        return new RecipeManager(access);
    }

    public static int dedupRecipes(RecipeManager manager, RegistryAccess access) {
        var deduped = new ArrayList<RecipeHolder<?>>(manager.getRecipes());
        int duplicates = FormConversionCraftingRecipeInjector.dedupGenerated(
                deduped, access, entry -> ((RecipeHolder<?>) entry).id(), entry -> ((RecipeHolder<?>) entry).value());
        if (duplicates > 0) manager.replaceRecipes(deduped);
        return duplicates;
    }

    public static void replaceDeduped(
            RecipeManager manager, Collection<RecipeHolder<?>> recipes, RegistryAccess access) {
        replaceDeduped(manager, recipes, access, configuredEnabledFilter());
    }

    static void replaceDeduped(
            RecipeManager manager,
            Collection<RecipeHolder<?>> recipes,
            RegistryAccess access,
            @Nullable Predicate<ResourceLocation> enabled) {
        var deduped = prepareDeduped(recipes, access, RecipeHolder::id, RecipeHolder::value, enabled);
        manager.replaceRecipes(deduped);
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

    // Unions stack with the active loader's common item tag (c:<path> / forge:<path>).
    public static Ingredient unionWithCommonTag(ItemStack stack, String commonTagPath) {
        return Ingredient.fromValues(java.util.stream.Stream.concat(
                java.util.Arrays.stream(Ingredient.of(stack).getValues()),
                java.util.Arrays.stream(Ingredient.of(
                                ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", commonTagPath)))
                        .getValues())));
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

    public static RecipeManager newScratchRecipeManager(RegistryAccess access) {
        return new RecipeManager();
    }

    public static int dedupRecipes(RecipeManager manager, RegistryAccess access) {
        var deduped = new ArrayList<Recipe<?>>(manager.getRecipes());
        int duplicates = FormConversionCraftingRecipeInjector.dedupGenerated(
                deduped, access, entry -> ((Recipe<?>) entry).getId(), entry -> (Recipe<?>) entry);
        if (duplicates > 0) manager.replaceRecipes(deduped);
        return duplicates;
    }

    public static void replaceDeduped(RecipeManager manager, Collection<Recipe<?>> recipes, RegistryAccess access) {
        replaceDeduped(manager, recipes, access, configuredEnabledFilter());
    }

    static void replaceDeduped(
            RecipeManager manager,
            Collection<Recipe<?>> recipes,
            RegistryAccess access,
            @Nullable Predicate<ResourceLocation> enabled) {
        var deduped = prepareDeduped(recipes, access, Recipe::getId, Function.identity(), enabled);
        manager.replaceRecipes(deduped);
    }

    public static ItemStack remainingItemAt(CraftingRecipe recipe, CraftingContainer grid, int slot) {
        if (slot < 0) return ItemStack.EMPTY;
        var remaining = recipe.getRemainingItems(grid);
        return slot < remaining.size() ? remaining.get(slot) : ItemStack.EMPTY;
    }

    /** Unions {@code stack} with the active loader's common item tag ({@code c:<path>} / {@code forge:<path>}). */
    public static Ingredient unionWithCommonTag(ItemStack stack, String commonTagPath) {
        return Ingredient.merge(List.of(
                Ingredient.of(stack),
                Ingredient.of(ItemTags.create(ResourceLocation.fromNamespaceAndPath("forge", commonTagPath)))));
    }
//?}

    private static @Nullable Predicate<ResourceLocation> configuredEnabledFilter() {
        var disabled = gregtech.GregTechConfig.disabledRecipes();
        return disabled.isEmpty() ? null : id -> !disabled.contains(id.toString());
    }

    /** Filters disabled IDs, keeps first entry per ID, and drops covered source rows in one pass before commit. */
    @SuppressWarnings("unchecked")
    private static <T> List<T> prepareDeduped(
            Collection<T> recipes,
            RegistryAccess access,
            Function<T, ResourceLocation> idOf,
            Function<T, Recipe<?>> valueOf,
            @Nullable Predicate<ResourceLocation> enabled) {
        int size = recipes.size();
        var unique = new ArrayList<T>(size);
        var seen = new HashSet<ResourceLocation>(Math.max(16, (int) (size / 0.75f) + 1));
        for (var entry : recipes) {
            var id = idOf.apply(entry);
            if (enabled != null && !enabled.test(id)) continue;
            if (seen.add(id)) unique.add(entry);
        }
        int duplicates = FormConversionCraftingRecipeInjector.dedupGenerated(
                unique, access, entry -> idOf.apply((T) entry), entry -> valueOf.apply((T) entry));
        RecipePublication.logDuplicates(duplicates);
        return unique;
    }

    public static int croppedSlotIndex(
            int slot, int gridWidth, int left, int top, int croppedWidth, int croppedHeight) {
        int x = slot % gridWidth - left;
        int y = slot / gridWidth - top;
        if (x < 0 || x >= croppedWidth || y < 0 || y >= croppedHeight) return -1;
        return x + y * croppedWidth;
    }
}
