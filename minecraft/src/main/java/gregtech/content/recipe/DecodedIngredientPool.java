package gregtech.content.recipe;

import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.stack.StackData;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * Interns plain item-only decoded {@link Ingredient} instances per composition state so synced
 * crafting rows share ingredient identity in recipe managers and downstream viewers.
 */
public final class DecodedIngredientPool {
    private record Pool(ItemMaterialRegistry.CompositionState state, Map<List<Item>, Ingredient> byItems) {}

    private static volatile Pool pool;

    private DecodedIngredientPool() {}

    /**
     * Returns a pooled equivalent for plain item-only vanilla ingredients whose values all hold
     * undamaged, data-free count-1 stacks; any tag, custom, damaged, multi-count, or data-bearing
     * ingredient is returned unchanged without triggering tag expansion.
     */
    public static Ingredient intern(Ingredient ingredient) {
        if (ingredient == null || ingredient == Ingredient.EMPTY) {
            return ingredient;
        }
        var key = plainItemsKey(ingredient);
        if (key == null) return ingredient;
        var byItems = currentPool();
        var existing = byItems.get(key);
        if (existing != null) return existing;
        var raced = byItems.putIfAbsent(key, ingredient);
        return raced != null ? raced : ingredient;
    }

    private static List<Item> plainItemsKey(Ingredient ingredient) {
//? if >=1.21.1 {
        /*if (ingredient.isCustom()) return null;
        var values = ingredient.getValues();
        if (values.length == 0) return null;
        if (values.length == 1) {
            if (!(values[0] instanceof Ingredient.ItemValue itemValue)) return null;
            var stack = itemValue.item();
            if (stack.isEmpty() || stack.getCount() != 1 || stack.isDamaged() || StackData.hasAnyData(stack)) {
                return null;
            }
            return List.of(stack.getItem());
        }
        var items = new Item[values.length];
        for (int i = 0; i < values.length; i++) {
            if (!(values[i] instanceof Ingredient.ItemValue itemValue)) return null;
            var stack = itemValue.item();
            if (stack.isEmpty() || stack.getCount() != 1 || stack.isDamaged() || StackData.hasAnyData(stack)) {
                return null;
            }
            items[i] = stack.getItem();
        }
        return List.of(items);
*///?} else {
        if (ingredient.getClass() != Ingredient.class
                || !(ingredient instanceof gregtech.mixin.IngredientValuesAccessor accessor)) {
            return null;
        }
        var values = accessor.gt6ce$values();
        if (values.length == 0) return null;
        if (values.length == 1) {
            if (!(values[0] instanceof Ingredient.ItemValue itemValue)) return null;
            var stacks = itemValue.getItems();
            if (stacks.size() != 1) return null;
            var stack = stacks.iterator().next();
            if (stack.isEmpty() || stack.getCount() != 1 || stack.isDamaged() || StackData.hasAnyData(stack)) {
                return null;
            }
            return List.of(stack.getItem());
        }
        var items = new Item[values.length];
        for (int i = 0; i < values.length; i++) {
            if (!(values[i] instanceof Ingredient.ItemValue itemValue)) return null;
            var stacks = itemValue.getItems();
            if (stacks.size() != 1) return null;
            var stack = stacks.iterator().next();
            if (stack.isEmpty() || stack.getCount() != 1 || stack.isDamaged() || StackData.hasAnyData(stack)) {
                return null;
            }
            items[i] = stack.getItem();
        }
        return List.of(items);
//?}
    }

    private static Map<List<Item>, Ingredient> currentPool() {
        var state = ItemMaterialRegistry.compositionState();
        var current = pool;
        if (current != null && current.state().equals(state)) return current.byItems();
        synchronized (DecodedIngredientPool.class) {
            state = ItemMaterialRegistry.compositionState();
            current = pool;
            if (current == null || !current.state().equals(state)) {
                current = new Pool(state, new ConcurrentHashMap<>());
                pool = current;
            }
            return current.byItems();
        }
    }
}
