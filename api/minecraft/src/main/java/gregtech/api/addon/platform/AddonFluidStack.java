package gregtech.api.addon.platform;

import java.util.Objects;
import net.minecraft.world.level.material.EmptyFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.Nullable;

/**
 * Immutable, loader-neutral fluid stack pairing a {@link Fluid} with a positive millibucket amount.
 * A null fluid, {@link Fluids#EMPTY}, or any non-positive amount normalizes to {@link #EMPTY}.
 */
public final class AddonFluidStack {
    /** Canonical empty fluid stack ({@link Fluids#EMPTY}, {@code 0} mB). */
    public static final AddonFluidStack EMPTY = new AddonFluidStack(null, 0);

    private final @Nullable Fluid fluid;
    private final int amount;

    private AddonFluidStack(@Nullable Fluid fluid, int amount) {
        this.fluid = fluid;
        this.amount = amount;
    }

    /**
     * Returns an immutable fluid stack for {@code fluid} and {@code amount} mB,
     * or {@link #EMPTY} when {@code fluid} is null/{@link Fluids#EMPTY} or {@code amount <= 0}.
     */
    public static AddonFluidStack of(@Nullable Fluid fluid, int amount) {
        if (fluid == null || amount <= 0 || fluid instanceof EmptyFluid) return EMPTY;
        return new AddonFluidStack(fluid, amount);
    }

    /** The underlying fluid, or {@link Fluids#EMPTY} when empty. */
    public Fluid fluid() {
        return fluid == null ? Fluids.EMPTY : fluid;
    }

    /** The fluid volume in millibuckets, or {@code 0} when empty. */
    public int amount() {
        return amount;
    }

    /** True when this stack carries no fluid ({@link #EMPTY}). */
    public boolean isEmpty() {
        return fluid == null || amount <= 0;
    }

    /**
     * Returns an immutable stack with the same fluid and {@code newAmount} mB,
     * or {@link #EMPTY} when this stack is empty or {@code newAmount <= 0}.
     */
    public AddonFluidStack withAmount(int newAmount) {
        if (isEmpty() || newAmount <= 0) return EMPTY;
        return newAmount == amount ? this : new AddonFluidStack(fluid, newAmount);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof AddonFluidStack that)) return false;
        return amount == that.amount && Objects.equals(fluid, that.fluid);
    }

    @Override
    public int hashCode() {
        return isEmpty() ? 0 : 31 * Objects.hashCode(fluid) + amount;
    }

    @Override
    public String toString() {
        return isEmpty()
                ? "AddonFluidStack[EMPTY]"
                : "AddonFluidStack[fluid=" + fluid + ", amount=" + amount + "]";
    }
}
