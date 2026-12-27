package gregtech.compat.common.dynamic;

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
     * Allows filling crafting grids but forbids recipe-tree (BoM) indexing and pattern encoding.
     */
    FILL_ONLY_NO_BOM,

    /**
     * Pure display/summary view with no backing recipe, excluded from recipe trees and grid fill.
     */
    DISPLAY_ONLY
}
