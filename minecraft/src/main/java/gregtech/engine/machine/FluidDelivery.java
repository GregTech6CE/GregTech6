package gregtech.engine.machine;

import gregtech.content.cover.ComponentCoverAccess;
import gregtech.content.cover.PanelCoverHost;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.fluid.GTFluidHandler.FluidAction;
import gregtech.engine.machine.runtime.PartContext;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** The caller locks the physical tank through lookup, delivery and settlement. */
public final class FluidDelivery {
    private FluidDelivery() {}

    /** A dedicated outlet need not expose a passive drain. Direct and deferred delivery must
     * nevertheless recheck the same source face and fluid before spending the physical stock. */
    public static BooleanSupplier outlet(
            PanelCoverHost host, Direction side, FluidTankGT tank, BooleanSupplier enabled) {
        var fluid = tank.getFluid();
        return () -> enabled.getAsBoolean()
                && tank.getFluidKey().equals(fluid.key())
                && ComponentCoverAccess.allowsFluid(host, side, fluid, false);
    }

    /** Reacquire the capability, not a new receiver at the same position. */
    public static void pushUpTo(
            PartContext context,
            GTFluidHandler tank,
            int maximum,
            BlockPos pos,
            Supplier<GTFluidHandler> lookup,
            BooleanSupplier routeOpen) {
        var level = context.owner().getLevel();
        if (level == null || !context.canMutate() || !level.hasChunkAt(pos)) return;
        var receiver = level.getBlockEntity(pos);
        if (receiver == context.owner() || receiver != null && receiver.isRemoved()) return;
        pushFirst(
                new GTFluidHandler[] {tank},
                maximum,
                lookup,
                () -> context.revalidate()
                        && (receiver == null || !receiver.isRemoved())
                        && level.hasChunkAt(pos)
                        && level.getBlockEntity(pos) == receiver
                        && routeOpen.getAsBoolean(),
                (slot, transfer) -> true);
    }

    /** Pin the receiver across probes. Only a genuine simulation refusal may skip to the next offer. */
    public static int pushFirst(
            GTFluidHandler[] tanks,
            int maximum,
            Supplier<GTFluidHandler> lookup,
            BooleanSupplier current,
            BiPredicate<Integer, FluidAmount> allows) {
        Supplier<GTFluidHandler> bound = null;
        GTFluidHandler target = null;
        for (int slot = 0; slot < tanks.length; slot++) {
            var offer = tanks[slot].drain(maximum, FluidAction.SIMULATE);
            if (offer.isEmpty() || !allows.test(slot, offer)) continue;
            if (bound == null) {
                target = lookup.get();
                bound = TransferSource.bind(target, current, lookup);
                if (bound == null) return 0;
            }
            int capacity = probe(target, offer, current);
            target = bound.get();
            if (target == null) return 0;
            if (capacity == 0) continue;
            var transfer = offer.withAmount(capacity);
            int index = slot;
            if (!allows.test(index, transfer)) return 0;
            return send(
                    tanks[slot],
                    target,
                    transfer,
                    current,
                    () -> allows.test(index, transfer) && current.getAsBoolean());
        }
        return 0;
    }

    /** A receiver's simulation is not a reservation and may have replaced the source. */
    public static int probe(GTFluidHandler target, FluidAmount offer, BooleanSupplier revalidate) {
        int capacity = target.fill(offer, FluidAction.SIMULATE);
        boolean live = revalidate.getAsBoolean();
        checkReceipt(offer, capacity);
        return live ? capacity : 0;
    }

    public static int send(GTFluidHandler tank, GTFluidHandler target, FluidAmount offer, BooleanSupplier revalidate) {
        return send(tank, target, offer, revalidate, revalidate);
    }

    private static int send(
            GTFluidHandler tank,
            GTFluidHandler target,
            FluidAmount offer,
            BooleanSupplier revalidate,
            BooleanSupplier canCommit) {
        int accepted = target.fill(offer, FluidAction.EXECUTE, canCommit);
        try {
            revalidate.getAsBoolean();
            checkReceipt(offer, accepted);
            return accepted;
        } finally {
            // The receiver owns this amount even if withdrawing the old ports throws.
            if (accepted > 0 && accepted <= offer.amountInt())
                tank.drain(offer.withAmount(accepted), FluidAction.EXECUTE);
        }
    }

    private static void checkReceipt(FluidAmount offer, int accepted) {
        if (accepted < 0 || accepted > offer.amountInt())
            throw new IllegalStateException("Invalid fluid receiver amount: " + accepted);
    }
}
