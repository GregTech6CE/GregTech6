package gregtech.content.recipe;

import java.util.Iterator;
import net.minecraft.recipebook.PlaceRecipe;
import net.minecraft.world.item.crafting.Recipe;

/** Choose only the fixed cell; vanilla callbacks still own inventory movement and ghost rendering. */
public final class FormConversionRecipeBook {
    private FormConversionRecipeBook() {}

    private static int fixedOffset(Recipe<?> recipe, int width, int height) {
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

    private static int adjustedSlot(int offset, int resultSlot) {
        return offset + (resultSlot >= 0 && resultSlot <= offset ? 1 : 0);
    }

//? if >=1.21.1 {
    /*public static <T> void place(
            PlaceRecipe<T> target,
            int width,
            int height,
            int resultSlot,
            net.minecraft.world.item.crafting.RecipeHolder<?> holder,
            Iterator<T> inputs,
            int count) {
        int offset = fixedOffset(holder.value(), width, height);
        if (offset == -2) return;
        if (offset >= 0) {
            if (!inputs.hasNext()) return;
            target.addItemToSlot(inputs.next(), adjustedSlot(offset, resultSlot), count, offset % width, offset / width);
            return;
        }
        target.placeRecipe(width, height, resultSlot, holder, inputs, count);
    }
*///?} else {
    public static <T> void place(
            PlaceRecipe<T> target,
            int width,
            int height,
            int resultSlot,
            Recipe<?> recipe,
            Iterator<T> inputs,
            int count) {
        int offset = fixedOffset(recipe, width, height);
        if (offset == -2) return;
        if (offset >= 0) {
            if (!inputs.hasNext()) return;
            target.addItemToSlot(inputs, adjustedSlot(offset, resultSlot), count, offset / width, offset % width);
            return;
        }
        target.placeRecipe(width, height, resultSlot, recipe, inputs, count);
    }
//?}
}
