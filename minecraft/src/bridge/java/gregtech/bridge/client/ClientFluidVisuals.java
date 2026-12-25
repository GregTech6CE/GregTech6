package gregtech.bridge.client;

import gregtech.engine.fluid.FluidAmount;
import gregtech.bridge.fluid.FluidCompat;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
*///?} else {
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.fluids.FluidStack;
//?}

/** Shared client fluid visual queries absorbing the Forge/NeoForge extension package split. */
public final class ClientFluidVisuals {
    private ClientFluidVisuals() {}

    @Nullable
    public static ResourceLocation stillTexture(Fluid fluid) {
        return IClientFluidTypeExtensions.of(fluid).getStillTexture();
    }

    @Nullable
    public static ResourceLocation stillTexture(@Nullable FluidAmount stack) {
        if (stack == null || stack.isEmpty()) return null;
        FluidStack nativeStack = FluidCompat.toNative(stack);
        return IClientFluidTypeExtensions.of(nativeStack.getFluid()).getStillTexture(nativeStack);
    }

    public static int tintColor(Fluid fluid) {
        return IClientFluidTypeExtensions.of(fluid).getTintColor();
    }

    public static int tintColor(@Nullable FluidAmount stack) {
        if (stack == null || stack.isEmpty()) return -1;
        FluidStack nativeStack = FluidCompat.toNative(stack);
        return IClientFluidTypeExtensions.of(nativeStack.getFluid()).getTintColor(nativeStack);
    }
}
