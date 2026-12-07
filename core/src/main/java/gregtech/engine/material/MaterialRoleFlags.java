package gregtech.engine.material;

import gregtech.api.material.*;
import gregtech.content.block.stone.StoneType;
import gregtech.content.worldgen.OreSourceCatalog;

/** Derived material roles applied after addon form publication and before immutable views are captured. */
public final class MaterialRoleFlags {
    private MaterialRoleFlags() {}

    /** Final derived pass, after addon form publication and before immutable views are captured. */
    static void applyDerived() {
        OreSourceCatalog.flagOreMaterials();
        // GT6's stone()/stonecent() factories grant STONE and BRITTLE to every rock material.
        // Imported compound catalogs include natural rocks, notably both granites.
        for (StoneType stone : StoneType.values()) {
            stone.material().put(MaterialProperty.STONE);
            MaterialInfoRegistry.addProcessingFlag(stone.material(), MaterialProcessingFlag.BRITTLE);
        }
    }
}
