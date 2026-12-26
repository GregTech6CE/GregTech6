package gregtech.api.platform.machine;

import gregtech.api.addon.platform.AddonFluidStack;
import gregtech.api.addon.platform.internal.AddonPlatform;

/**
 * Host-private, single-fluid storage for registered plain source fluids. Install with
 * {@link MachineParts#add}, expose only a {@link PlainFluidPort#route routed view}.
 * Transfers require a live server host even in simulation; committed changes report
 * {@link Change#INVENTORY}. This part does not track its contents to clients.
 */
public interface PlainFluidTank extends StoredPart {
    /**
     * Creates an empty tank for the supplied installation context. The configured capacity is not
     * read from saves. Excess contents from older configurations may be drained but not increased.
     * @throws IllegalArgumentException if capacity in mB is not positive
     * @throws IllegalStateException if the platform services have not been installed
     */
    static PlainFluidTank create(PartContext context, long capacity) {
        return AddonPlatform.get().plainFluidTank(context, capacity);
    }

    /** Configured capacity in mB. */
    long capacity();

    /** Exact stored volume in mB, including any excess preserved on load. */
    long amount();

    /** Immutable snapshot clamped to {@link Integer#MAX_VALUE} mB; use {@link #amount()} for full accounting. */
    AddonFluidStack contents();

    /** Accepted mB, or zero for empty, unregistered, flowing or incompatible input or a closed host. */
    int fill(AddonFluidStack offered, TransferMode mode);

    /** Up to the requested mB, or {@link AddonFluidStack#EMPTY} for a non-positive request or a closed host. */
    AddonFluidStack drain(int requested, TransferMode mode);
}
