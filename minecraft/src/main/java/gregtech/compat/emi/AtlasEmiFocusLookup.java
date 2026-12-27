package gregtech.compat.emi;

import gregtech.compat.common.MaterialAtlas;
import gregtech.compat.common.dynamic.DynamicCategoryLookup;
import gregtech.compat.common.dynamic.DynamicLookupRegistry;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.engine.fluid.FluidAmount;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * EMI focus lookup for {@link MaterialAtlas} pages.
 *
 * <p>On {@code OUTPUT} ({@code R}) focus, reorders {@link MaterialAtlas.Kind#ORE} pages using the
 * same primary-material-first semantics as JEI's {@code AtlasVariantLookup} so mutually-byproduct
 * ores each rank first for their own focus, and lazy-matches arbitrary host-rock ore variants on
 * both {@code OUTPUT} and {@code INPUT} ({@code U}) focus so {@link AtlasEmiRecipe} does not need
 * to expand every ore block state during EMI reload.</p>
 */
public final class AtlasEmiFocusLookup implements DynamicCategoryLookup {
    public static final String LOOKUP_ID = "material_atlas";

    record PageKey(MaterialAtlas.Kind kind, Object token) {}

    interface PageSource {
        List<PageKey> orePagesForOutput(ItemStack stack);

        List<PageKey> orePagesForFluidOutput(FluidAmount fluid);

        @Nullable
        PageKey variantPage(MaterialAtlas.Kind kind, ItemStack stack);
    }

    private final PageSource source;
    private final Function<Object, @Nullable PageKey> pageExtractor;
    private final Function<PageKey, @Nullable Object> recipeResolver;

    AtlasEmiFocusLookup(
            PageSource source,
            Function<Object, @Nullable PageKey> pageExtractor,
            Function<PageKey, @Nullable Object> recipeResolver) {
        this.source = Objects.requireNonNull(source, "source");
        this.pageExtractor = Objects.requireNonNull(pageExtractor, "pageExtractor");
        this.recipeResolver = Objects.requireNonNull(recipeResolver, "recipeResolver");
    }

    /**
     * Installs or replaces the {@link MaterialAtlas} EMI focus lookup on {@code registry} backed
     * by the registered {@link AtlasEmiRecipe} instances from {@link AtlasEmiRecipe#register}.
     */
    public static void install(
            DynamicLookupRegistry registry,
            MaterialAtlas atlas,
            Map<MaterialAtlas.Page, AtlasEmiRecipe> recipesByPage) {
        Objects.requireNonNull(registry, "registry");
        registry.registerCategoryLookup(EmiSupport.create(atlas, recipesByPage));
    }

    /**
     * Returns whether {@link AtlasEmiRecipe} must fall back to pre-expanding every host-rock
     * {@code OreBlock} state into EMI's static indices (only when {@link EmiFocusHook} is inactive).
     */
    static boolean shouldExpandOreHosts() {
        return !EmiFocusHook.isEnabled();
    }

    @Override
    public String lookupId() {
        return LOOKUP_ID;
    }

    @Override
    public <R> List<R> transform(
            FocusQuery query, @Nullable RecipeManager manager, ViewerKind viewerKind, List<R> currentRecipes) {
        if (viewerKind != ViewerKind.EMI || query == null || query.isEmpty() || currentRecipes == null) {
            return currentRecipes;
        }
        if (query.isOutput()) {
            return transformOutputs(query, currentRecipes);
        }
        if (query.isInput()) {
            return transformInputs(query, currentRecipes);
        }
        return currentRecipes;
    }

    private <R> List<R> transformOutputs(FocusQuery query, List<R> currentRecipes) {
        List<PageKey> desiredOrePages;
        PageKey variantMaterialPage = null;
        if (query.isFluid()) {
            desiredOrePages = source.orePagesForFluidOutput(query.fluid());
        } else if (query.isItem()) {
            ItemStack focused = query.item();
            desiredOrePages = source.orePagesForOutput(focused);
            variantMaterialPage = source.variantPage(MaterialAtlas.Kind.MATERIAL, focused);
        } else {
            return currentRecipes;
        }

        boolean hasDesiredOre = desiredOrePages != null && !desiredOrePages.isEmpty();
        if (!hasDesiredOre && variantMaterialPage == null) {
            return currentRecipes;
        }

        var existingOreOrder = new ArrayList<PageKey>();
        var existingOreByPage = new HashMap<PageKey, R>();
        boolean hasVariantMaterial = false;
        for (R recipe : currentRecipes) {
            PageKey key = pageExtractor.apply(recipe);
            if (key == null) {
                continue;
            }
            if (key.kind() == MaterialAtlas.Kind.ORE) {
                existingOreOrder.add(key);
                existingOreByPage.putIfAbsent(key, recipe);
            } else if (variantMaterialPage != null && variantMaterialPage.equals(key)) {
                hasVariantMaterial = true;
            }
        }

        var orderedOreRecipes = new ArrayList<R>();
        var orderedOrePages = new ArrayList<PageKey>();
        var seenOre = new HashSet<PageKey>();
        if (hasDesiredOre) {
            for (PageKey desired : desiredOrePages) {
                if (desired == null || !seenOre.add(desired)) {
                    continue;
                }
                R recipe = existingOreByPage.get(desired);
                if (recipe == null) {
                    recipe = resolveRecipe(desired);
                }
                if (recipe != null) {
                    orderedOreRecipes.add(recipe);
                    orderedOrePages.add(desired);
                }
            }
        }
        for (PageKey existing : existingOreOrder) {
            if (seenOre.add(existing)) {
                R recipe = existingOreByPage.get(existing);
                if (recipe != null) {
                    orderedOreRecipes.add(recipe);
                    orderedOrePages.add(existing);
                }
            }
        }

        R missingMaterialRecipe =
                variantMaterialPage != null && !hasVariantMaterial ? resolveRecipe(variantMaterialPage) : null;
        boolean oreChanged = !orderedOrePages.equals(existingOreOrder);
        if (!oreChanged && missingMaterialRecipe == null) {
            return currentRecipes;
        }

        var result = new ArrayList<R>(currentRecipes.size() + orderedOreRecipes.size() + 1);
        boolean insertedOre = false;
        for (R recipe : currentRecipes) {
            PageKey key = pageExtractor.apply(recipe);
            if (key != null && key.kind() == MaterialAtlas.Kind.ORE) {
                if (!insertedOre) {
                    result.addAll(orderedOreRecipes);
                    insertedOre = true;
                }
                continue;
            }
            result.add(recipe);
        }
        if (!insertedOre && !orderedOreRecipes.isEmpty()) {
            result.addAll(orderedOreRecipes);
        }
        if (missingMaterialRecipe != null) {
            result.add(missingMaterialRecipe);
        }
        return result;
    }

    private <R> List<R> transformInputs(FocusQuery query, List<R> currentRecipes) {
        List<ItemStack> candidates = query.candidateItems();
        if (candidates.isEmpty() && query.isItem()) {
            candidates = List.of(query.item());
        }
        if (candidates.isEmpty()) {
            return currentRecipes;
        }

        var wanted = new LinkedHashSet<PageKey>();
        for (ItemStack candidate : candidates) {
            if (candidate == null || candidate.isEmpty()) {
                continue;
            }
            PageKey materialPage = source.variantPage(MaterialAtlas.Kind.MATERIAL, candidate);
            if (materialPage != null) {
                wanted.add(materialPage);
            }
            PageKey orePage = source.variantPage(MaterialAtlas.Kind.ORE, candidate);
            if (orePage != null) {
                wanted.add(orePage);
            }
        }
        if (wanted.isEmpty()) {
            return currentRecipes;
        }

        var existingPages = new HashSet<PageKey>();
        for (R recipe : currentRecipes) {
            PageKey key = pageExtractor.apply(recipe);
            if (key != null) {
                existingPages.add(key);
            }
        }

        var additions = new ArrayList<R>();
        for (PageKey page : wanted) {
            if (existingPages.contains(page)) {
                continue;
            }
            R recipe = resolveRecipe(page);
            if (recipe != null) {
                additions.add(recipe);
            }
        }
        if (additions.isEmpty()) {
            return currentRecipes;
        }

        var result = new ArrayList<R>(currentRecipes.size() + additions.size());
        result.addAll(currentRecipes);
        result.addAll(additions);
        return result;
    }

    @SuppressWarnings("unchecked")
    private <R> @Nullable R resolveRecipe(PageKey key) {
        return (R) recipeResolver.apply(key);
    }

    /** Isolates EMI-typed recipe references so unit tests can load the lookup without EMI on the classpath. */
    private static final class EmiSupport {
        private EmiSupport() {}

        static AtlasEmiFocusLookup create(MaterialAtlas atlas, Map<MaterialAtlas.Page, AtlasEmiRecipe> recipesByPage) {
            Objects.requireNonNull(atlas, "atlas");
            Objects.requireNonNull(recipesByPage, "recipesByPage");
            var snapshot = Map.copyOf(recipesByPage);
            PageSource source = new PageSource() {
                @Override
                public List<PageKey> orePagesForOutput(ItemStack stack) {
                    return wrapPages(atlas.orePagesForOutput(stack));
                }

                @Override
                public List<PageKey> orePagesForFluidOutput(FluidAmount fluid) {
                    return wrapPages(atlas.orePagesForFluidOutput(fluid));
                }

                @Override
                public @Nullable PageKey variantPage(MaterialAtlas.Kind kind, ItemStack stack) {
                    MaterialAtlas.Page page = atlas.variantPage(kind, stack);
                    return page == null ? null : toKey(page);
                }
            };
            return new AtlasEmiFocusLookup(
                    source,
                    recipe -> recipe instanceof AtlasEmiRecipe atlasRecipe ? toKey(atlasRecipe.page()) : null,
                    key -> snapshot.get(key.token()));
        }

        private static PageKey toKey(MaterialAtlas.Page page) {
            return new PageKey(page.kind(), page);
        }

        private static List<PageKey> wrapPages(List<MaterialAtlas.Page> pages) {
            if (pages.isEmpty()) {
                return List.of();
            }
            var wrapped = new ArrayList<PageKey>(pages.size());
            for (MaterialAtlas.Page page : pages) {
                wrapped.add(toKey(page));
            }
            return wrapped;
        }
    }
}
