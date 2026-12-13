package gregtech.api.material.process;

import gregtech.api.material.DataKey;
import gregtech.api.material.Material;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Read-only queries over material process rules. Process membership does not invent recipes.
 * Custom values are shared by reference because the host has no copy contract for arbitrary addon types.
 * Both providers and readers must treat them as immutable after registration.
 */
public final class MaterialProcesses {
    private final Map<MaterialKey, Material> materials;
    private final Map<DataKey, SpecialProcessMethod> methods;
    private final List<SpecialProcessMethod> ordered;

    public MaterialProcesses(Map<MaterialKey, Material> materials, List<SpecialProcessMethod> methods) {
        this.materials = Map.copyOf(materials);
        ordered = List.copyOf(methods);
        this.methods = ordered.stream().collect(java.util.stream.Collectors.toUnmodifiableMap(
                method -> method.process().id(), java.util.function.Function.identity()));
    }

    /** Special process declarations in publication order. */
    public List<SpecialProcessMethod> methods() { return ordered; }

    public Optional<SpecialProcessMethod> method(DataKey id) {
        return Optional.ofNullable(methods.get(Objects.requireNonNull(id)));
    }

    /**
     * Returns matching rules. Their values are live caller-owned objects and must not be modified.
     */
    public <T> List<MaterialProcessRule<T>> find(MaterialKey material, MaterialProcessKey<T> process) {
        Objects.requireNonNull(process);
        var definition = materials.get(Objects.requireNonNull(material));
        return definition == null ? List.of() : definition.processes(process);
    }

    /**
     * Resolves the single rule declared by {@code process}. Multi-valued processes and missing
     * rules return empty; registration rejects zero or multiple rules for a single-valued process.
     */
    public <T> Optional<MaterialProcessRule<T>> findSingle(
            MaterialKey material, MaterialProcessKey<T> process) {
        Objects.requireNonNull(process);
        var definition = materials.get(Objects.requireNonNull(material));
        return definition == null ? Optional.empty() : definition.process(process);
    }

    public <T> List<MaterialProcessRule<T>> find(
            MaterialKey material, FormKey inputForm, MaterialProcessKey<T> process) {
        return find(material, process).stream()
                .filter(rule -> rule.forms().isEmpty() || rule.forms().contains(inputForm))
                .toList();
    }

    public boolean supports(MaterialKey material, MaterialProcessKey<?> process) {
        return !find(material, process).isEmpty();
    }

    public Set<MaterialProcessKey<?>> keys(MaterialKey material) {
        var definition = materials.get(Objects.requireNonNull(material));
        return definition == null ? Set.of() : definition.processKeys();
    }
}
