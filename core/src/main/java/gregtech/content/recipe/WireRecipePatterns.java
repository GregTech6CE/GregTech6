package gregtech.content.recipe;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Pure integer-partition and sampling rules for bare electric wire merging (sum {@code <= 16},
 * {@code 2..9} slots) and splitting ({@code 2x..16x -> 2..16 x 1x}).
 */
public final class WireRecipePatterns {
    public static final int MIN_SIZE = 1;
    public static final int MAX_SIZE = 16;
    public static final int MAX_GRID_SLOTS = 9;

    /** One sampled wire merge layout; {@code inputs} sums to {@code outputSize}. */
    public record MergeSample(int[] inputs, int outputSize) {}

    private static final List<List<int[]>> MERGE_PARTITIONS_BY_TARGET;

    static {
        var mergeByTarget = new ArrayList<List<int[]>>(MAX_SIZE + 1);
        for (int sum = 0; sum <= MAX_SIZE; sum++) {
            mergeByTarget.add(sum >= 2 ? computePartitions(sum, 2, Math.min(MAX_GRID_SLOTS, sum)) : List.of());
        }
        MERGE_PARTITIONS_BY_TARGET = List.copyOf(mergeByTarget);
    }

    private WireRecipePatterns() {}

    /** All ascending integer partitions of {@code target} into {@code 2..min(9, target)} wires. */
    public static List<int[]> mergePartitionsForTarget(int target) {
        if (target < 2 || target > MAX_SIZE) return List.of();
        return MERGE_PARTITIONS_BY_TARGET.get(target);
    }

    /** True if at least one valid merge partition sums to {@code target} using {@code availableSizes}. */
    public static boolean hasMergePartitionForTarget(int target, Set<Integer> availableSizes) {
        var all = mergePartitionsForTarget(target);
        if (all.isEmpty() || availableSizes.isEmpty()) return false;
        for (int[] parts : all) {
            if (allSizesPresent(availableSizes, parts)) return true;
        }
        return false;
    }

    /** True if {@code base} participates in at least one valid merge combination within {@code availableSizes}. */
    public static boolean hasMergeUsing(int base, Set<Integer> availableSizes) {
        if (base < MIN_SIZE || base >= MAX_SIZE || !availableSizes.contains(base)) return false;
        for (int target = base + 1; target <= MAX_SIZE; target++) {
            if (!availableSizes.contains(target)) continue;
            for (int[] parts : mergePartitionsForTarget(target)) {
                if (indexOf(parts, base) >= 0 && allSizesPresent(availableSizes, parts)) return true;
            }
        }
        return false;
    }

    /** Partitions summing to {@code target} whose every wire size is present in {@code availableSizes}. */
    public static List<int[]> mergePartitionsForTarget(int target, Set<Integer> availableSizes) {
        var all = mergePartitionsForTarget(target);
        if (all.isEmpty() || availableSizes.isEmpty()) return List.of();
        var filtered = new ArrayList<int[]>(all.size());
        for (int[] parts : all) {
            if (allSizesPresent(availableSizes, parts)) filtered.add(parts);
        }
        return List.copyOf(filtered);
    }

    /**
     * Valid merge samples containing {@code base} (placed at index 0) grouped by reachable
     * {@code target > base} where both {@code target} and all inputs exist in {@code availableSizes}.
     */
    public static List<List<MergeSample>> mergeSamplesUsingByTarget(int base, Set<Integer> availableSizes) {
        if (base < MIN_SIZE || base >= MAX_SIZE || !availableSizes.contains(base)) return List.of();
        var byTarget = new ArrayList<List<MergeSample>>();
        for (int target = base + 1; target <= MAX_SIZE; target++) {
            if (!availableSizes.contains(target)) continue;
            var samples = new ArrayList<MergeSample>();
            for (int[] parts : mergePartitionsForTarget(target)) {
                int baseIndex = indexOf(parts, base);
                if (baseIndex < 0 || !allSizesPresent(availableSizes, parts)) continue;
                int[] ordered = new int[parts.length];
                ordered[0] = base;
                int out = 1;
                for (int i = 0; i < parts.length; i++) {
                    if (i != baseIndex) ordered[out++] = parts[i];
                }
                samples.add(new MergeSample(ordered, target));
            }
            if (!samples.isEmpty()) byTarget.add(List.copyOf(samples));
        }
        return List.copyOf(byTarget);
    }

    /** Samples one random merge partition summing to {@code target} using only {@code availableSizes}, or null. */
    public static int[] sampleMergeForTarget(int target, Set<Integer> availableSizes, Random random) {
        var partitions = mergePartitionsForTarget(target, availableSizes);
        if (partitions.isEmpty()) return null;
        return partitions.get(random.nextInt(partitions.size())).clone();
    }

    /**
     * Samples one random merge combination using {@code base} as slot 0 and a uniformly chosen
     * reachable target size in {@code availableSizes}, or null if none exist.
     */
    public static MergeSample sampleMergeUsing(int base, Set<Integer> availableSizes, Random random) {
        var byTarget = mergeSamplesUsingByTarget(base, availableSizes);
        if (byTarget.isEmpty()) return null;
        var bucket = byTarget.get(random.nextInt(byTarget.size()));
        var chosen = bucket.get(random.nextInt(bucket.size()));
        return new MergeSample(chosen.inputs().clone(), chosen.outputSize());
    }

    private static int indexOf(int[] values, int target) {
        for (int i = 0; i < values.length; i++) {
            if (values[i] == target) return i;
        }
        return -1;
    }

    private static boolean allSizesPresent(Set<Integer> availableSizes, int[] parts) {
        for (int size : parts) {
            if (!availableSizes.contains(size)) return false;
        }
        return true;
    }

    private static List<int[]> computePartitions(int total, int minParts, int maxParts) {
        var results = new ArrayList<int[]>();
        int[] buffer = new int[maxParts];
        collectPartitions(total, 1, 0, minParts, maxParts, buffer, results);
        return List.copyOf(results);
    }

    private static void collectPartitions(
            int remaining, int minValue, int depth, int minParts, int maxParts, int[] buffer, List<int[]> results) {
        if (remaining == 0) {
            if (depth >= minParts) {
                int[] copy = new int[depth];
                System.arraycopy(buffer, 0, copy, 0, depth);
                results.add(copy);
            }
            return;
        }
        if (depth >= maxParts) return;
        for (int value = minValue; value <= remaining; value++) {
            buffer[depth] = value;
            collectPartitions(remaining - value, value, depth + 1, minParts, maxParts, buffer, results);
        }
    }
}
