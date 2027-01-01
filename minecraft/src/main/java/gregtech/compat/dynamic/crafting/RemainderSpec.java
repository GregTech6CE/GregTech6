package gregtech.compat.dynamic.crafting;

import gregtech.bridge.recipe.CraftingRecipeCompat;
import java.util.Objects;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;

/**
 * Resolves per-slot crafting remainders (such as worn tools or emptied fluid containers) for a
 * {@link CraftingDisplaySpec} by delegating to the live backend {@link CraftingRecipe}.
 */
public record RemainderSpec(CraftingRecipe recipe) {
    public RemainderSpec {
        Objects.requireNonNull(recipe, "recipe");
    }

    public static RemainderSpec ofBacking(CraftingRecipe recipe) {
        return new RemainderSpec(recipe);
    }

    public ItemStack remainderAt(CraftingContainer grid, int slot) {
        Objects.requireNonNull(grid, "grid");
        return CraftingRecipeCompat.remainingItemAt(recipe, grid, slot);
    }
}
