package gregtech.engine.fluid;

import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

/**
 * Immutable, loader-neutral fluid volume pairing a {@link FluidKey} identity with a non-negative
 * millibucket {@code long} amount. Empty or non-positive volumes normalize canonically to
 * {@link #EMPTY}.
 */
public record FluidAmount(FluidKey key, long amount) {
    public static final FluidAmount EMPTY = new FluidAmount(FluidKey.EMPTY, 0L);

    public FluidAmount {
        if (key == null || key.isEmpty() || amount <= 0L) {
            key = FluidKey.EMPTY;
            amount = 0L;
        }
    }

    public static FluidAmount of(@Nullable Fluid fluid, long amount) {
        if (amount <= 0L || fluid == null || fluid == Fluids.EMPTY) return EMPTY;
        return new FluidAmount(FluidKey.of(fluid), amount);
    }

    public static FluidAmount of(@Nullable FluidKey key, long amount) {
        if (amount <= 0L || key == null || key.isEmpty()) return EMPTY;
        return new FluidAmount(key, amount);
    }

    public boolean isEmpty() {
        return amount <= 0L || key.isEmpty();
    }

    /** Underlying {@link Fluid}, or {@link Fluids#EMPTY} when empty. */
    public Fluid fluid() {
        return key.fluid();
    }

    /** Clamped {@code int} millibuckets in {@code [0, Integer.MAX_VALUE]} for int-bounded APIs. */
    public int amountInt() {
        return LongFluidStorage.bindInt(amount);
    }

    /** Returns an immutable copy with {@code newAmount}, or {@link #EMPTY} if empty or {@code <= 0}. */
    public FluidAmount withAmount(long newAmount) {
        if (isEmpty() || newAmount <= 0L) return EMPTY;
        return newAmount == amount ? this : new FluidAmount(key, newAmount);
    }

    /** Returns an immutable copy with {@code replacement} fluid, preserving metadata and amount. */
    public FluidAmount withFluid(@Nullable Fluid replacement) {
        if (isEmpty() || replacement == null || replacement == Fluids.EMPTY) return EMPTY;
        FluidKey next = key.withFluid(replacement);
        return next == key ? this : new FluidAmount(next, amount);
    }

    /** Saturating addition; returns {@link #EMPTY} if empty or result is non-positive. */
    public FluidAmount plus(long delta) {
        if (isEmpty() || delta == 0L) return this;
        long next = delta > 0L && amount > Long.MAX_VALUE - delta ? Long.MAX_VALUE : amount + delta;
        return withAmount(next);
    }

    /** Subtracts {@code delta}, returning {@link #EMPTY} when depleted. */
    public FluidAmount minus(long delta) {
        if (isEmpty() || delta <= 0L) return this;
        return delta >= amount ? EMPTY : new FluidAmount(key, amount - delta);
    }

    /** True when both are non-empty and share the exact same {@link FluidKey} (fluid + metadata). */
    public boolean sameFluid(@Nullable FluidAmount other) {
        return other != null && !isEmpty() && !other.isEmpty() && key.equals(other.key);
    }

    /** True when empty or carrying no custom NBT / data components. */
    public boolean isPlain() {
        return key.isPlain();
    }

    public @Nullable Object dataKey() {
        return key.dataKey();
    }

    public String metadataKey() {
        return key.metadataKey();
    }

    public Component displayName() {
        return key.displayName();
    }
}
