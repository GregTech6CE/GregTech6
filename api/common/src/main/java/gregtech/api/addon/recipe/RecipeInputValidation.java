/* SPDX-License-Identifier: LGPL-3.0-or-later */

package gregtech.api.addon.recipe;

/** Validates retained input indexes and the positive stack amounts they reference. */
public final class RecipeInputValidation {
    private RecipeInputValidation() {}

    public static int[] keptItems(int[] indexes, int itemInputs) {
        return normalize(indexes, itemInputs, "item input count", "Kept input ", "Duplicate kept input ");
    }

    public static int[] keptFluids(int[] indexes, int fluidInputs) {
        return normalize(indexes, fluidInputs, "fluid input count", "Kept fluid input ", "Duplicate kept fluid input ");
    }

    /** Null and an empty list mark nothing. Out of range and duplicates fail. Order is kept. */
    private static int[] normalize(int[] indexes, int count, String countLabel, String outside, String duplicate) {
        if (count < 0) throw new IllegalArgumentException("Invalid " + countLabel + ": " + count);
        if (indexes == null || indexes.length == 0) return new int[0];
        boolean[] seen = new boolean[count];
        int[] copy = indexes.clone();
        for (int index : copy) {
            if (index < 0 || index >= count)
                throw new IllegalArgumentException(
                        outside + index + " is outside " + (count == 0 ? "an empty range" : "0.." + (count - 1)));
            if (seen[index]) throw new IllegalArgumentException(duplicate + index);
            seen[index] = true;
        }
        return copy;
    }

    public static void requirePositiveCount(int count, int index) {
        if (count > 0) return;
        throw new IllegalArgumentException(
                "Item input " + index + " has count " + count + "; mark it in keptInputs and leave the count at 1");
    }

    /** Native fluid representatives stay positive so they retain their identity when copied. */
    public static void requirePositiveFluid(int amount, int index) {
        if (amount > 0) return;
        throw new IllegalArgumentException("Fluid input " + index + " has amount " + amount);
    }
}
