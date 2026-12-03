package gregtech.compat.common;

import gregtech.content.material.Materials;
import gregtech.content.registry.GTCraftingTables;
import java.util.List;
import net.minecraft.world.item.ItemStack;

/** Every material table opens the same 3×3 menu, so JEI and EMI list only the default steel pair. */
public final class CraftingTableDisplay {
    private CraftingTableDisplay() {}

    public static List<ItemStack> tables() {
        return List.of(
                new ItemStack(GTCraftingTables.advanced(Materials.Steel)),
                new ItemStack(GTCraftingTables.charging(Materials.Steel)));
    }
}
