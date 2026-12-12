package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link WireRecipePatterns}. */
class WireRecipePatternsTest {
    private static final Set<Integer> ALL_SIZES =
            IntStream.rangeClosed(1, 16).boxed().collect(Collectors.toUnmodifiableSet());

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
    void mergeUseCandidatesAndSamplingSatisfyBaseAndSumInvariants() {
        assertTrue(WireRecipePatterns.mergeSamplesUsingByTarget(16, ALL_SIZES).isEmpty());
        assertTrue(WireRecipePatterns.mergeSamplesUsingByTarget(0, ALL_SIZES).isEmpty());

        for (int base = 1; base <= 15; base++) {
            var byTarget = WireRecipePatterns.mergeSamplesUsingByTarget(base, ALL_SIZES);
            assertFalse(byTarget.isEmpty(), "expected merge targets for base " + base);
            for (var bucket : byTarget) {
                assertFalse(bucket.isEmpty());
                for (var sample : bucket) {
                    assertEquals(base, sample.inputs()[0]);
                    assertTrue(sample.inputs().length >= 2 && sample.inputs().length <= 9);
                    assertTrue(sample.outputSize() > base && sample.outputSize() <= 16);
                    assertEquals(
                            sample.outputSize(), Arrays.stream(sample.inputs()).sum());
                }
            }
        }

        Random random = new Random(42L);
        assertNull(WireRecipePatterns.sampleMergeUsing(16, ALL_SIZES, random));
        assertNull(WireRecipePatterns.sampleMergeUsing(0, ALL_SIZES, random));

        var fifteen = WireRecipePatterns.sampleMergeUsing(15, ALL_SIZES, random);
        assertNotNull(fifteen);
        assertArrayEquals(new int[] {15, 1}, fifteen.inputs());
        assertEquals(16, fifteen.outputSize());

        int[] eightSample = WireRecipePatterns.sampleMergeForTarget(8, ALL_SIZES, random);
        assertNotNull(eightSample);
        assertEquals(8, Arrays.stream(eightSample).sum());
    }

    @Test
    void partialSizeFamiliesFilterOutMissingWireSizes() {
        Set<Integer> partial = Set.of(1, 2, 4);
        Set<String> four = WireRecipePatterns.mergePartitionsForTarget(4, partial).stream()
                .map(Arrays::toString)
                .collect(Collectors.toSet());
        assertEquals(Set.of("[1, 1, 1, 1]", "[1, 1, 2]", "[2, 2]"), four);

        var usingTwo = WireRecipePatterns.mergeSamplesUsingByTarget(2, partial);
        assertEquals(1, usingTwo.size());
        for (var sample : usingTwo.get(0)) {
            assertEquals(4, sample.outputSize());
            assertEquals(2, sample.inputs()[0]);
            for (int size : sample.inputs()) assertTrue(partial.contains(size));
        }

        Random random = new Random(7L);
        assertNotNull(WireRecipePatterns.sampleMergeForTarget(4, partial, random));
        assertNotNull(WireRecipePatterns.sampleMergeUsing(2, partial, random));
        assertNull(WireRecipePatterns.sampleMergeForTarget(3, Set.of(2, 3), random));
        assertNull(WireRecipePatterns.sampleMergeUsing(4, partial, random));

        assertTrue(WireRecipePatterns.hasMergePartitionForTarget(4, Set.of(2, 4)));
        assertTrue(WireRecipePatterns.hasMergeUsing(2, Set.of(2, 4)));
        assertFalse(WireRecipePatterns.hasMergePartitionForTarget(3, Set.of(2, 3)));
        assertFalse(WireRecipePatterns.hasMergeUsing(4, Set.of(2, 4)));
        assertFalse(WireRecipePatterns.hasMergeUsing(16, ALL_SIZES));
    }
}
