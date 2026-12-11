package gregtech.content.recipe;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.content.data.MaterialPrefix;
import gregtech.engine.material.MaterialInfoRegistry;
import gregtech.engine.material.MaterialProcessingFlag;
import gregtech.engine.prefix.BlockMaterialPrefix;
import java.util.List;

/** Generic Cutter handlers at GT6 3703e403, Loader_Recipes_Handlers–652. */
public final class SourceCutterRules {
    private SourceCutterRules() {}

    public record Rule(
            MaterialPrefix input,
            BlockMaterialPrefix blockInput,
            MaterialPrefix output,
            int outputCount,
            int baseTicks,
            long eut) {
        public long inputUnits() {
            return input != null ? input.getMaterialWeight() : blockInput.getMaterialWeight();
        }
    }

    public record Coolant(String field, int multiplier) {}

    public record Decision(boolean allowed, long ticks, int fluidAmount) {}

    // Spectral dew is retired. The water entry stands for every water, distilled water included, at the
    // plain-water multiplier; the adapter binds it to the shared water input group.
    private static final List<Coolant> COOLANTS =
            List.of(new Coolant("minecraft:water", 4), new Coolant("Lubricant", 1));

    public static List<Coolant> sourceCoolants() {
        return COOLANTS;
    }

    private static final class Rows {
        static final List<Rule> ALL = List.of(
                new Rule(MaterialPrefix.stickLong, null, MaterialPrefix.stick, 2, 16, 32),
                new Rule(MaterialPrefix.stick, null, MaterialPrefix.bolt, 4, 48, 32),
                new Rule(MaterialPrefix.plate, null, MaterialPrefix.plateTiny, 8, 64, 32),
                new Rule(MaterialPrefix.plateGem, null, MaterialPrefix.plateGemTiny, 8, 64, 32),
                new Rule(MaterialPrefix.gemChipped, null, MaterialPrefix.plateGemTiny, 2, 16, 32),
                new Rule(MaterialPrefix.gemFlawed, null, MaterialPrefix.plateGemTiny, 4, 32, 32),
                new Rule(MaterialPrefix.gem, null, MaterialPrefix.plateGem, 1, 16, 96),
                new Rule(MaterialPrefix.gemFlawless, null, MaterialPrefix.plateGem, 2, 16, 96),
                new Rule(MaterialPrefix.gemExquisite, null, MaterialPrefix.plateGem, 4, 48, 96),
                new Rule(MaterialPrefix.gemLegendary, null, MaterialPrefix.plateGem, 8, 112, 96),
                new Rule(MaterialPrefix.bouleGt, null, MaterialPrefix.plateGem, 4, 48, 32),
                new Rule(MaterialPrefix.ingotDouble, null, MaterialPrefix.ingot, 2, 16, 32),
                new Rule(MaterialPrefix.ingotTriple, null, MaterialPrefix.ingot, 3, 32, 32),
                new Rule(MaterialPrefix.ingotQuadruple, null, MaterialPrefix.ingot, 4, 48, 32),
                new Rule(MaterialPrefix.ingotQuintuple, null, MaterialPrefix.ingot, 5, 64, 32),
                new Rule(MaterialPrefix.plateDouble, null, MaterialPrefix.plate, 2, 16, 32),
                new Rule(MaterialPrefix.plateTriple, null, MaterialPrefix.plate, 3, 32, 32),
                new Rule(MaterialPrefix.plateQuadruple, null, MaterialPrefix.plate, 4, 48, 32),
                new Rule(MaterialPrefix.plateQuintuple, null, MaterialPrefix.plate, 5, 64, 32),
                new Rule(null, BlockMaterialPrefix.blockSolid, MaterialPrefix.plate, 8, 112, 32));
    }

    public static List<Rule> rules() {
        return Rows.ALL;
    }

    /** Native adapter must still require real input/output holders and an available coolant binding. */
    public static Decision evaluate(GTMaterial material, Rule rule, Coolant coolant) {
        if (material == null) return new Decision(false, 0, 0);
        GTMaterial resolved = material.resolve();
        if (!resolved.isValid() || resolved.has(MaterialProperty.ANTIMATTER)) return new Decision(false, 0, 0);
        boolean coated = MaterialInfoRegistry.hasProcessingFlag(resolved, MaterialProcessingFlag.COATED);
        long ticks = (long) rule.baseTicks() * coolant.multiplier();
        long amount = ticks * ((long) resolved.getToolQuality() + 1);
        // FL.amount binds positive quantities to int. Invalid addon quality must not yield a free-fluid row.
        int fluid = (int) Math.max(0, Math.min(Integer.MAX_VALUE, amount));
        return new Decision(!coated && fluid > 0, ticks, fluid);
    }
}
