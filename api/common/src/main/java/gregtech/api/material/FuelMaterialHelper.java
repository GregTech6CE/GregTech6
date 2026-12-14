package gregtech.api.material;

import gregtech.api.material.process.FuelRule;
import gregtech.api.material.process.MaterialProcessKeys;
import gregtech.api.material.process.MaterialProcessRule;
import java.util.Optional;

/** Fuel value and residue queries. */
public final class FuelMaterialHelper {
    private FuelMaterialHelper() {}

    public static Optional<FuelRule> rule(MaterialKey material) {
        return GregTechMaterials.find(material)
                .flatMap(definition -> definition.process(MaterialProcessKeys.FUEL))
                .map(MaterialProcessRule::value);
    }

}
