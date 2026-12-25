package gregtech.api.addon.platform;

import gregtech.api.addon.platform.internal.AddonPlatform;
import net.minecraft.world.level.material.Fluid;
import org.jspecify.annotations.Nullable;

/**
 * GregTech fluids. {@code name} is the fluid field, such as {@code DistW}, not a material name.
 * An unknown field, a null argument, or a non-positive amount is {@link AddonFluidStack#EMPTY}, never null.
 * That is the same absence as {@link AddonItems#stack(String, String)} returning {@link net.minecraft.world.item.ItemStack#EMPTY}.
 */
public final class AddonFluids {
    private AddonFluids() {}

    public enum Kind { STILL, FLOWING }

    public static AddonFluidStack fluid(@Nullable String name, @Nullable Kind kind, int millibuckets) {
        return AddonPlatform.get().fluid(name, kind, millibuckets);
    }

    public static AddonFluidStack still(@Nullable String name, int millibuckets) {
        return fluid(name, Kind.STILL, millibuckets);
    }

    /** True when {@code stack} is a gas. An empty stack is false. */
    public static boolean gas(@Nullable AddonFluidStack stack) {
        return stack != null && !stack.isEmpty() && gas(stack.fluid());
    }

    /** True when {@code fluid} is a gas. Null and empty are false. */
    public static boolean gas(@Nullable Fluid fluid) {
        return fluid != null && AddonPlatform.get().gas(fluid);
    }

    /** True when {@code stack} is acid. An empty stack is false. */
    public static boolean acid(@Nullable AddonFluidStack stack) {
        return stack != null && !stack.isEmpty() && acid(stack.fluid());
    }

    /** True when {@code fluid} is acid. Null and empty are false. */
    public static boolean acid(@Nullable Fluid fluid) {
        return fluid != null && AddonPlatform.get().acid(fluid);
    }

    /** True when {@code stack} is plasma. An empty stack is false. */
    public static boolean plasma(@Nullable AddonFluidStack stack) {
        return stack != null && !stack.isEmpty() && plasma(stack.fluid());
    }

    /** True when {@code fluid} is plasma. Null and empty are false. */
    public static boolean plasma(@Nullable Fluid fluid) {
        return fluid != null && AddonPlatform.get().plasma(fluid);
    }

    /** True when {@code stack} is magical. An empty stack is false. */
    public static boolean magic(@Nullable AddonFluidStack stack) {
        return stack != null && !stack.isEmpty() && magic(stack.fluid());
    }

    /** True when {@code fluid} is magical. Null and empty are false. */
    public static boolean magic(@Nullable Fluid fluid) {
        return fluid != null && AddonPlatform.get().magic(fluid);
    }

    /** True when {@code stack} is a GT6 simple fluid (allowed in ordinary wooden vessels). An empty stack is false. */
    public static boolean simple(@Nullable AddonFluidStack stack) {
        return stack != null && !stack.isEmpty() && simple(stack.fluid());
    }

    /** True when {@code fluid} is a GT6 simple fluid (allowed in ordinary wooden vessels). Null and empty are false. */
    public static boolean simple(@Nullable Fluid fluid) {
        return fluid != null && AddonPlatform.get().simple(fluid);
    }
}
