package gregtech.api.addon.material;

import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;
import gregtech.api.material.process.MaterialProcessKey;
import java.util.Set;

/** An addon-owned process rule attached to an existing or addon-defined real material. */
public record MaterialProcessDeclaration<T>(
        MaterialKey material, MaterialProcessKey<T> process, Set<FormKey> forms, T value) {
    public MaterialProcessDeclaration {
        java.util.Objects.requireNonNull(material, "material");
        java.util.Objects.requireNonNull(process, "process");
        forms = Set.copyOf(forms);
        java.util.Objects.requireNonNull(value, "value");
        if (!process.type().isInstance(value))
            throw new IllegalArgumentException("Process value type mismatch for " + process.id());
    }

    public MaterialProcessDeclaration(String name, MaterialProcessKey<T> process, Set<FormKey> forms, T value) {
        this(new MaterialKey(name), process, forms, value);
    }

    public String materialName() { return material.name(); }
}
