package gregtech.api.material.view;

import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;
import gregtech.api.material.process.MaterialProcessCardinality;
import gregtech.api.material.process.MaterialProcessKey;
import gregtech.api.material.process.MaterialProcessRule;
import java.util.List;
import java.util.Set;

/**
 * Read-only queries over material process rules. Process membership does not invent recipes.
 * Custom values are shared by reference because the host has no copy contract for arbitrary addon types.
 * Both providers and readers must treat them as immutable after registration.
 */
public interface MaterialProcessesView {
    /**
     * Returns matching rules. Their values are live caller-owned objects and must not be modified.
     */
    <T> List<MaterialProcessRule<T>> find(MaterialKey material, MaterialProcessKey<T> process);

    /**
     * Resolves the single rule declared by {@code process}. Multi-valued processes and missing
     * rules return empty; registration rejects zero or multiple rules for a single-valued process.
     */
    default <T> java.util.Optional<MaterialProcessRule<T>> findSingle(
            MaterialKey material, MaterialProcessKey<T> process) {
        if (process.cardinality() != MaterialProcessCardinality.SINGLE) return java.util.Optional.empty();
        var rules = find(material, process);
        return rules.size() == 1 ? java.util.Optional.of(rules.get(0)) : java.util.Optional.empty();
    }

    default <T> List<MaterialProcessRule<T>> find(
            MaterialKey material, FormKey inputForm, MaterialProcessKey<T> process) {
        return find(material, process).stream()
                .filter(rule -> rule.forms().isEmpty() || rule.forms().contains(inputForm))
                .toList();
    }

    default boolean supports(MaterialKey material, MaterialProcessKey<?> process) {
        return !find(material, process).isEmpty();
    }

    Set<MaterialProcessKey<?>> keys(MaterialKey material);
}
