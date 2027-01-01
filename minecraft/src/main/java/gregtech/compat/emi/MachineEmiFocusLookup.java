package gregtech.compat.emi;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import gregtech.compat.dynamic.DynamicCategoryLookup;
import gregtech.compat.dynamic.DynamicLookupRegistry;
import gregtech.compat.dynamic.FocusQuery;
import gregtech.compat.dynamic.machine.DynamicMachineFamily;
import gregtech.engine.recipe.Recipe;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * Unified EMI focus lookup for any {@link DynamicMachineFamily}.
 *
 * <p>When a focused item or fluid resolves to concrete machine recipe(s) and at least one
 * {@link UnifiedMachineEmiRecipe} template owned by the same family survived EMI's recipe filters
 * in {@code currentRecipes}, replaces only that family's cycling template(s) with exact
 * {@link MachineEmiRecipe} pages ({@code supportsRecipeTree() == false}). If a resource pack
 * filtered out the family's templates or category, nothing is re-injected.</p>
 */
public final class MachineEmiFocusLookup<R> implements DynamicCategoryLookup<R> {
    public static final String LOOKUP_PREFIX = "machine:";

    private final String lookupId;
    private final Class<R> recipeType;
    private final Function<FocusQuery, List<Recipe>> recipeResolver;
    private final Predicate<R> templatePredicate;
    private final BiFunction<Recipe, Integer, @Nullable R> concreteFactory;

    MachineEmiFocusLookup(
            String familyId,
            Class<R> recipeType,
            Function<FocusQuery, List<Recipe>> recipeResolver,
            Predicate<R> templatePredicate,
            BiFunction<Recipe, Integer, @Nullable R> concreteFactory) {
        Objects.requireNonNull(familyId, "familyId");
        if (familyId.isBlank()) {
            throw new IllegalArgumentException("familyId must not be blank");
        }
        this.lookupId = LOOKUP_PREFIX + familyId;
        this.recipeType = Objects.requireNonNull(recipeType, "recipeType");
        this.recipeResolver = Objects.requireNonNull(recipeResolver, "recipeResolver");
        this.templatePredicate = Objects.requireNonNull(templatePredicate, "templatePredicate");
        this.concreteFactory = Objects.requireNonNull(concreteFactory, "concreteFactory");
    }

    /**
     * Installs or replaces the EMI focus lookup for {@code family} on {@code registry} bound to
     * this reload's category and {@link MachineIngredientResolver} cache.
     */
    public static void install(
            DynamicLookupRegistry registry,
            DynamicMachineFamily family,
            EmiRecipeCategory category,
            MachineIngredientResolver ingredients) {
        Objects.requireNonNull(registry, "registry");
        registry.registerCategoryLookup(EmiSupport.create(family, category, ingredients));
    }

    @Override
    public String lookupId() {
        return lookupId;
    }

    @Override
    public Class<R> recipeType() {
        return recipeType;
    }

    @Override
    public List<R> transform(FocusQuery query, @Nullable RecipeManager manager, List<R> currentRecipes) {
        if (query.isEmpty() || currentRecipes.isEmpty()) {
            return currentRecipes;
        }
        int insertIndex = -1;
        for (int i = 0; i < currentRecipes.size(); i++) {
            if (templatePredicate.test(currentRecipes.get(i))) {
                insertIndex = i;
                break;
            }
        }
        // Only refine templates that survived EMI's recipe filters; never re-inject filtered categories.
        if (insertIndex < 0) {
            return currentRecipes;
        }

        List<Recipe> resolved = recipeResolver.apply(query);
        if (resolved == null || resolved.isEmpty()) {
            return currentRecipes;
        }

        var concrete = new ArrayList<R>(resolved.size());
        for (int i = 0; i < resolved.size(); i++) {
            Recipe recipe = resolved.get(i);
            if (recipe == null) {
                continue;
            }
            R built = concreteFactory.apply(recipe, i);
            if (built != null) {
                concrete.add(built);
            }
        }
        if (concrete.isEmpty()) {
            return currentRecipes;
        }

        var merged = new ArrayList<R>(currentRecipes.size() + concrete.size());
        boolean inserted = false;
        for (R existing : currentRecipes) {
            if (templatePredicate.test(existing)) {
                if (!inserted) {
                    merged.addAll(concrete);
                    inserted = true;
                }
                continue;
            }
            merged.add(existing);
        }
        return merged;
    }

    /** Isolates EMI-typed recipe references so unit tests can load the lookup without EMI on the classpath. */
    private static final class EmiSupport {
        private EmiSupport() {}

        static MachineEmiFocusLookup<EmiRecipe> create(
                DynamicMachineFamily family, EmiRecipeCategory category, MachineIngredientResolver ingredients) {
            Objects.requireNonNull(family, "family");
            Objects.requireNonNull(category, "category");
            Objects.requireNonNull(ingredients, "ingredients");
            String familyId = family.familyId();
            var map = family.recipeMap();
            return new MachineEmiFocusLookup<>(
                    familyId,
                    EmiRecipe.class,
                    family::lookup,
                    recipe -> recipe instanceof UnifiedMachineEmiRecipe summary && familyId.equals(summary.familyId()),
                    (recipe, index) -> new MachineEmiRecipe(
                            category, map, recipe, family.recipeId(recipe, index), ingredients, false));
        }
    }
}
