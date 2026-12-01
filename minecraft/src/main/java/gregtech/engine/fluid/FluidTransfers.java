package gregtech.engine.fluid;

import gregtech.engine.fluid.PendingFluidTransfers.Port;
import gregtech.engine.stack.StackCompat;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
//?}

/** Transfers through live ports. Ordinary handlers cannot promise to take a failed delivery back. */
public final class FluidTransfers {
    private FluidTransfers() {}

    public static int move(Level world, Port origin, Supplier<IFluidHandler> source,
            Port destination, Supplier<IFluidHandler> target, Predicate<FluidStack> permitted,
            ToIntFunction<FluidStack> limit, int budget, boolean visitAll) {
        return move(world, origin, source, destination, target, permitted, limit, budget, visitAll, () -> true);
    }

    /** The route check reads local state only, so it can run after both capability lookups. */
    public static int move(Level world, Port origin, Supplier<IFluidHandler> source,
            Port destination, Supplier<IFluidHandler> target, Predicate<FluidStack> permitted,
            ToIntFunction<FluidStack> limit, int budget, boolean visitAll, BooleanSupplier routeOpen) {
        return move(world, origin, source, destination, target, permitted, limit, budget, visitAll, false, routeOpen);
    }

    public static int moveFirst(Level world, Port origin, Supplier<IFluidHandler> source,
            Port destination, Supplier<IFluidHandler> target, Predicate<FluidStack> permitted,
            ToIntFunction<FluidStack> limit, int budget) {
        return move(world, origin, source, destination, target, permitted, limit, budget, false, true, () -> true);
    }

    private static int move(Level world, Port origin, Supplier<IFluidHandler> source,
            Port destination, Supplier<IFluidHandler> target, Predicate<FluidStack> permitted,
            ToIntFunction<FluidStack> limit, int budget, boolean visitAll, boolean firstFluid, BooleanSupplier routeOpen) {
        if (!(world instanceof ServerLevel level) || budget <= 0) return 0;
        var data = PendingFluidTransfers.get(level);
        if (!data.enter(origin)) return 0;
        try {
            var from = source.get();
            if (from == null) return 0;
            var originEndpoint = FluidEndpoint.capture(level, origin.pos(), origin.side());
            var destinationEndpoint = FluidEndpoint.capture(level, destination.pos(), destination.side());
            if (originEndpoint == null || destinationEndpoint == null) return 0;
            var sourceOwner = originEndpoint.owner();
            var targetOwner = destinationEndpoint.owner();
            var pending = data.pendingFor(origin, sourceOwner, destination, targetOwner);
            for (var held : pending) {
                if (held.from(sourceOwner)) pay(data, held, source.get(), held.fluid.getAmount());
                if (held.fluid.isEmpty()) return 0;
                if (permitted.test(held.fluid)) {
                    var offer = portion(held.fluid, Math.min(budget, limit.applyAsInt(held.fluid)));
                    int quantity = quoted(target, offer);
                    var receiver = quantity <= 0 ? null : target.get();
                    int paid = routeOpen.getAsBoolean() ? pay(data, held, receiver, quantity) : 0;
                    if (paid > 0) return paid;
                }
            }
            if (target.get() == null) return 0;
            int moved = 0;
            int tanks = firstFluid ? 1 : from.getTanks();
            for (int tank = 0; tank < tanks && moved < budget; tank++) {
                from = source.get();
                if (from == null || !firstFluid && tank >= from.getTanks()) break;
                var candidate = firstFluid ? from.drain(Integer.MAX_VALUE, IFluidHandler.FluidAction.SIMULATE)
                        : from.getFluidInTank(tank);
                if (candidate.isEmpty() || !permitted.test(candidate)
                        || pending.stream().anyMatch(held -> StackCompat.sameFluid(held.fluid, candidate))) continue;
                int maximum = Math.min(budget - moved, limit.applyAsInt(candidate));
                if (maximum <= 0) continue;
                var available = from.drain(portion(candidate, maximum), IFluidHandler.FluidAction.SIMULATE);
                if (available.isEmpty() || !StackCompat.sameFluid(candidate, available) || !permitted.test(available)) continue;
                var offer = portion(available, maximum);
                from = source.get();
                if (from == null || !routeOpen.getAsBoolean()) break;
                var delivery = new FluidTransferSource.Delivery();
                Integer sent = 0;
                try {
                    sent = FluidTransferAccess.offerReserved(from, offer, reserved -> delivery.prepare(() -> {
                        int quantity = quoted(target, reserved);
                        if (quantity <= 0) return 0;
                        // Either lookup can call external code. Check source permission and then
                        // recheck the local route before using the resolved receiver.
                        var receiver = target.get();
                        if (receiver == null || !FluidTransferAccess.permitsReservedOutput(source.get(), reserved)
                                || !originEndpoint.isCurrent() || !destinationEndpoint.isCurrent()
                                || !routeOpen.getAsBoolean()) return 0;
                        return delivery.execute(portion(reserved, quantity), receiver);
                    }));
                } catch (RuntimeException | Error failure) {
                    delivery.recordFailure(failure);
                }
                delivery.retain(level, origin, sourceOwner, destination, targetOwner);
                delivery.rethrowFailure();
                if (sent == null) {
                    int quantity = quoted(target, offer);
                    if (quantity <= 0) continue;
                    var offered = portion(offer, quantity);
                    var to = target.get();
                    if (to == null) continue;
                    if (!routeOpen.getAsBoolean()) break;
                    sent = FluidTransferAccess.receiveReserved(to, offered, room -> {
                        var current = source.get();
                        return current == null || !routeOpen.getAsBoolean() ? FluidStack.EMPTY
                                : current.drain(portion(offered, room), IFluidHandler.FluidAction.EXECUTE);
                    });
                    if (sent == null) {
                        from = source.get();
                        if (from == null || !routeOpen.getAsBoolean()) break;
                        var drained = from.drain(offered, IFluidHandler.FluidAction.EXECUTE);
                        if (drained.isEmpty()) continue;
                        int attempted = StackCompat.sameFluid(offer, drained) && permitted.test(drained)
                                ? Math.min(quantity, drained.getAmount()) : 0;
                        var balance = drained.copy();
                        try {
                            var receiver = attempted == 0 ? null : target.get();
                            sent = routeOpen.getAsBoolean() ? fill(receiver, portion(balance, attempted)) : 0;
                            balance.shrink(sent);
                            if (!balance.isEmpty() && owner(level, origin) == sourceOwner) {
                                balance.shrink(fill(source.get(), balance));
                            }
                        } catch (RuntimeException | Error failure) {
                            data.retain(origin, sourceOwner, destination, targetOwner, balance, true);
                            throw failure;
                        }
                        if (!balance.isEmpty()) {
                            data.retain(origin, sourceOwner, destination, targetOwner, balance, false);
                            return moved + sent;
                        }
                    }
                }
                moved += sent;
                if (!visitAll && sent > 0) break;
            }
            return moved;
        } finally {
            data.leave(origin);
        }
    }

    private static FluidStack portion(FluidStack fluid, int limit) {
        return FluidCompat.copyWithAmount(fluid, Math.min(fluid.getAmount(), Math.max(0, limit)));
    }

    private static int quoted(Supplier<IFluidHandler> target, FluidStack offered) {
        var handler = target.get();
        return handler == null || offered.isEmpty() ? 0
                : Math.min(offered.getAmount(), handler.fill(offered.copy(), IFluidHandler.FluidAction.SIMULATE));
    }

    private static int fill(@Nullable IFluidHandler handler, FluidStack fluid) {
        return handler == null ? 0 : FluidTransferSource.deliver(fluid,
                offered -> handler.fill(offered, IFluidHandler.FluidAction.EXECUTE));
    }

    private static @Nullable BlockEntity owner(ServerLevel level, Port port) {
        return level.hasChunkAt(port.pos()) ? level.getBlockEntity(port.pos()) : null;
    }

    private static int pay(PendingFluidTransfers data, PendingFluidTransfers.Delivery held,
            @Nullable IFluidHandler handler, int maximum) {
        if (handler == null || maximum <= 0) return 0;
        int accepted;
        try {
            accepted = fill(handler, portion(held.fluid, maximum));
        } catch (RuntimeException | Error failure) {
            // The handler might have kept the input before failing. Leave this record for
            // reconciliation, outside automatic retries and subsequent independent transfers.
            held.uncertain = true;
            data.setDirty();
            throw failure;
        }
        data.debit(held, accepted);
        return accepted;
    }
}
