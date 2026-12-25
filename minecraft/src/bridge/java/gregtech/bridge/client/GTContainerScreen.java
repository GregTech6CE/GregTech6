package gregtech.bridge.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;

/**
 * Thin {@link AbstractContainerScreen} adapter that absorbs 1.20.1 / 1.21.1 background rendering
 * and {@code mouseScrolled} signature differences without holding gameplay fields or state.
 */
public abstract class GTContainerScreen<T extends AbstractContainerMenu> extends AbstractContainerScreen<T> {

    protected GTContainerScreen(T menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
//? if <1.21.1 {
        renderBackground(graphics);
//?}
        super.render(graphics, mouseX, mouseY, partialTick);
    }

//? if >=1.21.1 {
    /*@Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return onMouseScrolled(mouseX, mouseY, scrollX, scrollY)
                || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    protected static boolean forwardMouseScrolled(
            Screen target, double mouseX, double mouseY, double scrollX, double scrollY) {
        return target.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
*///?} else {
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scroll) {
        return onMouseScrolled(mouseX, mouseY, 0.0D, scroll)
                || super.mouseScrolled(mouseX, mouseY, scroll);
    }

    protected static boolean forwardMouseScrolled(
            Screen target, double mouseX, double mouseY, double scrollX, double scrollY) {
        return target.mouseScrolled(mouseX, mouseY, scrollY);
    }
//?}

    /** Handles mouse wheel scrolling across 1.20.1 ({@code scrollX == 0}) and 1.21.1. */
    protected boolean onMouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return false;
    }
}
