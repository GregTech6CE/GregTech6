package gregtech.api.material;

import gregtech.api.material.form.FormKey;
import gregtech.api.material.form.MaterialFormRule;
import gregtech.api.material.process.MaterialProcessKey;
import gregtech.api.material.process.MaterialProcessRule;
import gregtech.api.material.property.PropertyKey;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Read-only definition published by the host. Obtain it from {@link GregTechMaterials#find(MaterialKey)}.
 * Native bindings are published separately. Custom process values remain provider-owned and must be
 * treated as immutable.
 */
public interface Material {
    /** Canonical identity, independent of the current publication. */
    MaterialKey key();
    /** Canonical registry name. For display text use {@link MaterialInfo#displayName()}. */
    default String name() { return key().name(); }
    /** Display facts and definition owner. */
    MaterialInfo info();
    /** RGB color of the material. */
    default int color() { return info().color(); }
    /** Typed metadata, empty if the property is absent. */
    <T> Optional<T> property(PropertyKey<T> property);
    /** Classification flags declared on this material. */
    Set<DataKey> flags();
    /** Includes memberships inherited through tag declarations. */
    Set<DataKey> tags();
    /** Checks resolved tag membership. */
    default boolean hasTag(DataKey tag) { return tags().contains(Objects.requireNonNull(tag)); }
    /** Item-form identities only. Use {@link #formRules()} for blocks and fluids too. */
    Set<FormKey> forms();
    /** Checks whether an item form is defined, independent of native registration. */
    default boolean hasForm(FormKey form) { return forms().contains(Objects.requireNonNull(form)); }
    /** All item, block and fluid definition rules. */
    Set<MaterialFormRule> formRules();
    /** Keys with at least one rule on this material. */
    Set<MaterialProcessKey<?>> processKeys();
    /** All rules for a process in declaration order, empty for an unknown key. */
    <T> List<MaterialProcessRule<T>> processes(MaterialProcessKey<T> process);
    /** Rules applicable to the given input form, including rules with no form restriction. */
    default <T> List<MaterialProcessRule<T>> processes(MaterialProcessKey<T> process, FormKey input) {
        Objects.requireNonNull(input, "input");
        return processes(process).stream()
                .filter(rule -> rule.forms().isEmpty() || rule.forms().contains(input))
                .toList();
    }
    /** Single-valued rule, empty for missing or multi-valued keys. */
    <T> Optional<MaterialProcessRule<T>> process(MaterialProcessKey<T> process);
}
