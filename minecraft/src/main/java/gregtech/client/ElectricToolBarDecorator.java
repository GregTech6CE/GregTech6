package gregtech.client;

import gregtech.content.data.GregTechTags;
import gregtech.content.item.ElectricToolItem;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/**
 * Renders the GT6-style blue EU energy bar above the vanilla durability bar on assembled electric
 * tools so both charge (blue, top) and material head durability (green-to-red, bottom) are visible
 * simultaneously.
 */
public final class ElectricToolBarDecorator {
    private ElectricToolBarDecorator() {}

    public static boolean render(GuiGraphics graphics, Font font, ItemStack stack, int x, int y) {
        if (!(stack.getItem() instanceof ElectricToolItem electric) || !electric.showsDualBars(stack)) {
            return false;
        }
        long capacity = electric.getEnergyCapacity(stack, GregTechTags.Energy.EU);
        if (capacity <= 0) {
            return false;
        }
        long stored = electric.getEnergyStored(stack, GregTechTags.Energy.EU);
        int width = Mth.clamp((int) Math.round(stored * 13.0 / capacity), 0, 13);
        int barX = x + 2;
        int barY = y + 11;
        graphics.fill(RenderType.guiOverlay(), barX, barY, barX + 13, barY + 2, 0xFF000000);
        if (width > 0) {
            graphics.fill(
                    RenderType.guiOverlay(),
                    barX,
                    barY,
                    barX + width,
                    barY + 1,
                    ElectricToolItem.ENERGY_BAR_COLOR | 0xFF000000);
        }
        return false;
    }
}
