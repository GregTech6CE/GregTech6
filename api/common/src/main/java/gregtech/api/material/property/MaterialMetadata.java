package gregtech.api.material.property;

import gregtech.api.material.DataKey;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Immutable scalar metadata, with explicit type checking and no mutable value containers.
 * Only boxed primitive numbers, boolean, String and the three key records are accepted.
 * A custom class or collection requires a future explicitly registered immutable value contract.
 * Classification metadata alone never grants processing or form generation capabilities. */
public final class MaterialMetadata {
    private final Map<PropertyKey<?>, Object> properties;
    private final Map<DataKey, Class<?>> types;
    private final Set<DataKey> flags;
    private final Set<DataKey> tags;

    private MaterialMetadata(Builder builder) {
        properties = Map.copyOf(builder.properties);
        types = Map.copyOf(builder.types);
        flags = Set.copyOf(builder.flags);
        tags = Set.copyOf(builder.tags);
    }
    public static Builder builder() { return new Builder(); }
    public <T> Optional<T> property(PropertyKey<T> key) {
        Class<?> type = types.get(key.id());
        if (type != null && type != key.type())
            throw new IllegalArgumentException("Property type conflict: " + key.id());
        return Optional.ofNullable(key.type().cast(properties.get(key)));
    }
    public Set<PropertyKey<?>> keys() { return properties.keySet(); }
    public Set<DataKey> flags() { return flags; }
    public Set<DataKey> tags() { return tags; }
    @Override public boolean equals(Object other) {
        return other instanceof MaterialMetadata that && properties.equals(that.properties)
                && flags.equals(that.flags) && tags.equals(that.tags);
    }
    @Override public int hashCode() { return java.util.Objects.hash(properties, flags, tags); }
    @Override public String toString() {
        return "MaterialMetadata[properties=" + properties + ", flags=" + flags + ", tags=" + tags + "]";
    }

    public static final class Builder {
        private final Map<DataKey, Class<?>> types = new LinkedHashMap<>();
        private final Map<PropertyKey<?>, Object> properties = new LinkedHashMap<>();
        private final java.util.Set<DataKey> flags = new java.util.LinkedHashSet<>();
        private final java.util.Set<DataKey> tags = new java.util.LinkedHashSet<>();
        public <T> Builder property(PropertyKey<T> key, T value) {
            java.util.Objects.requireNonNull(key);
            java.util.Objects.requireNonNull(value);
            if (!key.type().isInstance(value)) throw new IllegalArgumentException("Property type mismatch: " + key.id());
            if (!(value instanceof String || value instanceof Integer || value instanceof Long || value instanceof Float
                    || value instanceof Double || value instanceof Boolean || value instanceof Byte || value instanceof Short
                    || value instanceof MaterialKey || value instanceof FormKey || value instanceof DataKey))
                throw new IllegalArgumentException("Unsupported immutable property value: " + key.id());
            Class<?> existing = types.putIfAbsent(key.id(), key.type());
            if (existing != null && existing != key.type())
                throw new IllegalArgumentException("Property type conflict: " + key.id());
            if (properties.putIfAbsent(key, value) != null) throw new IllegalArgumentException("Duplicate property: " + key.id());
            return this;
        }
        public Builder flag(DataKey key) { flags.add(java.util.Objects.requireNonNull(key)); return this; }
        public Builder tag(DataKey key) { tags.add(java.util.Objects.requireNonNull(key)); return this; }
        public MaterialMetadata build() { return new MaterialMetadata(this); }
    }
}
