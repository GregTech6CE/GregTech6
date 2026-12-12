package gregtech.api.material.view;

import gregtech.api.material.DataKey;
import gregtech.api.material.MaterialInfo;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.property.MaterialMetadata;
import gregtech.api.material.property.PropertyKey;

/** One immutable material view. It cannot refer to mutable GTMaterial objects. */
public record MaterialSnapshot(MaterialKey key, MaterialInfo info, MaterialMetadata metadata) implements MaterialView {
    public MaterialSnapshot {
        java.util.Objects.requireNonNull(key);
        java.util.Objects.requireNonNull(info);
        java.util.Objects.requireNonNull(metadata);
    }
    @Override public <T> java.util.Optional<T> property(PropertyKey<T> key) { return metadata.property(key); }
    @Override public java.util.Set<DataKey> flags() { return metadata.flags(); }
}
