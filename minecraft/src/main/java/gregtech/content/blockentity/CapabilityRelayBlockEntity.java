package gregtech.content.blockentity;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.machine.TransferSource;
import java.util.*;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Live, sided capability forwarding without local storage.
 * The destination lookup does not load its chunk; subclass route resolution may scan other chunks.
 * A shared visit set guards nested relay operations against cycles.
 */
public abstract class CapabilityRelayBlockEntity extends MachineBlockEntity {

    public record Target(BlockPos position, Direction side, net.minecraft.world.level.Level level) {

        public Target(BlockPos position, Direction side) {
            this(position, side, null);
        }
    }

    protected final net.minecraft.world.level.Level targetLevel(Target target) {
        return target.level() == null ? level : target.level();
    }

    private static final gregtech.engine.logistics.RelayVisitSet<CapabilityRelayBlockEntity> ACTIVE =
            new gregtech.engine.logistics.RelayVisitSet<>();
    private final Map<Direction, GTItemHandler> itemCaps = new EnumMap<>(Direction.class);
    private final Map<Direction, GTFluidHandler> fluidCaps = new EnumMap<>(Direction.class);

    protected CapabilityRelayBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, StateFormat.FLAT_LOCAL);
        exposeFluids(this::fluidPort);
        exposeItems(this::itemPort);
    }

    protected abstract Target target(Direction side);

    protected boolean permitsItem(ItemStack stack) {
        return true;
    }

    protected boolean permitsFluid(FluidAmount stack) {
        return true;
    }

    protected boolean permitsItem(Direction side, ItemStack stack) {
        return permitsItem(stack);
    }

    protected boolean permitsFluid(Direction side, FluidAmount stack) {
        return permitsFluid(stack);
    }

    protected boolean supportsItems() {
        return true;
    }

    protected boolean supportsFluids() {
        return true;
    }

    protected boolean supportsFluidExtraction() {
        return true;
    }

    protected boolean exposes(Direction side) {
        return side != null;
    }

    /** Resolving a foreign handler or previewing its contents can close or replace this relay. */
    protected final boolean canForward(Direction side, boolean execute) {
        return exposes(side) && (execute ? canMutate() && context.revalidate() : canRead());
    }

    protected final <T, R> R forward(
            Direction side, BiFunction<BlockEntity, Direction, T> lookup, R unavailable, Function<T, R> operation) {
        return forward(side, lookup, unavailable, false, (handler, open) -> operation.apply(handler));
    }

    /** Check the original binding after the last foreign probe, immediately before the actual transfer. */
    protected final <T, R> R forward(
            Direction side,
            BiFunction<BlockEntity, Direction, T> lookup,
            R unavailable,
            boolean execute,
            BiFunction<T, BooleanSupplier, R> operation) {
        if (level == null || !canForward(side, false)) return unavailable;
        var visited = ACTIVE.get();
        if (!visited.add(this)) return unavailable;
        try {
            var destination = target(side);
            if (destination == null) return unavailable;
            var destinationLevel = targetLevel(destination);
            if (!destinationLevel.hasChunkAt(destination.position())) return unavailable;
            var entity = destinationLevel.getBlockEntity(destination.position());
            if (entity == null || entity == this || entity.isRemoved()) return unavailable;
            var handler = lookup.apply(entity, destination.side());
            if (handler == null || entity.isRemoved() || !canForward(side, false)) return unavailable;
            return operation.apply(handler, () -> {
                if (!canForward(side, execute)) return false;
                return !execute
                        || destination.equals(target(side))
                                && !entity.isRemoved()
                                && destinationLevel.hasChunkAt(destination.position())
                                && destinationLevel.getBlockEntity(destination.position()) == entity;
            });
        } finally {
            visited.remove(this);
            if (visited.isEmpty()) ACTIVE.remove();
        }
    }

    private @Nullable GTItemHandler itemPort(@Nullable Direction side) {
        return !isRemoved() && side != null && exposes(side) && supportsItems()
                ? itemCaps.computeIfAbsent(side, ItemRelay::new)
                : null;
    }

    private @Nullable GTFluidHandler fluidPort(@Nullable Direction side) {
        return !isRemoved() && side != null && exposes(side) && supportsFluids()
                ? fluidCaps.computeIfAbsent(side, FluidRelay::new)
                : null;
    }
    /** Relay operations share the same capability lookup facade across both loaders. */
    protected @Nullable GTItemHandler lookupItemHandler(BlockEntity entity, Direction side) {
        return BlockCapabilities.itemHandler(entity, side);
    }

    protected @Nullable GTFluidHandler lookupFluidHandler(BlockEntity entity, Direction side) {
        return BlockCapabilities.fluidHandler(entity, side);
    }

    private <R> R forwardItems(Direction side, R unavailable, Function<GTItemHandler, R> operation) {
        return forward(side, this::lookupItemHandler, unavailable, operation);
    }

    private <R> R forwardFluids(Direction side, R unavailable, Function<GTFluidHandler, R> operation) {
        return forward(side, this::lookupFluidHandler, unavailable, operation);
    }

    private Object transferOwner(Direction side, BiFunction<BlockEntity, Direction, ?> lookup) {
        // Resolve through the same cycle guard as the transfer. Native inventories can be rewrapped per lookup.
        return forward(
                side,
                (entity, face) -> TransferSource.ownerOf(lookup.apply(entity, face), entity),
                null,
                Function.identity());
    }

    /** A stable destination can be a casing or another relay with a different inventory after a preview. */
    private <T, R> R extract(
            Direction side,
            BiFunction<BlockEntity, Direction, T> lookup,
            R unavailable,
            boolean execute,
            BiFunction<T, BooleanSupplier, R> operation) {
        return forward(side, lookup, unavailable, execute, (handler, open) -> {
            var owner = TransferSource.ownerOf(handler, handler);
            if (owner == null) return unavailable;
            return operation.apply(
                    handler, () -> TransferSource.ownerOf(handler, handler) == owner && open.getAsBoolean());
        });
    }

    private final class ItemRelay implements TransferSource.Items {
        private final Direction side;

        ItemRelay(Direction side) {
            this.side = side;
        }

        @Override
        public Object transferOwner() {
            return CapabilityRelayBlockEntity.this.transferOwner(
                    side, CapabilityRelayBlockEntity.this::lookupItemHandler);
        }

        @Override
        public int getSlots() {
            return forwardItems(side, 0, GTItemHandler::getSlots);
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return forwardItems(
                    side,
                    ItemStack.EMPTY,
                    targetHandler -> slot >= 0 && slot < targetHandler.getSlots()
                            ? targetHandler.getStackInSlot(slot)
                            : ItemStack.EMPTY);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return insertItem(slot, stack, simulate, () -> true);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate, BooleanSupplier bound) {
            return forward(
                    side,
                    CapabilityRelayBlockEntity.this::lookupItemHandler,
                    stack,
                    !simulate,
                    (targetHandler, open) -> slot >= 0
                                    && slot < targetHandler.getSlots()
                                    && permitsItem(side, stack)
                                    && open.getAsBoolean()
                            // Vanilla InvWrapper can retain the offered instance in an empty slot.
                            // The receiver must own its stack; later extraction must not mutate the caller's offer.
                            ? targetHandler.insertItem(
                                    slot,
                                    stack.copy(),
                                    simulate,
                                    () -> bound.getAsBoolean() && permitsItem(side, stack) && open.getAsBoolean())
                            : stack);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return extract(
                    side,
                    CapabilityRelayBlockEntity.this::lookupItemHandler,
                    ItemStack.EMPTY,
                    !simulate,
                    (targetHandler, open) -> slot >= 0
                                    && slot < targetHandler.getSlots()
                                    && permitsItem(side, targetHandler.getStackInSlot(slot))
                                    && open.getAsBoolean()
                            ? targetHandler.extractItem(slot, amount, simulate)
                            : ItemStack.EMPTY);
        }

        @Override
        public int getSlotLimit(int slot) {
            return forwardItems(
                    side,
                    0,
                    targetHandler ->
                            slot >= 0 && slot < targetHandler.getSlots() ? targetHandler.getSlotLimit(slot) : 0);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return forwardItems(
                    side,
                    false,
                    targetHandler -> slot >= 0
                            && slot < targetHandler.getSlots()
                            && permitsItem(side, stack)
                            && targetHandler.isItemValid(slot, stack));
        }
    }

    private final class FluidRelay implements TransferSource.Fluids {
        private final Direction side;

        FluidRelay(Direction side) {
            this.side = side;
        }

        @Override
        public Object transferOwner() {
            return CapabilityRelayBlockEntity.this.transferOwner(
                    side, CapabilityRelayBlockEntity.this::lookupFluidHandler);
        }

        @Override
        public int getTanks() {
            return forwardFluids(side, 0, GTFluidHandler::getTanks);
        }

        @Override
        public FluidAmount getFluidInTank(int tank) {
            return forwardFluids(
                    side,
                    FluidAmount.EMPTY,
                    targetHandler -> tank >= 0 && tank < targetHandler.getTanks()
                            ? targetHandler.getFluidInTank(tank)
                            : FluidAmount.EMPTY);
        }

        @Override
        public int getTankCapacity(int tank) {
            return forwardFluids(
                    side,
                    0,
                    targetHandler ->
                            tank >= 0 && tank < targetHandler.getTanks() ? targetHandler.getTankCapacity(tank) : 0);
        }

        @Override
        public boolean isFluidValid(int tank, FluidAmount stack) {
            return forwardFluids(
                    side,
                    false,
                    targetHandler -> tank >= 0
                            && tank < targetHandler.getTanks()
                            && permitsFluid(side, stack)
                            && targetHandler.isFluidValid(tank, stack));
        }

        @Override
        public int fill(FluidAmount stack, FluidAction action) {
            return fill(stack, action, () -> true);
        }

        @Override
        public int fill(FluidAmount stack, FluidAction action, BooleanSupplier bound) {
            return forward(
                    side,
                    CapabilityRelayBlockEntity.this::lookupFluidHandler,
                    0,
                    action.execute(),
                    (targetHandler, open) -> permitsFluid(side, stack) && open.getAsBoolean()
                            ? targetHandler.fill(
                                    stack,
                                    action,
                                    () -> bound.getAsBoolean() && permitsFluid(side, stack) && open.getAsBoolean())
                            : 0);
        }

        @Override
        public int minimumFillAmount(int simulatedFill) {
            return forwardFluids(side, 1, handler -> handler.minimumFillAmount(simulatedFill));
        }

        @Override
        public FluidAmount drain(FluidAmount stack, FluidAction action) {
            return supportsFluidExtraction()
                    ? extract(
                            side,
                            CapabilityRelayBlockEntity.this::lookupFluidHandler,
                            FluidAmount.EMPTY,
                            action.execute(),
                            (targetHandler, open) -> permitsFluid(side, stack) && open.getAsBoolean()
                                    ? targetHandler.drain(stack, action)
                                    : FluidAmount.EMPTY)
                    : FluidAmount.EMPTY;
        }

        @Override
        public FluidAmount drain(int amount, FluidAction action) {
            return supportsFluidExtraction()
                    ? extract(
                            side,
                            CapabilityRelayBlockEntity.this::lookupFluidHandler,
                            FluidAmount.EMPTY,
                            action.execute(),
                            (targetHandler, open) -> {
                                var candidate = GTFluidHandler.previewDrain(
                                        targetHandler, amount, fluid -> permitsFluid(side, fluid));
                                if (candidate.isEmpty() || !open.getAsBoolean()) return FluidAmount.EMPTY;
                                return action.simulate() ? candidate : targetHandler.drain(candidate, action);
                            })
                    : FluidAmount.EMPTY;
        }
    }
}
