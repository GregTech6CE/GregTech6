package gregtech.api.material.view;

import gregtech.api.material.DataKey;
import gregtech.api.material.MaterialInfo;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.property.PropertyKey;

/** Immutable intrinsic material facts. Substitution groups are queried separately from real materials. */
public interface MaterialView {
    MaterialKey key();
    MaterialInfo info();
    <T> java.util.Optional<T> property(PropertyKey<T> key);
    java.util.Set<DataKey> flags();
}
