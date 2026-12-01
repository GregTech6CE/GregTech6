package gregtech.compat.emi;

import dev.emi.emi.api.recipe.EmiCraftingRecipe;
import dev.emi.emi.api.recipe.EmiPlayerInventory;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.VanillaEmiRecipeCategories;
import dev.emi.emi.api.recipe.handler.EmiCraftContext;
import dev.emi.emi.api.recipe.handler.StandardRecipeHandler;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.SlotWidget;
import dev.emi.emi.api.widget.Widget;
import gregtech.client.AdvancedCraftingTransferClient;
import gregtech.engine.inventory.menu.AdvancedCraftingMenu;
import gregtech.engine.inventory.menu.AdvancedCraftingTransfer;
import gregtech.network.PacketFillAdvancedCrafting;
import java.util.ArrayDeque;
import java.util.IdentityHashMap;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** EMI fill and instant-craft integration for both advanced and charging worktables. */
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
                && recipe.supportsRecipeTree()
                && recipe.getInputs().size() <= 9;
    }

    @Override
    public EmiPlayerInventory getInventory(AbstractContainerScreen<AdvancedCraftingMenu> screen) {
        var menu = screen.getMenu();
        return new WorktableInventory(
                getInputSources(menu).stream()
                        .map(Slot::getItem)
                        .map(ItemStack::copy)
                        .toList(),
                menu.blueprint().copy(),
                menu.transferCapabilities());
    }

    private static final class WorktableInventory extends EmiPlayerInventory {
        private final List<ItemStack> sourceStacks;
        private final ItemStack blueprint;
        private final int transferCapabilities;

        private WorktableInventory(List<ItemStack> stacks, ItemStack blueprint, int transferCapabilities) {
            super(stacks.stream().map(EmiStack::of).toList());
            this.sourceStacks = stacks;
            this.blueprint = blueprint;
            this.transferCapabilities = transferCapabilities;
        }

        @Override
        public boolean isEqual(EmiPlayerInventory other) {
            if (!(other instanceof WorktableInventory inventory)
                    || transferCapabilities != inventory.transferCapabilities
                    || !ItemStack.matches(blueprint, inventory.blueprint)
                    || !super.isEqual(other)
                    || sourceStacks.size() != inventory.sourceStacks.size()) return false;
            for (int i = 0; i < sourceStacks.size(); i++) {
                if (!ItemStack.matches(sourceStacks.get(i), inventory.sourceStacks.get(i))) return false;
            }
            return true;
        }
    }

    @Override
    public boolean canCraft(EmiRecipe recipe, EmiCraftContext<AdvancedCraftingMenu> context) {
        var transfer = worktableRecipe(recipe, context.getScreenHandler());
        return transfer == null
                ? StandardRecipeHandler.super.canCraft(recipe, context)
                : AdvancedCraftingTransferClient.supported(context.getScreenHandler(), transfer)
                        && select(transfer, context).placement() != null;
    }

    @Override
    public boolean craft(EmiRecipe recipe, EmiCraftContext<AdvancedCraftingMenu> context) {
        var transfer = worktableRecipe(recipe, context.getScreenHandler());
        if (transfer == null) return StandardRecipeHandler.super.craft(recipe, context);
        if (!AdvancedCraftingTransferClient.supported(context.getScreenHandler(), transfer)
                || select(transfer, context).placement() == null) return false;
        var destination = switch (context.getDestination()) {
            case NONE -> AdvancedCraftingTransfer.Destination.FILL;
            case CURSOR -> AdvancedCraftingTransfer.Destination.CURSOR;
            case INVENTORY -> AdvancedCraftingTransfer.Destination.INVENTORY;
        };
        return AdvancedCraftingTransferClient.send(new PacketFillAdvancedCrafting(
                context.getScreenHandler().containerId, recipe.getId(), context.getAmount(), destination));
    }

    @Override
    public List<ClientTooltipComponent> getTooltip(EmiRecipe recipe, EmiCraftContext<AdvancedCraftingMenu> context) {
        var transfer = worktableRecipe(recipe, context.getScreenHandler());
        if (transfer != null) {
            if (!AdvancedCraftingTransferClient.supported(context.getScreenHandler(), transfer))
                return List.of(ClientTooltipComponent.create(
                        AdvancedCraftingTransferClient.unsupportedMessage().getVisualOrderText()));
            if (select(transfer, context).blueprintConflict())
                return List.of(ClientTooltipComponent.create(
                        AdvancedCraftingTransferClient.blueprintMessage().getVisualOrderText()));
        }
        return StandardRecipeHandler.super.getTooltip(recipe, context);
    }

    @Override
    public void render(
            EmiRecipe recipe, EmiCraftContext<AdvancedCraftingMenu> context, List<Widget> widgets, GuiGraphics draw) {
        var transfer = worktableRecipe(recipe, context.getScreenHandler());
        if (transfer == null) {
            StandardRecipeHandler.super.render(recipe, context, widgets, draw);
            return;
        }
        if (!AdvancedCraftingTransferClient.supported(context.getScreenHandler(), transfer)) return;
        var available = select(transfer, context).available();
        // EMI uses the input objects in its widgets, and one object can be reused in multiple slots.
        var slots = new IdentityHashMap<EmiIngredient, ArrayDeque<Boolean>>();
        for (int i = 0; i < recipe.getInputs().size(); i++) {
            var input = recipe.getInputs().get(i);
            if (!input.isEmpty())
                slots.computeIfAbsent(input, unused -> new ArrayDeque<>()).addLast(available.get(i));
        }
        for (var widget : widgets) {
            if (!(widget instanceof SlotWidget slot) || slot.getRecipe() != null) continue;
            var matches = slots.get(slot.getStack());
            if (matches == null || !Boolean.FALSE.equals(matches.pollFirst())) continue;
            var bounds = slot.getBounds();
            draw.fill(bounds.x(), bounds.y(), bounds.x() + bounds.width(), bounds.y() + bounds.height(), 0x44FF0000);
        }
    }

    private static @Nullable AdvancedCraftingTransfer.Recipe worktableRecipe(
            EmiRecipe recipe, AdvancedCraftingMenu menu) {
        var client = Minecraft.getInstance();
        if (!(recipe instanceof EmiCraftingRecipe)
                || recipe.getId() == null
                || client.level == null
                || client.player == null) return null;
        return AdvancedCraftingTransferClient.find(client.level, recipe.getId(), menu);
    }

    private static AdvancedCraftingTransfer.Selection select(
            AdvancedCraftingTransfer.Recipe recipe, EmiCraftContext<AdvancedCraftingMenu> context) {
        var client = Minecraft.getInstance();
        return AdvancedCraftingTransfer.select(
                recipe, client.level, client.player, context.getScreenHandler(), Math.max(1, context.getAmount()));
    }
}
