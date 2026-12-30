/* GregTech-6 Team / Gregorius Techneticies; LGPL-3.0-or-later.
 * Original funnel/tap access is separate from automatic sided fluid capabilities. */
package gregtech.engine.fluid;

import gregtech.engine.machine.TransferSource;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.Direction;

public interface FluidToolTarget {

    /** Cap nozzles use funnel access; gas nozzles use tap access, as in TileEntityBase01Root. */
    GTFluidHandler fluidToolHandler(Direction side, boolean filling);

    /** Follow a new controller between operations, never in the middle of one. */
    static <T> GTFluidHandler relay(Supplier<T> owner, Function<T, GTFluidHandler> target) {
        return new TransferSource.Fluids() {
            @Override
            public Object transferOwner() {
                return owner.get();
            }

            private GTFluidHandler current(T host) {
                if (host == null) return null;
                var handler = target.apply(host);
                return owner.get() == host ? handler : null;
            }

            @Override
            public int getTanks() {
                var handler = current(owner.get());
                return handler == null ? 0 : handler.getTanks();
            }

            @Override
            public FluidAmount getFluidInTank(int tank) {
                var handler = current(owner.get());
                return handler == null ? FluidAmount.EMPTY : handler.getFluidInTank(tank);
            }

            @Override
            public int getTankCapacity(int tank) {
                var handler = current(owner.get());
                return handler == null ? 0 : handler.getTankCapacity(tank);
            }

            @Override
            public long getTankCapacityLong(int tank) {
                var handler = current(owner.get());
                return handler == null ? 0L : handler.getTankCapacityLong(tank);
            }

            @Override
            public boolean isFluidValid(int tank, FluidAmount fluid) {
                var handler = current(owner.get());
                return handler != null && handler.isFluidValid(tank, fluid);
            }

            @Override
            public int fill(FluidAmount fluid, FluidAction action) {
                return fill(fluid, action, () -> true);
            }

            @Override
            public int fill(FluidAmount fluid, FluidAction action, BooleanSupplier bound) {
                T host = owner.get();
                var handler = current(host);
                return handler == null
                        ? 0
                        : handler.fill(fluid, action, () -> bound.getAsBoolean() && owner.get() == host);
            }

            @Override
            public FluidAmount drain(FluidAmount fluid, FluidAction action) {
                var handler = current(owner.get());
                return handler == null ? FluidAmount.EMPTY : handler.drain(fluid, action);
            }

            @Override
            public FluidAmount drain(int amount, FluidAction action) {
                var handler = current(owner.get());
                return handler == null ? FluidAmount.EMPTY : handler.drain(amount, action);
            }
        };
    }
}
