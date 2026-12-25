package gregtech.compat.emi;

import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.stack.EmiStackInteraction;
import gregtech.client.gui.FluidRecipeScreen;

/** R/U over a machine tank uses its real fluid identity and current components. */
final class FluidScreenStackProvider {
    static void register(EmiRegistry registry) {
        registry.addGenericStackProvider((screen, x, y) -> {
            if (!(screen instanceof FluidRecipeScreen fluids)) return EmiStackInteraction.EMPTY;
            var fluid = fluids.fluidAt(x, y);
            if (fluid.isEmpty()) return EmiStackInteraction.EMPTY;
            return new EmiStackInteraction(EmiBridge.fluidStack(fluid));
        });
    }
}
