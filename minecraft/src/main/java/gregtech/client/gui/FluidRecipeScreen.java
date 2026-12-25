package gregtech.client.gui;

import gregtech.engine.fluid.FluidAmount;

/** Fluid hover boundary for optional recipe viewers; no viewer classes are loaded by a screen. */
public interface FluidRecipeScreen {
    FluidAmount fluidAt(int x, int y);
}
