package gregtech.api.material.process;

import gregtech.api.material.DataKey;
import java.util.Objects;

/**
 * One special process method. Target and reagent materials attach {@link SpecialProcessValue}
 * rules through the same {@link MaterialProcessKey}.
 */
public record SpecialProcessMethod(
        MaterialProcessKey<SpecialProcessValue> process,
        String recipeMap,
        String displayNameKey) {
    public SpecialProcessMethod {
        Objects.requireNonNull(process, "process");
        if (process.type() != SpecialProcessValue.class)
            throw new IllegalArgumentException("Special process method has the wrong process value type");
        if (recipeMap == null || recipeMap.isBlank())
            throw new IllegalArgumentException("Special process method has no recipe map");
        if (displayNameKey == null || displayNameKey.isBlank())
            throw new IllegalArgumentException("Special process method has no display name key");
    }

    /** Material classification tag assigned to every processable material. */
    public DataKey targetTag() {
        return new DataKey(process.id().namespace(), process.id().path() + "/target");
    }

    /** Material classification tag assigned to every processing reagent. */
    public DataKey reagentTag() {
        return new DataKey(process.id().namespace(), process.id().path() + "/reagent");
    }

    public static Builder builder(String namespace, String path) {
        return new Builder(new DataKey(namespace, path));
    }

    public static final class Builder {
        private final DataKey id;
        private String recipeMap;
        private String displayNameKey;
        private MaterialProcessCardinality cardinality = MaterialProcessCardinality.MULTIPLE;

        private Builder(DataKey id) { this.id = id; }
        public Builder recipeMap(String value) { recipeMap = Objects.requireNonNull(value, "recipeMap"); return this; }
        public Builder displayNameKey(String value) { displayNameKey = Objects.requireNonNull(value, "displayNameKey"); return this; }
        public Builder cardinality(MaterialProcessCardinality value) { cardinality = Objects.requireNonNull(value, "cardinality"); return this; }

        public SpecialProcessMethod build() {
            return new SpecialProcessMethod(new MaterialProcessKey<>(id, SpecialProcessValue.class, cardinality),
                    recipeMap, displayNameKey);
        }
    }
}
