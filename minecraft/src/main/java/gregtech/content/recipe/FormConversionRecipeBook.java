package gregtech.content.recipe;

import net.minecraft.world.item.crafting.Recipe;

/** Choose only the fixed cell; vanilla callbacks still own inventory movement and ghost rendering. */
public final class FormConversionRecipeBook {
    private FormConversionRecipeBook() {}

    public static int fixedOffset(Recipe<?> recipe, int width, int height) {
        if (recipe instanceof ToolShapelessRecipe conversion
                && conversion.formSelector().variants() > 1
                && conversion.getIngredients().size() == 1) {
            int offset = conversion.formSelector().offset();
            // An undersized grid must never fall back to the wrong first slot.
            if (width <= 0 || height <= 0 || offset >= width * height) return -2;
            return offset;
        }
        return -1;
    }
}
