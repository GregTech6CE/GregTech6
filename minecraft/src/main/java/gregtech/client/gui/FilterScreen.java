package gregtech.client.gui;

import gregtech.content.logistics.FilterRules;
import gregtech.engine.inventory.menu.FilterMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

public class FilterScreen extends MachineContainerScreen<FilterMenu> {
    private Button mode;

    public FilterScreen(FilterMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageHeight = menu.prefixMode() ? 132 : 222;
        inventoryLabelY = menu.prefixMode() ? 38 : 128;
    }

    @Override
    protected void init() {
        super.init();
        mode = addRenderableWidget(Button.builder(
                        modeText(), clickedButton -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0))
                .bounds(leftPos + 92, topPos + 3, 76, 13)
                .build());
    }

    private Component modeText() {
        return Component.translatable(menu.blacklist() ? "gt6ce.filter.blacklist" : "gt6ce.filter.whitelist");
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        GuiTemplates.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        var slot = GuiTemplates.sprite("slot/item");
        for (var placed : menu.slots) slot.draw(graphics, leftPos + placed.x - 1, topPos + placed.y - 1);
        if (menu.supportsFluids() && !menu.prefixMode()) {
            for (int i = 0; i < menu.templateSlots(); i++) {
                var placed = menu.getSlot(i);
                if (!placed.hasItem())
                    FluidSlotPresentation.icon(graphics, menu.fluidTemplate(i), leftPos + placed.x, topPos + placed.y);
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        if (menu.prefixMode()) {
            String label = prefixText(menu.getSlot(0).getItem()).getString();
            graphics.drawString(font, font.plainSubstrByWidth(label, imageWidth - 16), 8, 38, 0x404040, false);
        } else if (menu.supportsItemMatchModes()) {
            graphics.pose().pushPose();
            // Match the depth of vanilla's slot decorations, above the item and below the cursor.
            graphics.pose().translate(0, 0, 300);
            for (int i = 0; i < menu.templateSlots(); i++) {
                var slot = menu.getSlot(i);
                if (!slot.hasItem()) continue;
                boolean wildcard = menu.ignoresItemData(i);
                graphics.drawString(
                        font, wildcard ? "*" : "=", slot.x + 11, slot.y - 1, wildcard ? 0xFFFF55 : 0xFFFFFF, true);
            }
            graphics.pose().popPose();
        }
    }

    private static Component prefixText(ItemStack stack) {
        if (stack.isEmpty()) return Component.translatable("gt6ce.filter.prefix_empty");
        String prefix = FilterRules.prefix(stack);
        if (prefix.isEmpty()) return Component.translatable("gt6ce.filter.prefix_unknown");
        return Component.translatable(
                "gt6ce.filter.prefix_selected", Component.translatableWithFallback("oredict.prefix." + prefix, prefix));
    }

    @Override
    protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        var tooltip = super.getTooltipFromContainerItem(stack);
        if (hoveredSlot == null || hoveredSlot.index >= menu.templateSlots()) return tooltip;
        var lines = new ArrayList<>(tooltip);
        if (menu.prefixMode()) {
            lines.add(prefixText(stack));
        } else {
            if (menu.supportsItemMatchModes()) {
                lines.add(Component.translatable(
                        menu.ignoresItemData(hoveredSlot.index)
                                ? "gt6ce.filter.item_wildcard"
                                : "gt6ce.filter.item_exact"));
                lines.add(Component.translatable("gt6ce.filter.toggle_slot").withStyle(ChatFormatting.GRAY));
            }
            var fluid = menu.fluidTemplate(hoveredSlot.index);
            if (!fluid.isEmpty()) {
                lines.add(fluid.displayName());
                lines.add(Component.translatable("gt6ce.filter.fluid_match"));
            }
        }
        lines.add(Component.translatable("gt6ce.filter.clear_slot").withStyle(ChatFormatting.GRAY));
        return lines;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        mode.setMessage(modeText());
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (hoveredSlot != null
                && hoveredSlot.index < menu.templateSlots()
                && !hoveredSlot.hasItem()
                && menu.getCarried().isEmpty()) {
            var fluid = menu.fluidTemplate(hoveredSlot.index);
            if (!fluid.isEmpty()) {
                var lines = new ArrayList<>(FluidSlotPresentation.viewerTooltip(fluid, 0L));
                lines.add(Component.translatable("gt6ce.filter.fluid_match"));
                lines.add(Component.translatable("gt6ce.filter.clear_slot").withStyle(ChatFormatting.GRAY));
                graphics.renderTooltip(font, lines, Optional.empty(), mouseX, mouseY);
            }
        }
        if (menu.prefixMode()
                && hoveredSlot == menu.getSlot(0)
                && !menu.getCarried().isEmpty())
            graphics.renderTooltip(font, prefixText(menu.getCarried()), mouseX, mouseY);
    }
}
