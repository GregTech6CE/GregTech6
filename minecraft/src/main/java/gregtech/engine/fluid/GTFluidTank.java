package gregtech.engine.fluid;

import java.util.Objects;
import java.util.function.Predicate;
import org.jetbrains.annotations.Nullable;

/** Single-slot int-capacity mutable fluid tank replacing loader {@code FluidTank}. */
public class GTFluidTank implements GTFluidHandler {
    protected Predicate<FluidAmount> validator;
    protected FluidAmount fluid = FluidAmount.EMPTY;
    protected int capacity;

    public GTFluidTank(int capacity) {
        this(capacity, f -> true);
    }

    public GTFluidTank(int capacity, Predicate<FluidAmount> validator) {
        this.capacity = Math.max(0, capacity);
        this.validator = Objects.requireNonNull(validator, "validator");
    }

    public GTFluidTank setCapacity(int capacity) {
        this.capacity = Math.max(0, capacity);
        return this;
    }

    public GTFluidTank setValidator(Predicate<FluidAmount> validator) {
        this.validator = Objects.requireNonNull(validator, "validator");
        return this;
    }

    public boolean isFluidValid(@Nullable FluidAmount stack) {
        return stack != null && validator.test(stack);
    }

    public int getCapacity() {
        return capacity;
    }

    public FluidAmount getFluid() {
        return fluid;
    }

    public int getFluidAmount() {
        return fluid.amountInt();
    }

    public boolean isEmpty() {
        return fluid.isEmpty();
    }

    public int getSpace() {
        return Math.max(0, capacity - fluid.amountInt());
    }

    public void setFluid(@Nullable FluidAmount stack) {
        this.fluid = stack == null ? FluidAmount.EMPTY : stack;
    }

    protected void onContentsChanged() {}

    @Override
    public int getTanks() {
        return 1;
    }

    @Override
    public FluidAmount getFluidInTank(int tank) {
        return getFluid();
    }

    @Override
    public int getTankCapacity(int tank) {
        return getCapacity();
    }

    @Override
    public boolean isFluidValid(int tank, FluidAmount stack) {
        return isFluidValid(stack);
    }

    @Override
    public int fill(FluidAmount resource, FluidAction action) {
        if (resource == null || resource.isEmpty() || !isFluidValid(resource)) {
            return 0;
        }
        int offered = resource.amountInt();
        if (fluid.isEmpty()) {
            int filled = Math.min(capacity, offered);
            if (filled <= 0) {
                return 0;
            }
            if (action.execute()) {
                fluid = resource.withAmount(filled);
                onContentsChanged();
            }
            return filled;
        }
        if (!fluid.sameFluid(resource)) {
            return 0;
        }
        int filled = Math.min(Math.max(0, capacity - fluid.amountInt()), offered);
        if (filled <= 0) {
            return 0;
        }
        if (action.execute()) {
            fluid = fluid.withAmount((long) fluid.amountInt() + filled);
            onContentsChanged();
        }
        return filled;
    }

    @Override
    public FluidAmount drain(FluidAmount resource, FluidAction action) {
        if (resource == null || resource.isEmpty() || !fluid.sameFluid(resource)) {
            return FluidAmount.EMPTY;
        }
        return drain(resource.amountInt(), action);
    }

    @Override
    public FluidAmount drain(int maxDrain, FluidAction action) {
        if (maxDrain <= 0 || fluid.isEmpty()) {
            return FluidAmount.EMPTY;
        }
        int drained = Math.min(fluid.amountInt(), maxDrain);
        if (drained <= 0) {
            return FluidAmount.EMPTY;
        }
        FluidAmount result = fluid.withAmount(drained);
        if (action.execute()) {
            fluid = fluid.minus(drained);
            onContentsChanged();
        }
        return result;
    }
}
