package gregtech.content.tool;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.world.item.ItemStack;

/** Contents a machine can reserve space for before the target's native removal callback releases them. */
public interface KnownRemovalDrops {
    record Preview(List<ItemStack> blockLoot, List<ItemStack> removalDrops) {}

    /** Only sample ordinary loot when it is separate from the contents delivered by removal. */
    Preview previewDrops(Supplier<List<ItemStack>> ordinaryLoot);
}
