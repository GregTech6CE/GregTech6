package gregtech.engine.material;

import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.stack.StackCompat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/** A material can reach an ingredient through its explicit item and several equivalent tags. */
public final class MaterialIngredientCandidates {
    private MaterialIngredientCandidates() {}

    /** Filter the expanded view, not the tag itself: ordinary recipes can still use the same item. */
    public static ItemStack[] resolve(Ingredient ingredient, ItemStack[] candidates) {
        var items = unique(candidates);
        if (items.length == 0 || !ItemMaterialForms.tagsPublished()) return items;
        var accepts = CraftingRecipeCompat.tagCandidateFilter(ingredient, ItemFormTags::recipeFilter);
        if (accepts == null) return items;
        int kept = 0;
        for (int i = 0; i < items.length; i++) {
            var stack = items[i];
            if (!accepts.test(stack)) {
                if (kept == i) items = items.clone();
                continue;
            }
            if (kept != i) items[kept] = stack;
            kept++;
        }
        return kept == items.length ? items : Arrays.copyOf(items, kept);
    }

    public static ItemStack[] unique(ItemStack[] candidates) {
        if (candidates.length < 2) return candidates;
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
                || result.stream()
                        .noneMatch(stack -> !ItemMaterialForms.forms(stack).isEmpty())) return candidates;
        return result.toArray(ItemStack[]::new);
    }
}
