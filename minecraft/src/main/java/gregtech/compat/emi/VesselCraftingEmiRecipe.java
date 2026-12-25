package gregtech.compat.emi;

import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiCraftingRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import gregtech.content.recipe.CraftingRecipeCompat;
import gregtech.content.recipe.CreosoteAxleRecipe;
import gregtech.content.recipe.FiniteBottleFillingRecipe;
import gregtech.content.recipe.QuarterFluidCraftingIngredient;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipe;

final class VesselCraftingEmiRecipe extends EmiCraftingRecipe {
    private VesselCraftingEmiRecipe(
            List<EmiIngredient> inputs, EmiStack output, ResourceLocation id, boolean shapeless) {
        super(inputs, output, id, shapeless);
    }

    private static boolean vessel(Ingredient ingredient) {
        var custom = CraftingRecipeCompat.customIngredientOf(ingredient);
        return custom instanceof FiniteBottleFillingRecipe.ContainerIngredient
                || custom instanceof QuarterFluidCraftingIngredient
                || custom instanceof CreosoteAxleRecipe.ContainerIngredient;
    }

    static void register(EmiRegistry registry) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        var replaced = new HashSet<ResourceLocation>();
        for (var entry : gregtech.content.recipe.RecipeLookupCompat.entries(registry.getRecipeManager())) {
            var recipe = entry.recipe();
            var id = entry.id();
            if (!(recipe instanceof CraftingRecipe crafting)
                    || crafting.isSpecial()
                    || crafting.getIngredients().stream().noneMatch(VesselCraftingEmiRecipe::vessel)) continue;
            var output = crafting.getResultItem(level.registryAccess());
            if (output.isEmpty() || !crafting.canCraftInDimensions(3, 3)) continue;
            var inputs = new ArrayList<EmiIngredient>();
            int width = crafting instanceof ShapedRecipe shaped ? shaped.getWidth() : 3;
            for (var ingredient : crafting.getIngredients()) {
                var input = EmiIngredient.of(ingredient);
                if (vessel(ingredient) && input.getEmiStacks().size() > 1)
                    input = new VesselEmiIngredient(input.getEmiStacks(), input.getAmount());
                inputs.add(input);
                if (inputs.size() % 3 == width) while (inputs.size() % 3 != 0) inputs.add(EmiStack.EMPTY);
            }
            setRemainders(crafting, inputs);
            registry.addRecipe(
                    new VesselCraftingEmiRecipe(inputs, EmiStack.of(output), id, !(crafting instanceof ShapedRecipe)));
            replaced.add(id);
        }
        registry.removeRecipes(recipe -> recipe instanceof EmiCraftingRecipe
                && !(recipe instanceof VesselCraftingEmiRecipe)
                && replaced.contains(recipe.getId()));
    }

    // Match EMI's crafting grid, including the other ingredients when computing tool and vessel returns.
    private static void setRemainders(CraftingRecipe recipe, List<EmiIngredient> inputs) {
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
            if (original.isEmpty()) continue;
            for (var stack : inputs.get(slot).getEmiStacks()) {
                grid.setItem(slot, stack.getItemStack().copy());
                var remaining = CraftingRecipeCompat.remainingItemAt(recipe, grid, slot);
                if (!remaining.isEmpty()) stack.setRemainder(EmiStack.of(remaining));
            }
            grid.setItem(slot, original);
        }
    }
}
