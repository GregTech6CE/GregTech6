package gregtech.compat.common;

import gregtech.content.material.Materials;
import gregtech.content.registry.GTCraftingTables;
import gregtech.content.registry.RegisteredBlock;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/**
 * Groups all material variants of the advanced and charging crafting tables into two rotating
 * workstation slots, keeping steel first so every material remains searchable without widening the sidebar.
 */
public final class CraftingTableDisplay {
    private CraftingTableDisplay() {}

    public static List<WorkstationGroup> tableGroups() {
        var groups = new ArrayList<WorkstationGroup>(2);
        addGroup(
                groups,
                "advanced_crafting_table",
                GTCraftingTables.advanced(Materials.Steel),
                GTCraftingTables.ADVANCED);
        addGroup(
                groups,
                "charging_crafting_table",
                GTCraftingTables.charging(Materials.Steel),
                GTCraftingTables.CHARGING);
        return List.copyOf(groups);
    }

    private static <T extends Block> void addGroup(
            List<WorkstationGroup> groups, String key, T primary, List<RegisteredBlock<T>> all) {
        var stacks = new ArrayList<ItemStack>(all.size());
        var primaryStack = new ItemStack(primary);
        if (!primaryStack.isEmpty()) stacks.add(primaryStack);
        for (var holder : all) {
            if (!holder.isBound()) continue;
            var block = holder.get();
            if (block == primary) continue;
            var stack = new ItemStack(block);
            if (!stack.isEmpty()) stacks.add(stack);
        }
        if (!stacks.isEmpty()) groups.add(new WorkstationGroup(key, stacks));
    }
}
