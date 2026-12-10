package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.engine.material.ItemMaterialForm;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link WireRecipePatterns} and wire rules in {@link OriginalFormConversions}. */
class WireRecipePatternsTest {
    private static final Set<Integer> ALL_SIZES =
            IntStream.rangeClosed(1, 16).boxed().collect(Collectors.toUnmodifiableSet());

    @Test
    void splitSamplesCoverTwoThroughSixteenSequentially() {
        var splits = WireRecipePatterns.splitSamples();
        assertEquals(15, splits.size());
        for (int i = 0; i < splits.size(); i++) {
            int expected = i + 2;
            assertEquals(expected, splits.get(i).inputSize());
            assertEquals(expected, splits.get(i).outputCount());
        }
    }

    @Test
    void mergePartitionsSatisfyGridAndSumInvariantsForEverySize() {
        assertTrue(WireRecipePatterns.mergePartitionsForTarget(1).isEmpty());
        assertTrue(WireRecipePatterns.mergePartitionsForTarget(17).isEmpty());
        assertEquals(1, WireRecipePatterns.mergePartitionsForTarget(2).size());
        assertArrayEquals(
                new int[] {1, 1}, WireRecipePatterns.mergePartitionsForTarget(2).get(0));

        for (int target = 2; target <= 16; target++) {
            var partitions = WireRecipePatterns.mergePartitionsForTarget(target);
            assertFalse(partitions.isEmpty(), "expected partitions for target " + target);
            Set<String> unique = new HashSet<>();
            for (int[] parts : partitions) {
                assertTrue(parts.length >= 2 && parts.length <= Math.min(9, target));
                int sum = 0;
                for (int i = 0; i < parts.length; i++) {
                    assertTrue(parts[i] >= 1 && parts[i] < target);
                    if (i > 0) assertTrue(parts[i] >= parts[i - 1]);
                    sum += parts[i];
                }
                assertEquals(target, sum);
                assertTrue(unique.add(Arrays.toString(parts)), "duplicate partition for " + target);
            }
        }

        Set<String> eight = WireRecipePatterns.mergePartitionsForTarget(8).stream()
                .map(Arrays::toString)
                .collect(Collectors.toSet());
        assertTrue(eight.contains("[1, 7]"));
        assertTrue(eight.contains("[2, 3, 3]"));
        assertTrue(eight.contains("[1, 2, 2, 3]"));
        assertTrue(eight.contains("[4, 4]"));
    }

    @Test
    void mergeUseSamplingAlwaysStartsWithBaseAndSumsWithinSixteen() {
        Random random = new Random(42L);
        assertNull(WireRecipePatterns.sampleMergeUsing(16, ALL_SIZES, random));
        assertNull(WireRecipePatterns.sampleMergeUsing(0, ALL_SIZES, random));

        for (int base = 1; base <= 15; base++) {
            for (int trial = 0; trial < 30; trial++) {
                var sample = WireRecipePatterns.sampleMergeUsing(base, ALL_SIZES, random);
                assertNotNull(sample);
                assertEquals(base, sample.inputs()[0]);
                assertTrue(sample.inputs().length >= 2 && sample.inputs().length <= 9);
                assertTrue(sample.outputSize() > base && sample.outputSize() <= 16);
                assertEquals(sample.outputSize(), Arrays.stream(sample.inputs()).sum());
            }
        }

        var fifteen = WireRecipePatterns.sampleMergeUsing(15, ALL_SIZES, random);
        assertNotNull(fifteen);
        assertArrayEquals(new int[] {15, 1}, fifteen.inputs());
        assertEquals(16, fifteen.outputSize());
    }

    @Test
    void partialSizeFamiliesFilterOutMissingWireSizes() {
        Set<Integer> partial = Set.of(1, 2, 4);
        Random random = new Random(7L);

        Set<String> four = WireRecipePatterns.mergePartitionsForTarget(4, partial).stream()
                .map(Arrays::toString)
                .collect(Collectors.toSet());
        assertEquals(Set.of("[1, 1, 1, 1]", "[1, 1, 2]", "[2, 2]"), four);

        for (int trial = 0; trial < 20; trial++) {
            int[] parts = WireRecipePatterns.sampleMergeForTarget(4, partial, random);
            assertNotNull(parts);
            for (int size : parts) assertTrue(partial.contains(size));

            var useSample = WireRecipePatterns.sampleMergeUsing(2, partial, random);
            assertNotNull(useSample);
            assertEquals(4, useSample.outputSize());
            assertEquals(2, useSample.inputs()[0]);
            for (int size : useSample.inputs()) assertTrue(partial.contains(size));
        }

        assertNull(WireRecipePatterns.sampleMergeForTarget(3, Set.of(2, 3), random));
        assertNull(WireRecipePatterns.sampleMergeUsing(4, partial, random));
    }

    @Test
    void originalFormConversionsInterceptsDynamicBareWireRules() {
        var cu1 = new ItemMaterialForm("wireGt01", "Copper");
        var cu2 = new ItemMaterialForm("wireGt02", "Copper");
        var cu3 = new ItemMaterialForm("wireGt03", "Copper");
        var cu8 = new ItemMaterialForm("wireGt08", "Copper");
        var tin1 = new ItemMaterialForm("wireGt01", "Tin");

        assertTrue(OriginalFormConversions.canReplaceOutput(cu8, 4));
        assertTrue(OriginalFormConversions.canReplaceOutput(cu1, 1));
        assertFalse(OriginalFormConversions.canReplaceOutput(cu1, 2));
        assertFalse(OriginalFormConversions.canReplaceOutput(cu2, 1));

        // Arbitrary same-material merges and >1x -> 1x splits are replaced.
        assertTrue(OriginalFormConversions.replaces(List.of(cu1, cu2, cu2, cu3), 4, 1, true, false, cu8));
        assertTrue(OriginalFormConversions.replaces(List.of(cu8), 1, 1, true, false, cu1));

        // Non-1x splits, wrong sums, cross-material merges, and GT-owned recipes are not replaced.
        assertFalse(OriginalFormConversions.replaces(List.of(cu8), 1, 1, true, false, cu2));
        assertFalse(OriginalFormConversions.replaces(List.of(cu1, cu2), 2, 1, true, false, cu8));
        assertFalse(OriginalFormConversions.replaces(List.of(cu1, tin1), 2, 1, true, false, cu2));
        assertFalse(OriginalFormConversions.replaces(List.of(cu1, cu2), 2, 1, true, true, cu3));
    }
}
