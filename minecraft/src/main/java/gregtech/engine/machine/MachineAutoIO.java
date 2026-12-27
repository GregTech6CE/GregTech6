package gregtech.engine.machine;

import static gregtech.engine.fluid.GTFluidHandler.FluidAction.EXECUTE;
import static gregtech.engine.fluid.GTFluidHandler.FluidAction.SIMULATE;

import gregtech.api.platform.machine.Change;
import gregtech.bridge.capability.AdjacentCapabilityCache;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.transport.ItemPipeTransferAdapter;
import gregtech.content.world.GarbageData;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.BlockContents;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.machine.MachineToolSettings.Transfer;
import gregtech.engine.multiblock.BoundMachinePort;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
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
    private FluidAmount pendingInput = FluidAmount.EMPTY;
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
        if (!pendingInput.isEmpty()) tag.put(NBT_PENDING_INPUT, NbtCompat.saveFluid(pendingInput, lookup));
    }

    public void load(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        pendingInput = tag.contains(NBT_PENDING_INPUT)
                ? NbtCompat.readFluid(tag.getCompound(NBT_PENDING_INPUT), lookup)
                : FluidAmount.EMPTY;
    }

    /** A neighbour may replace the machine before returning its receipt. */
    public void dropContents() {
        if (running) {
            dropPending = true;
            return;
        }
        if (!pendingInput.isEmpty()) {
            GarbageData.get(owner.getLevel()).trash(pendingInput);
            pendingInput = FluidAmount.EMPTY;
        }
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

    public void inputItems(Direction side) {
        pullItems(null, side.getOpposite());
    }

    /** A declared source has its own receiving face, not a face on the controller. */
    public void inputItemsAt(BlockPos source, Direction face) {
        pullItems(source, face);
    }

    private void pullItems(@Nullable BlockPos declared, Direction face) {
        if (!inventory.hasItemInputSpace() || !ports.beginTransfer()) return;
        try {
            Direction side = face.getOpposite();
            if (declared == null && ports.shuttered(side)) return;
            var entity = peer(declared == null ? owner.getBlockPos().relative(side) : declared);
            if (entity == null) return;
            var source =
                    declared == null ? adjacentItems.get(entity, face) : BlockCapabilities.itemHandler(entity, face);
            if (source == null) return;
            GTItemHandler target = inventory.itemView();
            int inputs = inventory.itemStore().visibleInputs();
            for (int src = 0; src < source.getSlots(); src++) {
                var stack = source.getStackInSlot(src);
                for (int slot = 0; slot < inputs && !stack.isEmpty(); slot++) {
                    if (declared == null && !ports.allowsItemTraffic(side, stack, true)) break;
                    if (!ports.canInsertAutomatically(slot, stack)) continue;
                    var offer = stack.copy();
                    int count = offer.getCount()
                            - target.insertItem(slot, offer, true).getCount();
                    if (count <= 0) continue;
                    if (!current(entity)) return;
                    var taken = source.extractItem(src, count, false);
                    if (taken.isEmpty()) continue;
                    // A source can change during extraction. Never authorize a different stack with the old probe.
                    boolean allowed = ports.canTransfer()
                            && taken.getCount() <= count
                            && StackCompat.sameItem(taken, offer)
                            && (declared != null || ports.allowsItemTraffic(side, taken, true))
                            && ports.canInsertAutomatically(slot, taken);
                    returnOrDrop(allowed ? target.insertItem(slot, taken, false) : taken, source, entity);
                    if (!current(entity)) return;
                    stack = source.getStackInSlot(src);
                }
            }
        } finally {
            ports.endTransfer();
        }
    }

    private void returnOrDrop(ItemStack leftover, GTItemHandler source, BlockEntity entity) {
        if (leftover.isEmpty()) return;
        var returned = ItemPipeTransferAdapter.transfer(leftover, () -> current(entity) ? source : null);
        var remainder = leftover.copyWithCount(leftover.getCount() - returned.accepted());
        if (!remainder.isEmpty()) Block.popResource(owner.getLevel(), owner.getBlockPos(), remainder);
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
                    if (!extracted.isEmpty()) dropOutput(level, pos, side, extracted);
                    continue;
                }
                var result = ItemPipeTransferAdapter.transfer(
                        offered,
                        () -> current(entity) && ports.allowsItemTraffic(side, offered, false)
                                ? adjacentItems.get(entity, side.getOpposite())
                                : null,
                        () -> !dropPending && current(entity));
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

    /** A full tank must not hide the source's other fluids and starve the remaining inputs. */
    private void pullFluids(@Nullable BlockPos declared, Direction face) {
        if (!inventory.hasFluidInputSpace() || !ports.beginTransfer()) return;
        try {
            Direction side = face.getOpposite();
            if (declared == null && ports.shuttered(side)) return;
            // Retry under the current route and cover rules before asking any source for more.
            if (!pendingInput.isEmpty()) {
                if (declared != null || ports.allowsFluidTraffic(side, pendingInput, true))
                    pendingInput = pendingInput.minus(inventory.fill(pendingInput, EXECUTE));
                return;
            }
            var entity = peer(declared == null ? owner.getBlockPos().relative(side) : declared);
            if (entity == null) return;
            var source =
                    declared == null ? adjacentFluids.get(entity, face) : BlockCapabilities.fluidHandler(entity, face);
            if (source == null) return;
            int tanks = source.getTanks();
            for (int tank = 0; tank < Math.max(1, tanks); tank++) {
                var candidate = tanks > 0 ? source.getFluidInTank(tank) : source.drain(Integer.MAX_VALUE, SIMULATE);
                if (candidate == null || candidate.isEmpty()) continue;
                if (declared == null && !ports.allowsFluidTraffic(side, candidate, true)) continue;
                int capacity = inventory.fill(candidate, SIMULATE);
                if (capacity <= 0) continue;
                if (!current(entity)) return;
                Level level = owner.getLevel();
                var drained = source.drain(candidate.withAmount(capacity), EXECUTE);
                if (drained.isEmpty()) continue;
                boolean expected = drained.sameFluid(candidate) && drained.amount() <= capacity;
                boolean allowed = expected
                        && ports.canTransfer()
                        && (declared != null || ports.allowsFluidTraffic(side, drained, true));
                var remainder = drained.minus(allowed ? inventory.fill(drained, EXECUTE) : 0);
                if (!remainder.isEmpty() && peer(entity.getBlockPos()) == entity) {
                    int returned = source.fill(remainder, EXECUTE);
                    if (returned < 0 || returned > remainder.amount())
                        throw new IllegalStateException("Invalid fluid refund amount: " + returned);
                    remainder = remainder.minus(returned);
                }
                if (!remainder.isEmpty()) {
                    // An output-only source need not accept a refund. Never write a detached host.
                    if (expected && ports.context.canMutate()) {
                        pendingInput = remainder;
                        ports.context.changed(Change.SAVE);
                    } else GarbageData.get(level).trash(remainder);
                    return;
                }
                if (!current(entity)) return;
            }
        } finally {
            ports.endTransfer();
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
            if (accepted < 0 || accepted > offered.amountInt())
                throw new IllegalStateException("Fluid handler returned an invalid accepted amount: " + accepted);
            if (accepted > 0) inventory.drain(offered.withAmount(accepted), EXECUTE);
        } finally {
            ports.endTransfer();
        }
    }
}
