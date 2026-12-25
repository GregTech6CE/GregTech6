package gregtech.engine.fluid;

import gregtech.content.blockentity.machine.MultiblockTankControllerBlockEntity;
import gregtech.content.blockentity.machine.TankBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Read-only totals: native long storage takes precedence over an int capability view. */
public record FluidStorageInspection(long amount, long capacity) {
    public static FluidStorageInspection read(BlockEntity entity, GTFluidHandler handler) {
        if (entity instanceof TankBlockEntity vessel) {
            var tank = vessel.getFluidTank();
            return new FluidStorageInspection(tank.getAmount(), tank.capacity());
        }
        if (entity instanceof MultiblockTankControllerBlockEntity vessel)
            return new FluidStorageInspection(vessel.fluidAmountForInspection(), vessel.fluidCapacityForInspection());
        long amount = 0, capacity = 0;
        for (int i = 0; i < handler.getTanks(); i++) {
            amount += handler.getFluidAmountLong(i);
            capacity += handler.getTankCapacityLong(i);
        }
        return new FluidStorageInspection(amount, capacity);
    }
}
