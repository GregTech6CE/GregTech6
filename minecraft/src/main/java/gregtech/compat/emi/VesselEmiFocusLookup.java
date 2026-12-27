package gregtech.compat.emi;

import dev.emi.emi.api.recipe.EmiRecipe;
import gregtech.compat.common.dynamic.DynamicCategoryLookup;
import gregtech.compat.common.dynamic.DynamicLookupRegistry;
import gregtech.compat.common.dynamic.FocusQuery;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * EMI focus enhancement for {@link VesselCraftingEmiRecipe}: when the player queries uses
 * ({@code U}) of a concrete filled fluid container (such as a wooden bucket or bottle), pins
 * matching {@link VesselEmiIngredient} slots in surviving crafting recipes to that exact container
 * instead of cycling unrelated vessels.
 */
final class VesselEmiFocusLookup implements DynamicCategoryLookup<EmiRecipe> {
    static final String LOOKUP_ID = "emi_vessel_crafting_focus";

    static void install(DynamicLookupRegistry registry) {
        registry.registerCategoryLookup(new VesselEmiFocusLookup());
    }

    @Override
    public String lookupId() {
        return LOOKUP_ID;
    }

    @Override
    public Class<EmiRecipe> recipeType() {
        return EmiRecipe.class;
    }

    @Override
    public List<EmiRecipe> transform(
            FocusQuery query, @Nullable RecipeManager manager, List<EmiRecipe> currentRecipes) {
        if (!query.isInput() || !query.isItem() || currentRecipes.isEmpty()) {
            return currentRecipes;
        }
        ItemStack focused = query.item();
        for (var candidate : query.candidateItems()) {
            if (!candidate.isEmpty() && !EmiDynamicSupport.matchesVesselStack(candidate, focused)) {
                return currentRecipes;
            }
        }

        List<EmiRecipe> rewritten = null;
        for (int i = 0; i < currentRecipes.size(); i++) {
            EmiRecipe recipe = currentRecipes.get(i);
            if (!(recipe instanceof VesselCraftingEmiRecipe vesselRecipe)) {
                continue;
            }
            VesselCraftingEmiRecipe narrowed = vesselRecipe.withFocusedVessel(focused);
            if (narrowed == null) {
                continue;
            }
            if (rewritten == null) {
                rewritten = new ArrayList<>(currentRecipes);
            }
            rewritten.set(i, narrowed);
        }
        return rewritten == null ? currentRecipes : rewritten;
    }
}
