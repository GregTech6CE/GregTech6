package gregtech.compat.common.dynamic;

import java.util.function.LongSupplier;

/**
 * Shared 1-second cycling clock and overflow-safe index arithmetic used across EMI and JEI.
 *
 * <p>All single-slot candidate cycles, correlated multi-slot {@link CycleSpec} frames, and
 * shape-grouped vessel cycles derive their step indices from these helpers so both recipe viewers
 * stay phase-aligned and immune to negative seeds or long-running signed overflow.</p>
 */
public final class ViewerCycleClock {
    public static final long STEP_MILLIS = 1000L;
    public static final LongSupplier WALL_CLOCK_SECONDS = () -> Math.floorDiv(System.currentTimeMillis(), STEP_MILLIS);

    private ViewerCycleClock() {}

    /** Returns the current wall-clock step in whole seconds using {@link Math#floorDiv}. */
    public static long currentStep() {
        return WALL_CLOCK_SECONDS.getAsLong();
    }

    /** Computes a non-negative index in {@code [0, size)} for {@code step}, or {@code 0} when {@code size <= 1}. */
    public static int indexFor(long step, int size) {
        if (size <= 1) {
            return 0;
        }
        return (int) Math.floorMod(step, (long) size);
    }

    /**
     * Computes a deterministic non-negative index in {@code [0, size)} offset by unsigned
     * {@code seed} without signed overflow for arbitrary {@code long} steps or negative seeds.
     */
    public static int seededIndexFor(int seed, long step, int size) {
        if (size <= 1) {
            return 0;
        }
        long stepMod = Math.floorMod(step, (long) size);
        long seedMod = Math.floorMod(Integer.toUnsignedLong(seed), (long) size);
        return (int) ((seedMod + stepMod) % size);
    }

    /** Active group index for 2D round-robin cycling across {@code groupCount} groups. */
    public static int groupIndex(long step, int groupCount) {
        return indexFor(step, groupCount);
    }

    /** Round counter incremented once every full pass through {@code groupCount} groups. */
    public static long groupRound(long step, int groupCount) {
        if (groupCount <= 1) {
            return step;
        }
        return Math.floorDiv(step, (long) groupCount);
    }

    /** Active member index within a group of {@code memberCount} items during round-robin cycling. */
    public static int groupedMemberIndex(long step, int groupCount, int memberCount) {
        return indexFor(groupRound(step, groupCount), memberCount);
    }
}
