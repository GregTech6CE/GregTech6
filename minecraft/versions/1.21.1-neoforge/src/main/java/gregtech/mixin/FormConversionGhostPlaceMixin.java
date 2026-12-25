package gregtech.mixin;

import gregtech.content.recipe.CraftingRecipeCompat;
import gregtech.content.recipe.FormConversionRecipeBook;
import java.util.Iterator;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The recipe-book ghost uses exactly the same cell as its server placement. Client-only mixin. */
@Mixin(RecipeBookComponent.class)
public abstract class FormConversionGhostPlaceMixin {
    @Redirect(
            method = "setupGhostRecipe",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/gui/screens/recipebook/RecipeBookComponent;placeRecipe(IIILnet/minecraft/world/item/crafting/RecipeHolder;Ljava/util/Iterator;I)V"),
            require = 1)
    private void gregtech$placeFormGhost(
            RecipeBookComponent target,
            int width,
            int height,
            int resultSlot,
            RecipeHolder<?> recipe,
            Iterator<Ingredient> inputs,
            int count) {
        CraftingRecipeCompat.placeRecipeWithFixedOffset(
                target, width, height, resultSlot, recipe, inputs, count, FormConversionRecipeBook::fixedOffset);
    }
}
