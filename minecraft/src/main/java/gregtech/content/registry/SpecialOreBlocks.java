package gregtech.content.registry;

import java.util.List;
import net.minecraft.world.level.block.Block;

/**
 * Membership lookup over the active platform node's registered special ore block list.
 * Keeps 1.21.1 {@code GTSpecialOreBlocks.all()} and 1.20.1 {@code GTIconSetBlocks.all()} semantics unchanged.
 */
public final class SpecialOreBlocks {
    private SpecialOreBlocks() {}

    public static List<RegisteredBlock<Block>> all() {
//? if >=1.21.1 {
/*        return GTSpecialOreBlocks.all();
*///?} else {
        return GTIconSetBlocks.all();
//?}
    }

    public static boolean contains(Block block) {
        return all().stream().anyMatch(holder -> holder.isPresent() && holder.get() == block);
    }
}
