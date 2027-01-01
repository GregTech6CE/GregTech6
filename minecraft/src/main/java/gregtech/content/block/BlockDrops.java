package gregtech.content.block;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.StackCompat;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.loot.LootParams;

/** Helpers for native block loot. */
public final class BlockDrops {
    private static final ThreadLocal<Set<BlockEntity>> DEFERRED_REMOVAL_SPILL = new ThreadLocal<>();

    private BlockDrops() {}

    /** The built-in table requests these stacks only if its pool actually rolls. */
    public interface Dynamic {
        ResourceLocation ID = Mc.gregtechId("block_drops");

        default LootParams.Builder withBlockDrops(LootParams.Builder builder, LootParams.DynamicDrop drops) {
            return builder.withDynamicDrop(ID, drops);
        }
    }

    /**
     * Defers {@code onRemove}'s fallback spill during a harvesting player break so
     * {@code playerDestroy -> getDrops} rolls the block's loot table with contents intact.
     */
    public static boolean deferRemovalSpill(
            Level level, BlockPos pos, Player player, boolean willHarvest, BooleanSupplier destroy) {
        if (level.isClientSide || !willHarvest || player.isCreative()) return destroy.getAsBoolean();
        var entity = level.getBlockEntity(pos);
        if (entity == null) return destroy.getAsBoolean();
        var active = DEFERRED_REMOVAL_SPILL.get();
        if (active == null) {
            active = Collections.newSetFromMap(new IdentityHashMap<>());
            DEFERRED_REMOVAL_SPILL.set(active);
        }
        active.add(entity);
        try {
            return destroy.getAsBoolean();
        } finally {
            active.remove(entity);
            if (active.isEmpty()) DEFERRED_REMOVAL_SPILL.remove();
        }
    }

    public static boolean isRemovalSpillDeferred(@Nullable BlockEntity entity) {
        if (entity == null) return false;
        var active = DEFERRED_REMOVAL_SPILL.get();
        return active != null && active.contains(entity);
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
