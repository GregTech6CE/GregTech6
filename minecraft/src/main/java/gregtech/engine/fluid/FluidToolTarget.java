/* GregTech-6 Team / Gregorius Techneticies; LGPL-3.0-or-later.
 * Original funnel/tap access is separate from automatic sided fluid capabilities. */
package gregtech.engine.fluid;

import java.util.function.Supplier;
import net.minecraft.core.Direction;

public interface FluidToolTarget {

    /** Cap nozzles use funnel access; gas nozzles use tap access, as in TileEntityBase01Root. */
    GTFluidHandler fluidToolHandler(Direction side, boolean filling);

    /** Resolve every operation again so a retained part handle cannot access a broken structure. */
    static GTFluidHandler relay(Supplier<GTFluidHandler> target) {
        return new GTFluidHandler() {

            @Override
            public int getTanks() {
                var handler = target.get();
                return handler == null ? 0 : handler.getTanks();
            }

            @Override
            public FluidAmount getFluidInTank(int tank) {
                var handler = target.get();
                return handler == null ? FluidAmount.EMPTY : handler.getFluidInTank(tank);
            }

            @Override
            public int getTankCapacity(int tank) {
                var handler = target.get();
                return handler == null ? 0 : handler.getTankCapacity(tank);
            }

            @Override
            public long getTankCapacityLong(int tank) {
                var handler = target.get();
                return handler == null ? 0L : handler.getTankCapacityLong(tank);
            }

            @Override
            public boolean isFluidValid(int tank, FluidAmount fluid) {
                var handler = target.get();
                return handler != null && handler.isFluidValid(tank, fluid);
            }

            @Override
            public int fill(FluidAmount fluid, FluidAction action) {
                var handler = target.get();
                return handler == null ? 0 : handler.fill(fluid, action);
            }

            @Override
            public FluidAmount drain(FluidAmount fluid, FluidAction action) {
                var handler = target.get();
                return handler == null ? FluidAmount.EMPTY : handler.drain(fluid, action);
            }

            @Override
            public FluidAmount drain(int amount, FluidAction action) {
                var handler = target.get();
                return handler == null ? FluidAmount.EMPTY : handler.drain(amount, action);
            }
        };
    }
}
