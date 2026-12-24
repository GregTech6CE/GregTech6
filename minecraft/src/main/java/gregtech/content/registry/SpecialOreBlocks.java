package gregtech.content.registry;

import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.world.level.block.Block;

/**
 * Membership lookup over the active platform node's registered special ore block list.
 */
public final class SpecialOreBlocks {
    private static volatile Supplier<List<RegisteredBlock<Block>>> source = List::of;

    private SpecialOreBlocks() {}

    public static void bind(Supplier<List<RegisteredBlock<Block>>> provider) {
        source = Objects.requireNonNull(provider, "special ore block provider");
    }

    public static List<RegisteredBlock<Block>> all() {
        return source.get();
    }

    public static boolean contains(Block block) {
        return all().stream().anyMatch(holder -> holder.isPresent() && holder.get() == block);
    }
}
