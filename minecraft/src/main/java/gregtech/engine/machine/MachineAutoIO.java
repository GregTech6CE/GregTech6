package gregtech.engine.machine;

import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.SIMULATE;

import gregtech.bridge.capability.AdjacentCapabilityCache;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.inventory.ItemHandlerAdapters;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.cover.ComponentCoverAccess;
import gregtech.content.transport.ItemPipeTransferAdapter;
import gregtech.content.transport.pipe.fluid.FluidNetworkSources;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.BlockContents;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.machine.MachineToolSettings.Transfer;
import gregtech.engine.multiblock.BoundMachinePort;
import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/** The host calls individual transfers or runs the four standard routes at its chosen point in the tick. */
public final class MachineAutoIO {
    public record Routes(Runnable itemInput, Runnable itemOutput, Runnable fluidInput, Runnable fluidOutput) {
        public static final Runnable NONE = () -> {};

        public Routes withOutputs(Runnable items, Runnable fluids) {
            return new Routes(itemInput, items, fluidInput, fluids);
        }
    }

    interface Peers {
        @Nullable
        GTItemHandler adjacentItems(BlockEntity entity, Direction face);

        @Nullable
        GTItemHandler liveItems(BlockEntity entity, Direction face);

        @Nullable
        GTFluidHandler adjacentFluids(BlockEntity entity, Direction face);

        @Nullable
        GTFluidHandler liveFluids(BlockEntity entity, Direction face);

        void popResource(BlockEntity owner, ItemStack remainder);

        void dropContents(BlockEntity owner, MachineItemStore items);

        static Peers production(BlockEntity owner) {
            var items = AdjacentCapabilityCache.items(owner);
            var fluids = AdjacentCapabilityCache.fluids(owner);
            return new Peers() {
                @Override
                public @Nullable GTItemHandler adjacentItems(BlockEntity entity, Direction face) {
                    return items.get(entity, face);
                }

                @Override
                public @Nullable GTItemHandler liveItems(BlockEntity entity, Direction face) {
                    return BlockCapabilities.itemHandler(entity, face);
                }

                @Override
                public @Nullable GTFluidHandler adjacentFluids(BlockEntity entity, Direction face) {
                    return fluids.get(entity, face);
                }

                @Override
                public @Nullable GTFluidHandler liveFluids(BlockEntity entity, Direction face) {
                    return BlockCapabilities.fluidHandler(entity, face);
                }

                @Override
                public void popResource(BlockEntity host, ItemStack remainder) {
                    Block.popResource(host.getLevel(), host.getBlockPos(), remainder);
                }

                @Override
                public void dropContents(BlockEntity host, MachineItemStore store) {
                    BlockContents.drop(host, store);
                }
            };
        }
    }

    private final Predicate<Transfer> enabled;
    private final BlockEntity owner;
    private final MachineInventory inventory;
    private final MachinePorts ports;
    private final Peers peers;
    private boolean running;
    private boolean dropPending;

    public MachineAutoIO(MachinePorts ports, Predicate<Transfer> enabled) {
        this(ports, enabled, Peers.production(ports.owner));
    }

    MachineAutoIO(MachinePorts ports, Predicate<Transfer> enabled, Peers peers) {
        this.enabled = Objects.requireNonNull(enabled, "enabled");
        this.owner = ports.owner;
        this.inventory = ports.inventory;
        this.ports = ports;
        this.peers = Objects.requireNonNull(peers, "peers");
    }

    public Routes adjacent() {
        return new Routes(
                face(Transfer.ITEM_INPUT, this::inputItems),
                face(Transfer.ITEM_OUTPUT, this::outputItems),
                face(Transfer.FLUID_INPUT, this::inputFluids),
                face(Transfer.FLUID_OUTPUT, this::outputFluids));
    }

    /** Bind the declaration once, but resolve the absolute side after each rotation. */
    public Runnable face(Transfer transfer, Consumer<Direction> move) {
        int relative = transfer.side(ports.faces);
        return FaceConfig.autoValid(relative) ? () -> move.accept(ports.absolute(relative)) : Routes.NONE;
    }

    public void run(Routes routes) {
        if (running) return;
        running = true;
        try {
            run(Transfer.ITEM_INPUT, routes.itemInput);
            run(Transfer.ITEM_OUTPUT, routes.itemOutput);
            if (inventory.tanksInput().length > 0) run(Transfer.FLUID_INPUT, routes.fluidInput);
            if (inventory.tanksOutput().length > 0) run(Transfer.FLUID_OUTPUT, routes.fluidOutput);
        } finally {
            finish();
        }
    }

    /** A neighbour may replace the machine before returning its receipt. */
    public void dropContents() {
        if (running) {
            dropPending = true;
            return;
        }
        peers.dropContents(owner, inventory.items());
    }

    private void finish() {
        running = false;
        if (dropPending) {
            dropPending = false;
            dropContents();
        }
    }

    private void run(Transfer transfer, Runnable route) {
        if (!dropPending && route != Routes.NONE && enabled.test(transfer) && ports.writable()) route.run();
    }

    private @Nullable BlockEntity peer(BlockPos pos) {
        Level level = owner.getLevel();
        if (level == null || !level.hasChunkAt(pos)) return null;
        var entity = level.getBlockEntity(pos);
        if (entity == owner || entity == null || entity.isRemoved()) return null;
        if (entity instanceof BoundMachinePort part && part.isBoundTo(owner.getBlockPos())) return null;
        return entity;
    }

    private boolean current(BlockEntity entity) {
        return ports.canTransfer() && peer(entity.getBlockPos()) == entity;
    }

    private boolean routeOpen(Transfer transfer, @Nullable Direction declaredFront, Direction side) {
        if (dropPending || !enabled.test(transfer)) return false;
        // A declared position and receiving face are both relative to the controller's front.
        if (declaredFront != null) return declaredFront == ports.absolute(FaceConfig.FRONT);
        int relative = transfer.side(ports.faces);
        return (!FaceConfig.autoValid(relative) || side == ports.absolute(relative)) && !ports.shuttered(side);
    }

    public void inputItems(Direction side) {
        pullItems(null, side.getOpposite());
    }

    /** A declared source has its own receiving face, not a face on the controller. */
    public void inputItemsAt(BlockPos source, Direction face) {
        pullItems(source, face);
    }

    /** A refund also needs the original port, even if its owner has not changed. */
    private <T> @Nullable Supplier<T> bindSource(
            BlockEntity entity, T source, Supplier<T> lookup, BiPredicate<T, T> samePort) {
        return TransferSource.bind(source, () -> peer(entity.getBlockPos()) == entity, () -> {
            var current = lookup.get();
            return current != null && samePort.test(source, current) ? current : null;
        });
    }

    // The receiver's adjacent cache shuts down on removal. A refund still has to go through
    // the original neighbour's live sided capability, never through the retired cached handle.
    private @Nullable GTItemHandler itemSource(BlockEntity entity, Direction face) {
        return owner.isRemoved() ? peers.liveItems(entity, face) : peers.adjacentItems(entity, face);
    }

    private static boolean sameItemPort(GTItemHandler original, GTItemHandler current) {
        // A fresh lookup may have wrapped the same native handler in a new GT adapter.
        return original == current || ItemHandlerAdapters.toNative(original) == ItemHandlerAdapters.toNative(current);
    }

    private void pullItems(@Nullable BlockPos position, Direction face) {
        if (!inventory.hasItemInputSpace() || !ports.beginTransfer()) return;
        try {
            Direction side = face.getOpposite();
            boolean declared = position != null;
            var declaredFront = declared ? ports.absolute(FaceConfig.FRONT) : null;
            if (!routeOpen(Transfer.ITEM_INPUT, declaredFront, side)) return;
            var entity = peer(declared ? position : owner.getBlockPos().relative(side));
            if (entity == null) return;
            // Cache by entity and face even at a declared position: vanilla may wrap the same inventory
            // on every native lookup. Loader invalidation, not a fresh wrapper, changes the binding.
            var source = peers.adjacentItems(entity, face);
            if (source == null) return;
            var original = bindSource(entity, source, () -> itemSource(entity, face), MachineAutoIO::sameItemPort);
            if (original == null) return;
            GTItemHandler target = inventory.itemView();
            int inputs = inventory.inputCount();
            for (int src = 0; src < source.getSlots(); src++) {
                var stack = source.getStackInSlot(src);
                for (int slot = 0; slot < inputs && !stack.isEmpty(); slot++) {
                    if (!declared && !ports.allowsItemTraffic(side, stack, true)) break;
                    if (!ports.canInsertAutomatically(slot, stack)) continue;
                    var offer = stack.copy();
                    int count = offer.getCount()
                            - target.insertItem(slot, offer, true).getCount();
                    if (count <= 0) continue;
                    var current = original.get();
                    if (current == null
                            || !ports.context.revalidate()
                            || !ports.canTransfer()
                            || !routeOpen(Transfer.ITEM_INPUT, declaredFront, side)
                            || !declared && !ports.allowsItemTraffic(side, offer, true)) return;
                    var taken = current.extractItem(src, count, false);
                    if (taken.isEmpty()) {
                        if (!ports.context.revalidate() || original.get() == null) return;
                        continue;
                    }
                    // Never authorize a different stack or a new route with the old probe.
                    int destination = slot;
                    var remainder = inventory.items().insertInput(slot, taken, false, () -> {
                        try {
                            return ports.context.revalidate()
                                    && ports.canTransfer()
                                    && taken.getCount() <= count
                                    && StackCompat.sameItem(taken, offer)
                                    && ports.canInsertAutomatically(destination, taken)
                                    && routeOpen(Transfer.ITEM_INPUT, declaredFront, side)
                                    && (declared || ports.allowsItemTraffic(side, taken, true))
                                    && ports.canTransfer()
                                    && ports.context.revalidate();
                        } catch (RuntimeException | Error failure) {
                            // Only admission failed. A later onChanged failure must not refund a committed stack.
                            try {
                                returnOrDrop(taken, original);
                            } catch (RuntimeException | Error refund) {
                                if (refund != failure) failure.addSuppressed(refund);
                            }
                            throw failure;
                        }
                    });
                    if (!remainder.isEmpty()) {
                        returnOrDrop(remainder, original);
                        return;
                    }
                    if (!ports.canTransfer() || original.get() == null) return;
                    stack = source.getStackInSlot(src);
                }
            }
        } finally {
            ports.endTransfer();
        }
    }

    private void returnOrDrop(ItemStack leftover, Supplier<GTItemHandler> source) {
        var returned = ItemPipeTransferAdapter.transfer(leftover, source, () -> true);
        var remainder = leftover.copyWithCount(leftover.getCount() - returned.accepted());
        if (!remainder.isEmpty()) peers.popResource(owner, remainder);
        ports.context.revalidate();
    }

    public void outputItems(Direction side) {
        if (!inventory.hasItemOutput() || !ports.beginTransfer()) return;
        boolean standalone = !running;
        running = true;
        try {
            if (!routeOpen(Transfer.ITEM_OUTPUT, null, side)) return;
            var level = owner.getLevel();
            var pos = owner.getBlockPos().relative(side);
            if (!level.hasChunkAt(pos)) return;
            var entity = peer(pos);
            boolean drop = entity == null && level.isEmptyBlock(pos);
            if (entity == null && !drop) return;
            var items = inventory.items();
            ItemDelivery.Peer target = null;
            for (int slot = inventory.inputCount(); slot < items.getSlots(); slot++) {
                if (!ports.canTransfer() || !routeOpen(Transfer.ITEM_OUTPUT, null, side)) return;
                var offered = items.extractItem(slot, Integer.MAX_VALUE, true);
                if (offered.isEmpty() || !ports.allowsItemTraffic(side, offered, false)) continue;
                int accepted;
                if (drop) {
                    if (!ports.context.revalidate()
                            || !ports.canTransfer()
                            || !level.hasChunkAt(pos)
                            || !level.isEmptyBlock(pos)) return;
                    accepted = ItemDelivery.spawn(level, pos, offered, side);
                } else {
                    if (target == null) {
                        target = ItemDelivery.Peer.bind(
                                () -> current(entity), () -> peers.adjacentItems(entity, side.getOpposite()));
                        if (!ports.context.revalidate() || target == null) return;
                    }
                    accepted = target.insertStacked(
                            offered,
                            () -> ports.context.revalidate()
                                    && routeOpen(Transfer.ITEM_OUTPUT, null, side)
                                    && ports.allowsItemTraffic(side, offered, false));
                }
                try {
                    ports.context.revalidate();
                } finally {
                    if (accepted > 0) items.extractItem(slot, accepted, false);
                }
            }
        } finally {
            ports.endTransfer();
            if (standalone) finish();
        }
    }

    public void inputFluids(Direction side) {
        pullFluids(null, side.getOpposite());
    }

    public void inputFluidsAt(BlockPos source, Direction face) {
        pullFluids(source, face);
    }

    private @Nullable GTFluidHandler fluidSource(BlockEntity entity, Direction face, boolean declared) {
        return declared || owner.isRemoved() ? peers.liveFluids(entity, face) : peers.adjacentFluids(entity, face);
    }

    private boolean permitsInput(@Nullable Direction front, Direction side, FluidAmount fluid) {
        return routeOpen(Transfer.FLUID_INPUT, front, side)
                && (front != null || ports.allowsFluidTraffic(side, fluid, true))
                && ports.canTransfer()
                && ports.context.revalidate();
    }

    /** Revalidate ownership, not admission: a closed route or suspension cannot undo the source debit. */
    private boolean settleInput(
            FluidTankGT.Fill input, FluidAmount quote, FluidAmount drained, Supplier<GTFluidHandler> original) {
        boolean accepted = false;
        try {
            ports.context.revalidate();
        } finally {
            // Invalidation listeners may throw after suspending or retiring the original host.
            if (!dropPending
                    && !ports.context.removed()
                    && drained.sameFluid(quote)
                    && drained.amount() <= quote.amount()) accepted = input.commit(drained.amountInt()) > 0;
            if (!accepted) refundInput(original, drained);
        }
        return accepted;
    }

    private void refundInput(Supplier<GTFluidHandler> original, FluidAmount drained) {
        try {
            var source = original.get();
            if (source == null) return;
            int refunded = source.fill(drained, EXECUTE);
            if (refunded < 0 || refunded > drained.amount())
                throw new IllegalStateException("Invalid fluid refund amount: " + refunded);
        } finally {
            ports.context.revalidate();
        }
    }

    private void pullFluids(@Nullable BlockPos position, Direction face) {
        if (!ports.beginTransfer()) return;
        boolean standalone = !running;
        running = true;
        try {
            Direction side = face.getOpposite();
            boolean declared = position != null;
            var front = declared ? ports.absolute(FaceConfig.FRONT) : null;
            if (!routeOpen(Transfer.FLUID_INPUT, front, side)) return;
            var storage = inventory.tanks();
            if (!storage.hasInputSpace()) return;
            var entity = peer(declared ? position : owner.getBlockPos().relative(side));
            if (entity == null) return;
            var source = fluidSource(entity, face, declared);
            if (source == null) return;
            var original = bindSource(
                    entity, source, () -> fluidSource(entity, face, declared), ComponentCoverAccess::sameFluidPort);
            if (original == null) return;
            int tanks = source.getTanks();
            for (int tank = 0; tank < Math.max(1, tanks); tank++) {
                var candidate = tanks > 0 ? source.getFluidInTank(tank) : source.drain(Integer.MAX_VALUE, SIMULATE);
                if (candidate == null || candidate.isEmpty()) continue;
                if (!declared && !ports.allowsFluidTraffic(side, candidate, true)) continue;
                var input = storage.reserveInput(candidate);
                if (input == null) continue;
                var current = original.get();
                if (current == null || !ports.context.revalidate()) return;
                var request = candidate.withAmount(input.amount());
                var quote = current.drain(request, SIMULATE);
                current = original.get();
                if (current == null || !ports.context.revalidate()) return;
                if (quote.isEmpty() || !quote.sameFluid(request) || quote.amount() > request.amount()) continue;
                if (!permitsInput(front, side, quote) || !input.valid()) return;
                var drained = current.drain(quote, EXECUTE);
                if (!drained.isEmpty() && !settleInput(input, quote, drained, original)) return;
                if (!ports.context.revalidate()
                        || !ports.canTransfer()
                        || !routeOpen(Transfer.FLUID_INPUT, front, side)
                        || original.get() == null) return;
            }
        } finally {
            ports.endTransfer();
            if (standalone) finish();
        }
    }

    public void outputFluids(Direction side) {
        if (!inventory.hasFluidOutput() || !ports.beginTransfer()) return;
        try {
            if (!routeOpen(Transfer.FLUID_OUTPUT, null, side)) return;
            var entity = peer(owner.getBlockPos().relative(side));
            if (entity == null) return;
            var outputs = inventory.tanksOutput();
            if (FluidNetworkSources.isTarget(entity)) {
                for (var tank : outputs) {
                    var offer = tank.drain(Integer.MAX_VALUE, SIMULATE);
                    if (offer.isEmpty() || !ports.allowsFluidTraffic(side, offer, false)) continue;
                    FluidNetworkSources.offer(
                            owner,
                            entity,
                            side.getOpposite(),
                            tank,
                            offer.amountInt(),
                            offer.amountInt(),
                            () -> current(entity)
                                    && routeOpen(Transfer.FLUID_OUTPUT, null, side)
                                    && ports.allowsFluidTraffic(side, offer, false));
                }
                return;
            }
            FluidDelivery.pushFirst(
                    outputs,
                    Integer.MAX_VALUE,
                    () -> peers.adjacentFluids(entity, side.getOpposite()),
                    () -> ports.context.revalidate() && current(entity) && routeOpen(Transfer.FLUID_OUTPUT, null, side),
                    (slot, transfer) -> ports.allowsFluidTraffic(side, transfer, false));
        } finally {
            ports.endTransfer();
        }
    }
}
