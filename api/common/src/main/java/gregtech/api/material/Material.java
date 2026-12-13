package gregtech.api.material;

import gregtech.api.material.form.FormKey;
import gregtech.api.material.form.MaterialFormKind;
import gregtech.api.material.form.MaterialFormRule;
import gregtech.api.material.process.MaterialProcessCardinality;
import gregtech.api.material.process.MaterialProcessKey;
import gregtech.api.material.process.MaterialProcessRule;
import gregtech.api.material.property.MaterialMetadata;
import gregtech.api.material.property.PropertyKey;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Read-only facts for one canonical material at definition publication. Obtain instances from
 * {@link GregTechMaterials#find(MaterialKey)}. Native bindings are published separately.
 * Custom process values are shared with their provider and must be treated as immutable.
 */
public final class Material {
    private final MaterialKey key;
    private final MaterialInfo info;
    private final MaterialMetadata metadata;
    private final Set<DataKey> tags;
    private final Set<FormKey> forms;
    private final Set<MaterialFormRule> formRules;
    private final Map<MaterialProcessKey<?>, List<MaterialProcessRule<?>>> processes;

    /** Captures resolved tags, typed definition rules and ordered process rules for one material. */
    public Material(
            MaterialKey key, MaterialInfo info, MaterialMetadata metadata, Set<DataKey> tags,
            Set<MaterialFormRule> formRules, Map<MaterialProcessKey<?>, List<MaterialProcessRule<?>>> processes) {
        this.key = Objects.requireNonNull(key, "key");
        this.info = Objects.requireNonNull(info, "info");
        this.metadata = Objects.requireNonNull(metadata, "metadata");
        this.tags = Set.copyOf(tags);
        this.formRules = Set.copyOf(formRules);
        forms = this.formRules.stream()
                .filter(rule -> rule.kind() == MaterialFormKind.ITEM)
                .map(MaterialFormRule::form)
                .collect(Collectors.toUnmodifiableSet());
        var copy = new LinkedHashMap<MaterialProcessKey<?>, List<MaterialProcessRule<?>>>();
        processes.forEach((process, rules) -> {
            var frozen = List.copyOf(rules);
            if (process.cardinality() == MaterialProcessCardinality.SINGLE && frozen.size() != 1)
                throw new IllegalArgumentException("Expected one rule for " + process.id());
            for (var rule : frozen) process.type().cast(rule.value());
            copy.put(process, frozen);
        });
        this.processes = Map.copyOf(copy);
    }

    public MaterialKey key() { return key; }
    /** Canonical registry name. For display text use {@link MaterialInfo#displayName()}. */
    public String name() { return key.name(); }
    public MaterialInfo info() { return info; }
    public int color() { return info.color(); }
    public <T> Optional<T> property(PropertyKey<T> property) { return metadata.property(property); }
    public Set<DataKey> flags() { return metadata.flags(); }
    /** Includes memberships inherited through tag declarations. */
    public Set<DataKey> tags() { return tags; }
    public boolean hasTag(DataKey tag) { return tags.contains(Objects.requireNonNull(tag)); }
    /** Item-form identities only. Use {@link #formRules()} for blocks and fluids too. */
    public Set<FormKey> forms() { return forms; }
    public boolean hasForm(FormKey form) { return forms.contains(Objects.requireNonNull(form)); }
    public Set<MaterialFormRule> formRules() { return formRules; }
    public Set<MaterialProcessKey<?>> processKeys() { return processes.keySet(); }

    /** Values were checked against the key at construction. Both the list and its rules are immutable. */
    @SuppressWarnings("unchecked")
    public <T> List<MaterialProcessRule<T>> processes(MaterialProcessKey<T> process) {
        return (List<MaterialProcessRule<T>>) (List<?>) processes.getOrDefault(Objects.requireNonNull(process), List.of());
    }

    /** Multi-valued keys never select an arbitrary first rule. */
    public <T> Optional<MaterialProcessRule<T>> process(MaterialProcessKey<T> process) {
        if (process.cardinality() != MaterialProcessCardinality.SINGLE) return Optional.empty();
        var rules = processes(process);
        return rules.isEmpty() ? Optional.empty() : Optional.of(rules.get(0));
    }
}
