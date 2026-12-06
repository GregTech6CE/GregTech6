package gregtech.compat.common;

import gregtech.engine.material.ItemMaterialForm;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.MaterialUnification;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.stack.StackData;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Narrows material-unit viewer search aliases to accepted physical forms and same-prefix equivalents. */
public final class MaterialUnitAliases {
    private MaterialUnitAliases() {}

    public static List<ItemStack> physicalAlternatives(Recipe.MaterialInputDisplay unit) {
        return physicalAlternatives(unit.alternatives(), ItemMaterialForms.aliases());
    }

    public static List<ItemStack> physicalAlternatives(
            List<ItemStack> alternatives, Map<ItemMaterialForm, List<Item>> formAliases) {
        if (alternatives == null || alternatives.isEmpty()) return List.of();
        var result = new ArrayList<ItemStack>(alternatives.size());
        var seenPlain = Collections.newSetFromMap(new IdentityHashMap<Item, Boolean>());
        var seenCustom = new ArrayList<ItemStack>();
        for (var alt : alternatives) {
            if (alt == null || alt.isEmpty()) continue;
            addCandidate(alt, result, seenPlain, seenCustom);
            var canonical = MaterialUnification.canonical(alt);
            if (canonical != null && !canonical.isEmpty()) addCandidate(canonical, result, seenPlain, seenCustom);
            var form = ItemMaterialForms.plainForm(alt);
            if (form == null) continue;
            var peers = formAliases.get(form);
            if (peers == null) continue;
            for (var peer : peers) {
                if (peer == null || seenPlain.contains(peer)) continue;
                var peerStack = new ItemStack(peer);
                addCandidate(peerStack, result, seenPlain, seenCustom);
                var peerCanonical = MaterialUnification.canonical(peerStack);
                if (peerCanonical != null && !peerCanonical.isEmpty())
                    addCandidate(peerCanonical, result, seenPlain, seenCustom);
            }
        }
        return List.copyOf(result);
    }

    private static void addCandidate(
            ItemStack stack, List<ItemStack> result, Set<Item> seenPlain, List<ItemStack> seenCustom) {
        var single = stack.copyWithCount(1);
        if (!StackData.hasAnyData(single) && !single.isDamaged()) {
            if (seenPlain.add(single.getItem())) result.add(single);
            return;
        }
        for (var existing : seenCustom) {
            if (ItemStack.matches(existing, single)) return;
        }
        seenCustom.add(single);
        result.add(single);
    }
}
