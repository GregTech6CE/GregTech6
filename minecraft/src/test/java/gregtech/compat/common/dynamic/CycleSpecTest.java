package gregtech.compat.common.dynamic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class CycleSpecTest {
    @BeforeAll
    static void init() {
        DynamicTestBootstrap.ensureBootstrapped();
    }

    private static CycleSpec.CorrelatedFrames sampleCycle(CycleSpec.Mode mode) {
        return new CycleSpec.CorrelatedFrames(
                mode,
                List.of(
                        new CycleSpec.CorrelatedFrames.Frame(
                                List.of(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.STICK)),
                                new ItemStack(Items.IRON_SWORD)),
                        new CycleSpec.CorrelatedFrames.Frame(
                                List.of(new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.STICK)),
                                new ItemStack(Items.GOLDEN_SWORD)),
                        new CycleSpec.CorrelatedFrames.Frame(
                                List.of(new ItemStack(Items.DIAMOND), new ItemStack(Items.STICK)),
                                new ItemStack(Items.DIAMOND_SWORD))));
    }

    @Test
    void sequentialModeAdvancesInOrderAndIgnoresSeed() {
        var cycle = sampleCycle(CycleSpec.Mode.SEQUENTIAL);
        assertEquals(3, cycle.frameCount());
        assertEquals(2, cycle.slotCount());

        assertEquals(0, cycle.frameIndex(0, 0));
        assertEquals(1, cycle.frameIndex(99, 1));
        assertEquals(2, cycle.frameIndex(-42, 2));
        assertEquals(0, cycle.frameIndex(Integer.MIN_VALUE, 3));
        assertEquals(2, cycle.frameIndex(0, -1));

        var frame = cycle.frame(12345, 4);
        assertTrue(frame.inputAt(0).is(Items.GOLD_INGOT));
        assertTrue(frame.output().is(Items.GOLDEN_SWORD));
    }

    @Test
    void rotatingModeIsDeterministicAndSafeForNegativeSeedsAndExtremeSteps() {
        var cycle = sampleCycle(CycleSpec.Mode.ROTATING);

        int seed = -123456789;
        int start = cycle.frameIndex(seed, 0);
        assertEquals(start, cycle.frameIndex(seed, 0));
        assertEquals((start + 1) % 3, cycle.frameIndex(seed, 1));
        assertEquals((start + 2) % 3, cycle.frameIndex(seed, 2));
        assertEquals(start, cycle.frameIndex(seed, 3));

        int minSeedStart = cycle.frameIndex(Integer.MIN_VALUE, 0);
        assertTrue(minSeedStart >= 0 && minSeedStart < 3);
        assertEquals((minSeedStart + 1) % 3, cycle.frameIndex(Integer.MIN_VALUE, 1));

        int maxStepIdx = cycle.frameIndex(Integer.MIN_VALUE, Long.MAX_VALUE);
        int minStepIdx = cycle.frameIndex(-1, Long.MIN_VALUE);
        assertTrue(maxStepIdx >= 0 && maxStepIdx < 3);
        assertTrue(minStepIdx >= 0 && minStepIdx < 3);
    }

    @Test
    void singleAndEmptyFrameCyclesAndArityMismatchAreHandledSafely() {
        var single = new CycleSpec.CorrelatedFrames(
                CycleSpec.Mode.ROTATING,
                List.of(new CycleSpec.CorrelatedFrames.Frame(
                        List.of(new ItemStack(Items.IRON_INGOT)), new ItemStack(Items.IRON_NUGGET))));
        assertEquals(0, single.frameIndex(-999, 777));

        var empty = new CycleSpec.CorrelatedFrames(CycleSpec.Mode.SEQUENTIAL, List.of());
        assertEquals(0, empty.frameCount());
        assertEquals(0, empty.slotCount());
        assertEquals(0, empty.frameIndex(10, 5));
        assertThrows(IllegalStateException.class, () -> empty.frame(0, 0));

        assertThrows(
                IllegalArgumentException.class,
                () -> new CycleSpec.CorrelatedFrames(
                        CycleSpec.Mode.SEQUENTIAL,
                        List.of(
                                new CycleSpec.CorrelatedFrames.Frame(
                                        List.of(new ItemStack(Items.IRON_INGOT)), new ItemStack(Items.IRON_NUGGET)),
                                new CycleSpec.CorrelatedFrames.Frame(
                                        List.of(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.STICK)),
                                        new ItemStack(Items.IRON_SWORD)))));
    }
}
