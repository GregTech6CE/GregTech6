package gregtech.content.block.inventory;

import gregtech.content.item.GTBlockItem;
import java.util.function.Supplier;
import net.minecraft.world.level.block.Block;

public final class BottleCrateBlockItem extends GTBlockItem {
    public BottleCrateBlockItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    protected Supplier<Object> customItemRenderer() {
        return () -> gregtech.client.BottleCrateItemRenderer.instance();
    }
}
