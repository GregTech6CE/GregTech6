package gregtech.compat.emi;

import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiCraftingRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import gregtech.content.recipe.DecodedIngredientPool;
import gregtech.content.recipe.FormConversionDisplay;
import gregtech.content.recipe.ToolShapelessRecipe;
import java.util.Arrays;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Ingredient;

/** Preserve source selector positions in both the grid picture and EMI's standard crafting transfer. */
final class FormConversionEmiRecipe extends EmiCraftingRecipe {
    private FormConversionEmiRecipe(List<EmiIngredient> inputs, EmiStack output, ResourceLocation id) {
        super(inputs, output, id, false);
    }
    // Re-indexing a 3-wide grid into 2x2 changes the source leading-slot modulo.
    @Override public boolean canFit(int width, int height) { return width == 3 && height == 3; }
    static void register(EmiRegistry registry) {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null) return;
        var replaced = new HashSet<ResourceLocation>();
        var ingredientCache = new IdentityHashMap<Ingredient, EmiIngredient>();
        for (var entry : registry.getRecipeManager().getRecipes()) {
//? if >=1.21.1 {
            /*var recipe = entry.value();
            var id = entry.id();
*///?} else {
            var recipe = entry;
            var id = entry.getId();
//?}
            if (!(recipe instanceof ToolShapelessRecipe conversion)) continue;
            if (!FormConversionDisplay.hasLayout(conversion)) continue;
            var source = conversion.getIngredients().get(0);
            var emiSource = source == Ingredient.EMPTY || source.isEmpty()
                    ? EmiStack.EMPTY
                    : ingredientCache.computeIfAbsent(DecodedIngredientPool.intern(source), EmiIngredient::of);
            var grid = new EmiIngredient[9];
            Arrays.fill(grid, EmiStack.EMPTY);
            grid[conversion.formSelector().offset()] = emiSource;
            replaced.add(id);
            registry.addRecipe(new FormConversionEmiRecipe(List.of(grid),
                    EmiStack.of(conversion.getResultItem(level.registryAccess())), id));
        }
        // Some EMI versions apply removals after registration; never remove our replacements.
        registry.removeRecipes(recipe -> replaced.contains(recipe.getId()) && !(recipe instanceof FormConversionEmiRecipe));
    }
}
