package gregtech.compat.jei;

import gregtech.content.recipe.FormConversionRules;
import gregtech.engine.material.ItemMaterialForm;
import gregtech.engine.material.ItemMaterialForms;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.advanced.ISimpleRecipeManagerPlugin;
import mezz.jei.api.registration.IAdvancedRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import net.minecraft.world.item.crafting.RecipeHolder;
*///?}

/**
 * Lazy JEI lookup for dynamic {@link FormConversionRules} in the vanilla crafting category.
 *
 * <p>Builds deterministic {@code ShapedRecipe} (for slot-offset {@code 1ToY}) or
 * {@code ShapelessRecipe} (for single-variant {@code 1ToY} and {@code XToY}) views on demand per
 * focus, avoiding upfront registration of 16k+ recipes while preserving native JEI/AE2/RS crafting
 * transfer with real, non-empty input slots.</p>
 */
final class FormConversionJeiPlugin {
    private FormConversionJeiPlugin() {}

    static void registerPlugin(IAdvancedRegistration registration) {
        registration.addTypedRecipeManagerPlugin(RecipeTypes.CRAFTING, new Lookup());
    }

    static List<CraftingRecipe> recipesForInput(@Nullable RecipeManager manager, ItemStack stack) {
        if (!FormConversionRules.isActive(manager) || stack.isEmpty()) return List.of();
        return materialize(FormConversionRules.entriesForInput(stack), (entry, recipe) -> recipe);
    }

    static List<CraftingRecipe> recipesForOutput(@Nullable RecipeManager manager, ItemStack stack) {
        if (!FormConversionRules.isActive(manager) || stack.isEmpty()) return List.of();
        return materialize(FormConversionRules.entriesForOutput(stack), (entry, recipe) -> recipe);
    }

    private static <R> List<R> materialize(
            List<FormConversionRules.Entry> entries,
            BiFunction<FormConversionRules.Entry, CraftingRecipe, R> wrap) {
        if (entries.isEmpty()) return List.of();
        Map<ItemMaterialForm, List<Item>> aliases = ItemMaterialForms.aliases();
        Map<ItemMaterialForm, Ingredient> ingredients = new HashMap<>();
        var result = new ArrayList<R>(entries.size());
        for (var entry : entries) {
            Ingredient input = ingredients.computeIfAbsent(
                    entry.inputForm(), ignored -> FormConversionRules.inputIngredient(entry, aliases));
            CraftingRecipe recipe = FormConversionRules.displayRecipe(entry, input);
            if (recipe != null) result.add(wrap.apply(entry, recipe));
        }
        return result;
    }

    private abstract static class BaseLookup<R> implements ISimpleRecipeManagerPlugin<R> {
        protected abstract R wrap(FormConversionRules.Entry entry, CraftingRecipe recipe);

        private static @Nullable RecipeManager recipeManager() {
            var level = Minecraft.getInstance().level;
            return level == null ? null : level.getRecipeManager();
        }

        private static ItemStack stackOf(ITypedIngredient<?> ingredient) {
            return ingredient.getIngredient(VanillaTypes.ITEM_STACK).orElse(ItemStack.EMPTY);
        }

        @Override
        public boolean isHandledInput(ITypedIngredient<?> input) {
            if (!FormConversionRules.isActive(recipeManager())) return false;
            return FormConversionRules.hasInputEntry(stackOf(input));
        }

        @Override
        public boolean isHandledOutput(ITypedIngredient<?> output) {
            if (!FormConversionRules.isActive(recipeManager())) return false;
            return FormConversionRules.hasOutputEntry(stackOf(output));
        }

        @Override
        public List<R> getRecipesForInput(ITypedIngredient<?> input) {
            if (!FormConversionRules.isActive(recipeManager())) return List.of();
            return materialize(FormConversionRules.entriesForInput(stackOf(input)), this::wrap);
        }

        @Override
        public List<R> getRecipesForOutput(ITypedIngredient<?> output) {
            if (!FormConversionRules.isActive(recipeManager())) return List.of();
            return materialize(FormConversionRules.entriesForOutput(stackOf(output)), this::wrap);
        }

        @Override
        public List<R> getAllRecipes() {
            return List.of();
        }
    }

    private static final class Lookup
//? if >=1.21.1 {
            /*extends BaseLookup<RecipeHolder<CraftingRecipe>> {
        @Override
        protected RecipeHolder<CraftingRecipe> wrap(FormConversionRules.Entry entry, CraftingRecipe recipe) {
            return new RecipeHolder<>(entry.id(), recipe);
        }
*///?} else {
            extends BaseLookup<CraftingRecipe> {
        @Override
        protected CraftingRecipe wrap(FormConversionRules.Entry entry, CraftingRecipe recipe) {
            return recipe;
        }
//?}
    }
}
