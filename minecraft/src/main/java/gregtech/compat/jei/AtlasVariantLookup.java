package gregtech.compat.jei;

import gregtech.compat.common.MaterialAtlas;
import java.util.List;
import java.util.function.Supplier;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.advanced.ISimpleRecipeManagerPlugin;

/** Ore hosts and tool heads can share an atlas page while ordinary recipes keep their own JEI subtypes. */
record AtlasVariantLookup(MaterialAtlas.Kind kind, Supplier<MaterialAtlas> atlas)
        implements ISimpleRecipeManagerPlugin<MaterialAtlas.Page> {
    private MaterialAtlas.Page page(ITypedIngredient<?> ingredient) {
        var current = atlas.get();
        return current == null
                ? null
                : ingredient
                        .getIngredient(VanillaTypes.ITEM_STACK)
                        .map(stack -> current.variantPage(kind, stack))
                        .orElse(null);
    }

    private List<MaterialAtlas.Page> outputPages(ITypedIngredient<?> ingredient) {
        var current = atlas.get();
        if (current == null) return List.of();
        if (kind == MaterialAtlas.Kind.ORE) {
            var item = ingredient.getIngredient(VanillaTypes.ITEM_STACK);
            if (item.isPresent()) return current.orePagesForOutput(item.get());
            var fluid = ingredient.getIngredient(JeiBridge.fluidStackType());
            if (fluid.isPresent()) return current.orePagesForFluidOutput(fluid.get());
            return List.of();
        }
        var page = page(ingredient);
        return page == null ? List.of() : List.of(page);
    }

    @Override
    public boolean isHandledInput(ITypedIngredient<?> input) {
        return page(input) != null;
    }

    @Override
    public boolean isHandledOutput(ITypedIngredient<?> output) {
        return !outputPages(output).isEmpty();
    }

    @Override
    public List<MaterialAtlas.Page> getRecipesForInput(ITypedIngredient<?> input) {
        var page = page(input);
        return page == null ? List.of() : List.of(page);
    }

    @Override
    public List<MaterialAtlas.Page> getRecipesForOutput(ITypedIngredient<?> output) {
        return outputPages(output);
    }

    @Override
    public List<MaterialAtlas.Page> getAllRecipes() {
        return List.of();
    }
}
