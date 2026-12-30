package gregtech.client;

import gregtech.content.block.MaterialBlockItem;
import gregtech.content.recipe.MaterialWashingRules;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.MaterialEquivalence;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Appends material washing hints and foreign-item material composition tooltips. */
public final class MaterialTooltipHandler {
    private MaterialTooltipHandler() {}

    public static void onItemTooltip(ItemStack stack, TooltipFlag flags, List<Component> tooltip) {
        if (stack.isEmpty()) return;
        var form = MaterialEquivalence.pureFormWithMetadata(stack);
        if (form != null && MaterialWashingRules.row(form.prefix()) != null) {
            tooltip.add(Component.translatable("gt.behaviour.washing"));
        }
        if (ItemMaterialForms.nativeItemForm(stack.getItem()) != null
                || stack.getItem() instanceof MaterialBlockItem blockItem && blockItem.material() != null) {
            return;
        }
        ItemMaterialRegistry.get(stack).ifPresent(data -> MaterialTooltips.appendForeign(stack, data, tooltip, flags));
    }
}
