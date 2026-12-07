package gregtech.engine.recipe;

/** Thermal recycling arithmetic for material units, item mass, and melting duration. */
public final class SourceRecyclingMath {
    private SourceRecyclingMath() {}

    public record Result(long targetUnits, int millibuckets, long ticks) {}

    /** Single-component non-lava thermal conversion with integer mB/U. */
    public static Result singleLiquid(
            long inputUnits,
            long sourceUnit,
            long targetPerUnit,
            long liquidMbPerUnit,
            double inputDensity,
            long targetMelting,
            long liquidTemperature,
            long environmentTemperature) {
        if (inputUnits < 0
                || sourceUnit <= 0
                || targetPerUnit < 0
                || liquidMbPerUnit < 0
                || !Double.isFinite(inputDensity)
                || inputDensity < 0) throw new IllegalArgumentException("Invalid thermal arithmetic inputs");
        long target = unitsDown(inputUnits, sourceUnit, targetPerUnit);
        long mb = unitsDown(target, sourceUnit, liquidMbPerUnit);
        double weight = (inputDensity * 111.111111 * inputUnits) / sourceUnit;
        long ticks = (long)
                Math.max(16, (weight * (Math.max(targetMelting, liquidTemperature) - environmentTemperature)) / 1600);
        return new Result(target, Math.toIntExact(mb), ticks);
    }

    /** Multi-component thermal duration from total item mass and resolved output fluid. */
    public static long weightedTicks(
            double weight,
            long targetMelting,
            long actualFluidTemperature,
            long environmentTemperature,
            int millibuckets,
            boolean lava) {
        if (!Double.isFinite(weight)
                || weight < 0
                || targetMelting < 0
                || actualFluidTemperature < 0
                || environmentTemperature < 0
                || millibuckets <= 0) throw new IllegalArgumentException("Invalid thermal mass");
        long delta = Math.subtractExact(Math.max(targetMelting, actualFluidTemperature), environmentTemperature);
        double thermal = (weight * delta) / 1600;
        long lavaEnergy = Math.multiplyExact((long) millibuckets, 80L);
        long base = lava ? lavaEnergy / 16 + (lavaEnergy % 16 == 0 ? 0 : 1) : 16;
        double duration = Math.max(base, thermal);
        if (!Double.isFinite(thermal) || !Double.isFinite(duration) || duration >= 0x1.0p63)
            throw new ArithmeticException("Thermal duration exceeds supported long range");
        return (long) duration;
    }

    /** Converts input units to target units using exact ratio cancellation and floor division. */
    public static long targetUnits(long inputUnits, long sourceUnit, long targetPerUnit) {
        if (inputUnits < 0 || sourceUnit <= 0 || targetPerUnit < 0)
            throw new IllegalArgumentException("Invalid thermal amount");
        return unitsDown(inputUnits, sourceUnit, targetPerUnit);
    }

    /** Mass of one material portion: {@code density * 111.111111 * inputUnits / sourceUnit}. */
    public static double materialWeight(double density, long inputUnits, long sourceUnit) {
        if (!Double.isFinite(density) || density < 0 || inputUnits < 0 || sourceUnit <= 0)
            throw new IllegalArgumentException("Invalid thermal density");
        return (density * 111.111111 * inputUnits) / sourceUnit;
    }

    private static long unitsDown(long amount, long original, long target) {
        if (target == 0) return 0;
        if (original == target || original == 0) return amount;
        if (original % target == 0) {
            original /= target;
            target = 1;
        } else if (target % original == 0) {
            target /= original;
            original = 1;
        }
        return Math.max(0, Math.multiplyExact(amount, target) / original);
    }
}
