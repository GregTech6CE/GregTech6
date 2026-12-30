package gregtech.content.blockentity.machine;

import gregtech.engine.fluid.FluidTankGT;

/** Network fixtures need the physical stock without exposing it on the runtime capability. */
public final class TankTestAccess {
    private TankTestAccess() {}

    public static FluidTankGT stock(TankBlockEntity vessel) {
        return vessel.getFluidTank();
    }
}
