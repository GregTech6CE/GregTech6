package gregtech.bridge.fluid;

import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.fluid.GTFluidHandlerItem;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
//?}

/**
 * Single-point bidirectional adapter between {@link GTFluidHandler} / {@link GTFluidHandlerItem}
 * and loader-native {@code IFluidHandler} / {@code IFluidHandlerItem}.
 *
 * <p>Symmetric identity unwrapping ensures round-tripping a GT handler through native capability
 * registration and back (or an external native handler through a GT relay and back) preserves
 * reference identity and item-container capability without double-wrapping.</p>
 */
public final class FluidAdapters {
    private FluidAdapters() {}

    public static IFluidHandler.FluidAction toNativeAction(GTFluidHandler.FluidAction action) {
        return action == GTFluidHandler.FluidAction.EXECUTE
                ? IFluidHandler.FluidAction.EXECUTE
                : IFluidHandler.FluidAction.SIMULATE;
    }

    public static GTFluidHandler.FluidAction fromNativeAction(IFluidHandler.FluidAction action) {
        return action == IFluidHandler.FluidAction.EXECUTE
                ? GTFluidHandler.FluidAction.EXECUTE
                : GTFluidHandler.FluidAction.SIMULATE;
    }

    @Nullable
    public static IFluidHandler toNative(@Nullable GTFluidHandler handler) {
        if (handler == null) return null;
        if (handler instanceof FromNativeItem wrapped) return wrapped.delegate();
        if (handler instanceof FromNative wrapped) return wrapped.delegate();
        if (handler instanceof GTFluidHandlerItem itemHandler) return new ToNativeItem(itemHandler);
        return new ToNative(handler);
    }

    @Nullable
    public static GTFluidHandler fromNative(@Nullable IFluidHandler handler) {
        if (handler == null) return null;
        if (handler instanceof ToNativeItem wrapped) return wrapped.delegate();
        if (handler instanceof ToNative wrapped) return wrapped.delegate();
        if (handler instanceof IFluidHandlerItem itemHandler) return new FromNativeItem(itemHandler);
        return new FromNative(handler);
    }

    /** A fresh lookup may wrap the same native capability in a new adapter. */
    public static boolean sameHandler(GTFluidHandler original, @Nullable GTFluidHandler current) {
        if (original == current) return true;
        if (original instanceof FromNative wrapped && current instanceof FromNative other)
            return wrapped.delegate() == other.delegate();
        return original instanceof FromNativeItem item && current instanceof FromNativeItem other
                && item.delegate() == other.delegate();
    }

    @Nullable
    public static IFluidHandlerItem toNativeItem(@Nullable GTFluidHandlerItem handler) {
        if (handler == null) return null;
        if (handler instanceof FromNativeItem wrapped) return wrapped.delegate();
        return new ToNativeItem(handler);
    }

    @Nullable
    public static GTFluidHandlerItem fromNativeItem(@Nullable IFluidHandlerItem handler) {
        if (handler == null) return null;
        if (handler instanceof ToNativeItem wrapped) return wrapped.delegate();
        return new FromNativeItem(handler);
    }

    private record ToNative(GTFluidHandler delegate) implements IFluidHandler {
        @Override
        public int getTanks() {
            return delegate.getTanks();
        }

        @Override
        public @NotNull FluidStack getFluidInTank(int tank) {
            return FluidCompat.toNative(delegate.getFluidInTank(tank));
        }

        @Override
        public int getTankCapacity(int tank) {
            return delegate.getTankCapacity(tank);
        }

        @Override
        public boolean isFluidValid(int tank, @NotNull FluidStack stack) {
            return delegate.isFluidValid(tank, FluidCompat.fromNative(stack));
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return delegate.fill(FluidCompat.fromNative(resource), fromNativeAction(action));
        }

        @Override
        public @NotNull FluidStack drain(FluidStack resource, FluidAction action) {
            return FluidCompat.toNative(delegate.drain(FluidCompat.fromNative(resource), fromNativeAction(action)));
        }

        @Override
        public @NotNull FluidStack drain(int maxDrain, FluidAction action) {
            return FluidCompat.toNative(delegate.drain(maxDrain, fromNativeAction(action)));
        }
    }

    private record ToNativeItem(GTFluidHandlerItem delegate) implements IFluidHandlerItem {
        @Override
        public @NotNull ItemStack getContainer() {
            return delegate.getContainer();
        }

        @Override
        public int getTanks() {
            return delegate.getTanks();
        }

        @Override
        public @NotNull FluidStack getFluidInTank(int tank) {
            return FluidCompat.toNative(delegate.getFluidInTank(tank));
        }

        @Override
        public int getTankCapacity(int tank) {
            return delegate.getTankCapacity(tank);
        }

        @Override
        public boolean isFluidValid(int tank, @NotNull FluidStack stack) {
            return delegate.isFluidValid(tank, FluidCompat.fromNative(stack));
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return delegate.fill(FluidCompat.fromNative(resource), fromNativeAction(action));
        }

        @Override
        public @NotNull FluidStack drain(FluidStack resource, FluidAction action) {
            return FluidCompat.toNative(delegate.drain(FluidCompat.fromNative(resource), fromNativeAction(action)));
        }

        @Override
        public @NotNull FluidStack drain(int maxDrain, FluidAction action) {
            return FluidCompat.toNative(delegate.drain(maxDrain, fromNativeAction(action)));
        }
    }

    private record FromNative(IFluidHandler delegate) implements GTFluidHandler {
        @Override
        public int getTanks() {
            return delegate.getTanks();
        }

        @Override
        public FluidAmount getFluidInTank(int tank) {
            return FluidCompat.fromNative(delegate.getFluidInTank(tank));
        }

        @Override
        public int getTankCapacity(int tank) {
            return delegate.getTankCapacity(tank);
        }

        @Override
        public boolean isFluidValid(int tank, FluidAmount stack) {
            return delegate.isFluidValid(tank, FluidCompat.toNative(stack));
        }

        @Override
        public int fill(FluidAmount resource, FluidAction action) {
            return delegate.fill(FluidCompat.toNative(resource), toNativeAction(action));
        }

        @Override
        public FluidAmount drain(FluidAmount resource, FluidAction action) {
            return FluidCompat.fromNative(delegate.drain(FluidCompat.toNative(resource), toNativeAction(action)));
        }

        @Override
        public FluidAmount drain(int maxDrain, FluidAction action) {
            return FluidCompat.fromNative(delegate.drain(maxDrain, toNativeAction(action)));
        }
    }

    private record FromNativeItem(IFluidHandlerItem delegate) implements GTFluidHandlerItem {
        @Override
        public ItemStack getContainer() {
            return delegate.getContainer();
        }

        @Override
        public int getTanks() {
            return delegate.getTanks();
        }

        @Override
        public FluidAmount getFluidInTank(int tank) {
            return FluidCompat.fromNative(delegate.getFluidInTank(tank));
        }

        @Override
        public int getTankCapacity(int tank) {
            return delegate.getTankCapacity(tank);
        }

        @Override
        public boolean isFluidValid(int tank, FluidAmount stack) {
            return delegate.isFluidValid(tank, FluidCompat.toNative(stack));
        }

        @Override
        public int fill(FluidAmount resource, FluidAction action) {
            return delegate.fill(FluidCompat.toNative(resource), toNativeAction(action));
        }

        @Override
        public FluidAmount drain(FluidAmount resource, FluidAction action) {
            return FluidCompat.fromNative(delegate.drain(FluidCompat.toNative(resource), toNativeAction(action)));
        }

        @Override
        public FluidAmount drain(int maxDrain, FluidAction action) {
            return FluidCompat.fromNative(delegate.drain(maxDrain, toNativeAction(action)));
        }
    }
}
