package gregtech.engine.material;

import gregtech.engine.stack.StackCompat;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** A material can reach an ingredient through its explicit item and several equivalent tags. */
public final class MaterialIngredientCandidates {
    private MaterialIngredientCandidates() {}

    public static ItemStack[] unique(ItemStack[] candidates) {
        if (candidates.length < 2 || !hasDuplicateItem(candidates)) return candidates;
        var byItem = new IdentityHashMap<Item, List<ItemStack>>();
        var result = new ArrayList<ItemStack>(candidates.length);
        for (var candidate : candidates) {
            var sameItem = byItem.computeIfAbsent(candidate.getItem(), ignored -> new ArrayList<>());
            boolean duplicate = false;
            for (var existing : sameItem) {
                boolean sameData = StackCompat.sameItem(existing, candidate);
                if (sameData && existing.getCount() == candidate.getCount()) {
                    duplicate = true;
                    break;
                }
            }
            if (!duplicate) {
                sameItem.add(candidate);
                result.add(candidate);
            }
        }
        // Leave unrelated ingredients alone, including optional mods' custom representations.
        if (result.size() == candidates.length
                || result.stream().noneMatch(stack -> MaterialEquivalence.form(stack) != null)) return candidates;
        return result.toArray(ItemStack[]::new);
    }

    private static boolean hasDuplicateItem(ItemStack[] candidates) {
        int length = candidates.length;
        if (length <= 16) {
            for (int i = 0; i < length; i++) {
                var item = candidates[i].getItem();
                for (int j = i + 1; j < length; j++) {
                    if (item == candidates[j].getItem()) return true;
                }
            }
            return false;
        }
        int size = 1;
        int needed = length * 2;
        while (size < needed && size > 0) size <<= 1;
        if (size <= 0) return true;
        int mask = size - 1;
        var table = new Item[size];
        for (var candidate : candidates) {
            var item = candidate.getItem();
            if (item == null) return true;
            int hash = System.identityHashCode(item);
            int slot = (hash ^ (hash >>> 16)) & mask;
            while (true) {
                var existing = table[slot];
                if (existing == null) {
                    table[slot] = item;
                    break;
                }
                if (existing == item) return true;
                slot = (slot + 1) & mask;
            }
        }
        return false;
    }
}
