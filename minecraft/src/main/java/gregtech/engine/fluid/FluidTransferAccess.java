package gregtech.engine.fluid;

import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
//?}

/** An operation returns null when this port requires ordinary platform transfer semantics. */
public interface FluidTransferAccess extends IFluidHandler {
    default boolean permitsReservedOutput(FluidStack fluid) {
        return true;
    }

    /** Checks permissions on a live port even when this offer has reserved all its available fluid. */
    static boolean permitsReservedOutput(@Nullable IFluidHandler handler, FluidStack fluid) {
        if (handler instanceof FluidTransferAccess port) return port.permitsReservedOutput(fluid);
        if (handler instanceof FluidTransferSource source) return source.permitsReservedOutput(fluid);
        return handler != null;
    }

    default @Nullable Integer offerReserved(FluidStack fluid, java.util.function.ToIntFunction<FluidStack> accept) {
        return null;
    }

    default @Nullable Integer receiveReserved(FluidStack fluid, java.util.function.IntFunction<FluidStack> supply) {
        return null;
    }

    static @Nullable Integer offerReserved(@Nullable IFluidHandler handler, FluidStack fluid,
            java.util.function.ToIntFunction<FluidStack> accept) {
        if (handler instanceof FluidTransferAccess port) return port.offerReserved(fluid, accept);
        if (handler instanceof FluidTransferSource source) return source.transferOut(fluid, accept);
        return null;
    }

    static @Nullable Integer receiveReserved(@Nullable IFluidHandler handler, FluidStack fluid,
            java.util.function.IntFunction<FluidStack> supply) {
        if (handler instanceof FluidTransferAccess port) return port.receiveReserved(fluid, supply);
        if (handler instanceof FluidTransferReceiver receiver) return receiver.receiveTransfer(fluid, supply);
        return null;
    }
}
