package gregtech.api.material;

import gregtech.api.material.process.MaterialProcessKeys;
import gregtech.api.material.process.MaterialProcessRule;
import gregtech.api.material.process.MaterialTarget;
import java.util.Optional;

/** Ordinary material recycling and pulverization target queries. */
public final class PulverizationMaterialHelper {
    private PulverizationMaterialHelper() {}

    public static Optional<MaterialTarget> target(MaterialKey material) {
        return GregTechMaterials.find(material)
                .flatMap(definition -> definition.process(MaterialProcessKeys.PULVERIZING))
                .map(MaterialProcessRule::value)
                .filter(target -> target.amount() > 0);
    }

}
