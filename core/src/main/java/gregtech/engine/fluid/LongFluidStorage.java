package gregtech.engine.fluid;

import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.ToLongFunction;

/** State of one physical tank. Fluid values supplied by the adapter must be stable identity snapshots. */
public final class LongFluidStorage<F> {
    private final BiPredicate<F, F> sameFluid;
    private final Function<F, String> capacityKey;
    private F fluid;
    private long capacity, amount;
    private boolean preventDraining, keepFilterOnEmpty, voidExcess;
    private ToLongFunction<String> adjustableCapacity;
    private long adjustableMultiplier = 1;
    private long reservedInput, reservedOutput;
    private F inputFluid;

    public LongFluidStorage(long capacity, BiPredicate<F, F> sameFluid, Function<F, String> capacityKey) {
        this.capacity = Math.max(0, capacity);
        this.sameFluid = sameFluid;
        this.capacityKey = capacityKey;
    }

    public long amount() {
        return amount;
    }

    public F fluid() {
        return fluid;
    }

    public long baseCapacity() {
        return capacity;
    }

    public boolean hasPendingTransfer() {
        return reservedInput > 0 || reservedOutput > 0;
    }

    public boolean hasPendingOutput() {
        return reservedOutput > 0;
    }

    /** Unlike GT6's similarly named flag, this forbids extraction rather than retaining identity. */
    public void preventDraining(boolean value) {
        preventDraining = value;
    }

    public void keepFilterOnEmpty(boolean value) {
        keepFilterOnEmpty = value;
    }

    public void voidExcess(boolean value) {
        voidExcess = value;
    }

    /** The recipe index may increase its limits. Decreases must go through this method. */
    public boolean adjustableCapacity(ToLongFunction<String> limits, long multiplier) {
        if (!preservesInput(amount, capacity, limits, multiplier)) return false;
        adjustableCapacity = limits;
        adjustableMultiplier = multiplier;
        return true;
    }

    public long capacity() {
        return capacity(fluid == null ? null : capacityKey.apply(fluid));
    }

    public long capacity(String key) {
        return Math.max(amount, configuredCapacity(key, capacity, adjustableCapacity, adjustableMultiplier));
    }

    private static long configuredCapacity(String key, long base, ToLongFunction<String> limits, long multiplier) {
        long override = key == null || limits == null ? 0 : limits.applyAsLong(key);
        if (override <= 0 || multiplier <= 0) return base;
        long scaled = override > Long.MAX_VALUE / multiplier ? Long.MAX_VALUE : override * multiplier;
        return Math.max(base, scaled);
    }

    private boolean preservesInput(long contents, long base, ToLongFunction<String> limits, long multiplier) {
        return reservedInput == 0
                || configuredCapacity(capacityKey.apply(inputFluid), base, limits, multiplier) - contents
                        >= reservedInput;
    }

    public boolean matches(F candidate) {
        return candidate != null
                && (fluid != null && sameFluid.test(fluid, candidate)
                        || inputFluid != null && sameFluid.test(inputFluid, candidate));
    }

    public long fillable(F candidate, long offered) {
        if (candidate == null
                || offered <= 0
                || fluid != null && !sameFluid.test(fluid, candidate)
                || inputFluid != null && !sameFluid.test(inputFluid, candidate)) return 0;
        long space = capacity(capacityKey.apply(candidate)) - amount - reservedInput;
        return Math.max(0, Math.min(offered, space));
    }

    public long fill(F candidate, long offered) {
        long accepted = fillable(candidate, offered);
        if (accepted > 0) store(candidate, accepted);
        return accepted;
    }

    public long add(long offered) {
        long accepted = fill(fluid, offered);
        if (accepted == 0 && offered > 0 && fluid != null && reservedInput == 0 && voidExcess) return offered;
        return accepted;
    }

    private void store(F candidate, long accepted) {
        if (fluid == null) fluid = candidate;
        amount += accepted;
    }

    public long drainable(long requested) {
        if (preventDraining || fluid == null || requested <= 0) return 0;
        return Math.min(requested, amount - reservedOutput);
    }

    public long remove(long requested) {
        long removed = drainable(requested);
        if (removed > 0) take(removed);
        return removed;
    }

    public boolean drainAll(long requested) {
        if (requested < 0 || preventDraining || requested > drainable(requested)) return false;
        take(requested);
        return true;
    }

    private void take(long removed) {
        amount -= removed;
        if (amount == 0 && !keepFilterOnEmpty) fluid = null;
    }

    public boolean replace(F replacement, long contents) {
        return restore(replacement, contents, null);
    }

    /** Legacy contents above the configured capacity remain available for extraction. */
    public boolean restore(F replacement, long contents, Long storedCapacity) {
        if (hasPendingTransfer()) return false;
        fluid = replacement;
        amount = replacement == null ? 0 : Math.max(0, contents);
        if (storedCapacity != null) capacity = Math.max(0, storedCapacity);
        return true;
    }

    public boolean resize(long value, boolean preserveContents) {
        long resized = Math.max(0, value);
        long contents = preserveContents ? amount : Math.min(amount, resized);
        if (contents < reservedOutput || !preservesInput(contents, resized, adjustableCapacity, adjustableMultiplier))
            return false;
        capacity = resized;
        amount = contents;
        return true;
    }

    public Reservation<F> reserveInput(F candidate, long offered) {
        long quantity = fillable(candidate, offered);
        if (quantity == 0) return null;
        if (reservedInput == 0) inputFluid = candidate;
        reservedInput += quantity;
        return new Reservation<>(this, candidate, quantity, true);
    }

    public Reservation<F> reserveOutput(F candidate, long requested) {
        if (fluid == null || candidate == null || !sameFluid.test(fluid, candidate)) return null;
        long quantity = drainable(requested);
        if (quantity == 0) return null;
        reservedOutput += quantity;
        return new Reservation<>(this, fluid, quantity, false);
    }

    /** Settle a reservation before notifying observers. Zero releases the reservation without moving fluid. */
    public void settle(Reservation<F> reservation, long delivered) {
        if (reservation.owner != this || reservation.settled)
            throw new IllegalStateException("Fluid reservation is not active for this tank");
        if (delivered < 0 || delivered > reservation.amount)
            throw new IllegalArgumentException("Invalid fluid delivery amount: " + delivered);
        if (reservation.input) {
            if (delivered > 0) store(reservation.fluid, delivered);
            reservedInput -= reservation.amount;
            if (reservedInput == 0) inputFluid = null;
        } else {
            if (delivered > 0) take(delivered);
            reservedOutput -= reservation.amount;
        }
        reservation.settled = true;
    }

    public static final class Reservation<F> {
        private final LongFluidStorage<F> owner;
        private final F fluid;
        private final long amount;
        private final boolean input;
        private boolean settled;

        private Reservation(LongFluidStorage<F> owner, F fluid, long amount, boolean input) {
            this.owner = owner;
            this.fluid = fluid;
            this.amount = amount;
            this.input = input;
        }

        public F fluid() {
            return fluid;
        }

        public long amount() {
            return amount;
        }
    }

    public static int bindInt(long value) {
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, value));
    }
}
