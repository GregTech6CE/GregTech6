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
        var form = MaterialEquivalence.processingForm(stack);
        if (form != null && MaterialWashingRules.row(form.prefix()) != null) {
            tooltip.add(Component.translatable("gt.behaviour.washing"));
        }
        var item = stack.getItem();
        if (ItemMaterialForms.nativeItemForm(item) != null
                || ItemMaterialForms.nativeBlockForm(item) != null
                || item instanceof MaterialBlockItem blockItem && blockItem.rendersStoneTooltip()) {
            return;
        }
        ItemMaterialRegistry.get(stack).ifPresent(data -> MaterialTooltips.appendForeign(stack, data, tooltip, flags));
    }
}
