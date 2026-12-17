package gregtech.engine.material;

import gregtech.content.data.MaterialPrefix;
import java.util.List;
import net.minecraft.world.item.ItemStack;

/** Broad search aliases only for informational unit icons. Machine inputs carry their own sources. */
public final class MaterialDisplayBinding {
    private MaterialDisplayBinding() {}

    public static List<ItemStack> alternatives(ItemStack display) {
        if (!(display.getItem() instanceof MaterialFormItem item) || item.getPrefix() != MaterialPrefix.unit)
            return List.of();
        return ItemMaterialRegistry.materialItems(item.getMaterial()).stream()
                .map(ItemStack::new)
                .toList();
    }
}
