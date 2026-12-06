package gregtech.content.recipe;

import gregtech.api.material.GTMaterial;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.MaterialFactKeys;
import gregtech.engine.addon.AddonMaterials;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.function.Predicate;

/** One ownership decision shared by the audited input producer and the general thermal producer. */
final class ThermalRecoveryOwnership {
    private ThermalRecoveryOwnership() {}

    static boolean auditedInputRowsOwn(MaterialPrefix prefix, GTMaterial material) {
        if (material == null || !material.isValid()) return false;
        material = material.resolve();
        if (AddonMaterials.owns(material)) return false;
        return SourceThermalInputRules.form(prefix) != null || reviewedSpecialOwner(prefix, material);
    }

    static boolean reviewedSpecialOwner(MaterialPrefix prefix, GTMaterial material) {
        return reviewedSpecialOwner(
                prefix,
                material,
                GTMaterialRegistry::isCoreMaterial,
                resolved -> MaterialFactKeys.value(resolved, MaterialFactKeys.SOURCE_GENERATED_FLUID)
                        .map(rules -> rules.rules().stream().anyMatch(rule -> rule.wholeDustMetal()))
                        .orElse(false));
    }

    static boolean reviewedSpecialOwner(
            MaterialPrefix prefix,
            GTMaterial material,
            Predicate<GTMaterial> isCoreMaterial,
            Predicate<GTMaterial> wholeDustMetal) {
        if (material == null || !material.isValid()) return false;
        material = material.resolve();
        if (!isCoreMaterial.test(material)) return false;
        return wholeDustMetal.test(material)
                && (prefix == MaterialPrefix.dustSmall
                        || prefix == MaterialPrefix.dustTiny
                        || prefix == MaterialPrefix.dustDiv72);
    }
}
