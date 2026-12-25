package gregtech.client;

import gregtech.GregTechConfig;
import gregtech.bridge.platform.Mc;
import gregtech.engine.mod.GregTechIdentity;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Finalizes common block/cover tooltips at LOWEST priority after material fire hints. */
public final class CommonBlockTooltipHandler {
    private CommonBlockTooltipHandler() {}

    public static void onItemTooltip(ItemStack stack, List<Component> tooltip) {
        CoverTooltips.append(stack, Minecraft.getInstance().level, tooltip);
        CommonBlockTooltips.append(stack, tooltip);
        ResourceLocation itemId = Mc.itemId(stack.getItem());
        if (itemId != null && itemId.getNamespace().equals(GregTechIdentity.REGISTRY_NAMESPACE)) {
            tooltip.replaceAll(EnergyText::format);
            if (GregTechConfig.Rule.INTERNAL_NAMES.enabled()) {
                tooltip.add(Component.literal(itemId.toString()).withStyle(ChatFormatting.DARK_GRAY));
            }
        }
    }
}
