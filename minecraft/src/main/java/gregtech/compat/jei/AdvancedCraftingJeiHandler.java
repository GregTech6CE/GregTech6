package gregtech.compat.jei;

import gregtech.client.AdvancedCraftingTransferClient;
import gregtech.content.registry.GTMenuTypes;
import gregtech.engine.inventory.menu.AdvancedCraftingMenu;
import gregtech.engine.inventory.menu.AdvancedCraftingTransfer;
import gregtech.network.PacketFillAdvancedCrafting;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.api.recipe.transfer.IRecipeTransferInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.crafting.CraftingRecipe;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import net.minecraft.world.item.crafting.RecipeHolder;
*///?}

/** Keeps JEI transfer for recipes that need no worktable-specific layout or ingredient selection. */
//? if >=1.21.1 {
/*final class AdvancedCraftingJeiHandler implements IRecipeTransferHandler<AdvancedCraftingMenu, RecipeHolder<CraftingRecipe>> {
    private final IRecipeTransferHandler<AdvancedCraftingMenu, RecipeHolder<CraftingRecipe>> ordinary;
*///?} else {
final class AdvancedCraftingJeiHandler implements IRecipeTransferHandler<AdvancedCraftingMenu, CraftingRecipe> {
    private final IRecipeTransferHandler<AdvancedCraftingMenu, CraftingRecipe> ordinary;
//?}
    private final IRecipeTransferHandlerHelper helper;

    AdvancedCraftingJeiHandler(IRecipeTransferHandlerHelper helper) {
        this.helper = helper;
        this.ordinary = helper.createUnregisteredRecipeTransferHandler(new TransferInfo());
    }

    @Override
    public Class<AdvancedCraftingMenu> getContainerClass() {
        return AdvancedCraftingMenu.class;
    }

    @Override
    public Optional<MenuType<AdvancedCraftingMenu>> getMenuType() {
        return Optional.of(GTMenuTypes.ADVANCED_CRAFTING.get());
    }

    @Override
//? if >=1.21.1 {
    /*public RecipeType<RecipeHolder<CraftingRecipe>> getRecipeType() {
*///?} else {
    public RecipeType<CraftingRecipe> getRecipeType() {
//?}
        return RecipeTypes.CRAFTING;
    }

    @Override
    public @Nullable IRecipeTransferError transferRecipe(
            AdvancedCraftingMenu menu,
//? if >=1.21.1 {
            /*RecipeHolder<CraftingRecipe> recipe,
*///?} else {
            CraftingRecipe recipe,
//?}
            IRecipeSlotsView slots, Player player, boolean maxTransfer, boolean doTransfer) {
//? if >=1.21.1 {
        /*var id = recipe.id();
*///?} else {
        var id = recipe.getId();
//?}
        var transfer = id == null ? null : AdvancedCraftingTransferClient.find(player.level(), id, menu);
        if (transfer == null) return ordinary.transferRecipe(menu, recipe, slots, player, maxTransfer, doTransfer);
        if (!AdvancedCraftingTransferClient.supported(menu, transfer))
            return helper.createUserErrorWithTooltip(AdvancedCraftingTransferClient.unsupportedMessage());
        int amount = maxTransfer ? Integer.MAX_VALUE : 1;
        var selection = AdvancedCraftingTransfer.select(transfer, player.level(), player, menu, amount);
        if (selection.placement() == null) {
            if (selection.blueprintConflict())
                return helper.createUserErrorWithTooltip(AdvancedCraftingTransferClient.blueprintMessage());
            if (selection.available().contains(false)) {
                var message = Component.translatable("jei.tooltip.error.recipe.transfer.missing");
                // JEI centers smaller recipes. The occupied slots retain the recipe's input order.
                var inputs = slots.getSlotViews(RecipeIngredientRole.INPUT).stream().filter(view -> !view.isEmpty()).toList();
                var missing = new ArrayList<IRecipeSlotView>();
                int input = 0;
                for (int index = 0; index < transfer.ingredients().size(); index++) {
                    if (transfer.ingredients().get(index).isEmpty()) continue;
                    if (input >= inputs.size()) return helper.createUserErrorWithTooltip(message);
                    if (!selection.available().get(index)) missing.add(inputs.get(input));
                    input++;
                }
                if (input == inputs.size()) return helper.createUserErrorForMissingSlots(message, missing);
                return helper.createUserErrorWithTooltip(message);
            }
            return helper.createUserErrorWithTooltip(Component.translatable("jei.tooltip.error.recipe.transfer.inventory.full"));
        }
        if (doTransfer && !AdvancedCraftingTransferClient.send(new PacketFillAdvancedCrafting(
                menu.containerId, id, amount, AdvancedCraftingTransfer.Destination.FILL)))
            return helper.createUserErrorWithTooltip(AdvancedCraftingTransferClient.unsupportedMessage());
        return null;
    }

//? if >=1.21.1 {
    /*private final class TransferInfo implements IRecipeTransferInfo<AdvancedCraftingMenu, RecipeHolder<CraftingRecipe>> {
        @Override public RecipeType<RecipeHolder<CraftingRecipe>> getRecipeType() { return AdvancedCraftingJeiHandler.this.getRecipeType(); }
        @Override public boolean canHandle(AdvancedCraftingMenu menu, RecipeHolder<CraftingRecipe> recipe) { return recipe.value().canCraftInDimensions(3, 3); }
        @Override public List<Slot> getRecipeSlots(AdvancedCraftingMenu menu, RecipeHolder<CraftingRecipe> recipe) { return menu.craftingSlots(); }
        @Override public List<Slot> getInventorySlots(AdvancedCraftingMenu menu, RecipeHolder<CraftingRecipe> recipe) { return menu.transferInventorySlots(); }
*///?} else {
    private final class TransferInfo implements IRecipeTransferInfo<AdvancedCraftingMenu, CraftingRecipe> {
        @Override public RecipeType<CraftingRecipe> getRecipeType() { return AdvancedCraftingJeiHandler.this.getRecipeType(); }
        @Override public boolean canHandle(AdvancedCraftingMenu menu, CraftingRecipe recipe) { return recipe.canCraftInDimensions(3, 3); }
        @Override public List<Slot> getRecipeSlots(AdvancedCraftingMenu menu, CraftingRecipe recipe) { return menu.craftingSlots(); }
        @Override public List<Slot> getInventorySlots(AdvancedCraftingMenu menu, CraftingRecipe recipe) { return menu.transferInventorySlots(); }
//?}
        @Override
        public Class<AdvancedCraftingMenu> getContainerClass() {
            return AdvancedCraftingJeiHandler.this.getContainerClass();
        }

        @Override
        public Optional<MenuType<AdvancedCraftingMenu>> getMenuType() {
            return AdvancedCraftingJeiHandler.this.getMenuType();
        }
    }
}
