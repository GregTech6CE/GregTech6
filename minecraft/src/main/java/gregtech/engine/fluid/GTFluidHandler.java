package gregtech.engine.fluid;

/**
 * Version-neutral fluid capability replacing loader {@code IFluidHandler}.
 *
 * <p>Uses immutable {@link FluidAmount} values and side-effect-free {@link FluidAction#SIMULATE}
 * probes so transactional resource-oriented adapters can preview via {@code SIMULATE}, record a
 * snapshot, and commit via {@code EXECUTE} without leaking mutable stacks.</p>
 */
public interface GTFluidHandler {
    enum FluidAction {
        EXECUTE,
        SIMULATE;

        public boolean execute() {
            return this == EXECUTE;
        }

        public boolean simulate() {
            return this == SIMULATE;
        }
    }

    int getTanks();

    /** Immutable contents of {@code tank}, or {@link FluidAmount#EMPTY}. */
    FluidAmount getFluidInTank(int tank);

    int getTankCapacity(int tank);

    /** Full long capacity for tanks exceeding {@link Integer#MAX_VALUE}. */
    default long getTankCapacityLong(int tank) {
        return getTankCapacity(tank);
    }

    /** Convenience identity view for resource-oriented adapters. */
    default FluidKey getFluidKeyInTank(int tank) {
        return getFluidInTank(tank).key();
    }

    /** Convenience long amount view for resource-oriented adapters. */
    default long getFluidAmountLong(int tank) {
        return getFluidInTank(tank).amount();
    }

    boolean isFluidValid(int tank, FluidAmount stack);

    int fill(FluidAmount resource, FluidAction action);

    FluidAmount drain(FluidAmount resource, FluidAction action);

    FluidAmount drain(int maxDrain, FluidAction action);
}
