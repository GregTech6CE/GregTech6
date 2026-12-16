package gregtech.engine.machine.crucible;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.content.data.generated.MaterialForms;

/** Platform-free temperature/admission rules from saltnya's actual mold. */
public final class MoldCastingRules {
    private MoldCastingRules() {}

    public static long cool(long temperature, long environment) {
        if (temperature > environment)
            return Math.max(environment, temperature - Math.min(5, temperature - environment));
        if (temperature < environment)
            return Math.min(environment, temperature + Math.min(5, environment - temperature));
        return temperature;
    }

    /** Withdraw one complete casting charge, retaining every unused unit. */
    public static long castingAmount(long available, long required) {
        return required > 0 && available >= required ? required : 0;
    }

    /**
     * Reject gases and ambient non-melting liquids (such as rainwater) from casting molds while
     * preserving molten metals, glass, plastics, lava, molten salts, and cold-castable liquid
     * metals like mercury.
     */
    public static boolean canCast(GTMaterial material) {
        if (material == null) return false;
        GTMaterial resolved = material.resolve();
        if (!isCastablePhase(resolved)) return false;
        GTMaterial molten = resolved.getTargetSmeltingMaterial();
        if (molten != null && molten.resolve() != resolved) {
            return isCastablePhase(molten.resolve());
        }
        return true;
    }

    private static boolean isCastablePhase(GTMaterial material) {
        if (!material.isValid() || material.has(MaterialProperty.HIDDEN) || material.has(MaterialProperty.GAS)) {
            return false;
        }
        if (!material.has(MaterialProperty.LIQUID)) return true;
        return material.has(MaterialProperty.MELTING)
                || material.has(MaterialProperty.MOLTEN)
                || MaterialForms.has(material, "MOLTEN");
    }

    public static long acceptedAmount(
            GTMaterial material, long offered, long required, boolean acidProof, boolean occupied) {
        if (!canCast(material) || occupied || required <= 0 || offered < required) return 0;
        if (!acidProof && material.resolve().has(MaterialProperty.ACID)) return 0;
        return required;
    }

    /** Original GT6 mold boiling check: vaporize content above a positive boiling point. */
    public static boolean shouldVaporize(GTMaterial material, long amount, long temperature) {
        if (material == null || amount <= 0) return false;
        GTMaterial resolved = material.resolve();
        if (!resolved.isValid()) return false;
        int boilingPoint = resolved.getBoilingPoint();
        return boilingPoint > 0 && temperature > boilingPoint;
    }

    /** Whether mold/basin content has cooled below its melting point. */
    public static boolean isSolidified(GTMaterial material, long amount, long temperature) {
        if (material == null || amount <= 0) return false;
        GTMaterial resolved = material.resolve();
        return resolved.isValid() && temperature < resolved.getMeltingPoint();
    }

    /** Breaking a mold only drops solidified, full-charge output; unsolidified liquid is discarded. */
    public static boolean canDropSolidContent(
            GTMaterial material, long amount, long required, long temperature, boolean solidified) {
        return solidified && required > 0 && amount >= required && isSolidified(material, amount, temperature);
    }
}
