package gregtech.content.block;

import gregtech.bridge.platform.Mc;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.LootParams;

/** Helpers for native block loot. */
public final class BlockDrops {
    private BlockDrops() {}

    /** The built-in table requests these stacks only if its pool actually rolls. */
    public interface Dynamic {
        ResourceLocation ID = Mc.gregtechId("block_drops");

        default LootParams.Builder withBlockDrops(LootParams.Builder builder, LootParams.DynamicDrop drops) {
            return builder.withDynamicDrop(ID, drops);
        }
    }

    /** Attach portable data once, without replacing loot-table or modifier results. */
    public static void updateSelf(Block block, List<ItemStack> drops, Consumer<ItemStack> update) {
        for (var drop : drops) {
            if (!drop.is(block.asItem())) continue;
            update.accept(drop);
            return;
        }
    }
}
