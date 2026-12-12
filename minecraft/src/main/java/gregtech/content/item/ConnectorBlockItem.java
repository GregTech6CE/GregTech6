package gregtech.content.item;

import gregtech.engine.transport.PlacementClickContext;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;

/** BlockItem that exposes the clicked placement face to connectors via {@link PlacementClickContext}. */
public class ConnectorBlockItem extends BlockItem {
    public ConnectorBlockItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public InteractionResult place(BlockPlaceContext context) {
        try (var ignored = PlacementClickContext.open(context)) {
            return super.place(context);
        }
    }
}
