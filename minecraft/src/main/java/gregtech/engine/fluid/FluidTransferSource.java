package gregtech.engine.fluid;

import gregtech.engine.fluid.PendingFluidTransfers.Port;
import java.util.function.IntSupplier;
import java.util.function.ToIntFunction;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
//?}

/** A physical tank whose reserved output cannot be drained by a receiving capability's callbacks. */
public interface FluidTransferSource extends IFluidHandler {
    /**
     * Reserves the offer until the supplied callback returns a receipt. An exception releases the reservation.
     * Use {@link Delivery} when the external write can fail without a receipt.
     */
    int transferOut(FluidStack resource, ToIntFunction<FluidStack> receive);

    default boolean permitsReservedOutput(FluidStack resource) {
        return true;
    }

    static int deliver(FluidStack reserved, ToIntFunction<FluidStack> receive) {
        int accepted = receive.applyAsInt(reserved.copy());
        if (accepted < 0 || accepted > reserved.getAmount())
            throw new IllegalStateException("Invalid fluid receiver amount: " + accepted);
        return accepted;
    }

    static <F> int settleOutput(LongFluidStorage<F> storage, LongFluidStorage.Reservation<F> reservation,
            FluidStack reserved, ToIntFunction<FluidStack> receive, Runnable changed) {
        int debit = 0;
        try {
            debit = deliver(reserved, receive);
        } finally {
            storage.settle(reservation, debit);
        }
        if (debit > 0) FluidTransferNotifications.afterSettlement(receive, changed);
        return debit;
    }

    /** An execution attempt with no receipt for a caller outside a server world. */
    final class UnconfirmedReceipt extends Exception {
        private final FluidStack attempted;

        private UnconfirmedReceipt(FluidStack attempted) {
            super("No receipt for " + attempted.getAmount() + " mB of " + attempted.getFluid());
            this.attempted = attempted.copy();
        }

        public FluidStack attempted() {
            return attempted.copy();
        }
    }

    /** Keeps failures during preparation distinct from receipt failures after execution. */
    final class Delivery {
        private Throwable failure;
        private FluidStack uncertain = FluidStack.EMPTY;

        public int prepare(IntSupplier operation) {
            try {
                return operation.getAsInt();
            } catch (RuntimeException | Error error) {
                recordFailure(error);
                return 0;
            }
        }

        public int execute(FluidStack offered, IFluidHandler target) {
            return execute(offered, fluid -> target.fill(fluid, FluidAction.EXECUTE));
        }

        public int execute(FluidStack offered, ToIntFunction<FluidStack> operation) {
            try {
                return deliver(offered, operation);
            } catch (RuntimeException | Error error) {
                recordFailure(error);
                uncertain = offered;
                return offered.getAmount();
            }
        }

        public int complete(IntSupplier transfer) {
            int sent = prepare(transfer);
            if (!uncertain.isEmpty()) recordFailure(new UnconfirmedReceipt(uncertain));
            rethrowFailure();
            return sent;
        }

        public int complete(BlockEntity source, Direction side, FluidEndpoint target, IntSupplier transfer) {
            if (!(target.level() instanceof ServerLevel level)) return complete(transfer);
            int sent = prepare(transfer);
            retain(level, new Port(source.getBlockPos(), side), source,
                    new Port(target.pos(), target.side()), target.owner());
            rethrowFailure();
            return sent;
        }

        void retain(ServerLevel level, Port origin, @Nullable BlockEntity source,
                Port destination, @Nullable BlockEntity target) {
            if (uncertain.isEmpty()) return;
            try {
                PendingFluidTransfers.get(level).retain(origin, source, destination, target, uncertain, true);
            } catch (RuntimeException | Error error) {
                recordFailure(error);
                recordFailure(new UnconfirmedReceipt(uncertain));
            }
        }

        void recordFailure(Throwable error) {
            if (failure == null) failure = error;
            else if (failure != error) failure.addSuppressed(error);
        }

        public void rethrowFailure() {
            if (failure instanceof RuntimeException error) throw error;
            if (failure instanceof Error error) throw error;
        }
    }
}
