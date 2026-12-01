package gregtech.engine.fluid;

import gregtech.engine.fluid.PendingFluidTransfers.Port;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
//?}

/** One drain face taking indivisible blocks or quanta from the world. */
public final class WorldFluidTransfer {
    private final Port origin, destination;
    private final PendingFluidTransfers data;
    private final Supplier<IFluidHandler> target;

    public WorldFluidTransfer(ServerLevel level, BlockPos machine, Direction face, Supplier<IFluidHandler> target) {
        this.origin = new Port(machine.relative(face), face.getOpposite(), true);
        this.destination = new Port(machine, face);
        this.data = PendingFluidTransfers.get(level);
        this.target = target;
    }

    /** Returns -1 if there is no earlier debit, or the amount delivered on this attempt. */
    public int retry() {
        if (!data.enter(origin)) return 0;
        try {
            var held = data.find(origin, null, destination, null);
            if (held == null) return -1;
            var receiver = target.get();
            if (receiver == null) return 0;
            int quoted = receiver.fill(held.fluid.copy(), IFluidHandler.FluidAction.SIMULATE);
            var portion = FluidCompat.copyWithAmount(held.fluid, Math.min(quoted, held.fluid.getAmount()));
            if (portion.isEmpty()) return 0;
            receiver = target.get();
            if (receiver == null) return 0;
            try {
                int accepted = fill(receiver, portion);
                data.debit(held, accepted);
                return accepted;
            } catch (RuntimeException | Error failure) {
                held.uncertain = true;
                data.setDirty();
                throw failure;
            }
        } finally {
            data.leave(origin);
        }
    }

    /** True only after the guarded world write consumed this whole unit. */
    public boolean take(FluidStack unit, BooleanSupplier remove) {
        if (unit.isEmpty() || !data.enter(origin)) return false;
        boolean[] attempted = {false};
        boolean[] consumed = {false};
        BooleanSupplier debit = () -> {
            if (attempted[0]) return false;
            attempted[0] = true;
            consumed[0] = remove.getAsBoolean();
            return consumed[0];
        };
        try {
            if (data.find(origin, null, destination, null) != null) return false;
            var receiver = target.get();
            if (receiver == null) return false;
            Integer accepted = FluidTransferAccess.receiveReserved(receiver, unit, room -> {
                if (room < unit.getAmount() || target.get() == null || !debit.getAsBoolean()) return FluidStack.EMPTY;
                return target.get() != null ? unit.copy() : FluidStack.EMPTY;
            });
            if (accepted == null) {
                if (receiver.fill(unit.copy(), IFluidHandler.FluidAction.SIMULATE) < unit.getAmount()
                        || target.get() == null || !debit.getAsBoolean()) return false;
                receiver = target.get();
                accepted = receiver == null ? 0 : fill(receiver, unit);
            }
            if (!consumed[0]) return false;
            if (accepted < 0 || accepted > unit.getAmount()) throw new IllegalStateException("Invalid world fluid delivery: " + accepted);
            if (accepted < unit.getAmount()) data.retain(origin, null, destination, null,
                    FluidCompat.copyWithAmount(unit, unit.getAmount() - accepted), false);
            return true;
        } catch (RuntimeException | Error failure) {
            // World callbacks as well as foreign fills may throw after mutating state.
            if (attempted[0]) data.retain(origin, null, destination, null, unit, true);
            throw failure;
        } finally {
            data.leave(origin);
        }
    }

    private static int fill(IFluidHandler target, FluidStack offer) {
        return FluidTransferSource.deliver(offer, fluid -> target.fill(fluid, IFluidHandler.FluidAction.EXECUTE));
    }
}
