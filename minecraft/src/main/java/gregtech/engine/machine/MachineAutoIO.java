package gregtech.engine.machine;

import gregtech.bridge.capability.AdjacentCapabilityCache;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Face auto-I/O and the item/fluid transfer helpers used by a basic machine. */
public final class MachineAutoIO {
    public record Routes(Runnable itemInput, Runnable itemOutput, Runnable fluidInput, Runnable fluidOutput) {
        public static final Runnable NONE = () -> {};

        public Routes withOutputs(Runnable items, Runnable fluids) {
            return new Routes(itemInput, items, fluidInput, fluids);
        }
    }

    public interface Host {
        MachineInventory autoIOInventory();

        Direction autoIORelativeToAbsolute(int relDir);

        boolean autoIOShutters(Direction side);

        boolean autoIOAllowsItemTraffic(Direction side, ItemStack stack, boolean inserting);

        boolean autoIOAllowsFluidTraffic(Direction side, FluidAmount stack, boolean filling);

        boolean autoIOAcceptsInput(int slot, ItemStack stack);

        GTFluidHandler autoIOFluidOutputTarget(Level level, BlockPos pos, Direction absolute);

        BlockEntity autoIOOwner();
    }

    private final Host host;
    private final AdjacentCapabilityCache<GTItemHandler> adjacentItems;
    private final AdjacentCapabilityCache<GTFluidHandler> adjacentFluids;

    public MachineAutoIO(Host host) {
        this.host = host;
        this.adjacentItems = AdjacentCapabilityCache.items(host.autoIOOwner());
        this.adjacentFluids = AdjacentCapabilityCache.fluids(host.autoIOOwner());
    }

    public void inputItems(Level level, BlockPos pos, int relDir) {
        MachineInventory inventory = host.autoIOInventory();
        if (inventory == null || !inventory.hasItemInputSpace()) return;
        Direction absolute = host.autoIORelativeToAbsolute(relDir);
        if (host.autoIOShutters(absolute)) return;
        BlockPos adj = pos.relative(absolute);
        if (!level.hasChunkAt(adj)) return;
        BlockEntity be = level.getBlockEntity(adj);

        if (be instanceof gregtech.engine.multiblock.BoundMachinePort part
                && part.isBoundTo(host.autoIOOwner().getBlockPos())) return;

        if (be == null) return;
        GTItemHandler source = adjacentItems.get(be, absolute.getOpposite());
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

        if (be instanceof gregtech.engine.multiblock.BoundMachinePort part
                && part.isBoundTo(host.autoIOOwner().getBlockPos())) return;
        GTItemHandler target = be != null ? adjacentItems.get(be, absolute.getOpposite()) : null;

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
        ItemEntity entity =
                new ItemEntity(level, target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5, extracted);
        entity.setDeltaMovement(outward.getStepX() * 0.15, 0.1, outward.getStepZ() * 0.15);
        entity.setPickUpDelay(10);
        level.addFreshEntity(entity);
    }

    public void inputFluids(Level level, BlockPos pos, int relDir) {
        MachineInventory inventory = host.autoIOInventory();
        if (inventory == null || !inventory.hasFluidInputSpace()) return;
        Direction absolute = host.autoIORelativeToAbsolute(relDir);
        if (host.autoIOShutters(absolute)) return;
        BlockPos adj = pos.relative(absolute);
        if (!level.hasChunkAt(adj)) return;
        BlockEntity be = level.getBlockEntity(adj);

        if (be instanceof gregtech.engine.multiblock.BoundMachinePort part
                && part.isBoundTo(host.autoIOOwner().getBlockPos())) return;

        if (be == null) return;
        GTFluidHandler source = adjacentFluids.get(be, absolute.getOpposite());
        if (source == null) return;
        pullFluids(source, inventory, stack -> host.autoIOAllowsFluidTraffic(absolute, stack, true));
    }

    /**
     * Offers every fluid the source exposes, as GT6 does: one full input tank must not hide the
     * source's other fluids and starve the remaining inputs.
     */
    public static void pullFluids(GTFluidHandler source, GTFluidHandler target) {
        pullFluids(source, target, stack -> true);
    }

    private static void pullFluids(GTFluidHandler source, GTFluidHandler target, Predicate<FluidAmount> allows) {
        int tanks = source.getTanks();
        for (int tank = 0; tank < Math.max(1, tanks); tank++) {
            FluidAmount candidate = tanks > 0
                    ? source.getFluidInTank(tank)
                    : source.drain(Integer.MAX_VALUE, GTFluidHandler.FluidAction.SIMULATE);
            if (candidate != null && !candidate.isEmpty() && allows.test(candidate))
                moveFluid(source, target, candidate);
        }
    }

    private static void moveFluid(GTFluidHandler source, GTFluidHandler target, FluidAmount candidate) {
        int filled = target.fill(candidate, GTFluidHandler.FluidAction.SIMULATE);
        if (filled <= 0) return;
        FluidAmount drained = source.drain(candidate.withAmount(filled), GTFluidHandler.FluidAction.EXECUTE);
        if (!drained.isEmpty()) target.fill(drained, GTFluidHandler.FluidAction.EXECUTE);
    }

    public void outputFluids(Level level, BlockPos pos, int relDir) {
        MachineInventory inventory = host.autoIOInventory();
        if (inventory == null || !inventory.hasFluidOutput()) return;
        Direction absolute = host.autoIORelativeToAbsolute(relDir);
        if (host.autoIOShutters(absolute)) return;
        GTFluidHandler target = host.autoIOFluidOutputTarget(level, pos, absolute);
        if (target == null) return;
        FluidAmount drained = inventory.drain(Integer.MAX_VALUE, GTFluidHandler.FluidAction.SIMULATE);
        if (drained.isEmpty() || !host.autoIOAllowsFluidTraffic(absolute, drained, false)) return;
        int filled = target.fill(drained, GTFluidHandler.FluidAction.SIMULATE);
        if (filled <= 0) return;
        FluidAmount offered = drained.withAmount(Math.min(filled, drained.amountInt()));
        int accepted = target.fill(offered, GTFluidHandler.FluidAction.EXECUTE);
        if (accepted < 0 || accepted > offered.amountInt())
            throw new IllegalStateException("Fluid handler returned an invalid accepted amount: " + accepted);
        if (accepted > 0) {
            inventory.drain(offered.withAmount(accepted), GTFluidHandler.FluidAction.EXECUTE);
        }
    }

    /** Deduct only deliveries confirmed by the shared transfer engine. */
    public void pushOutputItems(GTItemHandler target, Direction side) {
        MachineInventory inventory = host.autoIOInventory();
        if (inventory == null) return;
        for (int slot = inventory.items().inputCount(); slot < inventory.items().getSlots(); slot++) {
            ItemStack offered = inventory.items().getStackInSlot(slot);
            if (offered.isEmpty() || !host.autoIOAllowsItemTraffic(side, offered, false)) continue;
            var result = gregtech.content.transport.ItemPipeTransferAdapter.transfer(offered.copy(), () -> target);
            if (result.accepted() > 0) inventory.items().extractItem(slot, result.accepted(), false);
        }
    }

    /** A changed source/target must not make an already extracted item disappear. */
    public void returnOrDrop(ItemStack leftover, GTItemHandler origin) {
        if (leftover.isEmpty()) return;
        var returned = gregtech.content.transport.ItemPipeTransferAdapter.transfer(leftover.copy(), () -> origin);
        ItemStack remainder = leftover.copyWithCount(leftover.getCount() - returned.accepted());
        if (!remainder.isEmpty()) {
            BlockEntity owner = host.autoIOOwner();
            Block.popResource(owner.getLevel(), owner.getBlockPos(), remainder);
        }
    }

    /** Default target lookup; controllers may override the host method to pick another face. */
    public GTFluidHandler defaultFluidOutputTarget(Level level, BlockPos pos, Direction absolute) {
        BlockPos adj = pos.relative(absolute);
        if (!level.hasChunkAt(adj)) return null;
        BlockEntity be = level.getBlockEntity(adj);

        if (be instanceof gregtech.engine.multiblock.BoundMachinePort part
                && part.isBoundTo(host.autoIOOwner().getBlockPos())) return null;

        if (be == null) return null;
        return adjacentFluids.get(be, absolute.getOpposite());
    }
}
