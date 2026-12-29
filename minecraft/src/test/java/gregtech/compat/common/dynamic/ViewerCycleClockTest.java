package gregtech.compat.common.dynamic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.Test;

final class ViewerCycleClockTest {
    @Test
    void indexForHandlesEdgeSizesAndNegativeSteps() {
        assertEquals(0, ViewerCycleClock.indexFor(0L, 0));
        assertEquals(0, ViewerCycleClock.indexFor(42L, 1));
        assertEquals(0, ViewerCycleClock.indexFor(-5L, 1));
        assertEquals(0, ViewerCycleClock.indexFor(0L, 4));
        assertEquals(3, ViewerCycleClock.indexFor(3L, 4));
        assertEquals(0, ViewerCycleClock.indexFor(4L, 4));
        assertEquals(3, ViewerCycleClock.indexFor(-1L, 4));
        assertEquals(2, ViewerCycleClock.indexFor(-6L, 4));
    }

    @Test
    void seededIndexForMatchesCycleSpecAndNeverOverflows() {
        var fixed = new CycleSpec.FixedCount(5);
        int[] seeds = {0, 1, -1, Integer.MIN_VALUE, Integer.MAX_VALUE, -123456789};
        long[] steps = {0L, 1L, -1L, Long.MAX_VALUE - 2L, Long.MAX_VALUE, Long.MIN_VALUE + 1L};

        for (int seed : seeds) {
            for (long step : steps) {
                int idx = ViewerCycleClock.seededIndexFor(seed, step, 5);
                assertTrue(idx >= 0 && idx < 5, "Index out of bounds for seed=" + seed + ", step=" + step);
                assertEquals(idx, fixed.frameIndex(seed, step));
            }
            // Consecutive steps always advance modulo size.
            int first = ViewerCycleClock.seededIndexFor(seed, 100L, 5);
            for (int delta = 1; delta < 5; delta++) {
                assertEquals((first + delta) % 5, ViewerCycleClock.seededIndexFor(seed, 100L + delta, 5));
            }
        }
        assertThrows(IllegalArgumentException.class, () -> new CycleSpec.FixedCount(-1));
    }

    @Test
    void groupedRoundRobinAdvancesAcrossGroupsThenWithinGroups() {
        // 3 groups; steps 0..2 hit round 0 across groups 0..2, steps 3..5 hit round 1, etc.
        assertEquals(0, ViewerCycleClock.groupIndex(0L, 3));
        assertEquals(0L, ViewerCycleClock.groupRound(0L, 3));
        assertEquals(1, ViewerCycleClock.groupIndex(1L, 3));
        assertEquals(0L, ViewerCycleClock.groupRound(1L, 3));
        assertEquals(2, ViewerCycleClock.groupIndex(2L, 3));
        assertEquals(0L, ViewerCycleClock.groupRound(2L, 3));

        assertEquals(0, ViewerCycleClock.groupIndex(3L, 3));
        assertEquals(1L, ViewerCycleClock.groupRound(3L, 3));
        assertEquals(1, ViewerCycleClock.groupedMemberIndex(3L, 3, 2));
        assertEquals(0, ViewerCycleClock.groupedMemberIndex(6L, 3, 2));

        // Negative steps remain non-negative via floorDiv/floorMod.
        assertEquals(2, ViewerCycleClock.groupIndex(-1L, 3));
        assertEquals(-1L, ViewerCycleClock.groupRound(-1L, 3));
        assertEquals(1, ViewerCycleClock.groupedMemberIndex(-1L, 3, 2));

        // CorrelatedFrames delegates to the exact same seededIndexFor formula.
        var emptyFrames = new CycleSpec.CorrelatedFrames(List.of(
                new CycleSpec.CorrelatedFrames.Frame(List.of(), ItemStack.EMPTY),
                new CycleSpec.CorrelatedFrames.Frame(List.of(), ItemStack.EMPTY),
                new CycleSpec.CorrelatedFrames.Frame(List.of(), ItemStack.EMPTY)));
        assertEquals(ViewerCycleClock.seededIndexFor(-77, 17L, 3), emptyFrames.frameIndex(-77, 17L));
    }
}
