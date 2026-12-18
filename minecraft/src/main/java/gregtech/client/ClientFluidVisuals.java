package gregtech.client;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
*///?} else {
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidType;
//?}

/** Shared client fluid visual queries absorbing the Forge/NeoForge extension package split. */
public final class ClientFluidVisuals {
    private ClientFluidVisuals() {}

    @Nullable
    public static ResourceLocation stillTexture(Fluid fluid) {
        return IClientFluidTypeExtensions.of(fluid).getStillTexture();
    }

    @Nullable
    public static ResourceLocation stillTexture(FluidStack stack) {
        return IClientFluidTypeExtensions.of(stack.getFluid()).getStillTexture(stack);
    }

    @Nullable
    public static ResourceLocation stillTexture(FluidType type) {
        return IClientFluidTypeExtensions.of(type).getStillTexture();
    }

    public static int tintColor(Fluid fluid) {
        return IClientFluidTypeExtensions.of(fluid).getTintColor();
    }

    public static int tintColor(FluidStack stack) {
        return IClientFluidTypeExtensions.of(stack.getFluid()).getTintColor(stack);
    }

    public static int tintColor(FluidType type) {
        return IClientFluidTypeExtensions.of(type).getTintColor();
    }
}
