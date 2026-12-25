package gregtech.bridge.fluid;

import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandlerItem;
import net.minecraft.world.item.ItemStack;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStack;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.templates.FluidHandlerItemStack;
//?}

/**
 * Version-neutral item-stack fluid handler composing loader {@link FluidHandlerItemStack}
 * (including the 1.21.1 {@code VESSEL_CONTENTS} component type) without exposing loader types in
 * its public or protected API.
 */
public class GTFluidHandlerItemStack implements GTFluidHandlerItem {
    protected ItemStack container;
    protected int capacity;
    private final FluidHandlerItemStack delegate;

    public GTFluidHandlerItemStack(ItemStack container, int capacity) {
        this.container = container;
        this.capacity = capacity;
        this.delegate = new Delegate(container, capacity);
    }

    public FluidAmount getFluid() {
        return FluidCompat.fromNative(delegate.getFluid());
    }

    public boolean canFillFluidType(FluidAmount fluid) {
        return true;
    }

    public boolean canDrainFluidType(FluidAmount fluid) {
        return true;
    }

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
        return capacity;
    }

    @Override
    public boolean isFluidValid(int tank, FluidAmount stack) {
        return delegate.isFluidValid(tank, FluidCompat.toNative(stack));
    }

    @Override
    public int fill(FluidAmount resource, FluidAction action) {
        return delegate.fill(FluidCompat.toNative(resource), FluidAdapters.toNativeAction(action));
    }

    @Override
    public FluidAmount drain(FluidAmount resource, FluidAction action) {
        return FluidCompat.fromNative(
                delegate.drain(FluidCompat.toNative(resource), FluidAdapters.toNativeAction(action)));
    }

    @Override
    public FluidAmount drain(int maxDrain, FluidAction action) {
        return FluidCompat.fromNative(delegate.drain(maxDrain, FluidAdapters.toNativeAction(action)));
    }

    private final class Delegate extends FluidHandlerItemStack {
        Delegate(ItemStack container, int capacity) {
//? if >=1.21.1 {
            /*super(gregtech.content.registry.GTFluidComponents.VESSEL_CONTENTS, container, capacity);
*///?} else {
            super(container, capacity);
//?}
        }

        @Override
        public boolean canFillFluidType(FluidStack fluid) {
            return GTFluidHandlerItemStack.this.canFillFluidType(FluidCompat.fromNative(fluid));
        }

        @Override
        public boolean canDrainFluidType(FluidStack fluid) {
            return GTFluidHandlerItemStack.this.canDrainFluidType(FluidCompat.fromNative(fluid));
        }

        @Override
        public int getTankCapacity(int tank) {
            return GTFluidHandlerItemStack.this.getTankCapacity(tank);
        }
    }
}
