/* GregTech-6 Team / Gregorius Techneticies; LGPL-3.0-or-later. */
package gregtech.engine.fluid;

import gregtech.bridge.stack.StackCompat;
import gregtech.engine.multiblock.HeatExchangerRules;
import gregtech.engine.recipe.RecipeInputs;
import gregtech.engine.recipe.RecipeMap;
import java.util.List;

/** One native fluid/recipe boundary for both sizes of original heat exchanger. */
public final class HotFluidFuelCycle {

    private HotFluidFuelCycle() {}

    public record Result(long heat, boolean active) {}

    private record Batch(HeatExchangerRules.Charge charge, FluidAmount output) {}

    public static Result charge(
            HeatExchangerRules.Settings settings, FluidTankGT hot, FluidTankGT cold, long heat, long history) {
        var idle = new Result(heat, false);
        var map = RecipeMap.RECIPE_MAPS.get(settings.fuelMap());
        if (hot.isEmpty() || map == null) return idle;
        var input = hot.getFluidLong();
        var fluids = List.of(input);
        var batch = map.planStaticRecipe(List.of(), fluids, row -> {
            int cost = RecipeInputs.singleFluidCost(row);
            if (cost == 0) return null;
            var output = row.fluidOutputs.length == 0 ? FluidAmount.EMPTY : row.fluidOutputs[0];
            if (!output.isEmpty() && !cold.isEmpty() && !StackCompat.sameFluid(cold.getFluidLong(), output))
                return null;
            var charge = HeatExchangerRules.charge(
                    input.amount(),
                    cost,
                    cold.getAmount(),
                    output.amountInt(),
                    heat,
                    settings.bufferTarget(),
                    row.energyPerTick,
                    row.durationTicks,
                    settings.efficiency());
            return charge == null ? null : new Batch(charge, output);
        });
        if (batch == null) {
            // Only an incomplete charge expires after 64 idle ticks. Backpressure never spoils it.
            if (!map.containsInput(input)
                    || history == 0 && map.findStaticRecipe(List.of(), fluids, row -> true) == null) hot.setEmpty();
            return idle;
        }
        var plan = batch.charge();
        hot.remove(plan.inputUsed());
        if (plan.outputMade() > 0) cold.setFluid(batch.output(), cold.getAmount() + plan.outputMade());
        return new Result(heat + plan.energyAdded(), true);
    }
}
