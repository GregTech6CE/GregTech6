package gregtech.compat.dynamic.crafting;

/**
 * Controls crafting-grid transfer, recipe-tree (BoM) eligibility, and pattern encoding behavior
 * for a {@link CraftingDisplaySpec}.
 */
public enum TransferPolicy {
    /**
     * Deterministic recipe backed by a transient vanilla {@code ShapedRecipe} or
     * {@code ShapelessRecipe} built by {@link SyntheticRecipeFactory}, supporting vanilla crafting
     * tables, 2x2 player grids, GT advanced crafting tables, and AE2/RS pattern encoding.
     */
    FULL_CRAFTING_AND_PATTERN,

    /**
     * Pure display/summary view excluded from recipe trees, crafting-grid fill, and pattern
     * encoding.
     */
    DISPLAY_ONLY
}
