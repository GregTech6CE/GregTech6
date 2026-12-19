package gregtech.content.block.inventory;

import gregtech.content.item.GTBlockItem;
import java.util.function.Supplier;

public final class MetalChestBlockItem extends GTBlockItem {
    public MetalChestBlockItem(MetalChestBlock block, Properties properties) {
        super(block, properties);
    }

    @Override
    protected Supplier<Object> customItemRenderer() {
        return () -> gregtech.client.MetalChestItemRenderer.instance();
    }
}
