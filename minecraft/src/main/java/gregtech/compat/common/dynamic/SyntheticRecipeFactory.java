package gregtech.compat.common.dynamic;

import gregtech.bridge.recipe.CraftingGridView;
import gregtech.bridge.recipe.GTCustomCraftingRecipe;
import gregtech.bridge.recipe.RecipeLookupCompat;
<<<<<<< HEAD
import gregtech.bridge.stack.StackCompat;
=======
import gregtech.content.item.ElectricToolItem;
import gregtech.content.recipe.CraftingToolIngredient;
>>>>>>> 9da76a87d (fix(recipe): support AE2 template substitutions, MaterialAtlas previews, and synced head disables)
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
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
     * specs. Returns {@code null} for {@link TransferPolicy#DISPLAY_ONLY} or specs that cannot
     * produce a valid non-empty recipe.
     */
    public static @Nullable CraftingRecipe create(@Nullable CraftingDisplaySpec spec) {
        if (spec == null || spec.transferPolicy() != TransferPolicy.FULL_CRAFTING_AND_PATTERN) {
            return null;
        }
        return build(spec);
    }

    /**
     * Builds a non-transferable marker {@link CraftingRecipe} for {@link TransferPolicy#DISPLAY_ONLY}
     * views. {@code canCraftInDimensions(3, 3)} returns {@code false} so pattern-encoding and
     * crafting-terminal transfer handlers (including AE2) reject the recipe instead of falling back
     * to processing-pattern encoding.
     */
    public static CraftingRecipe createDisplayOnlyMarker(ResourceLocation id) {
        return new DisplayOnlyCraftingRecipe(id);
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
        return buildShapeless(spec, group, result);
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
            if (exact.stack().isEmpty()) return Ingredient.EMPTY;
            ItemStack single = exact.stack().copyWithCount(1);
            return exact.returnsRemainder()
                            && single.getItem() instanceof ElectricToolItem electric
                            && electric.hasHead(single)
                    ? CraftingToolIngredient.of(List.of(single))
                    : Ingredient.of(single);
        }
        if (slot instanceof SlotSpec.Tag tag) {
            return Ingredient.of(tag.tag());
        }
        if (slot instanceof SlotSpec.Candidates candidates) {
            // Distinct display counts share one unit-sized crafting cell.
            var uniqueStacks = StackCompat.createTypeAndDataSet();
            boolean hasElectricCatalyst = false;
            for (ItemStack stack : candidates.stacks()) {
                if (!stack.isEmpty()) {
                    ItemStack single = stack.copyWithCount(1);
                    if (candidates.returnsRemainder()
                            && single.getItem() instanceof ElectricToolItem electric
                            && electric.hasHead(single)) {
                        hasElectricCatalyst = true;
                    }
                    uniqueStacks.add(single);
                }
            }
            if (uniqueStacks.isEmpty()) return Ingredient.EMPTY;
            return hasElectricCatalyst
                    ? CraftingToolIngredient.of(List.copyOf(uniqueStacks))
                    : Ingredient.of(uniqueStacks.toArray(ItemStack[]::new));
        }
        return null;
    }

    private static final class DisplayOnlyCraftingRecipe extends GTCustomCraftingRecipe {
        private DisplayOnlyCraftingRecipe(ResourceLocation id) {
            super(id, CraftingBookCategory.MISC);
        }

        @Override
        protected boolean onMatches(CraftingGridView grid, Level level) {
            return false;
        }

        @Override
        protected ItemStack onAssemble(CraftingGridView grid, HolderLookup.Provider access) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean canCraftInDimensions(int width, int height) {
            return false;
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return RecipeSerializer.SHAPELESS_RECIPE;
        }
    }
}
