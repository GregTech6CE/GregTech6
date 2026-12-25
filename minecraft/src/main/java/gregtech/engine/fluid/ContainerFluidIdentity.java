package gregtech.engine.fluid;

import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

/** Flow levels belong to world blocks; containers store the source identity of that same fluid. */
public final class ContainerFluidIdentity {
    private ContainerFluidIdentity() {}

    public static Fluid source(Fluid fluid) {
        return fluid instanceof FlowingFluid flowing ? flowing.getSource() : fluid;
    }

    /** Does not mutate the caller's key, preserving its components or opaque fluid metadata. */
    public static FluidKey canonical(@Nullable FluidKey key) {
        if (key == null || key.isEmpty()) return FluidKey.EMPTY;
        Fluid source = source(key.fluid());
        return source == key.fluid() ? key : key.withFluid(source);
    }

    /** Does not mutate the caller's amount, preserving its components or opaque fluid metadata. */
    public static FluidAmount canonical(@Nullable FluidAmount stack) {
        if (stack == null || stack.isEmpty()) return FluidAmount.EMPTY;
        Fluid source = source(stack.fluid());
        return source == stack.fluid() ? stack : stack.withFluid(source);
    }
}
