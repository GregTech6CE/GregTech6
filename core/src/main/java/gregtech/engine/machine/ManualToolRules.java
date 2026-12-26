package gregtech.engine.machine;

import gregtech.api.material.GTMaterial;
import gregtech.engine.tool.ToolDefinition;

/** Manual tool durability and click costs in GT6 units, without stack APIs. */
public final class ManualToolRules {

    private ManualToolRules() {}

    public static int maximumDurability(GTMaterial material, ToolDefinition type) {
        long base = material.getToolDurability();
        // A zero-durability striker is single-use; early stone tools such as Bluestone still use the fallback.
        if (base <= 0 && type != ToolDefinition.FLINT_AND_TINDER) base = 64;
        long maximum = Math.round(base * 100L * type.durabilityMultiplier());
        return (int) Math.max(1L, Math.min(Integer.MAX_VALUE, maximum));
    }

    public static int clickDamage(long gt6Return) {
        return (int) Math.ceil(gt6Return * 100.0D / 10000.0D);
    }
}
