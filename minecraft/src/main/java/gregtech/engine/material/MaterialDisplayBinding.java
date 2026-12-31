package gregtech.engine.material;

import gregtech.content.data.MaterialPrefix;
import java.util.List;
import net.minecraft.world.item.ItemStack;

/** Broad search aliases only for informational unit icons. Machine inputs carry their own sources. */
public final class MaterialDisplayBinding {
    private MaterialDisplayBinding() {}

    public static List<ItemStack> alternatives(ItemStack display) {
        var form = ItemMaterialForms.itemForm(display);
        if (form == null || form.prefix() != MaterialPrefix.unit) return List.of();
        return ItemMaterialRegistry.materialItems(form.material()).stream()
                .filter(item -> ItemMaterialForms.processingPrefix(item) != MaterialPrefix.unit)
                .map(ItemStack::new)
                .toList();
    }
}
