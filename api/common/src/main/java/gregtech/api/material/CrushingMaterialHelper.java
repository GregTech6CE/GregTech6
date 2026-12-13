package gregtech.api.material;

import gregtech.api.material.process.MaterialProcessKeys;
import gregtech.api.material.process.MaterialProcessRule;
import gregtech.api.material.process.MaterialTarget;
import java.util.Optional;

/** Crushing target queries. */
public final class CrushingMaterialHelper {
    private CrushingMaterialHelper() {}

    public static Optional<MaterialTarget> target(MaterialKey material) {
        return GregTechMaterials.find(material)
                .flatMap(definition -> definition.process(MaterialProcessKeys.CRUSHING))
                .map(MaterialProcessRule::value)
                .filter(target -> target.amount() > 0);
    }

}
