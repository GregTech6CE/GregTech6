package gregtech.api.material;

import gregtech.api.material.process.MaterialProcessKeys;
import gregtech.api.material.process.MaterialProcessRule;
import gregtech.api.material.process.OreProcessingRule;
import java.util.List;

/** Ore byproduct and multiplier queries. */
public final class OreProcessingMaterialHelper {
    private OreProcessingMaterialHelper() {}

    public static OreProcessingRule rule(MaterialKey material) {
        return GregTechMaterials.find(material)
                .flatMap(definition -> definition.process(MaterialProcessKeys.ORE_PROCESSING))
                .map(MaterialProcessRule::value)
                .orElseGet(() -> new OreProcessingRule(List.of(), 1, 1));
    }

}
