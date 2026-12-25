package gregtech.engine.addon;

import gregtech.api.addon.platform.AddonFluids;
import gregtech.api.addon.platform.internal.AddonPlatform;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidCompat;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
//?}

/**
 * Bridge base for {@link AddonPlatform} translating loader {@code FluidStack} calls at the public
 * addon SDK boundary into version-neutral {@link FluidAmount} values for shared engine code.
 */
public abstract class AddonPlatformAdapter extends AddonPlatform {
    protected abstract FluidAmount resolveFluid(
            @Nullable String name, AddonFluids.@Nullable Kind kind, int millibuckets);

    @Override
    public final FluidStack fluid(@Nullable String name, AddonFluids.@Nullable Kind kind, int millibuckets) {
        return FluidCompat.toNative(resolveFluid(name, kind, millibuckets));
    }

    @Override
    public boolean fluidMatches(FluidStack left, FluidStack right) {
        return FluidCompat.matches(left, right);
    }

    @Override
    public int hashFluidStack(FluidStack stack) {
        return FluidCompat.hashFluid(stack);
    }
}
