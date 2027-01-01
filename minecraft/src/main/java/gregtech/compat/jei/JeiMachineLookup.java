package gregtech.compat.jei;

import gregtech.bridge.platform.Mc;
import gregtech.compat.dynamic.DynamicLookupRegistry;
import gregtech.compat.dynamic.FocusQuery;
import gregtech.compat.dynamic.machine.DynamicMachineFamily;
import gregtech.compat.dynamic.machine.families.MachineFamilySupport;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.advanced.ISimpleRecipeManagerPlugin;
import org.jetbrains.annotations.Nullable;

/**
 * Unified JEI focus lookup for all {@link DynamicMachineFamily} instances registered on one
 * {@link RecipeMap}, mirroring {@link JeiCraftingLookup}.
 *
 * <p>Unfocused browsing returns each family's compact representative rows alongside any static
 * rows on the same map, while focusing any matching item or fluid resolves exact {@link Recipe}
 * rows on demand with per-query hot caching keyed by {@link DynamicLookupRegistry#lookupStateVersion()}.</p>
 */
final class JeiMachineLookup implements ISimpleRecipeManagerPlugin<Recipe> {
    private record LastQuery(
            FocusQuery.Role role, ITypedIngredient<?> ingredient, long stateVersion, List<Recipe> recipes) {}

    private final DynamicLookupRegistry registry;
    private final RecipeMap map;
    private volatile @Nullable LastQuery lastQuery;

    JeiMachineLookup(DynamicLookupRegistry registry, RecipeMap map) {
        this.registry = Objects.requireNonNull(registry, "registry");
        this.map = Objects.requireNonNull(map, "map");
    }

    private List<Recipe> resolve(FocusQuery.Role role, ITypedIngredient<?> ingredient) {
        List<DynamicMachineFamily> families = registry.machineFamiliesFor(map);
        if (families.isEmpty() || ingredient == null) {
            return List.of();
        }
        long stateVersion = registry.lookupStateVersion();
        LastQuery cached = lastQuery;
        if (cached != null
                && cached.role() == role
                && cached.ingredient() == ingredient
                && cached.stateVersion() == stateVersion) {
            return cached.recipes();
        }
        FocusQuery query = UnifiedDynamicJeiPlugin.toFocusQuery(role, ingredient);
        List<Recipe> resolved = lookup(families, query);
        lastQuery = new LastQuery(role, ingredient, stateVersion, resolved);
        return resolved;
    }

    static List<Recipe> lookup(List<DynamicMachineFamily> families, @Nullable FocusQuery query) {
        if (families.isEmpty() || query == null || query.isEmpty()) {
            return List.of();
        }
        if (families.size() == 1) {
            DynamicMachineFamily only = families.get(0);
            try {
                List<Recipe> found = only.lookup(query);
                return found == null || found.isEmpty() ? List.of() : found;
            } catch (RuntimeException failure) {
                Mc.logger()
                        .warn(
                                "[gregtech] DynamicMachineFamily '{}' failed JEI lookup ({})",
                                only.familyId(),
                                query.role(),
                                failure);
                return List.of();
            }
        }
        var combined = new ArrayList<Recipe>();
        for (DynamicMachineFamily family : families) {
            try {
                List<Recipe> found = family.lookup(query);
                if (found != null && !found.isEmpty()) {
                    combined.addAll(found);
                }
            } catch (RuntimeException failure) {
                Mc.logger()
                        .warn(
                                "[gregtech] DynamicMachineFamily '{}' failed JEI lookup ({})",
                                family.familyId(),
                                query.role(),
                                failure);
            }
        }
        return MachineFamilySupport.deduplicate(combined);
    }

    @Override
    public boolean isHandledInput(ITypedIngredient<?> input) {
        return !resolve(FocusQuery.Role.INPUT, input).isEmpty();
    }

    @Override
    public boolean isHandledOutput(ITypedIngredient<?> output) {
        return !resolve(FocusQuery.Role.OUTPUT, output).isEmpty();
    }

    @Override
    public List<Recipe> getRecipesForInput(ITypedIngredient<?> input) {
        return resolve(FocusQuery.Role.INPUT, input);
    }

    @Override
    public List<Recipe> getRecipesForOutput(ITypedIngredient<?> output) {
        return resolve(FocusQuery.Role.OUTPUT, output);
    }

    @Override
    public List<Recipe> getAllRecipes() {
        List<DynamicMachineFamily> families = registry.machineFamiliesFor(map);
        if (families.isEmpty()) {
            return List.of();
        }
        if (families.size() == 1) {
            DynamicMachineFamily only = families.get(0);
            try {
                List<Recipe> reps = only.representativeRecipes();
                return reps == null || reps.isEmpty() ? List.of() : reps;
            } catch (RuntimeException failure) {
                Mc.logger()
                        .warn(
                                "[gregtech] DynamicMachineFamily '{}' failed representativeRecipes",
                                only.familyId(),
                                failure);
                return List.of();
            }
        }
        var combined = new ArrayList<Recipe>();
        for (DynamicMachineFamily family : families) {
            try {
                List<Recipe> reps = family.representativeRecipes();
                if (reps != null && !reps.isEmpty()) {
                    combined.addAll(reps);
                }
            } catch (RuntimeException failure) {
                Mc.logger()
                        .warn(
                                "[gregtech] DynamicMachineFamily '{}' failed representativeRecipes",
                                family.familyId(),
                                failure);
            }
        }
        return combined.isEmpty() ? List.of() : List.copyOf(combined);
    }
}
