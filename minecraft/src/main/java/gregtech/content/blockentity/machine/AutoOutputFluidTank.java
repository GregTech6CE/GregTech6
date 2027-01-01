package gregtech.content.blockentity.machine;

import gregtech.content.cover.PanelCoverHost;
import gregtech.engine.fluid.FluidHazards;
import gregtech.engine.fluid.FluidPort;
import gregtech.engine.fluid.FluidToolTarget;
import gregtech.engine.fluid.GTFluidHandler;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;

/** Attachments bypass the external face mask, never the tank's own lifecycle and transfer guards. */
interface AutoOutputFluidTank extends GTFluidHandler, PanelCoverHost, FluidToolTarget {
    boolean isAutoOutput();

    @Override
    default @Nullable GTFluidHandler componentFluids(Direction side) {
        return getTanks() == 0 ? null : this;
    }

    @Override
    default @Nullable GTFluidHandler fluidToolHandler(Direction side, boolean filling) {
        return getTanks() == 0 ? null : new FluidPort(this, filling, !filling);
    }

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
