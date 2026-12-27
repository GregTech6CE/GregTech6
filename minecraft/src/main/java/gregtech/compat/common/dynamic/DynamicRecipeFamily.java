package gregtech.compat.common.dynamic;

import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * Service provider interface for one dynamic crafting recipe family shared by EMI and JEI.
 */
public interface DynamicRecipeFamily {
    /** Stable unique identifier for this family (e.g. {@code "manual_tools"}, {@code "electric_tools"}). */
    String familyId();

    /**
     * Returns {@code true} for native vanilla/custom representative recipes that should be hidden
     * from EMI and JEI because this family owns their display and the live recipe in
     * {@code manager} is still the expected native recipe type.
     */
    default boolean hidesNativeRecipe(ResourceLocation id, @Nullable RecipeManager manager) {
        return false;
    }

    /** Clears any per-reload lookup caches held by this family. */
    default void invalidateCache() {}

    /** Compact fallback summary/cycling specs registered statically during EMI reload. */
    List<CraftingDisplaySpec> staticEmiSpecs(@Nullable RecipeManager manager);

    /**
     * Returns {@code true} when {@link #staticEmiSpecs(RecipeManager)} already registers every
     * exact recipe for this family (for example {@code FormConversion} keeping static EMI BoM
     * trees). Viewers that preload {@code staticEmiSpecs} skip runtime focus lookups for complete
     * static families so static BoM identity and resource-pack filters remain authoritative, while
     * lazy viewers (such as JEI) continue querying {@link #lookup(FocusQuery, RecipeManager)}.
     */
    default boolean staticSpecsAreComplete() {
        return false;
    }

    /** Resolves focus-specific recipes on demand for both JEI and EMI focus lookups. */
    LookupResult lookup(FocusQuery query, @Nullable RecipeManager manager);

    /**
     * Result of a per-family focus lookup. When {@code specs} is non-empty and
     * {@code replaceStaticSummaries} is {@code true}, EMI removes static summary recipes belonging
     * to the same {@link #familyId()} from the displayed result list.
     */
    record LookupResult(List<CraftingDisplaySpec> specs, boolean replaceStaticSummaries) {
        public static final LookupResult EMPTY = new LookupResult(List.of(), false);

        public LookupResult {
            specs = List.copyOf(specs);
        }

        public boolean isEmpty() {
            return specs.isEmpty();
        }

        public static LookupResult exact(List<CraftingDisplaySpec> specs) {
            return specs.isEmpty() ? EMPTY : new LookupResult(specs, true);
        }

        public static LookupResult append(List<CraftingDisplaySpec> specs) {
            return specs.isEmpty() ? EMPTY : new LookupResult(specs, false);
        }
    }
}
