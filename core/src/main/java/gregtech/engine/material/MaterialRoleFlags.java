package gregtech.engine.material;

import gregtech.api.material.*;
import gregtech.content.block.stone.StoneType;

/** Derived material roles applied after addon form publication and before immutable views are captured. */
public final class MaterialRoleFlags {
    private MaterialRoleFlags() {}

    /** Final derived pass, after addon form publication and before immutable views are captured. */
    static void applyDerived() {
        for (StoneType stone : StoneType.values()) {
            stone.material().put(MaterialProperty.STONE);
        }
    }
}
