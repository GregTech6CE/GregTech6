package gregtech.engine.material;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.process.MaterialProcessKey;
import gregtech.api.material.process.MaterialProcessKeys;
import gregtech.api.material.process.MaterialTarget;
import gregtech.api.material.process.OreProcessingRule;
import java.util.List;

/** Runtime reads from the frozen material catalog and process registry. */
public final class PublishedMaterialFacts {
    private PublishedMaterialFacts() {}

    public static MaterialTarget target(GTMaterial material, MaterialProcessKey<MaterialTarget> key) {
        var canonical = material.resolve();
        return MaterialInfoRegistry.processes(new MaterialKey(canonical.getName()))
                .findSingle(key)
                .map(rule -> rule.value())
                .orElseGet(() -> new MaterialTarget(
                        new MaterialKey(canonical.getName()),
                        key.equals(MaterialProcessKeys.SMELTING) ? 0 : GTValues.U));
    }

    public static OreProcessingRule ore(GTMaterial material) {
        return MaterialInfoRegistry.processes(new MaterialKey(material.resolve().getName()))
                .findSingle(MaterialProcessKeys.ORE_PROCESSING)
                .map(rule -> rule.value())
                .orElseGet(() -> new OreProcessingRule(List.of(), 1, 1));
    }
}
