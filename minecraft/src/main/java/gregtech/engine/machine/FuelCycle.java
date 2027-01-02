package gregtech.engine.machine;

import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.machine.runtime.PartContext;
import gregtech.engine.recipe.FluidFuelBatch;
import gregtech.engine.recipe.RecipeMap;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;

/** Plans a complete fuel batch against the live exhaust tanks. Emitting the energy is a separate step. */
public final class FuelCycle {
    private final PartContext context;
    private final FluidTankGT fuel;
    private final FluidTankGT[] exhaust;
    private final EnergyView.Refill output;
    private final int efficiency;

    @Nullable
    private final RecipeMap recipes;

    public FuelCycle(
            PartContext context,
            @Nullable RecipeMap recipes,
            int efficiency,
            MachineTanks tanks,
            EnergyView.Refill output) {
        this.context = context;
        this.recipes = recipes;
        this.efficiency = efficiency;
        this.fuel = tanks.inputs()[0];
        this.exhaust = tanks.outputs();
        this.output = output;
    }

    /** Invoked inside the host's server step, which batches the fuel, exhaust and output changes. */
    public void burn() {
        burn(Long.MAX_VALUE, true);
    }

    /** Turbines set a working target independent of the heat store's physical capacity. */
    public void burn(long demand, boolean discardInvalidFuel) {
        if (recipes == null || fuel.isEmpty() || !context.canMutate()) return;
        long space = output.needed();
        long needed = Math.min(demand, space);
        if (needed <= 0) return;
        FluidAmount input = fuel.getFluid();
        var outputs = new ArrayList<FluidAmount>(exhaust.length);
        int[] capacities = new int[exhaust.length];
        for (int i = 0; i < exhaust.length; i++) {
            outputs.add(exhaust[i].getFluid());
            capacities[i] = exhaust[i].getCapacity();
        }
        var plan = recipes.planStaticRecipe(List.of(), List.of(input), recipe -> {
            var batch = FluidFuelBatch.plan(recipe, input, outputs, capacities, needed, efficiency);
            return batch != null && output.canGenerate(batch.energy()) ? batch : null;
        });
        if (plan != null) {
            // Matching can call recipe predicates. Never apply a stale plan over changed resources.
            if (!input.equals(fuel.getFluid()) || output.needed() != space || !context.revalidate()) return;
            for (int i = 0; i < exhaust.length; i++) {
                var tank = exhaust[i];
                if (!outputs.get(i).equals(tank.getFluid()) || tank.getCapacity() != capacities[i]) return;
            }
            if (!output.generate(plan.energy())) return;
            // Matching sees only an int-sized window of the tank, not its full long balance.
            fuel.remove(input.amountInt() - plan.input().amountInt());
            for (int i = 0; i < exhaust.length; i++)
                exhaust[i].setFluid(plan.outputs().get(i));
            return;
        }
        // Preserve the generator's invalid-fuel cleanup, never discard a charge blocked by exhaust.
        if (discardInvalidFuel
                && !recipes.containsInput(input)
                && input.equals(fuel.getFluid())
                && context.revalidate()) fuel.setEmpty();
    }
}
