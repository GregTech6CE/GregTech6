package gregtech.mixin;

import gregtech.content.recipe.GTToolAssemblyRecipe;
import gregtech.content.recipe.GTToolPatternRecipe;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Use the actual grid's material, not a representative steel tool, in Polymorph's choices. */
@Pseudo
@Mixin(targets = "com.illusivesoulworks.polymorph.common.capability.AbstractRecipeData", remap = false)
public abstract class PolymorphToolResultMixin {
    @Redirect(
            method = "getRecipe",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/item/crafting/Recipe;getResultItem(Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;",
                            remap = true),
            require = 0,
            remap = false)
    private ItemStack gt6ce$dynamicToolResult(Recipe<?> recipe, HolderLookup.Provider access) {
        // Polymorph already calls assemble(input, access) when the display result is empty.
        // Leave the recipe's own display result intact for recipe books and JEI/EMI.
        if (recipe instanceof GTToolPatternRecipe || recipe instanceof GTToolAssemblyRecipe) return ItemStack.EMPTY;
        return recipe.getResultItem(access);
    }
}
