package gregtech.content.recipe;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.stack.StackData;
import gregtech.content.data.MaterialPrefix;
import gregtech.engine.material.FormIdentity;
import gregtech.engine.material.ItemComposition;
import gregtech.engine.material.ItemMaterialRegistry;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;

/** A common storage tag identifies the material, not the number of units compressed into a block. */
final class ExternalStorageBlocks {
    private ExternalStorageBlocks() {}

    static Map<Item, Integer> units(
            List<CraftingRecipe> recipes,
            RegistryAccess access,
            Map<Item, GTMaterial> blocks,
            Map<Item, List<ItemComposition>> tags,
            Function<Item, FormIdentity> formOf) {
        var counts = new IdentityHashMap<Item, Integer>();
        for (var recipe : recipes) {
            var result = recipe.getResultItem(access);
            if (result.isEmpty()) continue;
            var block = blocks.get(result.getItem());
            boolean plain = recipe.getClass() == ShapedRecipe.class || recipe.getClass() == ShapelessRecipe.class;
            if (block != null) {
                // An unproven way to make this block must veto even a plausible unpacking recipe.
                int count = plain && result.getCount() == 1 && !StackData.hasAnyData(result)
                        ? packingUnits(recipe, block, tags, formOf)
                        : 0;
                counts.merge(result.getItem(), count, ExternalStorageBlocks::agree);
            } else if (plain && recipe.getIngredients().size() == 1) {
                var unit = unitMaterial(result.getItem(), tags, formOf);
                if (unit == null || StackData.hasAnyData(result)) continue;
                var inputs = CraftingRecipeCompat.plainCandidates(
                        recipe.getIngredients().get(0));
                if (inputs == null) continue;
                for (var input : inputs) {
                    var material = blocks.get(input);
                    if (material == null) continue;
                    int count = material == unit && consumed(input) ? result.getCount() : 0;
                    counts.merge(input, count, ExternalStorageBlocks::agree);
                }
            }
        }
        counts.values().removeIf(count -> count != 4 && count != 9);
        return counts;
    }

    private static int agree(int previous, int next) {
        return previous == next ? previous : 0;
    }

    private static int packingUnits(
            CraftingRecipe recipe,
            GTMaterial material,
            Map<Item, List<ItemComposition>> tags,
            Function<Item, FormIdentity> formOf) {
        int count = 0;
        for (var ingredient : recipe.getIngredients()) {
            var inputs = CraftingRecipeCompat.plainCandidates(ingredient);
            if (inputs == null) return 0;
            if (inputs.isEmpty()) continue;
            for (var input : inputs) {
                if (unitMaterial(input, tags, formOf) != material || !consumed(input)) return 0;
            }
            count++;
        }
        return count;
    }

    private static boolean consumed(Item item) {
        var stack = new ItemStack(item);
        return !stack.hasCraftingRemainingItem()
                && stack.getCraftingRemainingItem().isEmpty();
    }

    private static GTMaterial unitMaterial(
            Item item, Map<Item, List<ItemComposition>> tags, Function<Item, FormIdentity> formOf) {
        var candidates = tags.get(item);
        var data = ItemMaterialRegistry.explicit(item).orElse(null);
        if (data == null && candidates != null && candidates.size() == 1) data = candidates.get(0);
        if (data == null || data.components().size() != 1 || data.amount() != GTValues.U) return null;
        var form = formOf.apply(item);
        if (form == null || form.material() != data.material() || !form.roles().isEmpty()) return null;
        var prefix = form.prefix();
        return prefix == MaterialPrefix.ingot || prefix == MaterialPrefix.gem || prefix == MaterialPrefix.dust
                ? data.material()
                : null;
    }
}
