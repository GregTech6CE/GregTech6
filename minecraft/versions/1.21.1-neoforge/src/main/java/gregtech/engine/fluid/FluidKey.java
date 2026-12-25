package gregtech.engine.fluid;

import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

/**
 * Immutable, loader-neutral fluid identity pairing a {@link Fluid} with optional
 * {@link DataComponentPatch} metadata on 1.21.1.
 */
public final class FluidKey {
    public static final FluidKey EMPTY = new FluidKey(FluidStack.EMPTY);

    private final FluidStack prototype;

    private FluidKey(FluidStack prototype) {
        this.prototype = prototype;
    }

    /** Plain key for {@code fluid} with no data components, or {@link #EMPTY} for null/empty. */
    public static FluidKey of(@Nullable Fluid fluid) {
        if (fluid == null || fluid == Fluids.EMPTY) return EMPTY;
        return new FluidKey(new FluidStack(fluid, 1));
    }

    public boolean isEmpty() {
        return prototype.isEmpty();
    }

    /** Underlying vanilla/mod {@link Fluid}, or {@link Fluids#EMPTY} when empty. */
    public Fluid fluid() {
        return prototype.isEmpty() ? Fluids.EMPTY : prototype.getFluid();
    }

    /** Replaces the fluid while preserving any attached {@link DataComponentPatch}. */
    public FluidKey withFluid(@Nullable Fluid replacement) {
        if (isEmpty() || replacement == null || replacement == Fluids.EMPTY) return EMPTY;
        if (replacement == fluid()) return this;
        return new FluidKey(new FluidStack(replacement.builtInRegistryHolder(), 1, prototype.getComponentsPatch()));
    }

    /** True when this key carries an empty {@link DataComponentPatch}. */
    public boolean isPlain() {
        return isEmpty() || prototype.getComponentsPatch().isEmpty();
    }

    /** Value-equality metadata key ({@link DataComponentPatch}). */
    public @Nullable Object dataKey() {
        return isEmpty() ? DataComponentPatch.EMPTY : prototype.getComponentsPatch();
    }

    /** Stable string key for metadata ({@code ""} when empty). */
    public String metadataKey() {
        return isEmpty() ? "" : String.valueOf(prototype.getComponentsPatch());
    }

    /** Localized display name of this fluid identity ({@link Component#empty()} when empty). */
    public Component displayName() {
        return isEmpty() ? Component.empty() : prototype.getHoverName();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof FluidKey that)) return false;
        if (isEmpty()) return that.isEmpty();
        return !that.isEmpty() && FluidStack.isSameFluidSameComponents(prototype, that.prototype);
    }

    @Override
    public int hashCode() {
        if (isEmpty()) return 0;
        return FluidStack.hashFluidAndComponents(prototype);
    }

    @Override
    public String toString() {
        if (isEmpty()) return "FluidKey[EMPTY]";
        DataComponentPatch patch = prototype.getComponentsPatch();
        return patch.isEmpty()
                ? "FluidKey[" + prototype.getFluid() + "]"
                : "FluidKey[" + prototype.getFluid() + ", components=" + patch + "]";
    }

    public static FluidKey fromNative(@Nullable FluidStack stack) {
        if (stack == null || stack.isEmpty()) return EMPTY;
        return new FluidKey(stack.copyWithAmount(1));
    }

    public FluidStack toNative(int amount) {
        if (isEmpty() || amount <= 0) return FluidStack.EMPTY;
        return prototype.copyWithAmount(amount);
    }
}
