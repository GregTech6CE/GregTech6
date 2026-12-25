package gregtech.engine.energy;

import java.math.BigInteger;

/**
 * Pure per-tick dispatch rules for the bipolar RU -> KU rotation engine.
 *
 * <p>A single connected shaft end receives up to 100 % of the engine's rated RU throughput without
 * exceeding {@code outputRate} per KU packet (protecting downstream tools such as the bronze
 * automatic hammer from overvoltage). When both shaft ends carry loads, output splits 50 % / 50 %.
 * The host block entity still drains {@code ruBuffer} every tick per GT6 {@code WASTE_ENERGY}
 * semantics; fuel savings come from sensor + redstone source control rather than silent backpressure.
 */
public final class RotationEngineDispatch {
    private RotationEngineDispatch() {}

    public record Plan(long size, long positivePackets, long negativePackets) {
        public static final Plan NONE = new Plan(0, 0, 0);

        public boolean hasEmission() {
            return size > 0 && (positivePackets > 0 || negativePackets > 0);
        }
    }

    /** Whether {@code ruBuffer} is sufficient to drive the rotation shaft this tick. */
    public static boolean canRun(long ruBuffer, long inputRate, long outputRate) {
        return availableKu(ruBuffer, inputRate, outputRate) >= Math.max(1L, outputRate / 2);
    }

    public static Plan plan(
            long ruBuffer, long inputRate, long outputRate, boolean positiveConnected, boolean negativeConnected) {
        if ((!positiveConnected && !negativeConnected) || ruBuffer <= 0 || inputRate <= 0 || outputRate <= 0) {
            return Plan.NONE;
        }
        long minSize = Math.max(1L, outputRate / 2);
        long availableKu = availableKu(ruBuffer, inputRate, outputRate);

        if (positiveConnected && negativeConnected) {
            long size = Math.min(outputRate, availableKu / 2);
            return size >= minSize ? new Plan(size, 1, 1) : Plan.NONE;
        }
        if (availableKu < minSize) {
            return Plan.NONE;
        }
        long size = Math.min(outputRate, availableKu);
        long packets = availableKu >= outputRate * 2 ? 2L : 1L;
        return positiveConnected ? new Plan(size, packets, 0) : new Plan(size, 0, packets);
    }

    private static long availableKu(long ruBuffer, long inputRate, long outputRate) {
        if (ruBuffer <= 0 || inputRate <= 0 || outputRate <= 0) {
            return 0;
        }
        BigInteger twoOutput = BigInteger.valueOf(outputRate).multiply(BigInteger.TWO);
        return BigInteger.valueOf(ruBuffer)
                .multiply(twoOutput)
                .divide(BigInteger.valueOf(inputRate))
                .min(twoOutput)
                .longValue();
    }
}
