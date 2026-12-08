package gregtech.engine.material;

import gregtech.api.material.*;
import gregtech.content.block.stone.StoneType;
import gregtech.content.material.Materials;
import gregtech.content.worldgen.OreSourceCatalog;

/** Derived material roles applied after addon form publication and before immutable views are captured. */
public final class MaterialRoleFlags {
    private MaterialRoleFlags() {}

    /** Final derived pass, after addon form publication and before immutable views are captured. */
    static void applyDerived() {
        OreSourceCatalog.flagOreMaterials();
        // Imported compound catalogs include natural rocks, notably all three granites.
        for (StoneType stone : StoneType.values()) {
            stone.material().put(MaterialProperty.STONE);
        }
        Materials.Granite.put(MaterialProperty.STONE);
    }
}
