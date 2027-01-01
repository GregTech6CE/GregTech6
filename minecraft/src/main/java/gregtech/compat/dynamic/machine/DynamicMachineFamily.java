package gregtech.compat.dynamic.machine;

import gregtech.compat.dynamic.FocusQuery;
import gregtech.compat.dynamic.machine.families.MachineFamilySupport;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Service provider interface for one dynamic machine recipe family shared by EMI and JEI.
 *
 * <p>Mirrors {@code DynamicCraftingFamily} for GT6CE's own {@link RecipeMap} machines without
 * vanilla crafting-grid or {@code RecipeManager} constraints. EMI pre-registers compact
 * {@link #viewerTemplates()} summaries as fallback and resource-pack filter anchors, then replaces
 * surviving templates with concrete {@link Recipe} rows on focus ({@code supportsRecipeTree() ==
 * false}). JEI browses {@link #representativeRecipes()} unfocused and queries {@link #lookup}
 * lazily per focus.</p>
 */
public interface DynamicMachineFamily {
    /** Stable unique identifier for this family (e.g. {@code "arc_welder"}). */
    String familyId();

    /** Target GT6CE machine {@link RecipeMap} owning this dynamic family. */
    RecipeMap recipeMap();

    /**
     * Monotonic state version for live rule/filter changes external to
     * {@code DynamicLookupRegistry#invalidateCaches()}. Viewers incorporate this into hot-lookup
     * cache keys so dynamic updates take effect immediately.
     */
    default long stateVersion() {
        return 0L;
    }

    /** Clears any per-reload lookup or viewer-template caches held by this family. */
    default void invalidateCache() {}

    /** Compact aggregated templates registered statically in EMI as fallback and filter anchors. */
    List<MachineDisplaySpec> viewerTemplates();

    /**
     * Representative recipes shown during unfocused JEI browsing. Defaults to the first variant of
     * each entry in {@link #viewerTemplates()}.
     */
    default List<Recipe> representativeRecipes() {
        List<MachineDisplaySpec> templates = viewerTemplates();
        if (templates.isEmpty()) {
            return List.of();
        }
        var reps = new ArrayList<Recipe>(templates.size());
        for (MachineDisplaySpec spec : templates) {
            reps.add(spec.representative());
        }
        return List.copyOf(reps);
    }

    /** Resolves concrete machine recipes on demand for both EMI and JEI focus lookups. */
    List<Recipe> lookup(FocusQuery query);

    /**
     * Deterministic synthetic EMI recipe ID (with leading {@code '/'}) for one concrete focus row.
     * Structured IDs keep the door open for future on-demand ID resolution without changing viewer
     * adapters.
     */
    default ResourceLocation recipeId(Recipe recipe, int index) {
        return MachineFamilySupport.dynamicRecipeId(familyId(), recipe, index);
    }

    /** Optional on-demand preview recipe for {@code MaterialAtlas} item output lookups. */
    default @Nullable Recipe previewFor(ItemStack output) {
        return null;
    }

    /** Optional on-demand preview recipe for {@code MaterialAtlas} fluid output lookups. */
    default @Nullable Recipe previewFor(FluidAmount output) {
        return null;
    }
}
