package gregtech.api.addon.material;

import gregtech.api.material.MaterialKey;

/**
 * Removes the crucible smelting target of a material, including a built-in one.
 * Applied after every addon's {@link SmeltingTargetDeclaration}s. The material keeps its
 * identity in the crucible instead of turning into another material once it melts.
 */
public record SmeltingTargetRemoval(MaterialKey material) {
    public SmeltingTargetRemoval(String material) {
        this(new MaterialKey(material));
    }

    public SmeltingTargetRemoval {
        java.util.Objects.requireNonNull(material, "material");
    }
}
