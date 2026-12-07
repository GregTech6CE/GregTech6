package gregtech.content.recipe;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.content.material.MaterialFactKeys;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialInfoRegistry;
import gregtech.engine.material.MaterialProcessingFlag;
import java.util.ArrayList;
import java.util.List;

/**
 * Bounded source-policy adapter. Furnace permission is the source INPUT's FURNACE trait,
 * not its smelting target's permission, MELTING, BLACKLISTED_SMELTER or fluid phase.
 */
public final class OreSourcePolicy {
    private OreSourcePolicy() {}

    public static MaterialFactKeys.Decision furnaceDecision(GTMaterial material) {
        if (material == null || !material.isValid()) return MaterialFactKeys.Decision.UNKNOWN;
        var resolved = material.resolve();
        if (!resolved.isValid()) return MaterialFactKeys.Decision.UNKNOWN;
        if (MaterialInfoRegistry.hasProcessingFlag(resolved, MaterialProcessingFlag.FURNACE)) {
            return MaterialFactKeys.Decision.YES;
        }
        var reviewed = reviewedDecision(resolved, MaterialFactKeys.SOURCE_FURNACE);
        if (reviewed != MaterialFactKeys.Decision.UNKNOWN) {
            return reviewed;
        }
        // Core materials (excluding port-only Superconductor 9516) without FURNACE must stay NO
        // so reconciled MELTING flags do not emit phantom furnace smelting recipes.
        if (GTMaterialRegistry.isCoreMaterial(resolved) && resolved.getId() != 9516) {
            return MaterialFactKeys.Decision.NO;
        }
        return MaterialFactKeys.Decision.UNKNOWN;
    }

    public static boolean furnaceInput(GTMaterial material) {
        if (material == null || !material.isValid()) return false;
        var resolved = material.resolve();
        var decision = furnaceDecision(resolved);
        if (decision != MaterialFactKeys.Decision.UNKNOWN)
            return FurnaceSmeltingRules.reviewedAllows(decision, resolved.has(MaterialProperty.HIDDEN));
        // Preserve this caller's old bounded profile/MELTING compatibility behavior only for UNKNOWN.
        return resolved.has(MaterialProperty.MELTING);
    }
    /** Reviewed native inputs belong to the later source furnace listener, not legacy dust-first producers. */
    public static boolean usesReviewedFurnaceListener(GTMaterial material) {
        if (material == null || !material.isValid()) return false;
        var resolved = material.resolve();
        var decision = furnaceDecision(resolved);
        if (decision != MaterialFactKeys.Decision.UNKNOWN)
            return FurnaceSmeltingRules.reviewedAllows(decision, resolved.has(MaterialProperty.HIDDEN));
        // Do not reserve unknown inputs unless their pre-existing reviewed listener path already did.
        return false;
    }
    /** Loader_Recipes_Ores389-393: only opposite magnetic class, declaration order unchanged. */
    public static List<GTMaterial> magneticCandidates(GTMaterial material) {
        var out = new ArrayList<GTMaterial>();
        boolean magnetic = magneticClass(material);
        for (var byproduct : material.getByProducts())
            if (byproduct != null && byproduct.isValid() && magneticClass(byproduct) != magnetic) out.add(byproduct);
        return out;
    }
    /** Direct paired-source magnetic positives; omitted/addon identities retain legacy flags. */
    private static boolean magneticClass(GTMaterial material) {
        var m = material.resolve();
        return m.has(MaterialProperty.MAGNETIC);
    }

    private static MaterialFactKeys.Decision reviewedDecision(
            GTMaterial material, gregtech.api.addon.material.MaterialProcessKey<MaterialFactKeys.Decision> key) {
        return MaterialFactKeys.value(material, key).orElse(MaterialFactKeys.Decision.UNKNOWN);
    }
}
