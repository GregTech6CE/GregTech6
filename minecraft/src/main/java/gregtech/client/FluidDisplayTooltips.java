package gregtech.client;

import gregtech.content.fluid.OriginalFluidDisplayRules;
import gregtech.content.item.FluidDisplayItemLike;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Appends creative-fill tooltip hint to fluid display items. */
public final class FluidDisplayTooltips {
    private FluidDisplayTooltips() {}

    public static void onItemTooltip(ItemStack stack, List<Component> tooltip) {
        if (stack.getItem() instanceof FluidDisplayItemLike) {
            tooltip.add(Component.translatable(OriginalFluidDisplayRules.PREFIX + "creative_fill")
                    .withStyle(ChatFormatting.AQUA));
        }
    }
}
