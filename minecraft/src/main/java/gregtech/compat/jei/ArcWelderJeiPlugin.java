package gregtech.compat.jei;

import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.recipe.ArcWelderRecipes;
import gregtech.engine.recipe.Recipe;
import java.util.List;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.advanced.ISimpleRecipeManagerPlugin;
import mezz.jei.api.registration.IAdvancedRegistration;
//? if >=1.21.1 {
/*import mezz.jei.api.neoforge.NeoForgeTypes;
*///?} else {
import mezz.jei.api.forge.ForgeTypes;
//?}

/**
 * Lazy JEI focus lookup for dynamic EU Arc Welder recipes.
 *
 * <p>Unfocused browsing returns the compact deterministic representative rows (1 per template)
 * alongside the explicit non-dense wall recipes, while focusing any weldable item, programming
 * circuit, or shielding gas resolves exact Arc Welder recipes on demand.</p>
 */
final class ArcWelderJeiPlugin {
    private ArcWelderJeiPlugin() {}

    static void registerPlugin(IAdvancedRegistration registration) {
        registration.addTypedRecipeManagerPlugin(
                RecipeMapCategory.recipeType(MachineRecipeMaps.ArcWelder), new Lookup());
    }

    private static final class Lookup implements ISimpleRecipeManagerPlugin<Recipe> {
        @Override
        public boolean isHandledInput(ITypedIngredient<?> input) {
            var item = input.getIngredient(VanillaTypes.ITEM_STACK);
            if (item.isPresent()) return !ArcWelderRecipes.recipesForInput(item.get()).isEmpty();
//? if >=1.21.1 {
            /*var fluid = input.getIngredient(NeoForgeTypes.FLUID_STACK);
*///?} else {
            var fluid = input.getIngredient(ForgeTypes.FLUID_STACK);
//?}
            return fluid.isPresent() && !ArcWelderRecipes.recipesForFluid(fluid.get()).isEmpty();
        }

        @Override
        public boolean isHandledOutput(ITypedIngredient<?> output) {
            var item = output.getIngredient(VanillaTypes.ITEM_STACK);
            return item.isPresent() && !ArcWelderRecipes.recipesForOutput(item.get()).isEmpty();
        }

        @Override
        public List<Recipe> getRecipesForInput(ITypedIngredient<?> input) {
            var item = input.getIngredient(VanillaTypes.ITEM_STACK);
            if (item.isPresent()) return ArcWelderRecipes.recipesForInput(item.get());
//? if >=1.21.1 {
            /*var fluid = input.getIngredient(NeoForgeTypes.FLUID_STACK);
*///?} else {
            var fluid = input.getIngredient(ForgeTypes.FLUID_STACK);
//?}
            return fluid.isPresent() ? ArcWelderRecipes.recipesForFluid(fluid.get()) : List.of();
        }

        @Override
        public List<Recipe> getRecipesForOutput(ITypedIngredient<?> output) {
            var item = output.getIngredient(VanillaTypes.ITEM_STACK);
            return item.isPresent() ? ArcWelderRecipes.recipesForOutput(item.get()) : List.of();
        }

        @Override
        public List<Recipe> getAllRecipes() {
            return ArcWelderRecipes.viewerRepresentativeRecipes();
        }
    }
}
