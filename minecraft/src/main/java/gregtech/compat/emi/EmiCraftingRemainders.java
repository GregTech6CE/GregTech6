package gregtech.compat.emi;

import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import java.util.List;
import java.util.function.IntPredicate;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;

/** Ask the actual crafting recipe for each displayed return, with the other ingredients in place. */
final class EmiCraftingRemainders {
    private EmiCraftingRemainders() {}

    static void apply(CraftingRecipe recipe, List<EmiIngredient> inputs, IntPredicate returnsItem) {
        var grid = new TransientCraftingContainer(
                new AbstractContainerMenu(null, 0) {
                    @Override
                    public boolean stillValid(Player player) {
                        return false;
                    }

                    @Override
                    public ItemStack quickMoveStack(Player player, int slot) {
                        return ItemStack.EMPTY;
                    }
                },
                3,
                3);
        int limit = Math.min(inputs.size(), 9);
        for (int slot = 0; slot < limit; slot++) {
            var input = inputs.get(slot);
            if (!input.isEmpty())
                grid.setItem(slot, input.getEmiStacks().get(0).getItemStack().copy());
        }
        for (int slot = 0; slot < limit; slot++) {
            var original = grid.getItem(slot);
            if (original.isEmpty() || !returnsItem.test(slot)) continue;
            for (var stack : inputs.get(slot).getEmiStacks()) {
                grid.setItem(slot, stack.getItemStack().copy());
                var remaining = CraftingRecipeCompat.remainingItemAt(recipe, grid, slot);
                if (!remaining.isEmpty()) stack.setRemainder(EmiStack.of(remaining));
            }
            grid.setItem(slot, original);
        }
    }
}
