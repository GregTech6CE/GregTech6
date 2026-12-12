package gregtech.api.material.property;

import gregtech.api.material.DataKey;

/** Typed property identity. A catalog rejects the same ID registered with different value types. */
public record PropertyKey<T>(DataKey id, Class<T> type) {
    public PropertyKey {
        java.util.Objects.requireNonNull(id, "id");
        java.util.Objects.requireNonNull(type, "type");
    }
}
