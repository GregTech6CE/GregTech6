package gregtech.engine.recipe;

import gregtech.bridge.stack.StackCompat;
import gregtech.engine.fluid.FluidAmount;
import java.util.List;

/** Pure, bounded planning of fluid fuel charges before the input or any exhaust tank changes. */
public final class FluidFuelBatch {
    public record Plan(FluidAmount input, FluidAmount output, long energy, int charges) {}

    private FluidFuelBatch() {}

    public record MultiPlan(FluidAmount input, List<FluidAmount> outputs, long energy, int charges) {}

    public static Plan plan(
            Recipe recipe, FluidAmount input, FluidAmount output, int capacity, long needed, int efficiency) {
        var plan = plan(recipe, input, List.of(output), new int[] {capacity}, needed, efficiency);
        return plan == null ? null : new Plan(plan.input(), plan.outputs().get(0), plan.energy(), plan.charges());
    }

    public static MultiPlan plan(
            Recipe recipe,
            FluidAmount input,
            List<FluidAmount> outputs,
            int[] capacities,
            long needed,
            int efficiency) {
        int cost = RecipeInputs.singleFluidCost(recipe);
        if (cost <= 0
                || !recipe.enabled
                || recipe.fakeRecipe
                || recipe.energyPerTick >= 0
                || recipe.itemOutputs.length != 0
                || recipe.fluidOutputs.length > outputs.size()
                || capacities.length != outputs.size()
                || needed <= 0
                || efficiency <= 0) return null;
        long energy = FluidFuelChargeMath.energy(recipe.energyPerTick, recipe.durationTicks, efficiency);
        if (energy <= 0) return null;
        int target = (int) Math.min(Integer.MAX_VALUE, needed / energy + (needed % energy == 0 ? 0 : 1));
        for (int i = 0; i < recipe.fluidOutputs.length; i++) {
            var exhaust = recipe.fluidOutputs[i];
            var output = outputs.get(i);
            if (exhaust.isEmpty()) continue;
            if (!output.isEmpty() && !StackCompat.sameFluid(output, exhaust)) return null;
            target = Math.min(target, (int) (Math.max(0L, capacities[i] - output.amount()) / exhaust.amount()));
        }
        target = (int) Math.min(target, Long.MAX_VALUE / energy);
        int charges = Math.min(target, input.amountInt() / cost);
        if (charges == 0) return null;
        var remaining = RecipeInputs.consume(recipe, List.of(), List.of(input), charges);
        if (remaining == null) return null;
        var products = new java.util.ArrayList<FluidAmount>();
        for (int i = 0; i < outputs.size(); i++) {
            var product = outputs.get(i);
            if (i < recipe.fluidOutputs.length && !recipe.fluidOutputs[i].isEmpty()) {
                var exhaust = recipe.fluidOutputs[i];
                long added = exhaust.amount() * charges;
                product = product.isEmpty() ? exhaust.withAmount(added) : product.plus(added);
            }
            products.add(product);
        }
        return new MultiPlan(remaining.fluids().get(0), List.copyOf(products), energy * charges, charges);
    }
}
