package gregtech.compat.common.dynamic;

import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * Generic focus extension hook for non-crafting viewer categories (such as material/ore atlas
 * ordering and dynamic machine lookups) sharing the same {@link DynamicLookupRegistry} bus without
 * adding viewer-specific mixins.
 */
public interface DynamicCategoryLookup {
    enum ViewerKind {
        EMI,
        JEI
    }

    /** Stable unique identifier for this handler (e.g. {@code "material_atlas"}, {@code "arc_welder"}). */
    String lookupId();

    /** Execution priority; lower numbers run earlier. Ties break by registration order. */
    default int priority() {
        return 0;
    }

    /** Optional target viewer category id, or {@code null} to inspect any lookup result list. */
    default @Nullable ResourceLocation categoryId() {
        return null;
    }

    /**
     * Transforms a viewer's current lookup result list for {@code query} (reordering, replacing,
     * or injecting dynamic entries). Implementations that do not handle {@code viewerKind} or find
     * no change return {@code currentRecipes} unchanged.
     */
    <R> List<R> transform(
            FocusQuery query, @Nullable RecipeManager manager, ViewerKind viewerKind, List<R> currentRecipes);
}
