package gregtech.content.recipe;

import gregtech.api.material.GTValues;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** GT6 purified crushed ore Centrifuge rules (Loader_Recipes_Ores 464-470). */
public final class SourcePurifiedCentrifugePlan {
    private SourcePurifiedCentrifugePlan() {}

    private static final long SOURCE_U72 = GTValues.U / 72;
    public static final int AMBIENT_K = 293;
    public static final long POWER = 16L;
    public static final List<Long> CHANCES = List.of(10000L, 1000L, 1000L, 1000L);

    public static boolean eligible(
            boolean valid,
            boolean antimatter,
            boolean bedrock,
            boolean hasDust,
            boolean hasWholePurified,
            boolean hasTinyPurified) {
        return valid && !antimatter && !bedrock && hasDust && hasWholePurified && hasTinyPurified;
    }

    /** First 3 byproducts, padded with {@code self}. */
    public static <M> List<M> byproducts(M self, List<M> ordered) {
        Objects.requireNonNull(self);
        Objects.requireNonNull(ordered);
        var result = new ArrayList<M>(3);
        for (int index = 0; index < 3; index++) result.add(index < ordered.size() ? ordered.get(index) : self);
        return List.copyOf(result);
    }

    public static long duration(int scale, int toolQuality) {
        int clamped = Math.max(0, Math.min(15, toolQuality));
        return scale * 16L * (clamped + 1L);
    }

    /** Rounds {@code (U/72) * referenceMb / referenceUnits} up to whole millibuckets. */
    public static int tinyFluid(long referenceUnits, long referenceMb) {
        if (referenceUnits <= 0 || referenceMb <= 0) return 0;
        BigInteger[] ratio = BigInteger.valueOf(SOURCE_U72)
                .multiply(BigInteger.valueOf(referenceMb))
                .divideAndRemainder(BigInteger.valueOf(referenceUnits));
        BigInteger rounded = ratio[0].add(ratio[1].signum() == 0 ? BigInteger.ZERO : BigInteger.ONE);
        if (rounded.compareTo(BigInteger.valueOf(Integer.MAX_VALUE)) > 0) return 0;
        return rounded.intValue();
    }
}
