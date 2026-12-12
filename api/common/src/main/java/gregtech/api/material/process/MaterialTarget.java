package gregtech.api.material.process;

import gregtech.api.material.MaterialKey;

/** A material target and amount in GregTech material units. */
public record MaterialTarget(MaterialKey material, long amount) {
    public MaterialTarget {
        java.util.Objects.requireNonNull(material, "material");
        if (amount < 0) throw new IllegalArgumentException("Negative material target amount");
    }
}
