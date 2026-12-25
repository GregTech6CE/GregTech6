package gregtech.client;

import gregtech.bridge.platform.Mc;
import gregtech.content.plant.BedrockFlowers;
import gregtech.engine.mod.GregTechIdentity;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** GT6 BlockFlowersA/B tells the player which bedrock deposit each plant indicates. */
public final class BedrockFlowerTooltips {
    private BedrockFlowerTooltips() {}

    public static void onItemTooltip(ItemStack stack, List<Component> tooltip) {
        var id = Mc.itemId(stack.getItem());
        if (id == null || !GregTechIdentity.REGISTRY_NAMESPACE.equals(id.getNamespace())) return;
        BedrockFlowers.Flower flower = BedrockFlowers.byId(id.getPath());
        if (flower == null) return;
        tooltip.add(Component.translatable(
                        "tooltip.gt6ce.bedrock_flower.indicates",
                        Component.translatable("tooltip.gt6ce.bedrock_flower.deposit." + flower.indicator()))
                .withStyle(ChatFormatting.GRAY));
        if (flower.occursInRealLife()) {
            tooltip.add(Component.translatable("tooltip.gt6ce.bedrock_flower.real_life")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
