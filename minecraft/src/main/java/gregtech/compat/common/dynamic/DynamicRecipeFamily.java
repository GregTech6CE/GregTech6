package gregtech.compat.common.dynamic;

import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * Service provider interface for one dynamic crafting recipe family shared by EMI and JEI.
 */
public interface DynamicRecipeFamily {
    enum Tier {
        /** High-frequency base conversions eligible for optional static EMI registration and BoM. */
        TIER_1_BOM_CORE,
        /** Combinatorial deterministic recipes resolved on demand by focus, with minimal static summaries. */
        TIER_2_FOCUS_EXACT,
        /** Rule- or state-driven interactive recipes resolved per focus. */
        TIER_3_RULE_INTERACTIVE
    }

    /** Stable unique identifier for this family (e.g. {@code "manual_tools"}, {@code "electric_tools"}). */
    String familyId();

    Tier tier();

    /**
     * Returns {@code true} for native vanilla/custom representative recipes that should be hidden
     * from EMI and JEI because this family owns their display.
     */
    default boolean hidesNativeRecipe(ResourceLocation id) {
        return false;
    }

    /**
     * Specs registered statically during EMI reload:
     * <ul>
     *   <li>{@link Tier#TIER_1_BOM_CORE}: full static set when BoM coverage is required;</li>
     *   <li>{@link Tier#TIER_2_FOCUS_EXACT} / {@link Tier#TIER_3_RULE_INTERACTIVE}: compact
     *       fallback summary/cycling entries that also serve when focus hooks are disabled.</li>
     * </ul>
     */
    List<CraftingDisplaySpec> staticEmiSpecs(@Nullable RecipeManager manager);

    /**
     * Resolves focus-specific recipes on demand for both JEI and EMI focus lookups.
     */
    LookupResult lookup(FocusQuery query, @Nullable RecipeManager manager);

    /**
     * Result of a per-family focus lookup. When {@code specs} is non-empty and
     * {@code replaceStaticSummaries} is {@code true}, EMI removes static summary recipes belonging
     * to the same {@link #familyId()} from the displayed result list.
     */
    record LookupResult(List<CraftingDisplaySpec> specs, boolean replaceStaticSummaries) {
        public static final LookupResult EMPTY = new LookupResult(List.of(), false);

        public LookupResult {
            specs = specs == null ? List.of() : List.copyOf(specs);
        }

        public boolean isEmpty() {
            return specs.isEmpty();
        }

        public static LookupResult exact(List<CraftingDisplaySpec> specs) {
            return specs == null || specs.isEmpty() ? EMPTY : new LookupResult(specs, true);
        }

        public static LookupResult append(List<CraftingDisplaySpec> specs) {
            return specs == null || specs.isEmpty() ? EMPTY : new LookupResult(specs, false);
        }
    }
}
