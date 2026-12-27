package gregtech.compat.common.dynamic;

import gregtech.bridge.recipe.CraftingRecipeCompat;
import java.util.Objects;
import java.util.function.BiFunction;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;

/**
 * Resolves per-slot crafting remainders (such as worn tools or emptied fluid containers) for a
 * {@link CraftingDisplaySpec}, delegating either to the live backend {@link CraftingRecipe} or to
 * a custom resolver function.
 */
public sealed interface RemainderSpec permits RemainderSpec.BackingRecipe, RemainderSpec.Custom {
    ItemStack remainderAt(CraftingContainer grid, int slot);

    static RemainderSpec ofBacking(CraftingRecipe recipe) {
        return new BackingRecipe(recipe);
    }

    static RemainderSpec custom(BiFunction<CraftingContainer, Integer, ItemStack> resolver) {
        return new Custom(resolver);
    }

    /** Delegates remainder computation to the real crafting recipe across 1.20.1 and 1.21.1. */
    record BackingRecipe(CraftingRecipe recipe) implements RemainderSpec {
        public BackingRecipe {
            Objects.requireNonNull(recipe, "recipe");
        }

        @Override
        public ItemStack remainderAt(CraftingContainer grid, int slot) {
            Objects.requireNonNull(grid, "grid");
            return CraftingRecipeCompat.remainingItemAt(recipe, grid, slot);
        }
    }

    /** Computes remainders through a custom per-slot function. */
    record Custom(BiFunction<CraftingContainer, Integer, ItemStack> resolver) implements RemainderSpec {
        public Custom {
            Objects.requireNonNull(resolver, "resolver");
        }

        @Override
        public ItemStack remainderAt(CraftingContainer grid, int slot) {
            Objects.requireNonNull(grid, "grid");
            ItemStack result = resolver.apply(grid, slot);
            return result == null ? ItemStack.EMPTY : result;
        }
    }
}
