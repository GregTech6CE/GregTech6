package gregtech.compat.emi;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.VanillaEmiRecipeCategories;
import dev.emi.emi.api.recipe.handler.StandardRecipeHandler;
import gregtech.engine.inventory.menu.AdvancedCraftingMenu;
import java.util.List;
import net.minecraft.world.inventory.Slot;

/** Standard EMI fill and instant-craft integration for both advanced and charging worktables. */
public final class AdvancedCraftingEmiHandler implements StandardRecipeHandler<AdvancedCraftingMenu> {
    @Override
    public List<Slot> getInputSources(AdvancedCraftingMenu menu) {
        return menu.transferInputSources();
    }

    @Override
    public List<Slot> getCraftingSlots(AdvancedCraftingMenu menu) {
        return menu.craftingSlots();
    }

    @Override
    public Slot getOutputSlot(AdvancedCraftingMenu menu) {
        return menu.getSlot(AdvancedCraftingMenu.RESULT);
    }

    @Override
    public boolean supportsRecipe(EmiRecipe recipe) {
        return recipe.getCategory() == VanillaEmiRecipeCategories.CRAFTING
                && (recipe.supportsRecipeTree()
                        || WireSizeEmiRecipes.isSplitTransferRecipe(recipe)
                        || DynamicFillTransferHandler.supportsFillOnlyRecipe(recipe))
                && recipe.getInputs().size() <= 9;
    }
}
