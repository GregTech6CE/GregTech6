package gregtech.engine.material.form;

import gregtech.engine.material.FormIdentity;
import gregtech.engine.material.ItemMaterialForms.Origin;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Immutable declaration and reverse-index snapshot. Stack-dependent roles are never cached by item. */
public record FormIndex(
        Map<Item, Binding> entries,
        Map<FormIdentity.Key, List<Item>> aliases,
        Map<Item, List<FormIdentity.Key>> conflicts) {
    public record Binding(Origin origin, FormIdentity base, Function<ItemStack, FormIdentity> extractor) {
        FormIdentity resolve(ItemStack stack) {
            return extractor == null ? base : extractor.apply(stack);
        }
    }

    public FormIndex {
        entries = Map.copyOf(entries);
        aliases = immutable(aliases);
        conflicts = immutable(conflicts);
    }

    private static <K, V> Map<K, List<V>> immutable(Map<K, List<V>> values) {
        var copy = new java.util.HashMap<K, List<V>>();
        values.forEach((key, list) -> copy.put(key, List.copyOf(list)));
        return Map.copyOf(copy);
    }

    public FormIdentity formOf(ItemStack stack) {
        if (stack.isEmpty()) return null;
        var binding = entries.get(stack.getItem());
        return binding == null ? null : binding.resolve(stack);
    }

    public FormIdentity usableFormOf(ItemStack stack) {
        if (stack.isEmpty() || stack.isDamaged()) return null;
        var form = formOf(stack);
        return form != null && form.material().isValid() ? form : null;
    }
}
