package gregtech.engine.fluid;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import java.util.function.ToIntFunction;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
//?}

/** Lets a reserved transfer publish its paired container before notifying the tank owner. */
final class FluidTransferNotifications implements AutoCloseable {
    private final List<Runnable> pending = new ArrayList<>(1);

    IntFunction<FluidStack> supply(IntFunction<FluidStack> operation) {
        return new Supply(this, operation);
    }

    ToIntFunction<FluidStack> receive(ToIntFunction<FluidStack> operation) {
        return new Receive(this, operation);
    }

    static void afterSettlement(Object callback, Runnable notification) {
        if (callback instanceof Deferred deferred) deferred.notifications().pending.add(notification);
        else notification.run();
    }

    @Override
    public void close() {
        Throwable failure = null;
        for (var notification : pending) {
            try {
                notification.run();
            } catch (RuntimeException | Error problem) {
                if (failure == null) failure = problem;
                else if (failure != problem) failure.addSuppressed(problem);
            }
        }
        if (failure instanceof RuntimeException error) throw error;
        if (failure instanceof Error error) throw error;
    }

    private interface Deferred {
        FluidTransferNotifications notifications();
    }

    private record Supply(FluidTransferNotifications notifications, IntFunction<FluidStack> operation)
            implements Deferred, IntFunction<FluidStack> {
        @Override public FluidStack apply(int room) { return operation.apply(room); }
    }

    private record Receive(FluidTransferNotifications notifications, ToIntFunction<FluidStack> operation)
            implements Deferred, ToIntFunction<FluidStack> {
        @Override public int applyAsInt(FluidStack offered) { return operation.applyAsInt(offered); }
    }
}
