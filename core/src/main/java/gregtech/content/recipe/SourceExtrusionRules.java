package gregtech.content.recipe;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialProperty;
import gregtech.api.material.process.MaterialProcessKeys;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialInfoRegistry;
import gregtech.engine.material.MaterialProcessingFlag;
import gregtech.engine.material.PublishedMaterialFacts;
import java.util.Optional;

/** Native extrusion recipe rules backed by canonical material properties and forging targets. */
public final class SourceExtrusionRules {
    private SourceExtrusionRules() {}

    public static boolean simple(GTMaterial material) {
        return MaterialInfoRegistry.hasProcessingFlag(material, MaterialProcessingFlag.EXTRUDABLE_SIMPLE);
    }

    public static boolean extrudable(GTMaterial material) {
        if (material == null || !material.isValid()) return false;
        GTMaterial resolved = material.resolve();
        return resolved.isValid()
                && !resolved.has(MaterialProperty.ANTIMATTER)
                && (resolved.has(MaterialProperty.SMITHABLE) || simple(resolved));
    }

    public static Optional<GTMaterial> forgingTarget(GTMaterial material) {
        if (material == null || !material.isValid()) return Optional.empty();
        var target = PublishedMaterialFacts.target(material, MaterialProcessKeys.FORGING);
        if (target.amount() < GTValues.U) return Optional.empty();
        GTMaterial resolved = GTMaterialRegistry.get(target.material().name());
        return resolved != null && resolved.isValid() ? Optional.of(resolved.resolve()) : Optional.empty();
    }

    public static long[] amounts(long inputWeight, long outputWeight) {
        if (inputWeight <= 0 || outputWeight <= 0) return null;
        long input = outputWeight > inputWeight ? (outputWeight + inputWeight - 1) / inputWeight : 1;
        long output = outputWeight > inputWeight ? 1 : inputWeight / outputWeight;
        if (input > 64 || output < 1) return null;
        return new long[] {input, Math.min(128, output), output};
    }

    public static long normalTicks(GTMaterial input, GTMaterial output, long inputUnits) {
        double kilograms = input.getDensity() * 111.111111 * inputUnits / GTValues.U;
        return Math.max(16, 1 + (long) Math.abs((output.getMeltingPoint() - 293d) * kilograms / (75 * 96)));
    }

    public static long simpleTicks(long outputUnits) {
        return Math.max(1, (outputUnits * 64 + GTValues.U - 1) / GTValues.U);
    }
}
