package gregtech.api.material;

import gregtech.api.material.process.MaterialProcessKeys;
import gregtech.api.material.process.MaterialProcessRule;
import gregtech.api.material.process.MaterialTarget;
import java.util.Optional;

/** Smelting queries for callers that must not depend on the legacy GTMaterial field layout. */
public final class SmeltingMaterialHelper {
    private SmeltingMaterialHelper() {}

    public static Optional<MaterialTarget> target(MaterialKey material) {
        return GregTechMaterials.find(material)
                .flatMap(definition -> definition.process(MaterialProcessKeys.SMELTING))
                .map(MaterialProcessRule::value)
                .filter(target -> target.amount() > 0);
    }

    public static boolean isMaterialSmeltable(MaterialKey material) {
        return target(material).isPresent();
    }

}
