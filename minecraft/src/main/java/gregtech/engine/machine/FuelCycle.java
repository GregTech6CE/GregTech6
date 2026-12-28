package gregtech.engine.machine;

import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidTank;
import gregtech.engine.machine.runtime.Change;
import gregtech.engine.machine.runtime.PartContext;
import gregtech.engine.recipe.FluidFuelBatch;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;

/** Plans a complete fuel batch against the live exhaust tanks. Emitting the energy is a separate step. */
public final class FuelCycle {
    private final PartContext context;
    private final GTFluidTank fuel;
    private final List<GTFluidTank> exhaust;
    private final GeneratedEnergy output;
    private final int efficiency;
    private final Runnable batch = this::burnBatch;

    @Nullable
    private final RecipeMap recipes;

    public FuelCycle(
            PartContext context,
            @Nullable RecipeMap recipes,
            int efficiency,
            GTFluidTank fuel,
            List<GTFluidTank> exhaust,
            GeneratedEnergy output) {
        this.context = context;
        this.recipes = recipes;
        this.efficiency = efficiency;
        this.fuel = fuel;
        this.exhaust = List.copyOf(exhaust);
        this.output = output;
    }

    public void burn() {
        if (recipes != null && !fuel.isEmpty() && output.needed() > 0) context.batch(batch);
    }

    private void burnBatch() {
        long needed = output.needed();
        FluidAmount input = fuel.getFluid();
        var outputs = new ArrayList<FluidAmount>(exhaust.size());
        int[] capacities = new int[exhaust.size()];
        for (int i = 0; i < exhaust.size(); i++) {
            outputs.add(exhaust.get(i).getFluid());
            capacities[i] = exhaust.get(i).getCapacity();
        }
        var candidates = recipes.fluidInputCandidates(input);
        Iterable<Recipe> rows = candidates != null ? candidates : recipes.recipeRows;
        for (Recipe recipe : rows) {
            var plan = FluidFuelBatch.plan(recipe, input, outputs, capacities, needed, efficiency);
            if (plan == null) continue;
            // Matching can call recipe predicates. Never apply a stale plan over changed resources.
            if (fuel.getFluid() != input || output.needed() != needed) return;
            for (int i = 0; i < exhaust.size(); i++) {
                var tank = exhaust.get(i);
                if (tank.getFluid() != outputs.get(i) || tank.getCapacity() != capacities[i]) return;
            }
            if (!output.generate(plan.energy())) continue;
            fuel.setFluid(plan.input());
            for (int i = 0; i < exhaust.size(); i++)
                exhaust.get(i).setFluid(plan.outputs().get(i));
            context.changed(Change.INVENTORY);
            return;
        }
        // Preserve the generator's invalid-fuel cleanup, never discard a charge blocked by exhaust.
        if (!recipes.containsInput(input) && fuel.getFluid() == input && context.canMutate()) {
            fuel.setFluid(FluidAmount.EMPTY);
            context.changed(Change.INVENTORY);
        }
    }
}
