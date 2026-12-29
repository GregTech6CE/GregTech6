package gregtech.compat.emi;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import gregtech.bridge.platform.Mc;
import gregtech.compat.common.dynamic.DynamicCategoryLookup;
import gregtech.compat.common.dynamic.DynamicLookupRegistry;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.recipe.ArcWelderRecipes;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.recipe.Recipe;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * EMI focus lookup for dynamic EU Arc Welder recipes.
 *
 * <p>Reuses {@link ArcWelderRecipes}'s exact focus queries (shared with {@code ArcWelderJeiPlugin}):
 * when a focused weldable item, output, programmed circuit, or shielding gas resolves to concrete
 * Arc Welder recipe(s) and at least one {@link ArcWelderEmiRecipe} template survived EMI's recipe
 * filters in {@code currentRecipes}, replaces the cycling template(s) with exact
 * {@link MachineEmiRecipe} pages ({@code supportsRecipeTree() == false}). If a resource pack
 * filtered out the Arc Welder templates/category, nothing is re-injected.</p>
 */
public final class ArcWelderEmiFocusLookup<R> implements DynamicCategoryLookup<R> {
    public static final String LOOKUP_ID = "arc_welder";

    private final Class<R> recipeType;
    private final Function<FocusQuery, List<Recipe>> recipeResolver;
    private final Predicate<R> templatePredicate;
    private final BiFunction<Recipe, Integer, @Nullable R> concreteFactory;

    ArcWelderEmiFocusLookup(
            Class<R> recipeType,
            Function<FocusQuery, List<Recipe>> recipeResolver,
            Predicate<R> templatePredicate,
            BiFunction<Recipe, Integer, @Nullable R> concreteFactory) {
        this.recipeType = Objects.requireNonNull(recipeType, "recipeType");
        this.recipeResolver = Objects.requireNonNull(recipeResolver, "recipeResolver");
        this.templatePredicate = Objects.requireNonNull(templatePredicate, "templatePredicate");
        this.concreteFactory = Objects.requireNonNull(concreteFactory, "concreteFactory");
    }

    /**
     * Installs or replaces the Arc Welder EMI focus lookup on {@code registry} for the given
     * Arc Welder category and reload-scoped {@link MachineIngredientResolver} cache.
     */
    public static void install(
            DynamicLookupRegistry registry, EmiRecipeCategory category, MachineIngredientResolver ingredients) {
        Objects.requireNonNull(registry, "registry");
        registry.registerCategoryLookup(EmiSupport.create(category, ingredients));
    }

    @Override
    public String lookupId() {
        return LOOKUP_ID;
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

    /**
     * Resolves concrete Arc Welder recipes for a focus query using {@link ArcWelderRecipes}'s
     * shared query methods. Multi-candidate input ingredients narrow only when all matching
     * candidates agree on the same deduplicated recipe set (e.g. unified material aliases); broad
     * multi-material tags return empty so compact cycling templates stay intact.
     */
    static List<Recipe> resolveQuery(
            FocusQuery query,
            Function<ItemStack, List<Recipe>> byOutput,
            Function<ItemStack, List<Recipe>> byInput,
            Function<FluidAmount, List<Recipe>> byFluid) {
        if (query.isEmpty()) {
            return List.of();
        }
        if (query.isOutput()) {
            return query.isItem() ? deduplicate(byOutput.apply(query.item())) : List.of();
        }
        if (query.isFluid()) {
            return deduplicate(byFluid.apply(query.fluid()));
        }
        List<ItemStack> candidates = query.candidateItems();
        if (candidates.size() == 1) {
            return deduplicate(byInput.apply(candidates.get(0)));
        }
        if (candidates.size() > 1) {
            return resolveNarrowCandidates(candidates, byInput);
        }
        return query.isItem() ? deduplicate(byInput.apply(query.item())) : List.of();
    }

    private static List<Recipe> resolveNarrowCandidates(
            List<ItemStack> candidates, Function<ItemStack, List<Recipe>> byInput) {
        List<Recipe> narrowed = null;
        Set<String> narrowedKeys = null;
        for (ItemStack candidate : candidates) {
            if (candidate.isEmpty()) {
                continue;
            }
            List<Recipe> matched = deduplicate(byInput.apply(candidate));
            if (matched.isEmpty()) {
                continue;
            }
            Set<String> keys = signatures(matched);
            if (narrowed == null) {
                narrowed = matched;
                narrowedKeys = keys;
            } else if (!narrowedKeys.equals(keys)) {
                return List.of();
            }
        }
        return narrowed == null ? List.of() : narrowed;
    }

    private static List<Recipe> deduplicate(@Nullable List<Recipe> recipes) {
        if (recipes == null || recipes.isEmpty()) {
            return List.of();
        }
        var unique = new LinkedHashMap<String, Recipe>(recipes.size());
        for (Recipe recipe : recipes) {
            if (recipe != null) {
                unique.putIfAbsent(recipeSignature(recipe), recipe);
            }
        }
        return unique.isEmpty() ? List.of() : List.copyOf(unique.values());
    }

    private static Set<String> signatures(List<Recipe> recipes) {
        var keys = new LinkedHashSet<String>(recipes.size());
        for (Recipe recipe : recipes) {
            keys.add(recipeSignature(recipe));
        }
        return keys;
    }

    static ResourceLocation dynamicRecipeId(Recipe recipe, int index) {
        String outputHint = "recipe";
        if (recipe.itemOutputs != null) {
            for (ItemStack out : recipe.itemOutputs) {
                if (out != null && !out.isEmpty()) {
                    outputHint = BuiltInRegistries.ITEM.getKey(out.getItem()).getPath();
                    break;
                }
            }
        }
        String hash = Integer.toUnsignedString(recipeSignature(recipe).hashCode(), 36);
        return Mc.gregtechId("/arc_welder/focus/" + outputHint + "/" + index + "_" + hash);
    }

    private static String recipeSignature(Recipe recipe) {
        var sb = new StringBuilder(128);
        sb.append(recipe.energyPerTick).append('@').append(recipe.durationTicks).append("|in:");
        appendItems(sb, recipe.itemInputs);
        sb.append("|fin:");
        appendFluids(sb, recipe.fluidInputs);
        sb.append("|out:");
        appendItems(sb, recipe.itemOutputs);
        return sb.toString();
    }

    private static void appendItems(StringBuilder sb, @Nullable ItemStack[] stacks) {
        if (stacks == null) {
            return;
        }
        for (ItemStack stack : stacks) {
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            sb.append(BuiltInRegistries.ITEM.getKey(stack.getItem()))
                    .append('x')
                    .append(stack.getCount())
                    .append(';');
        }
    }

    private static void appendFluids(StringBuilder sb, @Nullable FluidAmount[] fluids) {
        if (fluids == null) {
            return;
        }
        for (FluidAmount fluid : fluids) {
            if (fluid == null || fluid.isEmpty()) {
                continue;
            }
            sb.append(BuiltInRegistries.FLUID.getKey(fluid.fluid()))
                    .append('x')
                    .append(fluid.amount())
                    .append(';');
        }
    }

    /** Isolates EMI-typed recipe references so unit tests can load the lookup without EMI on the classpath. */
    private static final class EmiSupport {
        private EmiSupport() {}

        static ArcWelderEmiFocusLookup<EmiRecipe> create(
                EmiRecipeCategory category, MachineIngredientResolver ingredients) {
            Objects.requireNonNull(category, "category");
            Objects.requireNonNull(ingredients, "ingredients");
            return new ArcWelderEmiFocusLookup<>(
                    EmiRecipe.class,
                    query -> resolveQuery(
                            query,
                            ArcWelderRecipes::recipesForOutput,
                            ArcWelderRecipes::recipesForInput,
                            ArcWelderRecipes::recipesForFluid),
                    recipe -> recipe instanceof ArcWelderEmiRecipe,
                    (recipe, index) -> new MachineEmiRecipe(
                            category,
                            MachineRecipeMaps.ArcWelder,
                            recipe,
                            dynamicRecipeId(recipe, index),
                            ingredients,
                            false));
        }
    }
}
