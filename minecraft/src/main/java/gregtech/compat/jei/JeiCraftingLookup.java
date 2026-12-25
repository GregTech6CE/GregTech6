package gregtech.compat.jei;

import gregtech.content.recipe.RecipeLookupCompat;
import java.util.List;
import mezz.jei.api.ingredients.ITypedIngredient;

/** Version-neutral crafting lookup SPI registered through {@code JeiBridge}. */
interface JeiCraftingLookup {
    boolean isHandledInput(ITypedIngredient<?> input);

    boolean isHandledOutput(ITypedIngredient<?> output);

    List<RecipeLookupCompat.CraftingEntry> getRecipesForInput(ITypedIngredient<?> input);

    List<RecipeLookupCompat.CraftingEntry> getRecipesForOutput(ITypedIngredient<?> output);

    default List<RecipeLookupCompat.CraftingEntry> getAllRecipes() {
        return List.of();
    }
}
