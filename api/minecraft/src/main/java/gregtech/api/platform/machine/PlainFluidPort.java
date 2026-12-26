package gregtech.api.platform.machine;

import gregtech.api.addon.platform.AddonFluidStack;
import java.util.Objects;

/**
 * Restricted transfer view for plain fluids only. Adapters must reject stacks carrying NBT or
 * data components before conversion or transfer: {@link AddonFluidStack} cannot represent them.
 * Simulation uses the same permissions as execution and grants no reservation.
 */
public interface PlainFluidPort {
    /** Returns the accepted mB, never the remainder. Empty input or denied access returns zero. */
    int fill(AddonFluidStack offered, TransferMode mode);

    /** Returns up to the requested mB, or {@link AddonFluidStack#EMPTY} for a non-positive or denied request. */
    AddonFluidStack drain(int requested, TransferMode mode);

    /**
     * Routes fills and drains independently. Both resolvers must be side-effect-free local lookups
     * returning a tank of this host, or null for a closed direction. Unsided queries are denied.
     * Each call checks the owning context before resolving its tank. A view retains the context,
     * world face and routing rules, not a tank or an access decision.
     * After changing the rules call {@link PartContext#invalidatePorts()}.
     */
    static SidedPort<PlainFluidPort> route(
            PartContext context, SidedPort<PlainFluidTank> input, SidedPort<PlainFluidTank> output) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(input, "input");
        Objects.requireNonNull(output, "output");
        return face -> {
            if (face == null || (input.view(face) == null && output.view(face) == null)) return null;
            return new PlainFluidPort() {
                @Override
                public int fill(AddonFluidStack offered, TransferMode mode) {
                    if (!context.canMutate()) return 0;
                    PlainFluidTank tank = input.view(face);
                    return tank == null ? 0 : tank.fill(offered, mode);
                }

                @Override
                public AddonFluidStack drain(int requested, TransferMode mode) {
                    if (!context.canMutate()) return AddonFluidStack.EMPTY;
                    PlainFluidTank tank = output.view(face);
                    return tank == null ? AddonFluidStack.EMPTY : tank.drain(requested, mode);
                }
            };
        };
    }
}
