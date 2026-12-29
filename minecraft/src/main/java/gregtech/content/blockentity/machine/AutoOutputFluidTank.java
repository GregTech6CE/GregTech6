package gregtech.content.blockentity.machine;

import gregtech.engine.fluid.FluidHazards;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;

/** Shared vertical auto-output direction and gas anti-backflow contract for tanks and creative tanks. */
interface AutoOutputFluidTank {
    boolean isAutoOutput();

    static Direction normalOutputDirection(Fluid fluid) {
        return FluidHazards.isLighterThanAir(fluid) ? Direction.UP : Direction.DOWN;
    }

    static Direction[] outputDirections(Fluid fluid) {
        return FluidHazards.isGas(fluid)
                ? new Direction[] {Direction.UP, Direction.DOWN}
                : new Direction[] {normalOutputDirection(fluid)};
    }

    /** Prevents gas returning into an adjacent auto-output tank on the opposite vertical edge. */
    static boolean blocksGasReturn(Fluid fluid, Direction side, BlockEntity target) {
        return FluidHazards.isGas(fluid)
                && side != normalOutputDirection(fluid)
                && target instanceof AutoOutputFluidTank other
                && other.isAutoOutput();
    }
}
