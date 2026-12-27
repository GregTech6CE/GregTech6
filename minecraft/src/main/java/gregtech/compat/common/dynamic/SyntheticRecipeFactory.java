package gregtech.compat.common.dynamic;

import gregtech.bridge.recipe.RecipeLookupCompat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import org.jetbrains.annotations.Nullable;

/**
 * Synthesizes transient vanilla {@code ShapedRecipe} and {@code ShapelessRecipe} instances from
 * deterministic {@link CraftingDisplaySpec} entries via {@link RecipeLookupCompat}.
 *
 * <p>Used by EMI {@code getBackingRecipe()} (for AE2 pattern encoding and crafting terminal
 * transfer) and by JEI dynamic crafting lookups so both viewers expose identical real
 * {@link Ingredient}s.</p>
 */
public final class SyntheticRecipeFactory {
    private SyntheticRecipeFactory() {}

    /**
     * Builds a transient vanilla crafting recipe for {@link TransferPolicy#FULL_CRAFTING_AND_PATTERN}
     * specs. Returns {@code null} for {@code FILL_ONLY_NO_BOM}, {@code DISPLAY_ONLY}, or specs that
     * cannot produce a valid non-empty recipe.
     */
    public static @Nullable CraftingRecipe create(@Nullable CraftingDisplaySpec spec) {
        if (spec == null || spec.transferPolicy() != TransferPolicy.FULL_CRAFTING_AND_PATTERN) {
            return null;
        }
        return build(spec);
    }

    /**
     * Builds a transient vanilla crafting recipe for deterministic transfer policies
     * ({@link TransferPolicy#FULL_CRAFTING_AND_PATTERN} and {@link TransferPolicy#FILL_ONLY_NO_BOM}).
     * Always returns {@code null} for {@link TransferPolicy#DISPLAY_ONLY} or cycled specs.
     */
    public static @Nullable CraftingRecipe createForTransfer(@Nullable CraftingDisplaySpec spec) {
        if (spec == null || spec.transferPolicy() == TransferPolicy.DISPLAY_ONLY) {
            return null;
        }
        return build(spec);
    }

    private static @Nullable CraftingRecipe build(CraftingDisplaySpec spec) {
        if (spec.output().isEmpty()) {
            return null;
        }
        String group = "gt." + spec.familyId();
        ItemStack result = spec.output().copy();
        GridShape shape = spec.shape();
        if (shape instanceof GridShape.Shaped shaped) {
            return buildShaped(spec, shaped, group, result);
        }
        if (shape instanceof GridShape.Shapeless) {
            return buildShapeless(spec, group, result);
        }
        return null;
    }

    private static @Nullable CraftingRecipe buildShaped(
            CraftingDisplaySpec spec, GridShape.Shaped shaped, String group, ItemStack result) {
        List<SlotSpec> slots = spec.inputs();
        Ingredient[] nine = new Ingredient[9];
        int minX = 3;
        int minY = 3;
        int maxX = -1;
        int maxY = -1;
        for (int i = 0; i < 9; i++) {
            Ingredient ingredient = toIngredient(slots.get(i));
            if (ingredient == null) {
                return null;
            }
            nine[i] = ingredient;
            if (!ingredient.isEmpty()) {
                int x = i % 3;
                int y = i / 3;
                if (x < minX) minX = x;
                if (y < minY) minY = y;
                if (x > maxX) maxX = x;
                if (y > maxY) maxY = y;
            }
        }
        if (maxX < 0) {
            return null;
        }
        if (shaped.forceFullGrid()) {
            NonNullList<Ingredient> grid = NonNullList.withSize(9, Ingredient.EMPTY);
            for (int i = 0; i < 9; i++) {
                grid.set(i, nine[i]);
            }
            return RecipeLookupCompat.shaped(spec.id(), group, CraftingBookCategory.MISC, 3, 3, grid, result);
        }

        int outWidth = shaped.width();
        int outHeight = shaped.height();
        int originX = 0;
        int originY = 0;
        int spanX = maxX - minX + 1;
        int spanY = maxY - minY + 1;
        if (maxX >= outWidth || maxY >= outHeight) {
            if (spanX <= outWidth && spanY <= outHeight) {
                originX = Math.min(minX, 3 - outWidth);
                originY = Math.min(minY, 3 - outHeight);
            } else {
                outWidth = 3;
                outHeight = 3;
            }
        }
        NonNullList<Ingredient> compact = NonNullList.withSize(outWidth * outHeight, Ingredient.EMPTY);
        for (int y = 0; y < outHeight; y++) {
            for (int x = 0; x < outWidth; x++) {
                compact.set(y * outWidth + x, nine[(originY + y) * 3 + (originX + x)]);
            }
        }
        return RecipeLookupCompat.shaped(
                spec.id(), group, CraftingBookCategory.MISC, outWidth, outHeight, compact, result);
    }

    private static @Nullable CraftingRecipe buildShapeless(CraftingDisplaySpec spec, String group, ItemStack result) {
        var resolved = new ArrayList<Ingredient>(spec.inputs().size());
        for (SlotSpec slot : spec.inputs()) {
            if (slot.isEmpty()) {
                continue;
            }
            Ingredient ingredient = toIngredient(slot);
            if (ingredient == null) {
                return null;
            }
            if (!ingredient.isEmpty()) {
                resolved.add(ingredient);
            }
        }
        if (resolved.isEmpty()) {
            return null;
        }
        NonNullList<Ingredient> ingredients = NonNullList.createWithCapacity(resolved.size());
        ingredients.addAll(resolved);
        return RecipeLookupCompat.shapeless(spec.id(), group, CraftingBookCategory.MISC, result, ingredients);
    }

    private static @Nullable Ingredient toIngredient(SlotSpec slot) {
        if (slot instanceof SlotSpec.Empty) {
            return Ingredient.EMPTY;
        }
        if (slot instanceof SlotSpec.Exact exact) {
            return exact.stack().isEmpty()
                    ? Ingredient.EMPTY
                    : Ingredient.of(exact.stack().copyWithCount(1));
        }
        if (slot instanceof SlotSpec.Tag tag) {
            return Ingredient.of(tag.tag());
        }
        if (slot instanceof SlotSpec.Candidates candidates) {
            var stacks = new ArrayList<ItemStack>(candidates.stacks().size());
            for (ItemStack stack : candidates.stacks()) {
                if (stack != null && !stack.isEmpty()) {
                    stacks.add(stack.copyWithCount(1));
                }
            }
            return stacks.isEmpty() ? Ingredient.EMPTY : Ingredient.of(stacks.toArray(ItemStack[]::new));
        }
        if (slot instanceof SlotSpec.Cycled) {
            return null;
        }
        return Ingredient.EMPTY;
    }
}
