package gregtech.mixin;

import gregtech.content.recipe.CraftingRecipeCompat;
import gregtech.content.recipe.FormConversionRecipeBook;
import java.util.Iterator;
import net.minecraft.recipebook.ServerPlaceRecipe;
import net.minecraft.world.item.crafting.Recipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Keep vanilla inventory accounting while placing position-sensitive form recipes. */
@Mixin(ServerPlaceRecipe.class)
public abstract class FormConversionServerPlaceMixin {
    @Redirect(
            method = "handleRecipeClicked",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/recipebook/ServerPlaceRecipe;placeRecipe(IIILnet/minecraft/world/item/crafting/Recipe;Ljava/util/Iterator;I)V"),
            require = 1)
    private void gregtech$placeForm(
            ServerPlaceRecipe<?> target,
            int width,
            int height,
            int resultSlot,
            Recipe<?> recipe,
            Iterator<Integer> inputs,
            int count) {
        CraftingRecipeCompat.placeRecipeWithFixedOffset(
                target, width, height, resultSlot, recipe, inputs, count, FormConversionRecipeBook::fixedOffset);
    }
}
