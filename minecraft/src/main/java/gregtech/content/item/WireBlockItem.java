package gregtech.content.item;

import gregtech.engine.transport.PlacementClickContext;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;

/** Uses each registered wire's full source name, preserving material and size grammar. */
public class WireBlockItem extends BlockItem {
    public WireBlockItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public InteractionResult place(BlockPlaceContext context) {
        try (var ignored = PlacementClickContext.open(context)) {
            return super.place(context);
        }
    }
}
