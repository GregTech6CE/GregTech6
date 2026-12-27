package gregtech.compat.common.dynamic;

import java.util.List;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * Generic focus extension hook for non-crafting viewer categories (such as material/ore atlas
 * ordering and dynamic machine lookups) sharing the same {@link DynamicLookupRegistry} bus without
 * adding viewer-specific mixins.
 */
public interface DynamicCategoryLookup<R> {
    /** Stable unique identifier for this handler (e.g. {@code "material_atlas"}, {@code "arc_welder"}). */
    String lookupId();

    /** Execution priority; lower numbers run earlier. Ties break by registration order. */
    default int priority() {
        return 0;
    }

    /** Runtime recipe element type accepted and returned by {@link #transform}. */
    Class<R> recipeType();

    /**
     * Transforms a viewer's current lookup result list for {@code query} (reordering, replacing,
     * or injecting dynamic entries). Implementations that find no change return
     * {@code currentRecipes} unchanged.
     */
    List<R> transform(FocusQuery query, @Nullable RecipeManager manager, List<R> currentRecipes);
}
