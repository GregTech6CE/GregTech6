package gregtech.compat.common;

import gregtech.engine.material.ItemMaterialForm;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.MaterialUnification;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.stack.StackData;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Narrows material-unit viewer search aliases to accepted physical forms and same-prefix equivalents. */
public final class MaterialUnitAliases {
    private record SingleItemPool(
            long revision, Map<ItemMaterialForm, List<Item>> formAliases, Map<Item, List<ItemStack>> byItem) {}

    private static volatile SingleItemPool singleItemPool;

    private MaterialUnitAliases() {}

    public static List<ItemStack> physicalAlternatives(Recipe.MaterialInputDisplay unit) {
        return physicalAlternatives(unit.alternatives(), ItemMaterialForms.aliases());
    }

    /** Cached count=1 expansion for one plain item (self, canonical, same-form peers and their canonicals). */
    public static List<ItemStack> plainItemAlternatives(Item item, Map<ItemMaterialForm, List<Item>> formAliases) {
        if (item == null) return List.of();
        var byItem = poolFor(formAliases);
        var cached = byItem.get(item);
        if (cached != null) return cached;
        var expanded = expandPlainItem(item, formAliases);
        var raced = byItem.putIfAbsent(item, expanded);
        return raced != null ? raced : expanded;
    }

    public static List<ItemStack> physicalAlternatives(
            List<ItemStack> alternatives, Map<ItemMaterialForm, List<Item>> formAliases) {
        if (alternatives == null || alternatives.isEmpty()) return List.of();
        if (alternatives.size() == 1) {
            var only = alternatives.get(0);
            if (only == null || only.isEmpty()) return List.of();
            if (!StackData.hasAnyData(only) && !only.isDamaged()) {
                return plainItemAlternatives(only.getItem(), formAliases);
            }
        }
        var byItem = poolFor(formAliases);
        var result = new ArrayList<ItemStack>(alternatives.size());
        var seenPlain = Collections.newSetFromMap(new IdentityHashMap<Item, Boolean>());
        var seenCustom = new ArrayList<ItemStack>();
        for (var alt : alternatives) {
            if (alt == null || alt.isEmpty()) continue;
            if (!StackData.hasAnyData(alt) && !alt.isDamaged()) {
                var item = alt.getItem();
                var expanded = byItem.get(item);
                if (expanded == null) {
                    var built = expandPlainItem(item, formAliases);
                    var raced = byItem.putIfAbsent(item, built);
                    expanded = raced != null ? raced : built;
                }
                for (var candidate : expanded) {
                    addPrebuiltCandidate(candidate, result, seenPlain, seenCustom);
                }
                continue;
            }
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

    private static Map<Item, List<ItemStack>> poolFor(Map<ItemMaterialForm, List<Item>> formAliases) {
        long revision = ItemMaterialRegistry.compositionRevision();
        var current = singleItemPool;
        if (current != null && current.revision() == revision && current.formAliases() == formAliases) {
            return current.byItem();
        }
        synchronized (MaterialUnitAliases.class) {
            current = singleItemPool;
            if (current == null || current.revision() != revision || current.formAliases() != formAliases) {
                current = new SingleItemPool(revision, formAliases, new ConcurrentHashMap<>());
                singleItemPool = current;
            }
            return current.byItem();
        }
    }

    private static List<ItemStack> expandPlainItem(Item item, Map<ItemMaterialForm, List<Item>> formAliases) {
        var self = new ItemStack(item);
        if (self.isEmpty()) return List.of();
        var result = new ArrayList<ItemStack>(4);
        var seenPlain = Collections.newSetFromMap(new IdentityHashMap<Item, Boolean>());
        var seenCustom = new ArrayList<ItemStack>();
        addPrebuiltCandidate(self, result, seenPlain, seenCustom);
        var canonical = MaterialUnification.canonical(self);
        if (canonical != null && !canonical.isEmpty()) addCandidate(canonical, result, seenPlain, seenCustom);
        var form = ItemMaterialForms.plainForm(self);
        if (form != null) {
            var peers = formAliases.get(form);
            if (peers != null) {
                for (var peer : peers) {
                    if (peer == null || seenPlain.contains(peer)) continue;
                    var peerStack = new ItemStack(peer);
                    addPrebuiltCandidate(peerStack, result, seenPlain, seenCustom);
                    var peerCanonical = MaterialUnification.canonical(peerStack);
                    if (peerCanonical != null && !peerCanonical.isEmpty()) {
                        addCandidate(peerCanonical, result, seenPlain, seenCustom);
                    }
                }
            }
        }
        return List.copyOf(result);
    }

    private static void addCandidate(
            ItemStack stack, List<ItemStack> result, Set<Item> seenPlain, List<ItemStack> seenCustom) {
        addPrebuiltCandidate(stack.copyWithCount(1), result, seenPlain, seenCustom);
    }

    private static void addPrebuiltCandidate(
            ItemStack single, List<ItemStack> result, Set<Item> seenPlain, List<ItemStack> seenCustom) {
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
