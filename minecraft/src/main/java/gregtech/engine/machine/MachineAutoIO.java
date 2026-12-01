package gregtech.engine.machine;

import gregtech.engine.fluid.FluidEndpoint;
import gregtech.engine.fluid.FluidCompat;
import gregtech.engine.fluid.FluidTransferSource;
import gregtech.engine.multiblock.BoundMachinePort;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
*///?} else {
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;
//?}

/** Face auto-I/O and the item/fluid transfer helpers used by a basic machine. */
public final class MachineAutoIO {
    public interface Host {
        MachineInventory autoIOInventory();
        Direction autoIORelativeToAbsolute(int relDir);
        boolean autoIOShutters(Direction side);
        boolean autoIOAllowsItemTraffic(Direction side, ItemStack stack, boolean inserting);
        boolean autoIOAcceptsInput(int slot, ItemStack stack);
        boolean autoIOAllowsFluidTraffic(int relativeSide, FluidStack stack, boolean filling);
        FluidEndpoint autoIOFluidOutputTarget(Level level, BlockPos pos, Direction absolute);
        BlockEntity autoIOOwner();
    }

    private final Host host;
    private final AdjacentCapabilityCache<IItemHandler> adjacentItems;

    public MachineAutoIO(Host host) {
        this.host = host;
//? if >=1.21.1 {
/*        this.adjacentItems = new AdjacentCapabilityCache<>(host.autoIOOwner(), net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK);
*///?} else {
        this.adjacentItems = new AdjacentCapabilityCache<>(host.autoIOOwner(), ForgeCapabilities.ITEM_HANDLER);
//?}
    }

    public void inputItems(Level level, BlockPos pos, int relDir) {
        MachineInventory inventory = host.autoIOInventory();
        if (inventory == null || !inventory.hasItemInputSpace()) return;
        Direction absolute = host.autoIORelativeToAbsolute(relDir);
        if (host.autoIOShutters(absolute)) return;
        BlockPos adj = pos.relative(absolute);
        if (!level.hasChunkAt(adj)) return;
        BlockEntity be = level.getBlockEntity(adj);

//? if >=1.21.1 {
/*        if (be instanceof gregtech.engine.multiblock.BoundMachinePort part && part.isBoundTo(host.autoIOOwner().getBlockPos())) return;
*///?} else {
        if (be instanceof gregtech.content.blockentity.machine.MultiblockPortBlockEntity part && part.isBoundTo(host.autoIOOwner().getBlockPos())) return;
//?}

        if (be == null) return;
        IItemHandler source = adjacentItems.get(be, absolute.getOpposite());
        if (source == null) return;
        int inputCount = inventory.items().inputCount();
        if (inputCount <= 0 && inventory.potionInput() == null) return;
        for (int srcSlot = 0; srcSlot < source.getSlots(); srcSlot++) {
            ItemStack stack = source.getStackInSlot(srcSlot);
            if (stack.isEmpty()) continue;
            if (!host.autoIOAllowsItemTraffic(absolute, stack, true)) continue;
            if (inventory.potionInput() != null && inventory.potionInput().isItemValid(0, stack)) {
                ItemStack remaining = inventory.potionInput().insertItem(0, stack.copy(), true);
                int toTake = stack.getCount() - remaining.getCount();
                if (toTake > 0) {
                    ItemStack extracted = source.extractItem(srcSlot, toTake, false);
                    if (!extracted.isEmpty())
                        returnOrDrop(inventory.potionInput().insertItem(0, extracted, false), source);
                }
                continue;
            }
            for (int i = 0; i < inputCount; i++) {
                if (!host.autoIOAcceptsInput(i, stack)) continue;
                ItemStack remaining = inventory.items().insertItem(i, stack.copy(), true);
                int toTake = stack.getCount() - remaining.getCount();
                if (toTake <= 0) continue;
                ItemStack extracted = source.extractItem(srcSlot, toTake, false);
                if (!extracted.isEmpty()) {
                    ItemStack leftover = inventory.items().insertItem(i, extracted, false);
                    returnOrDrop(leftover, source);
                    if (source.getStackInSlot(srcSlot).isEmpty()) break;
                    stack = source.getStackInSlot(srcSlot);
                }
            }
        }
    }

    public void outputItems(Level level, BlockPos pos, int relDir) {
        MachineInventory inventory = host.autoIOInventory();
        if (inventory == null || !inventory.hasItemOutput()) return;
        Direction absolute = host.autoIORelativeToAbsolute(relDir);
        if (host.autoIOShutters(absolute)) return;
        BlockPos adj = pos.relative(absolute);
        if (!level.hasChunkAt(adj)) return;
        BlockEntity be = level.getBlockEntity(adj);

//? if >=1.21.1 {
/*        if (be instanceof gregtech.engine.multiblock.BoundMachinePort part && part.isBoundTo(host.autoIOOwner().getBlockPos())) return;
        IItemHandler target = be != null ? adjacentItems.get(be, absolute.getOpposite()) : null;
*///?} else {
        if (be instanceof gregtech.content.blockentity.machine.MultiblockPortBlockEntity part && part.isBoundTo(host.autoIOOwner().getBlockPos())) return;
        IItemHandler target = be != null ? adjacentItems.get(be, absolute.getOpposite()) : null;
//?}


        int firstOutputSlot = inventory.items().inputCount();
        int totalSlots = inventory.items().getSlots();

        if (target != null) {
            pushOutputItems(target, absolute);
        } else if (level.isEmptyBlock(adj)) {
            // Drop into air like a hopper
            for (int i = firstOutputSlot; i < totalSlots; i++) {
                ItemStack offered = inventory.items().getStackInSlot(i);
                if (!host.autoIOAllowsItemTraffic(absolute, offered, false)) continue;
                ItemStack extracted = inventory.items().extractItem(i, offered.getCount(), false);
                if (extracted.isEmpty()) continue;
                dropOutput(level, adj, absolute, extracted);
            }
        }
    }

    /** The caller has already checked the outlet and removed these items from its inventory. */
    public static void dropOutput(Level level, BlockPos target, Direction outward, ItemStack extracted) {
        ItemEntity entity = new ItemEntity(level, target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5, extracted);
        entity.setDeltaMovement(outward.getStepX() * 0.15, 0.1, outward.getStepZ() * 0.15);
        entity.setPickUpDelay(10);
        level.addFreshEntity(entity);
    }

    public void inputFluids(Level level, BlockPos pos, int relDir) {
        MachineInventory inventory = host.autoIOInventory();
        if (inventory == null || !inventory.hasFluidInputSpace()) return;
        Direction absolute = host.autoIORelativeToAbsolute(relDir);
        if (host.autoIOShutters(absolute)) return;
        BlockEntity owner = host.autoIOOwner();
        var source = externalFluidEndpoint(level, pos.relative(absolute), absolute.getOpposite(), owner.getBlockPos());
        if (source == null) return;
        pullFluids(() -> resolveExternalFluid(source, owner.getBlockPos()), inventory, stack -> !owner.isRemoved()
                && !host.autoIOShutters(absolute) && host.autoIOAllowsFluidTraffic(relDir, stack, true));
    }

    /**
     * Offers every fluid the source exposes, as GT6 does: one full input tank must not hide the
     * source's other fluids and starve the remaining inputs.
     */
    public static void pullFluids(Supplier<IFluidHandler> resolve, MachineInventory target, Predicate<FluidStack> allowed) {
        IFluidHandler current = resolve.get();
        if (current == null) return;
        int tanks = current.getTanks();
        if (tanks <= 0) {
            moveFluid(resolve, target, current.drain(Integer.MAX_VALUE, IFluidHandler.FluidAction.SIMULATE), allowed);
            return;
        }
        for (int tank = 0; tank < tanks; tank++) {
            if (tank > 0) current = resolve.get();
            if (current == null || tank >= current.getTanks()) return;
            moveFluid(resolve, target, current.getFluidInTank(tank), allowed);
        }
    }

    private static void moveFluid(Supplier<IFluidHandler> resolve, MachineInventory target, FluidStack candidate,
            Predicate<FluidStack> allowed) {
        if (candidate == null || candidate.isEmpty() || !allowed.test(candidate)) return;
        var requested = candidate.copy();
        target.receiveTransfer(requested, amount -> {
            var current = resolve.get();
            if (current == null || !allowed.test(requested)) return FluidStack.EMPTY;
            return current.drain(FluidCompat.copyWithAmount(requested, amount), IFluidHandler.FluidAction.EXECUTE);
        });
    }

    public void outputFluids(Level level, BlockPos pos, int relDir) {
        MachineInventory inventory = host.autoIOInventory();
        if (inventory == null || !inventory.hasFluidOutput()) return;
        Direction absolute = host.autoIORelativeToAbsolute(relDir);
        if (host.autoIOShutters(absolute)) return;
        FluidEndpoint target = host.autoIOFluidOutputTarget(level, pos, absolute);
        if (target == null) return;
        for (var tank : inventory.tanksOutput()) {
            if (host.autoIOOwner().isRemoved() || host.autoIOShutters(absolute)) return;
            FluidStack offered = tank.drain(Integer.MAX_VALUE, IFluidHandler.FluidAction.SIMULATE);
            if (offered.isEmpty() || !host.autoIOAllowsFluidTraffic(relDir, offered, false)) continue;
            IFluidHandler receiver = resolveExternalFluid(target, pos);
            if (receiver == null || host.autoIOOwner().isRemoved() || host.autoIOShutters(absolute)
                    || host.autoIORelativeToAbsolute(relDir) != absolute) return;
            if (!host.autoIOAllowsFluidTraffic(relDir, offered, false)) continue;
            if (pushFluid(host.autoIOOwner(), absolute, target, tank, receiver, offered) > 0) return;
        }
    }

    /** Reserve before execution and settle from the receipt when the receiver returns one. */
    public static int pushFluid(FluidTransferSource tank, IFluidHandler target, FluidStack offered) {
        var delivery = new FluidTransferSource.Delivery();
        return delivery.complete(() -> tank.transferOut(offered, reserved -> delivery.execute(reserved, target)));
    }

    /** Records unconfirmed output against the selected source and receiver. */
    public static int pushFluid(BlockEntity owner, Direction side, FluidEndpoint target,
            FluidTransferSource tank, IFluidHandler receiver, FluidStack offered) {
        if (!target.isCurrent()) return 0;
        var delivery = new FluidTransferSource.Delivery();
        return delivery.complete(owner, side, target,
                () -> tank.transferOut(offered, reserved -> delivery.execute(reserved, receiver)));
    }

    /** Deduct only deliveries confirmed by the shared transfer engine. */
    public void pushOutputItems(IItemHandler target, Direction side) {
        MachineInventory inventory = host.autoIOInventory();
        if (inventory == null) return;
        for (int slot = inventory.items().inputCount(); slot < inventory.items().getSlots(); slot++) {
            ItemStack offered = inventory.items().getStackInSlot(slot);
            if (offered.isEmpty() || !host.autoIOAllowsItemTraffic(side, offered, false)) continue;
            var result = gregtech.content.transport.ItemPipeTransferAdapter.transfer(
                    offered.copy(), () -> target);
            if (result.accepted() > 0) inventory.items().extractItem(slot, result.accepted(), false);
        }
    }

    /** A changed source/target must not make an already extracted item disappear. */
    public void returnOrDrop(ItemStack leftover, IItemHandler origin) {
        if (leftover.isEmpty()) return;
        var returned = gregtech.content.transport.ItemPipeTransferAdapter.transfer(
                leftover.copy(), () -> origin);
        ItemStack remainder = leftover.copyWithCount(leftover.getCount() - returned.accepted());
        if (!remainder.isEmpty()) {
            BlockEntity owner = host.autoIOOwner();
            Block.popResource(owner.getLevel(), owner.getBlockPos(), remainder);
        }
    }

    /** Default target lookup; controllers may override the host method to pick another face. */
    public FluidEndpoint defaultFluidOutputTarget(Level level, BlockPos pos, Direction absolute) {
        return externalFluidEndpoint(level, pos.relative(absolute), absolute.getOpposite(), host.autoIOOwner().getBlockPos());
    }

    public static FluidEndpoint externalFluidEndpoint(Level level, BlockPos pos, Direction face, BlockPos controller) {
        var endpoint = FluidEndpoint.capture(level, pos, face);
        if (endpoint == null || !isExternal(endpoint.owner(), controller)) return null;
        return endpoint;
    }

    public static IFluidHandler resolveExternalFluid(FluidEndpoint endpoint, BlockPos controller) {
        var current = endpoint.resolve();
        return current != null && isExternal(endpoint.owner(), controller) ? current : null;
    }

    private static boolean isExternal(BlockEntity owner, BlockPos controller) {
        return owner != null && !(owner instanceof BoundMachinePort part && part.isBoundTo(controller));
    }
}
