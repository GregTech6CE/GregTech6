package gregtech.compat.common;

import gregtech.content.data.MachineRecipeMaps;
import gregtech.engine.recipe.RecipeMap;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Navigation pages for the current publication. Only molds with the same source proof share a page. */
public final class MaterialUnitSources {
    private MaterialUnitSources() {}

    public record Entry(String family, ItemStack unit, List<ItemStack> members, List<ItemStack> molds) {}

    public static List<Entry> entries() {
        var entries = new ArrayList<Entry>();
        collect(entries, MachineRecipeMaps.Smelter, "smeltable");
        collect(entries, MachineRecipeMaps.Extruder, "extrudable");
        return List.copyOf(entries);
    }

    private static void collect(List<Entry> entries, RecipeMap map, String family) {
        if (!map.viewerAllowed) return;
        record SourceSet(Item unit, List<ItemStack> members) {}
        var groups = new LinkedHashMap<SourceSet, LinkedHashSet<Item>>();
        for (var row : map.recipeRows) {
            if (!row.enabled || row.hidden) continue;
            for (int i = 0; i < row.itemInputs.length; i++) {
                var display = row.materialInputDisplay(i);
                if (display == null) continue;
                var key = new SourceSet(row.itemInputs[i].getItem(), map.viewerMaterialInputs(row, display));
                var molds = groups.computeIfAbsent(key, ignored -> new LinkedHashSet<>());
                if (map == MachineRecipeMaps.Extruder)
                    for (int slot = 0; slot < row.itemInputs.length; slot++)
                        if (row.isCatalystInput(slot)) molds.add(row.itemInputs[slot].getItem());
            }
        }
        groups.forEach((key, molds) -> entries.add(new Entry(
                family,
                new ItemStack(key.unit()),
                key.members(),
                molds.stream().map(ItemStack::new).toList())));
    }
}
