package gregtech.content.tool;

import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.content.cover.CoverDrops;
import gregtech.engine.tool.MaterialEnchantmentStacks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** GT6 HarvestDropsEvent: Fire Aspect III smelts harvested drops without consuming furnace fuel. */
public final class EnchantmentHarvest {
    private EnchantmentHarvest() {}

    public static List<ItemStack> smelt(ServerLevel level, ItemStack tool, List<ItemStack> drops) {
        if (MaterialEnchantmentStacks.level(tool, "fire_aspect", level) < 3 || drops.isEmpty()) return drops;
        int smeltable = CoverDrops.smeltablePrefix(drops);
        List<ItemStack> result = new ArrayList<>(drops.size());
        for (int i = 0; i < smeltable; i++) {
            var drop = drops.get(i);
            var output = RecipeLookupCompat.smeltResult(level, drop.copyWithCount(1));
            if (output.isEmpty() && drop.is(net.minecraft.tags.ItemTags.LOGS_THAT_BURN))
                output = new ItemStack(Items.CHARCOAL);
            if (output.isEmpty()) {
                result.add(drop);
                continue;
            }
            long amount = (long) drop.getCount() * output.getCount();
            while (amount > 0) {
                int count = (int) Math.min(amount, output.getMaxStackSize());
                result.add(output.copyWithCount(count));
                amount -= count;
            }
        }
        for (int i = smeltable; i < drops.size(); i++) result.add(drops.get(i));
        return result;
    }
}
