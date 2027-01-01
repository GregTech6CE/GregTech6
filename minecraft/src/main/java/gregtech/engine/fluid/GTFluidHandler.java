package gregtech.engine.fluid;

import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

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

    /** Static layout for structure validation before attachment. Not permission to access any tank. */
    default int declaredTanks() {
        return getTanks();
    }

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

    /** Views pass their live route check through to stores that run callbacks during admission. */
    default int fill(FluidAmount resource, FluidAction action, BooleanSupplier canCommit) {
        return action.simulate() || canCommit.getAsBoolean() ? fill(resource, action) : 0;
    }

    /** Smallest useful offer for a positive simulated fill. This is a minimum, not a multiple. */
    default int minimumFillAmount(int simulatedFill) {
        return 1;
    }

    FluidAmount drain(FluidAmount resource, FluidAction action);

    FluidAmount drain(int maxDrain, FluidAction action);

    /** A host or permission view exposes an existing handler, not an independent inventory. */
    interface Delegating extends GTFluidHandler {
        GTFluidHandler delegate();

        @Override
        default int minimumFillAmount(int simulatedFill) {
            return delegate().minimumFillAmount(simulatedFill);
        }

        @Override
        default int getTanks() {
            return delegate().getTanks();
        }

        @Override
        default int declaredTanks() {
            return delegate().declaredTanks();
        }

        @Override
        default FluidAmount getFluidInTank(int tank) {
            return delegate().getFluidInTank(tank);
        }

        @Override
        default int getTankCapacity(int tank) {
            return delegate().getTankCapacity(tank);
        }

        @Override
        default long getTankCapacityLong(int tank) {
            return delegate().getTankCapacityLong(tank);
        }

        @Override
        default FluidKey getFluidKeyInTank(int tank) {
            return delegate().getFluidKeyInTank(tank);
        }

        @Override
        default long getFluidAmountLong(int tank) {
            return delegate().getFluidAmountLong(tank);
        }

        @Override
        default boolean isFluidValid(int tank, FluidAmount stack) {
            return delegate().isFluidValid(tank, stack);
        }

        @Override
        default int fill(FluidAmount stack, FluidAction action) {
            return fill(stack, action, () -> true);
        }

        @Override
        default int fill(FluidAmount stack, FluidAction action, BooleanSupplier bound) {
            return delegate().fill(stack, action, bound);
        }

        @Override
        default FluidAmount drain(FluidAmount stack, FluidAction action) {
            return delegate().drain(stack, action);
        }

        @Override
        default FluidAmount drain(int amount, FluidAction action) {
            return delegate().drain(amount, action);
        }
    }

    /** Keep the handler's preferred output unless a filter rejects it. A visible tank may be input-only. */
    static FluidAmount previewDrain(GTFluidHandler source, int maximum, Predicate<FluidAmount> permits) {
        if (maximum <= 0) return FluidAmount.EMPTY;
        var first = source.drain(maximum, FluidAction.SIMULATE);
        if (first.isEmpty() || first.amount() > maximum) return FluidAmount.EMPTY;
        if (permits.test(first)) return first;
        for (int tank = 0; tank < source.getTanks(); tank++) {
            var candidate = source.getFluidInTank(tank);
            if (candidate.isEmpty() || first.sameFluid(candidate) || !permits.test(candidate)) continue;
            var preview = source.drain(candidate.withAmount(maximum), FluidAction.SIMULATE);
            if (candidate.sameFluid(preview) && preview.amount() <= maximum && permits.test(preview)) return preview;
        }
        return FluidAmount.EMPTY;
    }
}
