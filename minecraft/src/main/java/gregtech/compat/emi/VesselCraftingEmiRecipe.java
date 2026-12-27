package gregtech.compat.emi;

import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiCraftingRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.bridge.recipe.RecipeLookupCompat.CraftingEntry;
import gregtech.content.recipe.CreosoteAxleRecipe;
import gregtech.content.recipe.FiniteBottleFillingRecipe;
import gregtech.content.recipe.QuarterFluidCraftingIngredient;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipe;
import org.jetbrains.annotations.Nullable;

final class VesselCraftingEmiRecipe extends EmiBridge.BackingCraftingRecipe {
    private final CraftingEntry backing;

    private VesselCraftingEmiRecipe(
            List<EmiIngredient> inputs,
            EmiStack output,
            ResourceLocation id,
            boolean shapeless,
            CraftingEntry backing) {
        super(inputs, output, id, shapeless, null);
        this.backing = backing;
    }

    @Override
    protected @Nullable CraftingEntry resolveBacking() {
        return backing;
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
        for (var entry : RecipeLookupCompat.craftingEntries(registry.getRecipeManager())) {
            var crafting = entry.recipe();
            var id = entry.id();
            if (crafting.isSpecial() || crafting.getIngredients().stream().noneMatch(VesselCraftingEmiRecipe::vessel))
                continue;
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
            EmiCraftingRemainders.apply(crafting, inputs, slot -> true);
            registry.addRecipe(new VesselCraftingEmiRecipe(
                    inputs, EmiStack.of(output), id, !(crafting instanceof ShapedRecipe), entry));
            replaced.add(id);
        }
        registry.removeRecipes(recipe -> recipe instanceof EmiCraftingRecipe
                && !(recipe instanceof VesselCraftingEmiRecipe)
                && replaced.contains(recipe.getId()));
    }
}
