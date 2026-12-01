package gregtech.engine.fluid;

import java.util.function.IntFunction;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
//?}

/** Reserves admission to the selected input before extracting from the supplier. */
public interface FluidTransferReceiver extends IFluidHandler {
    int receiveTransfer(FluidStack resource, IntFunction<FluidStack> supply);
}
