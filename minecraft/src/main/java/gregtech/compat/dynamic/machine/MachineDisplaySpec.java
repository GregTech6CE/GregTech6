package gregtech.compat.dynamic.machine;

import gregtech.compat.dynamic.CycleSpec;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import java.util.List;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;

/**
 * Viewer-neutral aggregated display specification for one dynamic machine recipe template.
 *
 * <p>Holds an ordered, non-empty list of concrete {@link Recipe} variants that cycle in lockstep
 * (inputs, outputs, and rendered energy/duration header) in EMI static fallback summaries while
 * exposing {@link #representative()} for JEI unfocused category browsing. All variants within one
 * template must keep the same non-empty item/fluid slot layout as {@link #representative()} (only
 * slot payloads, energy, and duration vary across frames).</p>
 */
public record MachineDisplaySpec(ResourceLocation id, String familyId, RecipeMap recipeMap, List<Recipe> variants) {
    public MachineDisplaySpec {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(familyId, "familyId");
        if (familyId.isBlank()) {
            throw new IllegalArgumentException("familyId must not be blank");
        }
        Objects.requireNonNull(recipeMap, "recipeMap");
        Objects.requireNonNull(variants, "variants");
        if (variants.isEmpty()) {
            throw new IllegalArgumentException("variants must not be empty");
        }
        variants = List.copyOf(variants);
    }

    /** Representative concrete recipe (first variant) used for base layout and JEI unfocused browsing. */
    public Recipe representative() {
        return variants.get(0);
    }

    /** Number of lockstep cycling variants in this template. */
    public int frameCount() {
        return variants.size();
    }

    /** Deterministic cycling specification driving slot and layout header lockstep in EMI. */
    public CycleSpec cycleSpec() {
        return new CycleSpec.FixedCount(variants.size());
    }
}
