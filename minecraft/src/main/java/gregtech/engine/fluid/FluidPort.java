package gregtech.engine.fluid;

//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
//?}

/** Transfer permissions around an existing tank; storage always belongs to the controller. */
public record FluidPort(IFluidHandler delegate,boolean accepts,boolean extracts) implements FluidTransferAccess {
    public Integer offerReserved(FluidStack stack, java.util.function.ToIntFunction<FluidStack> accept) { return extracts ? FluidTransferAccess.offerReserved(delegate, stack, accept) : Integer.valueOf(0); }
    public boolean permitsReservedOutput(FluidStack stack) { return extracts && FluidTransferAccess.permitsReservedOutput(delegate, stack); }
    public Integer receiveReserved(FluidStack stack, java.util.function.IntFunction<FluidStack> supply) { return accepts ? FluidTransferAccess.receiveReserved(delegate, stack, supply) : Integer.valueOf(0); }
    public int getTanks(){return delegate.getTanks();}
    public FluidStack getFluidInTank(int tank){return delegate.getFluidInTank(tank).copy();}
    public int getTankCapacity(int tank){return delegate.getTankCapacity(tank);}
    public boolean isFluidValid(int tank,FluidStack stack){return accepts&&delegate.isFluidValid(tank,stack);}
    public int fill(FluidStack stack,FluidAction action){return accepts?delegate.fill(stack,action):0;}
    public FluidStack drain(FluidStack stack,FluidAction action){return extracts?delegate.drain(stack,action):FluidStack.EMPTY;}
    public FluidStack drain(int amount,FluidAction action){return extracts?delegate.drain(amount,action):FluidStack.EMPTY;}
}
