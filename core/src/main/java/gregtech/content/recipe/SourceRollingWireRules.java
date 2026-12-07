package gregtech.content.recipe;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialProperty;
import gregtech.content.data.MaterialPrefix;
import gregtech.engine.material.MaterialInfoRegistry;
import gregtech.engine.material.MaterialProcessingFlag;
import gregtech.engine.prefix.BlockMaterialPrefix;
import java.math.BigInteger;
import java.util.List;

/** RollingMill and Wiremill pairs from GT6's {@code Loader_Recipes_Handlers}. */
public final class SourceRollingWireRules {
    private SourceRollingWireRules() {}

    public static final long EU_PER_TICK = 16;

    public enum Machine {
        ROLLING_MILL,
        WIREMILL
    }

    public record Rule(
            Machine machine,
            MaterialPrefix input,
            BlockMaterialPrefix blockInput,
            MaterialPrefix output,
            int outputCount,
            int easyTicks,
            int multiplier) {
        public long inputUnits() {
            return input == null ? blockInput.getMaterialWeight() : input.getMaterialWeight();
        }
    }

    public record Decision(boolean allowed, long ticks) {}

    private static final class Rows {
        static final List<Rule> ALL = List.of(
                new Rule(Machine.ROLLING_MILL, MaterialPrefix.nugget, null, MaterialPrefix.plateTiny, 1, 1, 256),
                new Rule(Machine.ROLLING_MILL, MaterialPrefix.ingot, null, MaterialPrefix.plate, 1, 16, 256),
                new Rule(
                        Machine.ROLLING_MILL, MaterialPrefix.ingotDouble, null, MaterialPrefix.plateDouble, 1, 32, 256),
                new Rule(
                        Machine.ROLLING_MILL, MaterialPrefix.ingotTriple, null, MaterialPrefix.plateTriple, 1, 48, 256),
                new Rule(
                        Machine.ROLLING_MILL,
                        MaterialPrefix.ingotQuadruple,
                        null,
                        MaterialPrefix.plateQuadruple,
                        1,
                        64,
                        256),
                new Rule(
                        Machine.ROLLING_MILL,
                        MaterialPrefix.ingotQuintuple,
                        null,
                        MaterialPrefix.plateQuintuple,
                        1,
                        80,
                        256),
                new Rule(Machine.ROLLING_MILL, MaterialPrefix.plateCurved, null, MaterialPrefix.plate, 1, 16, 256),
                new Rule(Machine.WIREMILL, MaterialPrefix.stick, null, MaterialPrefix.wireFine, 4, 8, 128),
                new Rule(Machine.WIREMILL, MaterialPrefix.stickLong, null, MaterialPrefix.wireFine, 8, 16, 128),
                new Rule(
                        Machine.ROLLING_MILL,
                        null,
                        BlockMaterialPrefix.blockSolid,
                        MaterialPrefix.plateDense,
                        1,
                        144,
                        256));
    }

    public static List<Rule> rules() {
        return Rows.ALL;
    }

    private static boolean easy(GTMaterial resolved) {
        return MaterialInfoRegistry.hasProcessingFlag(resolved, MaterialProcessingFlag.FURNACE)
                || MaterialInfoRegistry.hasProcessingFlag(resolved, MaterialProcessingFlag.SOFT);
    }

    public static Decision evaluate(GTMaterial material, Rule rule) {
        if (material == null) return new Decision(false, 0);
        GTMaterial resolved = material.resolve();
        if (!resolved.isValid()
                || resolved.has(MaterialProperty.ANTIMATTER)
                || !resolved.has(MaterialProperty.SMITHABLE)
                || MaterialInfoRegistry.hasProcessingFlag(resolved, MaterialProcessingFlag.COATED)) {
            return new Decision(false, 0);
        }
        long ticks = easy(resolved)
                ? rule.easyTicks()
                : hardTicks(
                        rule.inputUnits(),
                        rule.output().getMaterialWeight() * rule.outputCount(),
                        rule.multiplier(),
                        resolved.getToolQuality());
        return new Decision(true, ticks);
    }

    /** Physical wire admission and duration for both electric and signal wires. */
    public static Decision physicalWire(GTMaterial material) {
        if (material == null) return new Decision(false, 0);
        GTMaterial resolved = material.resolve();
        if (!resolved.isValid()
                || resolved.has(MaterialProperty.ANTIMATTER)
                || !resolved.has(MaterialProperty.SMITHABLE)
                || MaterialInfoRegistry.hasProcessingFlag(resolved, MaterialProcessingFlag.COATED)) {
            return new Decision(false, 0);
        }
        long ticks = easy(resolved) ? 16 : hardTicks(GTValues.U, GTValues.U, 128, resolved.getToolQuality());
        return new Decision(true, ticks);
    }

    public static long hardTicks(long inputUnits, long outputUnits, int multiplier, int quality) {
        BigInteger numerator = BigInteger.valueOf(inputUnits)
                .max(BigInteger.valueOf(outputUnits))
                .multiply(BigInteger.valueOf(multiplier))
                .multiply(BigInteger.valueOf((long) quality + 1));
        BigInteger unit = BigInteger.valueOf(GTValues.U);
        return numerator
                .add(unit.subtract(BigInteger.ONE))
                .divide(unit)
                .max(BigInteger.ONE)
                .min(BigInteger.valueOf(Long.MAX_VALUE))
                .longValue();
    }
}
