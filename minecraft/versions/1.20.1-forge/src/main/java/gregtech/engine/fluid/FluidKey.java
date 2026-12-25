package gregtech.engine.fluid;

import java.util.Objects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

/**
 * Immutable, loader-neutral fluid identity pairing a {@link Fluid} with optional Forge NBT tag
 * metadata on 1.20.1.
 */
public final class FluidKey {
    public static final FluidKey EMPTY = new FluidKey(FluidStack.EMPTY);

    private final FluidStack prototype;

    private FluidKey(FluidStack prototype) {
        this.prototype = prototype;
    }

    /** Plain key for {@code fluid} with no NBT tag, or {@link #EMPTY} for null/empty. */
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

    /** Replaces the fluid while preserving any attached NBT tag. */
    public FluidKey withFluid(@Nullable Fluid replacement) {
        if (isEmpty() || replacement == null || replacement == Fluids.EMPTY) return EMPTY;
        if (replacement == fluid()) return this;
        CompoundTag tag = prototype.getTag();
        return new FluidKey(new FluidStack(replacement, 1, tag == null ? null : tag.copy()));
    }

    /** True when this key carries no custom NBT tag. */
    public boolean isPlain() {
        return isEmpty() || !prototype.hasTag();
    }

    /** Value-equality metadata key ({@link CompoundTag}, defensively copied, or {@code null} when absent). */
    public @Nullable Object dataKey() {
        if (isEmpty() || !prototype.hasTag()) return null;
        return prototype.getTag().copy();
    }

    /** Stable string key for metadata ({@code ""} when absent). */
    public String metadataKey() {
        return isEmpty() || !prototype.hasTag() ? "" : prototype.getTag().toString();
    }

    /** Localized display name of this fluid identity ({@link Component#empty()} when empty). */
    public Component displayName() {
        return isEmpty() ? Component.empty() : prototype.getDisplayName();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof FluidKey that)) return false;
        if (isEmpty()) return that.isEmpty();
        return !that.isEmpty() && prototype.isFluidEqual(that.prototype);
    }

    @Override
    public int hashCode() {
        if (isEmpty()) return 0;
        return 31 * prototype.getFluid().hashCode() + Objects.hashCode(prototype.getTag());
    }

    @Override
    public String toString() {
        if (isEmpty()) return "FluidKey[EMPTY]";
        return prototype.hasTag()
                ? "FluidKey[" + prototype.getFluid() + ", tag=" + prototype.getTag() + "]"
                : "FluidKey[" + prototype.getFluid() + "]";
    }

    public static FluidKey fromNative(@Nullable FluidStack stack) {
        if (stack == null || stack.isEmpty()) return EMPTY;
        return new FluidKey(new FluidStack(stack, 1));
    }

    public FluidStack toNative(int amount) {
        if (isEmpty() || amount <= 0) return FluidStack.EMPTY;
        return new FluidStack(prototype, amount);
    }
}
