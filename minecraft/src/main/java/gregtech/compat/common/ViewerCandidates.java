package gregtech.compat.common;

import gregtech.bridge.stack.StackCompat;
import gregtech.engine.material.MaterialUnification;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.world.item.ItemStack;

/** Ordered independent alternatives only. Correlated rows must retain every frame, including repeats. */
public final class ViewerCandidates {
    private ViewerCandidates() {}

    public static List<ItemStack> distinct(List<ItemStack> options) {
        if (options.isEmpty()) return List.of();
        if (options.size() == 1) {
            var stack = options.get(0);
            return stack == null || stack.isEmpty() ? List.of() : List.of(stack);
        }
        var byCount = new HashMap<Integer, Set<ItemStack>>();
        var result = new ArrayList<ItemStack>(options.size());
        for (var stack : options) {
            if (stack == null || stack.isEmpty()) continue;
            if (byCount.computeIfAbsent(stack.getCount(), ignored -> StackCompat.createTypeAndDataSet())
                    .add(stack)) result.add(stack);
        }
        return List.copyOf(result);
    }

    /** Nominate preferred items before their originals without duplicating an existing choice. */
    public static List<ItemStack> withPreferred(List<ItemStack> choices) {
        var expanded = new ArrayList<ItemStack>(choices.size());
        for (var candidate : choices) {
            if (candidate == null || candidate.isEmpty()) continue;
            var preferred = MaterialUnification.canonical(candidate);
            if (preferred.getItem() != candidate.getItem()) expanded.add(preferred);
            expanded.add(candidate);
        }
        return distinct(expanded);
    }
}
