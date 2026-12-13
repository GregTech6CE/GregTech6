package gregtech.api.internal.material;

import gregtech.api.material.DataKey;
import gregtech.api.material.Material;
import gregtech.api.material.MaterialInfo;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;
import gregtech.api.material.form.MaterialFormKind;
import gregtech.api.material.form.MaterialFormRule;
import gregtech.api.material.process.MaterialProcessKey;
import gregtech.api.material.process.MaterialProcessRule;
import gregtech.api.material.property.MaterialMetadata;
import gregtech.api.material.property.PropertyKey;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Host publication of a resolved definition. The process index is already immutable. */
public record PublishedMaterial(
        MaterialKey key, MaterialInfo info, MaterialMetadata metadata, Set<DataKey> tags,
        Set<MaterialFormRule> formRules, MaterialProcessRules processIndex) implements Material {
    public PublishedMaterial {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(info, "info");
        Objects.requireNonNull(metadata, "metadata");
        tags = Set.copyOf(tags);
        formRules = Set.copyOf(formRules);
        Objects.requireNonNull(processIndex, "processIndex");
    }

    @Override public <T> Optional<T> property(PropertyKey<T> property) { return metadata.property(property); }
    @Override public Set<DataKey> flags() { return metadata.flags(); }
    @Override public Set<FormKey> forms() {
        return formRules.stream().filter(rule -> rule.kind() == MaterialFormKind.ITEM)
                .map(MaterialFormRule::form).collect(Collectors.toUnmodifiableSet());
    }
    @Override public boolean hasForm(FormKey form) {
        Objects.requireNonNull(form, "form");
        return formRules.stream().anyMatch(rule -> rule.kind() == MaterialFormKind.ITEM && rule.form().equals(form));
    }
    @Override public Set<MaterialProcessKey<?>> processKeys() { return processIndex.rules().keySet(); }
    @Override public <T> List<MaterialProcessRule<T>> processes(MaterialProcessKey<T> process) {
        return processIndex.find(process);
    }
    @Override public <T> Optional<MaterialProcessRule<T>> process(MaterialProcessKey<T> process) {
        return processIndex.findSingle(process);
    }
}
