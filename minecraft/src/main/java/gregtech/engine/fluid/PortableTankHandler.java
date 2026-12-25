package gregtech.engine.fluid;

import gregtech.content.block.machine.TankBlock;
import gregtech.engine.machine.TankSpec;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
//?}

/** Handheld tanks keep the same contents and material restrictions as their placed form. */
public final class PortableTankHandler implements IFluidHandlerItem {
    private final ItemStack container;
    private final TankSpec spec;
    private final FluidTankGT tank;
    private final boolean sealed;

    public static boolean accepts(Item item) {
        return item instanceof BlockItem block && block.getBlock() instanceof TankBlock;
    }

    public PortableTankHandler(ItemStack stack) {
        container = stack;
        spec = ((TankBlock) ((BlockItem) stack.getItem()).getBlock()).spec();
        tank = new FluidTankGT(spec.capacity()).setMaxTemperature(spec.maxTemperature());
        var data = data();
        sealed = data.getBoolean("gt.soft_hammer");
        if (data.contains("gt.tank")) {
            tank.readFromNBT(data.getCompound("gt.tank"), gregtech.engine.stack.RegistryContext.current());
        }
        tank.setOnChanged(this::save);
    }

    private CompoundTag data() {
        return gregtech.engine.stack.BlockEntityData.readOrEmpty(container);
    }

    private void save() {
        var data = data();
        if (tank.isEmpty()) data.remove("gt.tank");
        else {
            var contents = new CompoundTag();
            tank.writeToNBT(contents, gregtech.engine.stack.RegistryContext.current());
            data.put("gt.tank", contents);
        }
        gregtech.engine.stack.BlockEntityData.write(
                container, data, gregtech.content.registry.GTBlockEntities.TANK.get());
    }

    private boolean acceptsFluid(FluidStack fluid) {
        if (fluid == null || fluid.isEmpty()) return false;
        long temp = FluidHazards.temperature(fluid.getFluid(), fluid.getFluid().getFluidType().getTemperature(fluid));
        return FluidHazards.acceptsTankFluid(spec, fluid.getFluid(), temp);
    }

    @Override public ItemStack getContainer() { return container; }
    @Override public int getTanks() { return 1; }
    @Override public FluidStack getFluidInTank(int slot) { return FluidCompat.toNative(tank.getFluidInTank(slot)); }
    @Override public int getTankCapacity(int slot) { return tank.getTankCapacity(slot); }
    @Override public boolean isFluidValid(int slot, FluidStack fluid) {
        FluidAmount amount = FluidCompat.fromNative(fluid);
        if (fluid.isEmpty()) return tank.isFluidValid(slot, amount);
        return acceptsFluid(fluid) && tank.isFluidValid(slot, amount);
    }
    @Override public int fill(FluidStack fluid, FluidAction action) {
        if (container.getCount() != 1 || sealed || !acceptsFluid(fluid)) return 0;
        return tank.fill(FluidCompat.fromNative(fluid), FluidAdapters.fromNativeAction(action));
    }
    @Override public FluidStack drain(FluidStack fluid, FluidAction action) {
        return container.getCount() == 1 && !sealed
                ? FluidCompat.toNative(tank.drain(FluidCompat.fromNative(fluid), FluidAdapters.fromNativeAction(action)))
                : FluidStack.EMPTY;
    }
    @Override public FluidStack drain(int amount, FluidAction action) {
        return container.getCount() == 1 && !sealed
                ? FluidCompat.toNative(tank.drain(amount, FluidAdapters.fromNativeAction(action)))
                : FluidStack.EMPTY;
    }
}
