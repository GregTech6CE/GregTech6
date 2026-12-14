package gregtech.api.material.group;

import gregtech.api.material.MaterialKey;

/** Immutable group membership; membership alone does not authorize substitution in any process. */
public record MaterialGroup(MaterialGroupKey key, String displayName, java.util.Set<MaterialKey> members) {
    public MaterialGroup {
        java.util.Objects.requireNonNull(key);
        java.util.Objects.requireNonNull(displayName);
        members = java.util.Set.copyOf(members);
    }
}
