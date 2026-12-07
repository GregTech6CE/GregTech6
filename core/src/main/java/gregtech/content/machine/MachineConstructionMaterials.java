/* GregTech-6 Team / Gregorius Techneticies; LGPL-3.0-or-later.
 * Adapted from Loader_MultiTileEntities.metalset and CR.DEF_REV. */
package gregtech.content.machine;

import gregtech.api.material.*;
import gregtech.content.data.generated.GT6Materials;
import gregtech.engine.material.*;
import java.util.*;

/** Source assembly data for stable block identities, independent of the native loader. */
public final class MachineConstructionMaterials {
    private MachineConstructionMaterials() {}

    private static final Map<String, ItemComposition> LOOT_CHESTS = new HashMap<>();

    static {
        // The table variants share GT6's Mossy Stone Chest shell (Loader_MultiTileEntities).
        var lootShell = new ItemComposition(null, GT6Materials.Stones.Stone, GTValues.U * 8);
        for (var row : gregtech.content.loot.LootChestCatalog.ENTRIES)
            LOOT_CHESTS.put("loot_chest_" + row.substring(0, row.indexOf('|')), lootShell);
    }

    public static Optional<ItemComposition> block(String path) {
        var loot = LOOT_CHESTS.get(path);
        if (loot != null) return Optional.of(loot);
        var original = OriginalMachineMaterialData.block(path);
        return original.isPresent() ? original : OriginalDeviceMaterialData.block(path);
    }

    public static Optional<ItemComposition> machine(String name, int tier) {
        var recipe = BasicMachineCatalog.crafting(name, tier);
        if (recipe == null) return OriginalMachineMaterialData.multiblock(name, tier);
        return Optional.of(BasicMachineRecycling.derive(
                recipe, BasicMachineCatalog.casing(name, tier), BasicMachineCatalog.sourceId(name, tier)));
    }

    static List<MaterialComponent> machineWeights(String name, int tier) {
        return machine(name, tier).map(ItemComposition::components).orElse(List.of());
    }

    public static Map<String, ItemComposition> blocks() {
        var blocks = new HashMap<>(OriginalMachineMaterialData.blocks());
        blocks.putAll(LOOT_CHESTS);
        return Map.copyOf(blocks);
    }
}
