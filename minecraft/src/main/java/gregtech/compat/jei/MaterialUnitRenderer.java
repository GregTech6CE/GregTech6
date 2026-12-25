package gregtech.compat.jei;

import gregtech.client.MaterialUnitDisplay;
import java.util.List;
import mezz.jei.api.ingredients.IIngredientRenderer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Uses the usual item image but replaces its stack-count decoration with a material fraction. */
final class MaterialUnitRenderer implements IIngredientRenderer<ItemStack> {
    private final long units;

    MaterialUnitRenderer(long units) {
        this.units = units;
    }

    @Override
    public void render(GuiGraphics graphics, ItemStack stack) {
        graphics.renderItem(stack, 0, 0);
        MaterialUnitDisplay.draw(graphics, 0, 0, units);
    }

    @Override
    public List<Component> getTooltip(ItemStack stack, TooltipFlag flag) {
        return JeiBridge.tooltipLines(stack, flag);
    }
}
