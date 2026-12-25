/* GregTech-6 Team / Gregorius Techneticies; LGPL-3.0-or-later. */
package gregtech.engine.fluid;

import gregtech.engine.multiblock.HeatExchangerRules;
import gregtech.engine.recipe.*;
import gregtech.engine.stack.StackCompat;

/** One native fluid/recipe boundary for both sizes of original heat exchanger. */
public final class HotFluidFuelCycle {

    private HotFluidFuelCycle() {}

    public record Result(long heat, Recipe recipe, boolean active) {}

    public static Result charge(
            HeatExchangerRules.Settings settings,
            FluidTankGT hot,
            FluidTankGT cold,
            long heat,
            long history,
            Recipe lastRecipe) {
        var idleResult = new Result(heat, lastRecipe, false);
        var map = RecipeMap.RECIPE_MAPS.get(settings.fuelMap());
        if (hot.isEmpty() || map == null) return idleResult;
        Recipe fuelRecipe = map.recipeRows.contains(lastRecipe) && matches(lastRecipe, hot) ? lastRecipe : null;
        if (fuelRecipe == null) {
            var candidates = map.fluidInputCandidates(hot.getFluidLong());
            Iterable<Recipe> rows = candidates != null ? candidates : map.recipeRows;
            for (var candidate : rows)
                if (matches(candidate, hot)) {
                    fuelRecipe = candidate;
                    break;
                }
            if (fuelRecipe == null) {
                // A configurable map may contain presence-only rows. Reject without purging their fluid.
                for (var candidate : rows)
                    if (matchesFluid(candidate, hot) && candidate.isPresenceFluidInput(0)) return idleResult;
                hot.setEmpty();
                return idleResult;
            }
        }
        var output = fuelRecipe.fluidOutputs.length == 0 ? FluidAmount.EMPTY : fuelRecipe.fluidOutputs[0];
        if (!output.isEmpty() && !cold.isEmpty() && !StackCompat.sameFluid(cold.getFluidLong(), output))
            return idleResult;
        var plan = HeatExchangerRules.charge(
                hot.getAmount(),
                fuelRecipe.fluidInputs[0].amountInt(),
                cold.getAmount(),
                output.amountInt(),
                heat,
                settings.bufferTarget(),
                fuelRecipe.energyPerTick,
                fuelRecipe.durationTicks,
                settings.efficiency());
        if (plan == null) {
            if (hot.getAmount() < fuelRecipe.fluidInputs[0].amountInt() && history == 0) hot.setEmpty();
            return idleResult;
        }
        hot.remove(plan.inputUsed());
        if (plan.outputMade() > 0) cold.setFluid(output, cold.getAmount() + plan.outputMade());
        return new Result(heat + plan.energyAdded(), fuelRecipe, true);
    }

    private static boolean matches(Recipe recipe, FluidTankGT hot) {
        return matchesFluid(recipe, hot) && !recipe.isPresenceFluidInput(0);
    }

    private static boolean matchesFluid(Recipe recipe, FluidTankGT hot) {
        return recipe != null
                && recipe.enabled
                && !recipe.fakeRecipe
                && recipe.itemInputs.length == 0
                && recipe.fluidInputs.length == 1
                && !recipe.fluidInputs[0].isEmpty()
                && recipe.matchesFluidInput(0, hot.getFluidLong());
    }
}
