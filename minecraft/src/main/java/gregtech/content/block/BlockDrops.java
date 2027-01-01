package gregtech.content.block;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.StackCompat;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import javax.annotation.Nullable;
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

    /** Only one item, not the whole first stack, inherits the block entity's contents. */
    public static void updateSelf(Block block, List<ItemStack> drops, Consumer<ItemStack> update) {
        updateSelf(
                block,
                drops,
                stack -> {
                    update.accept(stack);
                    return stack;
                },
                null);
    }

    /** Some devices have a different item for their empty shells. */
    public static void updateSelf(
            Block block,
            List<ItemStack> drops,
            UnaryOperator<ItemStack> pack,
            @Nullable UnaryOperator<ItemStack> emptyShell) {
        for (int i = 0; i < drops.size(); i++) {
            var drop = drops.get(i);
            if (!drop.is(block.asItem())) continue;
            if (drop.getCount() == 1) {
                var packed = pack.apply(drop);
                if (packed != drop) drops.set(i, packed);
            } else {
                var packed = pack.apply(drop.copyWithCount(1));
                if (emptyShell != null || !StackCompat.sameItem(packed, drop)) {
                    drop.shrink(1);
                    drops.add(i, packed);
                }
            }
            if (emptyShell != null) {
                for (int j = i + 1; j < drops.size(); j++) {
                    var extra = drops.get(j);
                    if (extra.is(block.asItem())) drops.set(j, emptyShell.apply(extra));
                }
            }
            return;
        }
    }
}
