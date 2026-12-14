package gregtech.api.internal.material;

import gregtech.api.material.process.MaterialProcessCardinality;
import gregtech.api.material.process.MaterialProcessKey;
import gregtech.api.material.process.MaterialProcessRule;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Frozen rules for one material, shared by the host definition and its published API representation. */
public record MaterialProcessRules(Map<MaterialProcessKey<?>, List<MaterialProcessRule<?>>> rules) {
    public static final MaterialProcessRules EMPTY = new MaterialProcessRules(Map.of());

    public MaterialProcessRules {
        var copy = new LinkedHashMap<MaterialProcessKey<?>, List<MaterialProcessRule<?>>>();
        rules.forEach((key, values) -> {
            var frozen = List.copyOf(values);
            if (frozen.isEmpty()) throw new IllegalArgumentException("Empty process rules for " + key.id());
            if (key.cardinality() == MaterialProcessCardinality.SINGLE && frozen.size() != 1)
                throw new IllegalArgumentException("Single-valued process " + key.id()
                        + " must have exactly one rule, found " + frozen.size());
            for (var rule : frozen)
                if (!key.type().isInstance(rule.value()))
                    throw new IllegalArgumentException("Process value type mismatch for " + key.id());
            copy.put(key, frozen);
        });
        rules = Map.copyOf(copy);
    }

    /** Key equality includes the value type checked when the lists were frozen. */
    @SuppressWarnings("unchecked")
    public <T> List<MaterialProcessRule<T>> find(MaterialProcessKey<T> key) {
        return (List<MaterialProcessRule<T>>) (List<?>) rules.getOrDefault(key, List.of());
    }

    public <T> Optional<MaterialProcessRule<T>> findSingle(MaterialProcessKey<T> key) {
        if (key.cardinality() != MaterialProcessCardinality.SINGLE) return Optional.empty();
        var values = find(key);
        return values.isEmpty() ? Optional.empty() : Optional.of(values.get(0));
    }
}
