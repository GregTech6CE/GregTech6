package gregtech.engine.material.composition;

import gregtech.api.material.GTMaterial;
import gregtech.engine.material.ItemComposition;
import gregtech.engine.material.ItemCompositionResolution;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;

/** Lookup, diagnostics and traversal always describe the same resolved candidates. */
public final class CompositionIndex {
    private final Map<Item, ItemCompositionResolution> diagnostics;
    private final Map<Item, ItemComposition> entries;
    private final Map<GTMaterial, List<Item>> byMaterial;

    public CompositionIndex(Map<Item, ItemCompositionResolution> resolved) {
        this.diagnostics = Map.copyOf(resolved);
        var ordered = new LinkedHashMap<Item, ItemComposition>();
        var byMaterial = new IdentityHashMap<GTMaterial, List<Item>>();
        resolved.keySet().stream()
                .sorted(Comparator.comparing(item -> String.valueOf(BuiltInRegistries.ITEM.getKey(item))))
                .forEach(item -> {
                    var data = resolved.get(item).selected();
                    ordered.put(item, data);
                    if (data.components().size() == 1 && data.amount() > 0)
                        byMaterial
                                .computeIfAbsent(data.material().resolve(), ignored -> new ArrayList<>())
                                .add(item);
                });
        byMaterial.replaceAll((key, list) -> List.copyOf(list));
        this.byMaterial = Collections.unmodifiableMap(byMaterial);
        this.entries = Collections.unmodifiableMap(ordered);
    }

    public Map<Item, ItemCompositionResolution> diagnostics() {
        return diagnostics;
    }

    public Map<Item, ItemComposition> entries() {
        return entries;
    }

    public List<Item> items(GTMaterial material) {
        return byMaterial.getOrDefault(material.resolve(), List.of());
    }
}
