package gregtech.api.material.group;

import gregtech.api.material.DataKey;

/** Substitution-group key, deliberately distinct from classification and real material keys. */
public record MaterialGroupKey(DataKey id) {
    public MaterialGroupKey { java.util.Objects.requireNonNull(id, "id"); }
}
