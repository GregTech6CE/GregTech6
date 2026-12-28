package gregtech.engine.machine;

import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import org.jetbrains.annotations.Nullable;

/** A live proxy can change storage owners without invalidating its sided capability. */
public interface TransferSource {
    interface Items extends GTItemHandler, TransferSource {}

    interface Snapshot extends GTItemHandler.Snapshot, TransferSource {}

    interface Fluids extends GTFluidHandler, TransferSource {}

    /** Compare by identity within one pull. A missing binding must never authorize a refund. */
    @Nullable
    Object transferOwner();

    static @Nullable Object ownerOf(@Nullable Object handler, Object localOwner) {
        if (handler == null) return null;
        return handler instanceof TransferSource proxy ? proxy.transferOwner() : localOwner;
    }
}
