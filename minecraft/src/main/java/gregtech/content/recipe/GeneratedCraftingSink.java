package gregtech.content.recipe;

import java.util.List;
import java.util.Map;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.StonecutterRecipe;
//? if >=1.21.1 {
/*import gregtech.content.data.OriginalCraftingJson;
import java.util.LinkedHashMap;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import org.jetbrains.annotations.Nullable;
*///?} else {
import java.util.ArrayList;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
//?}

/**
 * Shared output sink for generated crafting recipes.
 *
 * <p>Builds concrete crafting recipes directly into a runtime batch on both loaders, and also
 * supports datapack JSON emission on 1.21.1 when explicitly requested.</p>
 */
public final class GeneratedCraftingSink {
//? if >=1.21.1 {
    /*private final @Nullable Map<ResourceLocation, byte[]> data;
    private final @Nullable List<RecipeHolder<?>> recipes;
    private final int initialSize;

    private GeneratedCraftingSink(
            @Nullable Map<ResourceLocation, byte[]> data, @Nullable List<RecipeHolder<?>> recipes) {
        this.data = data;
        this.recipes = recipes;
        this.initialSize = recipes != null ? recipes.size() : data.size();
    }

    public static GeneratedCraftingSink datapack(Map<ResourceLocation, byte[]> data) {
        return new GeneratedCraftingSink(data, null);
    }

    public static GeneratedCraftingSink batch(List<RecipeHolder<?>> recipes) {
        return new GeneratedCraftingSink(null, recipes);
    }

    public void shaped(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            String[] pattern,
            Map<Character, Ingredient> key,
            boolean allowMirror) {
        if (recipes != null) {
            var usedKey = new LinkedHashMap<Character, Ingredient>();
            for (String row : pattern) {
                for (int i = 0; i < row.length(); i++) {
                    char symbol = row.charAt(i);
                    if (symbol != ' ') usedKey.put(symbol, key.get(symbol));
                }
            }
            var base = new ShapedRecipe(group, category, ShapedRecipePattern.of(usedKey, List.of(pattern)), output);
            recipes.add(new RecipeHolder<>(id, new ToolShapedRecipe(base, allowMirror)));
            return;
        }
        OriginalCraftingJson.shaped(data, id, group, category, output, pattern, key, allowMirror);
    }

    public void shapeless(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            List<Ingredient> ingredients) {
        if (recipes != null) {
            recipes.add(new RecipeHolder<>(
                    id, new ShapelessRecipe(group, category, output, toNonNullList(ingredients))));
            return;
        }
        OriginalCraftingJson.shapeless(data, id, group, category, output, ingredients);
    }

    public void stonecutting(ResourceLocation id, String group, Ingredient ingredient, ItemStack output) {
        if (recipes != null) {
            recipes.add(new RecipeHolder<>(id, new StonecutterRecipe(group, ingredient, output)));
            return;
        }
        OriginalCraftingJson.stonecutting(data, id, group, ingredient, output);
    }

    public void toolShapeless(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            List<Ingredient> ingredients,
            boolean autocraftable,
            FormConversionSelector selector) {
        if (recipes != null) {
            recipes.add(new RecipeHolder<>(
                    id,
                    new ToolShapelessRecipe(
                            new ShapelessRecipe(group, category, output, toNonNullList(ingredients)),
                            autocraftable,
                            selector,
                            "",
                            "",
                            false,
                            FormConversionPlacement.FIXED)));
            return;
        }
        OriginalCraftingJson.shapeless(data, id, group, category, output, ingredients, autocraftable);
    }

    public void orderedFormConversion(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            List<Ingredient> ingredients,
            FormConversionSelector selector,
            String inputPrefix,
            String materialName) {
        if (recipes != null) {
            recipes.add(new RecipeHolder<>(
                    id,
                    new ToolShapelessRecipe(
                            new ShapelessRecipe(group, category, output, toNonNullList(ingredients)),
                            false,
                            selector,
                            inputPrefix,
                            materialName,
                            false,
                            FormConversionPlacement.FIXED)));
            return;
        }
        OriginalCraftingJson.orderedFormConversion(
                data, id, group, category, output, ingredients, selector, inputPrefix, materialName);
    }

    public int writtenCount() {
        return (recipes != null ? recipes.size() : data.size()) - initialSize;
    }

    public boolean isDatapack() {
        return recipes == null;
    }

    public void commit() {}
*///?} else {
    private final RecipeManager manager;
    private final List<Recipe<?>> recipes;
    private final int initialSize;

    private GeneratedCraftingSink(RecipeManager manager, List<Recipe<?>> recipes) {
        this.manager = manager;
        this.recipes = recipes;
        this.initialSize = recipes.size();
    }

    public static GeneratedCraftingSink runtime(RecipeManager manager) {
        return new GeneratedCraftingSink(manager, new ArrayList<>(manager.getRecipes()));
    }

    public static GeneratedCraftingSink runtime(RecipeManager manager, List<Recipe<?>> recipes) {
        return new GeneratedCraftingSink(manager, recipes);
    }

    public static GeneratedCraftingSink batch(List<Recipe<?>> recipes) {
        return new GeneratedCraftingSink(null, recipes);
    }

    public void shaped(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            String[] pattern,
            Map<Character, Ingredient> key,
            boolean allowMirror) {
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
        ShapedRecipe base = new ShapedRecipe(id, group, category, width, height, grid, output);
        recipes.add(new ToolShapedRecipe(base, allowMirror));
    }

    public void shapeless(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            List<Ingredient> ingredients) {
        recipes.add(new ShapelessRecipe(id, group, category, output, toNonNullList(ingredients)));
    }

    public void stonecutting(ResourceLocation id, String group, Ingredient ingredient, ItemStack output) {
        recipes.add(new StonecutterRecipe(id, group, ingredient, output));
    }

    public void toolShapeless(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            List<Ingredient> ingredients,
            boolean autocraftable,
            FormConversionSelector selector) {
        recipes.add(new ToolShapelessRecipe(
                new ShapelessRecipe(id, group, category, output, toNonNullList(ingredients)),
                autocraftable,
                selector,
                "",
                "",
                false,
                FormConversionPlacement.FIXED));
    }

    public void orderedFormConversion(
            ResourceLocation id,
            String group,
            CraftingBookCategory category,
            ItemStack output,
            List<Ingredient> ingredients,
            FormConversionSelector selector,
            String inputPrefix,
            String materialName) {
        recipes.add(new ToolShapelessRecipe(
                new ShapelessRecipe(id, group, category, output, toNonNullList(ingredients)),
                false,
                selector,
                inputPrefix,
                materialName,
                false,
                FormConversionPlacement.FIXED));
    }

    public int writtenCount() {
        return recipes.size() - initialSize;
    }

    public boolean isDatapack() {
        return false;
    }

    public void commit() {
        if (manager != null) RuntimeRecipeLifecycle.replaceGenerated(manager, recipes);
    }
//?}

    private static NonNullList<Ingredient> toNonNullList(List<Ingredient> ingredients) {
        if (ingredients instanceof NonNullList<Ingredient> existing) return existing;
        NonNullList<Ingredient> list = NonNullList.createWithCapacity(ingredients.size());
        list.addAll(ingredients);
        return list;
    }
}
