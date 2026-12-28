package gregtech.engine.fluid;

/** Transfer permissions around an existing tank; storage always belongs to the controller. */
public record FluidPort(GTFluidHandler delegate, boolean accepts, boolean extracts) implements GTFluidHandler {
    @Override
    public int getTanks() {
        return delegate.getTanks();
    }

    @Override
    public FluidAmount getFluidInTank(int tank) {
        return delegate.getFluidInTank(tank);
    }

    @Override
    public int getTankCapacity(int tank) {
        return delegate.getTankCapacity(tank);
    }

    @Override
    public long getTankCapacityLong(int tank) {
        return delegate.getTankCapacityLong(tank);
    }

    @Override
    public FluidKey getFluidKeyInTank(int tank) {
        return delegate.getFluidKeyInTank(tank);
    }

    @Override
    public long getFluidAmountLong(int tank) {
        return delegate.getFluidAmountLong(tank);
    }

    @Override
    public boolean isFluidValid(int tank, FluidAmount stack) {
        return accepts && delegate.isFluidValid(tank, stack);
    }

    @Override
    public int fill(FluidAmount stack, FluidAction action) {
        return accepts ? delegate.fill(stack, action) : 0;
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
