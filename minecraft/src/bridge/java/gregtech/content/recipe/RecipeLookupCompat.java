package gregtech.content.recipe;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.BlastingRecipe;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.item.crafting.SmokingRecipe;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import java.util.Optional;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.neoforged.neoforge.common.crafting.DifferenceIngredient;
*///?} else {
import com.mojang.datafixers.util.Pair;
import net.minecraft.world.SimpleContainer;
import net.minecraftforge.common.crafting.DifferenceIngredient;
//?}

/**
 * Version-neutral facade for {@link RecipeManager} iteration, replacement, cooking recipe construction,
 * crafting/smelting recipe queries, and non-craftable marker recipes.
 */
public final class RecipeLookupCompat {
    private RecipeLookupCompat() {}

//? if >=1.21.1 {
    /*public static final class RecipeEntry {
        private final RecipeHolder<?> raw;

        private RecipeEntry(RecipeHolder<?> raw) {
            this.raw = Objects.requireNonNull(raw);
        }

        public ResourceLocation id() {
            return raw.id();
        }

        public Recipe<?> recipe() {
            return raw.value();
        }
    }

    public static List<RecipeEntry> entries(RecipeManager manager) {
        var current = manager.getRecipes();
        var list = new ArrayList<RecipeEntry>(current.size());
        for (RecipeHolder<?> holder : current) list.add(new RecipeEntry(holder));
        return list;
    }

    public static RecipeEntry entry(ResourceLocation id, Recipe<?> recipe) {
        return new RecipeEntry(new RecipeHolder<>(id, recipe));
    }

    public static void replaceUnique(RecipeManager manager, Collection<RecipeEntry> entries) {
        Map<ResourceLocation, RecipeHolder<?>> unique = new LinkedHashMap<>(entries.size());
        for (var entry : entries) unique.putIfAbsent(entry.id(), entry.raw);
        manager.replaceRecipes(unique.values());
    }

    public static List<CraftingRecipe> craftingRecipes(RecipeManager manager) {
        var holders = manager.getAllRecipesFor(RecipeType.CRAFTING);
        var list = new ArrayList<CraftingRecipe>(holders.size());
        for (var holder : holders) list.add(holder.value());
        return list;
    }

    public static @Nullable Recipe<?> byKey(RecipeManager manager, ResourceLocation id) {
        return manager.byKey(id).map(RecipeHolder::value).orElse(null);
    }

    public static ShapedRecipe shaped(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            int width,
            int height,
            NonNullList<Ingredient> ingredients,
            ItemStack result) {
        return new ShapedRecipe(group, category, new ShapedRecipePattern(width, height, ingredients, Optional.empty()), result);
    }

    public static ShapedRecipe shapedFromPattern(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            String[] pattern,
            Map<Character, Ingredient> key) {
        var usedKey = new LinkedHashMap<Character, Ingredient>();
        for (String row : pattern) {
            for (int i = 0; i < row.length(); i++) {
                char symbol = row.charAt(i);
                if (symbol != ' ') usedKey.put(symbol, key.get(symbol));
            }
        }
        return new ShapedRecipe(group, category, ShapedRecipePattern.of(usedKey, List.of(pattern)), output);
    }

    public static final class MutableBatch {
        private final List<RecipeHolder<?>> raw;

        private MutableBatch(List<RecipeHolder<?>> raw) {
            this.raw = Objects.requireNonNull(raw, "raw");
        }

        public static MutableBatch empty() {
            return new MutableBatch(new ArrayList<>());
        }

        public static MutableBatch fromManager(RecipeManager manager) {
            return new MutableBatch(new ArrayList<>(manager.getRecipes()));
        }

        public static MutableBatch of(List<RecipeHolder<?>> raw) {
            return new MutableBatch(raw);
        }

        public void add(ResourceLocation id, Recipe<?> recipe) {
            raw.add(new RecipeHolder<>(id, recipe));
        }

        public int size() {
            return raw.size();
        }

        public int removeIf(BiPredicate<ResourceLocation, Recipe<?>> predicate) {
            int before = raw.size();
            raw.removeIf(holder -> predicate.test(holder.id(), holder.value()));
            return before - raw.size();
        }

        public List<RecipeEntry> entries() {
            var list = new ArrayList<RecipeEntry>(raw.size());
            for (var holder : raw) list.add(new RecipeEntry(holder));
            return list;
        }

        public void replaceUnique(RecipeManager manager) {
            Map<ResourceLocation, RecipeHolder<?>> unique = new LinkedHashMap<>(raw.size());
            for (var holder : raw) unique.putIfAbsent(holder.id(), holder);
            manager.replaceRecipes(unique.values());
        }

        public void replaceDeduped(
                RecipeManager manager,
                @Nullable Predicate<ResourceLocation> enabled,
                Consumer<List<RecipeEntry>> postFilter) {
            int size = raw.size();
            var unique = new ArrayList<RecipeEntry>(size);
            var seen = new HashSet<ResourceLocation>(Math.max(16, (int) (size / 0.75f) + 1));
            for (var holder : raw) {
                var id = holder.id();
                if (enabled != null && !enabled.test(id)) continue;
                if (seen.add(id)) unique.add(new RecipeEntry(holder));
            }
            postFilter.accept(unique);
            RecipeLookupCompat.replaceUnique(manager, unique);
        }
    }

    public static ShapelessRecipe shapeless(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack result,
            NonNullList<Ingredient> ingredients) {
        return new ShapelessRecipe(group, category, result, ingredients);
    }

    public static ItemStack resultItem(Recipe<?> recipe, @Nullable HolderLookup.Provider lookup) {
        return recipe.getResultItem(lookup);
    }

    public static SmeltingRecipe smelting(
            ResourceLocation id,
            String group,
            CookingBookCategory category,
            Ingredient input,
            ItemStack result,
            float experience,
            int cookingTime) {
        return new SmeltingRecipe(group, category, input, result, experience, cookingTime);
    }

    public static BlastingRecipe blasting(
            ResourceLocation id,
            String group,
            CookingBookCategory category,
            Ingredient input,
            ItemStack result,
            float experience,
            int cookingTime) {
        return new BlastingRecipe(group, category, input, result, experience, cookingTime);
    }

    public static SmokingRecipe smoking(
            ResourceLocation id,
            String group,
            CookingBookCategory category,
            Ingredient input,
            ItemStack result,
            float experience,
            int cookingTime) {
        return new SmokingRecipe(group, category, input, result, experience, cookingTime);
    }

    public static Ingredient differenceIngredient(Ingredient base, Ingredient subtracted) {
        return DifferenceIngredient.of(base, subtracted);
    }

    public static ItemStack smeltResult(Level level, ItemStack singleInput) {
        var input = new SingleRecipeInput(singleInput);
        return level.getRecipeManager()
                .getRecipeFor(RecipeType.SMELTING, input, level)
                .map(holder -> holder.value().assemble(input, level.registryAccess()))
                .orElse(ItemStack.EMPTY);
    }

    public static final class CraftingMatch {
        private final RecipeHolder<CraftingRecipe> raw;

        private CraftingMatch(RecipeHolder<CraftingRecipe> raw) {
            this.raw = raw;
        }

        public ResourceLocation id() {
            return raw.id();
        }

        public CraftingRecipe recipe() {
            return raw.value();
        }

        public Object identity() {
            return raw;
        }

        public void awardTo(ServerPlayer player) {
            player.awardRecipes(List.of(raw));
        }
    }

    public static final class CraftingQuery {
        private final CraftingInput.Positioned positioned;
        private final CraftingInput input;
        private final int gridWidth;
        private final int gridSize;

        private CraftingQuery(CraftingContainer grid) {
            this.positioned = grid.asPositionedCraftInput();
            this.input = positioned.input();
            this.gridWidth = grid.getWidth();
            this.gridSize = grid.getContainerSize();
        }

        public @Nullable CraftingMatch find(RecipeManager manager, Level level) {
            return manager.getRecipeFor(RecipeType.CRAFTING, input, level)
                    .map(CraftingMatch::new)
                    .orElse(null);
        }

        public @Nullable CraftingMatch find(
                RecipeManager manager, Level level, @Nullable ResourceLocation lastRecipeId) {
            return manager.getRecipeFor(RecipeType.CRAFTING, input, level, lastRecipeId)
                    .map(CraftingMatch::new)
                    .orElse(null);
        }

        public boolean matches(CraftingMatch match, Level level) {
            return match.raw.value().matches(input, level);
        }

        public ItemStack assemble(CraftingMatch match, RegistryAccess access) {
            return match.raw.value().assemble(input, access);
        }

        public NonNullList<ItemStack> remainingItems(CraftingMatch match) {
            return match.raw.value().getRemainingItems(input);
        }

        public NonNullList<ItemStack> positionedRemainingItems(CraftingMatch match) {
            // NeoForge recipes return one remainder per cropped input cell, not per table cell.
            // Vanilla ResultSlot uses the same positioned offset when returning buckets/tools.
            var croppedRemains = match.raw.value().getRemainingItems(input);
            var remains = NonNullList.withSize(gridSize, ItemStack.EMPTY);
            for (int y = 0; y < input.height(); y++) {
                for (int x = 0; x < input.width(); x++) {
                    remains.set(
                            x + positioned.left() + (y + positioned.top()) * gridWidth,
                            croppedRemains.get(x + y * input.width()));
                }
            }
            return remains;
        }
    }

    public static CraftingQuery craftingQuery(CraftingContainer grid) {
        return new CraftingQuery(grid);
    }

    public abstract static class MarkerRecipe implements Recipe<CraftingInput> {
        protected MarkerRecipe(@Nullable ResourceLocation id) {}

        @Override
        public boolean matches(CraftingInput input, Level level) {
            return false;
        }

        @Override
        public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean canCraftInDimensions(int width, int height) {
            return false;
        }

        @Override
        public ItemStack getResultItem(HolderLookup.Provider registries) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean isSpecial() {
            return true;
        }
    }
*///?} else {
    public static final class RecipeEntry {
        private final Recipe<?> raw;

        private RecipeEntry(Recipe<?> raw) {
            this.raw = Objects.requireNonNull(raw);
        }

        public ResourceLocation id() {
            return raw.getId();
        }

        public Recipe<?> recipe() {
            return raw;
        }
    }

    public static List<RecipeEntry> entries(RecipeManager manager) {
        var current = manager.getRecipes();
        var list = new ArrayList<RecipeEntry>(current.size());
        for (Recipe<?> recipe : current) list.add(new RecipeEntry(recipe));
        return list;
    }

    public static RecipeEntry entry(ResourceLocation id, Recipe<?> recipe) {
        return new RecipeEntry(recipe);
    }

    public static void replaceUnique(RecipeManager manager, Collection<RecipeEntry> entries) {
        Map<ResourceLocation, Recipe<?>> unique = new LinkedHashMap<>(entries.size());
        for (var entry : entries) unique.putIfAbsent(entry.id(), entry.raw);
        manager.replaceRecipes(unique.values());
    }

    public static List<CraftingRecipe> craftingRecipes(RecipeManager manager) {
        return manager.getAllRecipesFor(RecipeType.CRAFTING);
    }

    public static @Nullable Recipe<?> byKey(RecipeManager manager, ResourceLocation id) {
        return manager.byKey(id).orElse(null);
    }

    public static ShapedRecipe shaped(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            int width,
            int height,
            NonNullList<Ingredient> ingredients,
            ItemStack result) {
        return new ShapedRecipe(id, group, category, width, height, ingredients, result);
    }

    public static ShapedRecipe shapedFromPattern(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            String[] pattern,
            Map<Character, Ingredient> key) {
        int width = pattern[0].length();
        int height = pattern.length;
        NonNullList<Ingredient> grid = NonNullList.withSize(width * height, Ingredient.EMPTY);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                char symbol = pattern[y].charAt(x);
                if (symbol == ' ') continue;
                grid.set(x + y * width, key.get(symbol));
            }
        }
        return new ShapedRecipe(id, group, category, width, height, grid, output);
    }

    public static final class MutableBatch {
        private final List<Recipe<?>> raw;

        private MutableBatch(List<Recipe<?>> raw) {
            this.raw = Objects.requireNonNull(raw, "raw");
        }

        public static MutableBatch empty() {
            return new MutableBatch(new ArrayList<>());
        }

        public static MutableBatch fromManager(RecipeManager manager) {
            return new MutableBatch(new ArrayList<>(manager.getRecipes()));
        }

        public static MutableBatch of(List<Recipe<?>> raw) {
            return new MutableBatch(raw);
        }

        public void add(ResourceLocation id, Recipe<?> recipe) {
            raw.add(recipe);
        }

        public int size() {
            return raw.size();
        }

        public int removeIf(BiPredicate<ResourceLocation, Recipe<?>> predicate) {
            int before = raw.size();
            raw.removeIf(recipe -> predicate.test(recipe.getId(), recipe));
            return before - raw.size();
        }

        public List<RecipeEntry> entries() {
            var list = new ArrayList<RecipeEntry>(raw.size());
            for (var recipe : raw) list.add(new RecipeEntry(recipe));
            return list;
        }

        public void replaceUnique(RecipeManager manager) {
            Map<ResourceLocation, Recipe<?>> unique = new LinkedHashMap<>(raw.size());
            for (var recipe : raw) unique.putIfAbsent(recipe.getId(), recipe);
            manager.replaceRecipes(unique.values());
        }

        public void replaceDeduped(
                RecipeManager manager,
                @Nullable Predicate<ResourceLocation> enabled,
                Consumer<List<RecipeEntry>> postFilter) {
            int size = raw.size();
            var unique = new ArrayList<RecipeEntry>(size);
            var seen = new HashSet<ResourceLocation>(Math.max(16, (int) (size / 0.75f) + 1));
            for (var recipe : raw) {
                var id = recipe.getId();
                if (enabled != null && !enabled.test(id)) continue;
                if (seen.add(id)) unique.add(new RecipeEntry(recipe));
            }
            postFilter.accept(unique);
            RecipeLookupCompat.replaceUnique(manager, unique);
        }
    }

    public static ShapelessRecipe shapeless(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack result,
            NonNullList<Ingredient> ingredients) {
        return new ShapelessRecipe(id, group, category, result, ingredients);
    }

    public static ItemStack resultItem(Recipe<?> recipe, @Nullable HolderLookup.Provider lookup) {
        return recipe.getResultItem(lookup instanceof RegistryAccess access ? access : null);
    }

    public static SmeltingRecipe smelting(
            ResourceLocation id,
            String group,
            CookingBookCategory category,
            Ingredient input,
            ItemStack result,
            float experience,
            int cookingTime) {
        return new SmeltingRecipe(id, group, category, input, result, experience, cookingTime);
    }

    public static BlastingRecipe blasting(
            ResourceLocation id,
            String group,
            CookingBookCategory category,
            Ingredient input,
            ItemStack result,
            float experience,
            int cookingTime) {
        return new BlastingRecipe(id, group, category, input, result, experience, cookingTime);
    }

    public static SmokingRecipe smoking(
            ResourceLocation id,
            String group,
            CookingBookCategory category,
            Ingredient input,
            ItemStack result,
            float experience,
            int cookingTime) {
        return new SmokingRecipe(id, group, category, input, result, experience, cookingTime);
    }

    public static Ingredient differenceIngredient(Ingredient base, Ingredient subtracted) {
        return DifferenceIngredient.of(base, subtracted);
    }

    public static ItemStack smeltResult(Level level, ItemStack singleInput) {
        var input = new SimpleContainer(singleInput);
        return level.getRecipeManager()
                .getRecipeFor(RecipeType.SMELTING, input, level)
                .map(recipe -> recipe.assemble(input, level.registryAccess()))
                .orElse(ItemStack.EMPTY);
    }

    public static final class CraftingMatch {
        private final CraftingRecipe raw;

        private CraftingMatch(CraftingRecipe raw) {
            this.raw = raw;
        }

        public ResourceLocation id() {
            return raw.getId();
        }

        public CraftingRecipe recipe() {
            return raw;
        }

        public Object identity() {
            return raw;
        }

        public void awardTo(ServerPlayer player) {
            player.awardRecipes(List.of(raw));
        }
    }

    public static final class CraftingQuery {
        private final CraftingContainer grid;

        private CraftingQuery(CraftingContainer grid) {
            this.grid = grid;
        }

        public @Nullable CraftingMatch find(RecipeManager manager, Level level) {
            return manager.getRecipeFor(RecipeType.CRAFTING, grid, level)
                    .map(CraftingMatch::new)
                    .orElse(null);
        }

        public @Nullable CraftingMatch find(
                RecipeManager manager, Level level, @Nullable ResourceLocation lastRecipeId) {
            return manager.getRecipeFor(RecipeType.CRAFTING, grid, level, lastRecipeId)
                    .map(Pair::getSecond)
                    .map(CraftingMatch::new)
                    .orElse(null);
        }

        public boolean matches(CraftingMatch match, Level level) {
            return match.raw.matches(grid, level);
        }

        public ItemStack assemble(CraftingMatch match, RegistryAccess access) {
            return match.raw.assemble(grid, access);
        }

        public NonNullList<ItemStack> remainingItems(CraftingMatch match) {
            return match.raw.getRemainingItems(grid);
        }

        public NonNullList<ItemStack> positionedRemainingItems(CraftingMatch match) {
            return match.raw.getRemainingItems(grid);
        }
    }

    public static CraftingQuery craftingQuery(CraftingContainer grid) {
        return new CraftingQuery(grid);
    }

    public abstract static class MarkerRecipe implements Recipe<CraftingContainer> {
        private final @Nullable ResourceLocation id;

        protected MarkerRecipe(@Nullable ResourceLocation id) {
            this.id = id;
        }

        @Override
        public boolean matches(CraftingContainer container, Level level) {
            return false;
        }

        @Override
        public ItemStack assemble(CraftingContainer container, RegistryAccess access) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean canCraftInDimensions(int width, int height) {
            return false;
        }

        @Override
        public ItemStack getResultItem(RegistryAccess access) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean isSpecial() {
            return true;
        }

        @Override
        public ResourceLocation getId() {
            return id;
        }
    }
//?}

    /** Extracts the recipe ID from a raw {@code RecipeHolder<?>} (1.21.1) or {@code Recipe<?>} (1.20.1). */
    public static ResourceLocation rawEntryId(Object entry) {
//? if >=1.21.1 {
        /*return ((RecipeHolder<?>) entry).id();
*///?} else {
        return ((Recipe<?>) entry).getId();
//?}
    }

    /** Version-neutral pair of crafting recipe ID and value across 1.20.1 / 1.21.1. */
    public record CraftingEntry(ResourceLocation id, CraftingRecipe recipe) {}

    /** Lists all registered crafting recipes together with their IDs across 1.20.1 / 1.21.1. */
    public static List<CraftingEntry> craftingEntries(RecipeManager manager) {
//? if >=1.21.1 {
        /*var holders = manager.getAllRecipesFor(RecipeType.CRAFTING);
        var list = new ArrayList<CraftingEntry>(holders.size());
        for (var holder : holders) list.add(new CraftingEntry(holder.id(), holder.value()));
        return list;
*///?} else {
        var recipes = manager.getAllRecipesFor(RecipeType.CRAFTING);
        var list = new ArrayList<CraftingEntry>(recipes.size());
        for (var recipe : recipes) list.add(new CraftingEntry(recipe.getId(), recipe));
        return list;
//?}
    }
}
