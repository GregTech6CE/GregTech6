package gregtech.engine.machine;

import gregtech.engine.fluid.FluidAmount;

/** Read-only tank order shared by the initial menu payload, menu deltas and inspection. */
public interface RecipeDisplay {
    BasicMachineSpec spec();

    /** Full long mB amount, with all inputs before outputs. */
    FluidAmount getFluidInTank(int tank);

    long getTankCapacityLong(int tank);

    long fluidOutputDisplayCapacity(int output);

    /** Output bars show the recipe's accumulation threshold, not the physical storage limit. */
    default long fluidDisplayCapacity(int tank) {
        int inputs = spec().recipeMap().fluidInputTanks;
        return tank < inputs ? getTankCapacityLong(tank) : fluidOutputDisplayCapacity(tank - inputs);
    }
}
