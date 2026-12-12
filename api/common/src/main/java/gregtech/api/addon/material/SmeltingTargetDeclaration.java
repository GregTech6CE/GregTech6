package gregtech.api.addon.material;

import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialKey;

/**
 * What an addon material becomes once a crucible reaches its melting point.
 * {@code amount} is GregTech units produced for each {@link GTValues#U} of input, the same unit as a
 * composition part. Pass {@link GTValues#U} for one to one. A fraction such as {@link GTValues#U4} is
 * allowed; the amount must be a positive multiple of {@link GTValues#U72}.
 * Declaring a target also marks the material as melting, so the crucible smelting page lists it.
 */
public record SmeltingTargetDeclaration(MaterialKey material, MaterialKey target, long amount) {
    public SmeltingTargetDeclaration(String material, String target, long amount) {
        this(new MaterialKey(material), new MaterialKey(target), amount);
    }

    public SmeltingTargetDeclaration {
        java.util.Objects.requireNonNull(material, "material");
        java.util.Objects.requireNonNull(target, "target");
        if (amount <= 0 || amount % GTValues.U72 != 0)
            throw new IllegalArgumentException("Smelting amount must be a positive multiple of U72"
                    + " (one ingot is GTValues.U; a tiny dust is GTValues.U9): " + material);
    }
}
