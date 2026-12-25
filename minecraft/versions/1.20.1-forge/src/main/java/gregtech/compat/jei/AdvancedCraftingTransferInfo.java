package gregtech.compat.jei;

import gregtech.content.registry.GTMenuTypes;
import gregtech.engine.inventory.menu.AdvancedCraftingMenu;
import java.util.List;
import java.util.Optional;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.transfer.IRecipeTransferInfo;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.crafting.CraftingRecipe;

/** Uses JEI's validated transfer protocol and the actual 3x3 grid, rather than a ghost recipe. */
public final class AdvancedCraftingTransferInfo implements IRecipeTransferInfo<AdvancedCraftingMenu, CraftingRecipe> {
    @Override
    public RecipeType<CraftingRecipe> getRecipeType() {
        return RecipeTypes.CRAFTING;
    }

    @Override
    public boolean canHandle(AdvancedCraftingMenu menu, CraftingRecipe recipe) {
        return recipe.canCraftInDimensions(3, 3);
    }

    @Override
    public List<Slot> getRecipeSlots(AdvancedCraftingMenu menu, CraftingRecipe recipe) {
        return menu.craftingSlots();
    }

    @Override
    public List<Slot> getInventorySlots(AdvancedCraftingMenu menu, CraftingRecipe recipe) {
        return menu.transferInventorySlots();
    }

    @Override
    public Class<AdvancedCraftingMenu> getContainerClass() {
        return AdvancedCraftingMenu.class;
    }

    @Override
    public Optional<MenuType<AdvancedCraftingMenu>> getMenuType() {
        return Optional.of(GTMenuTypes.ADVANCED_CRAFTING.get());
    }
}
