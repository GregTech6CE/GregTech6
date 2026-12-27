package gregtech.compat.emi;

import dev.emi.emi.api.recipe.EmiRecipe;
import gregtech.compat.common.MaterialAtlas;
import gregtech.compat.common.dynamic.DynamicCategoryLookup;
import gregtech.compat.common.dynamic.DynamicLookupRegistry;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.engine.fluid.FluidAmount;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * EMI focus lookup for {@link MaterialAtlas} pages.
 *
 * <p>On {@code OUTPUT} ({@code R}) focus, reorders {@link MaterialAtlas.Kind#ORE} pages already
 * present in EMI's filtered result list using primary-material-first semantics so mutually-byproduct
 * ores each rank first for their own focus. Never re-injects pages removed by EMI resource-pack
 * recipe filters.</p>
 */
public final class AtlasEmiFocusLookup<R> implements DynamicCategoryLookup<R> {
    public static final String LOOKUP_ID = "material_atlas";

    record PageKey(MaterialAtlas.Kind kind, Object token) {}

    interface PageSource {
        List<PageKey> orePagesForOutput(ItemStack stack);

        List<PageKey> orePagesForFluidOutput(FluidAmount fluid);
    }

    private final Class<R> recipeType;
    private final PageSource source;
    private final Function<R, @Nullable PageKey> pageExtractor;

    AtlasEmiFocusLookup(Class<R> recipeType, PageSource source, Function<R, @Nullable PageKey> pageExtractor) {
        this.recipeType = Objects.requireNonNull(recipeType, "recipeType");
        this.source = Objects.requireNonNull(source, "source");
        this.pageExtractor = Objects.requireNonNull(pageExtractor, "pageExtractor");
    }

    /** Installs or replaces the {@link MaterialAtlas} EMI focus lookup on {@code registry}. */
    public static void install(DynamicLookupRegistry registry, MaterialAtlas atlas) {
        Objects.requireNonNull(registry, "registry");
        registry.registerCategoryLookup(EmiSupport.create(atlas));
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
        if (!query.isOutput() || query.isEmpty() || currentRecipes.isEmpty()) {
            return currentRecipes;
        }
        List<PageKey> desiredOrePages;
        if (query.isFluid()) {
            desiredOrePages = source.orePagesForFluidOutput(query.fluid());
        } else if (query.isItem()) {
            desiredOrePages = source.orePagesForOutput(query.item());
        } else {
            return currentRecipes;
        }
        if (desiredOrePages.isEmpty()) {
            return currentRecipes;
        }

        var existingOreOrder = new ArrayList<PageKey>();
        var existingOreByPage = new HashMap<PageKey, R>();
        for (R recipe : currentRecipes) {
            PageKey key = pageExtractor.apply(recipe);
            if (key != null && key.kind() == MaterialAtlas.Kind.ORE) {
                existingOreOrder.add(key);
                existingOreByPage.putIfAbsent(key, recipe);
            }
        }
        if (existingOreOrder.size() <= 1) {
            return currentRecipes;
        }

        var orderedOreRecipes = new ArrayList<R>(existingOreOrder.size());
        var orderedOrePages = new ArrayList<PageKey>(existingOreOrder.size());
        var seenOre = new HashSet<PageKey>(existingOreOrder.size());
        for (PageKey desired : desiredOrePages) {
            if (!seenOre.add(desired)) {
                continue;
            }
            R recipe = existingOreByPage.get(desired);
            if (recipe != null) {
                orderedOreRecipes.add(recipe);
                orderedOrePages.add(desired);
            }
        }
        for (PageKey existing : existingOreOrder) {
            if (seenOre.add(existing)) {
                orderedOreRecipes.add(existingOreByPage.get(existing));
                orderedOrePages.add(existing);
            }
        }
        if (orderedOrePages.equals(existingOreOrder)) {
            return currentRecipes;
        }

        var result = new ArrayList<R>(currentRecipes.size());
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
        return result;
    }

    /** Isolates EMI-typed recipe references so unit tests can load the lookup without EMI on the classpath. */
    private static final class EmiSupport {
        private EmiSupport() {}

        static AtlasEmiFocusLookup<EmiRecipe> create(MaterialAtlas atlas) {
            Objects.requireNonNull(atlas, "atlas");
            PageSource pageSource = new PageSource() {
                @Override
                public List<PageKey> orePagesForOutput(ItemStack stack) {
                    var pages = atlas.orePagesForOutput(stack);
                    if (pages.isEmpty()) {
                        return List.of();
                    }
                    var keys = new ArrayList<PageKey>(pages.size());
                    for (MaterialAtlas.Page page : pages) {
                        keys.add(new PageKey(MaterialAtlas.Kind.ORE, page));
                    }
                    return keys;
                }

                @Override
                public List<PageKey> orePagesForFluidOutput(FluidAmount fluid) {
                    var pages = atlas.orePagesForFluidOutput(fluid);
                    if (pages.isEmpty()) {
                        return List.of();
                    }
                    var keys = new ArrayList<PageKey>(pages.size());
                    for (MaterialAtlas.Page page : pages) {
                        keys.add(new PageKey(MaterialAtlas.Kind.ORE, page));
                    }
                    return keys;
                }
            };
            return new AtlasEmiFocusLookup<>(EmiRecipe.class, pageSource, recipe -> {
                if (recipe instanceof AtlasEmiRecipe atlasRecipe) {
                    MaterialAtlas.Page page = atlasRecipe.page();
                    return new PageKey(page.kind(), page);
                }
                return null;
            });
        }
    }
}
