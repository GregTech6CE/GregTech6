package gregtech.engine.fluid;

import java.util.function.BooleanSupplier;

/** Transfer permissions around an existing tank; storage always belongs to the controller. */
public record FluidPort(GTFluidHandler delegate, boolean accepts, boolean extracts)
        implements GTFluidHandler.Delegating {
    @Override
    public boolean isFluidValid(int tank, FluidAmount stack) {
        return accepts && delegate.isFluidValid(tank, stack);
    }

    @Override
    public int fill(FluidAmount stack, FluidAction action, BooleanSupplier bound) {
        return accepts ? delegate.fill(stack, action, bound) : 0;
    }

    @Override
    public int minimumFillAmount(int simulatedFill) {
        return delegate.minimumFillAmount(simulatedFill);
    }

    @Override
    public FluidAmount drain(FluidAmount stack, FluidAction action) {
        return extracts ? delegate.drain(stack, action) : FluidAmount.EMPTY;
    }

    @Override
    public FluidAmount drain(int amount, FluidAction action) {
        return extracts ? delegate.drain(amount, action) : FluidAmount.EMPTY;
    }
}
