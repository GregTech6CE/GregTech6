package gregtech.engine.machine;

import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import org.jetbrains.annotations.Nullable;

/** A live proxy can change storage owners without invalidating its sided capability. */
public interface TransferSource {
    interface Items extends GTItemHandler, TransferSource {}

    interface Fluids extends GTFluidHandler, TransferSource {}

    /** Compare by identity within one transfer, including any refund. */
    @Nullable
    Object transferOwner();

    static @Nullable Object ownerOf(@Nullable Object handler, Object localOwner) {
        if (handler == null) return null;
        return handler instanceof TransferSource proxy ? proxy.transferOwner() : localOwner;
    }

    /** Preserve the storage owner, not a capability wrapper or the permissions it had during simulation. */
    static <T> @Nullable Supplier<T> bind(@Nullable T handler, BooleanSupplier present, Supplier<T> lookup) {
        var owner = ownerOf(handler, present);
        if (!present.getAsBoolean() || owner == null) return null;
        return () -> {
            if (!present.getAsBoolean()) return null;
            var current = lookup.get();
            // Resolving a proxy's owner can itself replace the proxy.
            var liveOwner = ownerOf(current, present);
            return present.getAsBoolean() && liveOwner == owner ? current : null;
        };
    }
}
