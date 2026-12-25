package gregtech.engine.fluid;

import gregtech.bridge.fluid.FluidCompat;
import gregtech.content.block.machine.TankBlock;
import gregtech.engine.machine.TankSpec;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Handheld tanks keep the same contents and material restrictions as their placed form. */
public final class PortableTankHandler implements GTFluidHandlerItem {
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
            tank.readFromNBT(data.getCompound("gt.tank"), gregtech.bridge.stack.RegistryContext.current());
        }
        tank.setOnChanged(this::save);
    }

    private CompoundTag data() {
        return gregtech.bridge.stack.BlockEntityData.readOrEmpty(container);
    }

    private void save() {
        var data = data();
        if (tank.isEmpty()) data.remove("gt.tank");
        else {
            var contents = new CompoundTag();
            tank.writeToNBT(contents, gregtech.bridge.stack.RegistryContext.current());
            data.put("gt.tank", contents);
        }
        gregtech.bridge.stack.BlockEntityData.write(
                container, data, gregtech.content.registry.GTBlockEntities.TANK.get());
    }

    private boolean acceptsFluid(FluidAmount fluid) {
        if (fluid == null || fluid.isEmpty()) return false;
        long temp = FluidHazards.temperature(fluid.fluid(), FluidCompat.temperature(fluid));
        return FluidHazards.acceptsTankFluid(spec, fluid.fluid(), temp);
    }

    @Override
    public ItemStack getContainer() {
        return container;
    }

    @Override
    public int getTanks() {
        return 1;
    }

    @Override
    public FluidAmount getFluidInTank(int slot) {
        return tank.getFluidInTank(slot);
    }

    @Override
    public int getTankCapacity(int slot) {
        return tank.getTankCapacity(slot);
    }

    @Override
    public boolean isFluidValid(int slot, FluidAmount fluid) {
        if (fluid == null || fluid.isEmpty()) return tank.isFluidValid(slot, FluidAmount.EMPTY);
        return acceptsFluid(fluid) && tank.isFluidValid(slot, fluid);
    }

    @Override
    public int fill(FluidAmount fluid, FluidAction action) {
        if (container.getCount() != 1 || sealed || !acceptsFluid(fluid)) return 0;
        return tank.fill(fluid, action);
    }

    @Override
    public FluidAmount drain(FluidAmount fluid, FluidAction action) {
        return container.getCount() == 1 && !sealed ? tank.drain(fluid, action) : FluidAmount.EMPTY;
    }

    @Override
    public FluidAmount drain(int amount, FluidAction action) {
        return container.getCount() == 1 && !sealed ? tank.drain(amount, action) : FluidAmount.EMPTY;
    }
}
