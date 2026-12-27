package gregtech.compat.emi;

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
import java.util.Locale;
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
 * Arc Welder recipe(s), builds exact {@link MachineEmiRecipe} pages with real EU/duration
 * parameters and replaces the generic cycling {@link ArcWelderEmiRecipe} templates while leaving
 * static machine rows and unrelated categories untouched. Non-narrowed or unrelated queries leave
 * the compact cycling templates intact as fallback.</p>
 */
public final class ArcWelderEmiFocusLookup implements DynamicCategoryLookup {
    public static final String LOOKUP_ID = "arc_welder";
    public static final ResourceLocation CATEGORY_ID =
            Mc.gregtechId(MachineRecipeMaps.ArcWelder.internalName.toLowerCase(Locale.ROOT));

    private final Function<FocusQuery, List<Recipe>> recipeResolver;
    private final Predicate<Object> templatePredicate;
    private final BiFunction<Recipe, Integer, Object> concreteFactory;

    ArcWelderEmiFocusLookup(
            Function<FocusQuery, List<Recipe>> recipeResolver,
            Predicate<Object> templatePredicate,
            BiFunction<Recipe, Integer, Object> concreteFactory) {
        this.recipeResolver = Objects.requireNonNull(recipeResolver, "recipeResolver");
        this.templatePredicate = Objects.requireNonNull(templatePredicate, "templatePredicate");
        this.concreteFactory = Objects.requireNonNull(concreteFactory, "concreteFactory");
    }

    /**
     * Installs or replaces the Arc Welder EMI focus lookup on {@code registry} for the given
     * Arc Welder category and reload-scoped {@link MachineEmiIngredients} cache.
     */
    public static void install(
            DynamicLookupRegistry registry, EmiRecipeCategory category, MachineEmiIngredients ingredients) {
        Objects.requireNonNull(registry, "registry");
        registry.registerCategoryLookup(EmiSupport.create(category, ingredients));
    }

    @Override
    public String lookupId() {
        return LOOKUP_ID;
    }

    @Override
    public ResourceLocation categoryId() {
        return CATEGORY_ID;
    }

    @Override
    public <R> List<R> transform(
            FocusQuery query, @Nullable RecipeManager manager, ViewerKind viewerKind, List<R> currentRecipes) {
        if (viewerKind != ViewerKind.EMI || query == null || query.isEmpty() || currentRecipes == null) {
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
            R built = buildConcrete(recipe, i);
            if (built != null) {
                concrete.add(built);
            }
        }
        if (concrete.isEmpty()) {
            return currentRecipes;
        }

        var merged = new ArrayList<R>(currentRecipes.size() + concrete.size());
        int insertIndex = -1;
        for (R existing : currentRecipes) {
            if (templatePredicate.test(existing)) {
                if (insertIndex < 0) {
                    insertIndex = merged.size();
                }
                continue;
            }
            merged.add(existing);
        }
        if (insertIndex >= 0) {
            merged.addAll(insertIndex, concrete);
        } else {
            merged.addAll(concrete);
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
        if (query == null || query.isEmpty()) {
            return List.of();
        }
        if (query.isOutput()) {
            return query.isItem() ? deduplicate(byOutput.apply(query.item())) : List.of();
        }
        if (query.isInput()) {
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
            if (query.isItem()) {
                return deduplicate(byInput.apply(query.item()));
            }
        }
        return List.of();
    }

    private static List<Recipe> resolveNarrowCandidates(
            List<ItemStack> candidates, Function<ItemStack, List<Recipe>> byInput) {
        List<Recipe> narrowed = null;
        Set<String> narrowedKeys = null;
        for (ItemStack candidate : candidates) {
            if (candidate == null || candidate.isEmpty()) {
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

    @SuppressWarnings("unchecked")
    private <R> @Nullable R buildConcrete(Recipe recipe, int index) {
        return (R) concreteFactory.apply(recipe, index);
    }

    /** Isolates EMI-typed recipe references so unit tests can load the lookup without EMI on the classpath. */
    private static final class EmiSupport {
        private EmiSupport() {}

        static ArcWelderEmiFocusLookup create(EmiRecipeCategory category, MachineEmiIngredients ingredients) {
            Objects.requireNonNull(category, "category");
            Objects.requireNonNull(ingredients, "ingredients");
            return new ArcWelderEmiFocusLookup(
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
                            ingredients));
        }
    }
}
