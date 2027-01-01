package gregtech.compat.common;

import gregtech.bridge.stack.StackCompat;
import gregtech.engine.material.MaterialUnification;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.ItemStack;

/** Ordered independent alternatives only. Correlated rows must retain every frame, including repeats. */
public final class ViewerCandidates {
    private ViewerCandidates() {}

    /** Nominate preferred items before their originals without duplicating an existing choice. */
    public static List<ItemStack> withPreferred(List<ItemStack> choices) {
        var expanded = new ArrayList<ItemStack>(choices.size());
        for (var candidate : choices) {
            if (candidate == null || candidate.isEmpty()) continue;
            var preferred = MaterialUnification.canonical(candidate);
            if (preferred.getItem() != candidate.getItem()) expanded.add(preferred);
            expanded.add(candidate);
        }
        return StackCompat.distinctNonEmpty(expanded);
    }
}
