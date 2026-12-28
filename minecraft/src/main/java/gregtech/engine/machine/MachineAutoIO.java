package gregtech.engine.machine;

import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.SIMULATE;

import gregtech.bridge.capability.AdjacentCapabilityCache;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.inventory.ItemHandlerAdapters;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.cover.ComponentCoverAccess;
import gregtech.content.transport.ItemPipeTransferAdapter;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.BlockContents;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.machine.MachineToolSettings.Transfer;
import gregtech.engine.machine.runtime.Change;
import gregtech.engine.multiblock.BoundMachinePort;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/** The host calls individual transfers or runs the four standard routes at its chosen point in the tick. */
public final class MachineAutoIO {
    private static final String NBT_PENDING_INPUT = "gt.pending_fluid_input";

    public record Routes(Runnable itemInput, Runnable itemOutput, Runnable fluidInput, Runnable fluidOutput) {
        public static final Runnable NONE = () -> {};

        public Routes withOutputs(Runnable items, Runnable fluids) {
            return new Routes(itemInput, items, fluidInput, fluids);
        }
    }

    private final Predicate<Transfer> enabled;
    private final BlockEntity owner;
    private final MachineInventory inventory;
    private final MachinePorts ports;
    private final AdjacentCapabilityCache<GTItemHandler> adjacentItems;
    private final AdjacentCapabilityCache<GTFluidHandler> adjacentFluids;
    private final List<FluidAmount> pendingInputs = new ArrayList<>(0);
    private boolean running;
    private boolean dropPending;

    public MachineAutoIO(MachinePorts ports, Predicate<Transfer> enabled) {
        this.enabled = enabled;
        this.owner = ports.owner;
        this.inventory = ports.inventory;
        this.ports = ports;
        this.adjacentItems = AdjacentCapabilityCache.items(owner);
        this.adjacentFluids = AdjacentCapabilityCache.fluids(owner);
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

    public void save(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        if (pendingInputs.isEmpty()) tag.remove(NBT_PENDING_INPUT);
        else {
            var list = new ListTag();
            for (var fluid : pendingInputs) list.add(NbtCompat.saveFluid(fluid, lookup));
            tag.put(NBT_PENDING_INPUT, list);
        }
    }

    public void load(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        pendingInputs.clear();
        var pending = tag.getList(NBT_PENDING_INPUT, Tag.TAG_COMPOUND);
        int limit = inventory.tanksInput().length;
        for (int i = 0; i < pending.size() && pendingInputs.size() < limit; i++) {
            var fluid = NbtCompat.readFluid(pending.getCompound(i), lookup);
            if (!fluid.isEmpty() && !waitingFor(fluid)) pendingInputs.add(fluid);
        }
    }

    /** A neighbour may replace the machine before returning its receipt. */
    public void dropContents() {
        if (running) {
            dropPending = true;
            return;
        }
        pendingInputs.clear();
        BlockContents.drop(owner, inventory.items());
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

    private boolean inputRouteOpen(Transfer transfer, @Nullable Direction declaredFront, Direction side) {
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

    /** Pin one owner for the entire pull, but never retain its permissions or bypass the live port. */
    private <T> @Nullable Supplier<T> bindSource(
            BlockEntity entity, T source, Supplier<T> lookup, BiPredicate<T, T> samePort) {
        var origin = TransferSource.ownerOf(source, entity);
        if (origin == null) return null;
        return () -> {
            if (peer(entity.getBlockPos()) != entity) return null;
            var current = lookup.get();
            if (current == null || !samePort.test(source, current)) return null;
            return TransferSource.ownerOf(current, entity) == origin ? current : null;
        };
    }

    // The receiver's adjacent cache shuts down on removal. A refund still has to go through
    // the original neighbour's live sided capability, never through the retired cached handle.
    private @Nullable GTItemHandler itemSource(BlockEntity entity, Direction face) {
        return owner.isRemoved() ? BlockCapabilities.itemHandler(entity, face) : adjacentItems.get(entity, face);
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
            if (!inputRouteOpen(Transfer.ITEM_INPUT, declaredFront, side)) return;
            var entity = peer(declared ? position : owner.getBlockPos().relative(side));
            if (entity == null) return;
            // Cache by entity and face even at a declared position: vanilla may wrap the same inventory
            // on every native lookup. Loader invalidation, not a fresh wrapper, changes the binding.
            var source = adjacentItems.get(entity, face);
            if (source == null) return;
            var original = bindSource(entity, source, () -> itemSource(entity, face), MachineAutoIO::sameItemPort);
            if (original == null) return;
            GTItemHandler target = inventory.itemView();
            int inputs = inventory.itemStore().visibleInputs();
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
                            || !ports.canTransfer()
                            || !inputRouteOpen(Transfer.ITEM_INPUT, declaredFront, side)) return;
                    var taken = current.extractItem(src, count, false);
                    ports.context.revalidate();
                    if (taken.isEmpty()) {
                        if (original.get() == null) return;
                        continue;
                    }
                    // A source can change during extraction. Never authorize a different stack with the old probe.
                    boolean allowed = ports.canTransfer()
                            && taken.getCount() <= count
                            && StackCompat.sameItem(taken, offer)
                            && inputRouteOpen(Transfer.ITEM_INPUT, declaredFront, side)
                            && (declared || ports.allowsItemTraffic(side, taken, true))
                            && ports.canInsertAutomatically(slot, taken);
                    var remainder = allowed ? target.insertItem(slot, taken, false) : taken;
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
        var returned = ItemPipeTransferAdapter.transfer(leftover, source, () -> source.get() != null);
        var remainder = leftover.copyWithCount(leftover.getCount() - returned.accepted());
        if (!remainder.isEmpty()) Block.popResource(owner.getLevel(), owner.getBlockPos(), remainder);
        ports.context.revalidate();
    }

    public void outputItems(Direction side) {
        if (!inventory.hasItemOutput() || !ports.beginTransfer()) return;
        boolean standalone = !running;
        running = true;
        try {
            if (ports.shuttered(side)) return;
            var level = owner.getLevel();
            var pos = owner.getBlockPos().relative(side);
            if (!level.hasChunkAt(pos)) return;
            var entity = peer(pos);
            boolean drop = entity == null && level.isEmptyBlock(pos);
            if (entity == null && !drop) return;
            var items = inventory.items();
            for (int slot = inventory.inputCount(); slot < items.getSlots(); slot++) {
                if (dropPending || !ports.canTransfer()) return;
                var offered = items.extractItem(slot, Integer.MAX_VALUE, true);
                if (offered.isEmpty() || !ports.allowsItemTraffic(side, offered, false)) continue;
                if (drop) {
                    if (!ports.canTransfer() || !level.hasChunkAt(pos) || !level.isEmptyBlock(pos)) return;
                    var extracted = items.extractItem(slot, offered.getCount(), false);
                    if (!extracted.isEmpty()) {
                        dropOutput(level, pos, side, extracted);
                        ports.context.revalidate();
                    }
                    continue;
                }
                var result = ItemPipeTransferAdapter.transfer(
                        offered,
                        () -> current(entity) && ports.allowsItemTraffic(side, offered, false)
                                ? adjacentItems.get(entity, side.getOpposite())
                                : null,
                        () -> !dropPending && ports.context.revalidate() && current(entity));
                ports.context.revalidate();
                if (result.accepted() > 0) items.extractItem(slot, result.accepted(), false);
            }
        } finally {
            ports.endTransfer();
            if (standalone) finish();
        }
    }

    /** The caller has already checked the outlet and removed these items from its inventory. */
    public static void dropOutput(Level level, BlockPos target, Direction outward, ItemStack extracted) {
        ItemEntity entity =
                new ItemEntity(level, target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5, extracted);
        entity.setDeltaMovement(outward.getStepX() * 0.15, 0.1, outward.getStepZ() * 0.15);
        entity.setPickUpDelay(10);
        level.addFreshEntity(entity);
    }

    public void inputFluids(Direction side) {
        pullFluids(null, side.getOpposite());
    }

    public void inputFluidsAt(BlockPos source, Direction face) {
        pullFluids(source, face);
    }

    private boolean retryInput(boolean declared, Direction side) {
        for (int i = 0; i < pendingInputs.size(); i++) {
            var fluid = pendingInputs.get(i);
            if (!declared && !ports.allowsFluidTraffic(side, fluid, true)) continue;
            int filled = inventory.fill(fluid, EXECUTE);
            if (filled == 0) continue;
            var remaining = fluid.minus(filled);
            if (remaining.isEmpty()) pendingInputs.remove(i);
            else pendingInputs.set(i, remaining);
            ports.context.changed(Change.SAVE);
            return true;
        }
        return false;
    }

    private boolean waitingFor(FluidAmount candidate) {
        for (int i = 0; i < pendingInputs.size(); i++) if (pendingInputs.get(i).sameFluid(candidate)) return true;
        return false;
    }

    private @Nullable GTFluidHandler fluidSource(BlockEntity entity, Direction face, boolean declared) {
        return declared || owner.isRemoved()
                ? BlockCapabilities.fluidHandler(entity, face)
                : adjacentFluids.get(entity, face);
    }

    private void settleInput(@Nullable GTFluidHandler source, FluidAmount remainder, boolean expected) {
        if (source != null) {
            int returned = source.fill(remainder, EXECUTE);
            ports.context.revalidate();
            if (returned < 0 || returned > remainder.amount())
                throw new IllegalStateException("Invalid fluid refund amount: " + returned);
            remainder = remainder.minus(returned);
        }
        if (remainder.isEmpty()) return;
        // An output-only source need not accept a refund. Never write a detached host.
        if (expected && !dropPending && ports.context.canMutate()) {
            pendingInputs.add(remainder);
            ports.context.changed(Change.SAVE);
        }
    }

    /** A full tank must not hide the source's other fluids and starve the remaining inputs. */
    private void pullFluids(@Nullable BlockPos position, Direction face) {
        if (!inventory.hasFluidInputSpace() || !ports.beginTransfer()) return;
        boolean standalone = !running;
        running = true;
        try {
            Direction side = face.getOpposite();
            boolean declared = position != null;
            var declaredFront = declared ? ports.absolute(FaceConfig.FRONT) : null;
            if (!inputRouteOpen(Transfer.FLUID_INPUT, declaredFront, side)) return;
            // Reserve at most one receipt per input tank, never debit a waiting identity again.
            if (retryInput(declared, side) || pendingInputs.size() >= inventory.tanksInput().length) return;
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
                if (candidate == null || candidate.isEmpty() || waitingFor(candidate)) continue;
                if (!declared && !ports.allowsFluidTraffic(side, candidate, true)) continue;
                int capacity = inventory.fill(candidate, SIMULATE);
                if (capacity <= 0) continue;
                var current = original.get();
                if (current == null
                        || !ports.canTransfer()
                        || !inputRouteOpen(Transfer.FLUID_INPUT, declaredFront, side)) return;
                var drained = current.drain(candidate.withAmount(capacity), EXECUTE);
                ports.context.revalidate();
                if (drained.isEmpty()) {
                    if (original.get() == null) return;
                    continue;
                }
                boolean expected = drained.sameFluid(candidate) && drained.amount() <= capacity;
                boolean allowed = expected
                        && ports.canTransfer()
                        && inputRouteOpen(Transfer.FLUID_INPUT, declaredFront, side)
                        && (declared || ports.allowsFluidTraffic(side, drained, true));
                var remainder = drained.minus(allowed ? inventory.fill(drained, EXECUTE) : 0);
                if (!remainder.isEmpty()) {
                    settleInput(original.get(), remainder, expected);
                    return;
                }
                if (!ports.canTransfer() || original.get() == null) return;
            }
        } finally {
            ports.endTransfer();
            if (standalone) finish();
        }
    }

    public void outputFluids(Direction side) {
        if (!inventory.hasFluidOutput() || !ports.beginTransfer()) return;
        try {
            if (ports.shuttered(side)) return;
            var entity = peer(owner.getBlockPos().relative(side));
            if (entity == null) return;
            var target = adjacentFluids.get(entity, side.getOpposite());
            if (target == null) return;
            FluidAmount sample = inventory.drain(Integer.MAX_VALUE, SIMULATE);
            if (sample.isEmpty() || !ports.allowsFluidTraffic(side, sample, false)) return;
            int capacity = target.fill(sample, SIMULATE);
            if (capacity <= 0 || !current(entity)) return;
            FluidAmount offered = sample.withAmount(Math.min(capacity, sample.amountInt()));
            if (!ports.allowsFluidTraffic(side, offered, false)) return;
            target = adjacentFluids.get(entity, side.getOpposite());
            if (target == null) return;
            int accepted = target.fill(offered, EXECUTE);
            ports.context.revalidate();
            if (accepted < 0 || accepted > offered.amountInt())
                throw new IllegalStateException("Fluid handler returned an invalid accepted amount: " + accepted);
            if (accepted > 0) inventory.drain(offered.withAmount(accepted), EXECUTE);
        } finally {
            ports.endTransfer();
        }
    }
}
