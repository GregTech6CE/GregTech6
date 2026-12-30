package gregtech.content.blockentity.inventory;

import gregtech.content.blockentity.CoveredBlockEntity;
import gregtech.content.transport.pipe.fluid.FluidNetworkSources;
import gregtech.content.world.GarbageData;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandlerModifiable;
import gregtech.engine.inventory.GTItemHandlers;
import gregtech.engine.inventory.menu.GarbageDumpContainerMenu;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * GT6 Ender Garbage Dump: accesses the global {@link GarbageData} garbage piles.
 * Shows them in a chest-like GUI and continuously pushes retrieved trash into
 * the inventory/tank below (never into another bin).
 */
public class EnderGarbageDumpBlockEntity extends CoveredBlockEntity
        implements MenuProvider, GTFluidHandler, gregtech.engine.fluid.FluidToolTarget {

    /** Slots shown in the GUI (a double-chest page of the garbage piles). */
    public static final int VIEW_SLOTS = gregtech.content.storage.GarbageStorageRules.VIEW_SLOTS;

    public EnderGarbageDumpBlockEntity(BlockPos pos, BlockState state) {
        super(gregtech.content.registry.GTBlockEntities.ENDER_GARBAGE_DUMP.get(), pos, state);
    }

    /** Extract-only live view over the global garbage piles. */
    public final class GarbageView implements GTItemHandlerModifiable {

        @Override
        public int getSlots() {
            return VIEW_SLOTS;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return level == null || level.isClientSide
                    ? ItemStack.EMPTY
                    : GarbageData.get(level).viewItem(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return level == null || level.isClientSide
                    ? ItemStack.EMPTY
                    : GarbageData.get(level).extractItem(slot, amount, simulate);
        }

        @Override
        public void setStackInSlot(int slot, ItemStack stack) {
            /* read-only view */
        }

        @Override
        public int getSlotLimit(int slot) {
            return 64;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return false;
        }
    }

    private final GarbageView view = new GarbageView();

    public GarbageView view() {
        return view;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, EnderGarbageDumpBlockEntity dump) {
        if (!gregtech.content.storage.GarbageStorageRules.dumpDue(level.getGameTime())) return;
        BlockEntity below = level.getBlockEntity(pos.below());
        // never feed garbage back into a bin (it would loop forever)
        if (below == null || below instanceof EnderGarbageBlockEntity) return;
        var itemTarget = gregtech.bridge.capability.BlockCapabilities.itemHandler(below, Direction.UP);
        if (itemTarget != null) {
            GarbageData garbage = dump.garbage();
            ItemStack taken = garbage.extractItem(0, 64, true);
            if (!taken.isEmpty()) {
                ItemStack leftover = GTItemHandlers.insertItemStacked(itemTarget, taken.copy(), false);
                int moved = taken.getCount() - leftover.getCount();
                if (moved > 0) garbage.extractItem(0, moved, false);
            }
        }
        var fluidTarget = gregtech.bridge.capability.BlockCapabilities.fluidHandler(below, Direction.UP);
        if (fluidTarget != null) {
            GarbageData garbage = dump.garbage();
            FluidAmount available = garbage.drain(16000, true);
            if (!available.isEmpty()) {
                if (FluidNetworkSources.offerFrom(dump, below, Direction.UP, available, garbage::trash)) return;
                int filled = fluidTarget.fill(available, GTFluidHandler.FluidAction.EXECUTE);
                if (filled > 0) garbage.drain(filled, false);
            }
        }
    }

    // ── Fluid retrieval ──────────────────────────────────────────────────

    GarbageData garbage() {
        return level == null || level.isClientSide ? null : GarbageData.get(level);
    }

    @Override
    public int getTanks() {
        GarbageData data = garbage();
        return data == null ? 0 : data.fluidCount();
    }

    @Override
    public FluidAmount getFluidInTank(int tank) {
        GarbageData data = garbage();
        return data == null ? FluidAmount.EMPTY : data.viewFluid(tank);
    }

    @Override
    public int getTankCapacity(int tank) {
        return tank >= 0 && tank < getTanks() ? Integer.MAX_VALUE : 0;
    }

    @Override
    public boolean isFluidValid(int tank, FluidAmount stack) {
        return false;
    }

    @Override
    public int fill(FluidAmount resource, FluidAction action) {
        return 0;
    }

    @Override
    public FluidAmount drain(FluidAmount resource, FluidAction action) {
        GarbageData data = garbage();
        if (data == null || resource.isEmpty()) return FluidAmount.EMPTY;
        for (int i = 0; i < data.fluidCount(); i++) {
            FluidAmount stored = data.viewFluid(i);
            if (!stored.isEmpty() && gregtech.bridge.stack.StackCompat.sameFluid(stored, resource))
                return data.drainAt(i, resource.amountInt(), action.simulate());
        }
        return FluidAmount.EMPTY;
    }

    @Override
    public FluidAmount drain(int maxDrain, FluidAction action) {
        GarbageData data = garbage();
        return data == null ? FluidAmount.EMPTY : data.drain(maxDrain, action.simulate());
    }

    /** The dump has no funnel path; taps and nozzles read the garbage fluids. */
    @Override
    public GTFluidHandler fluidToolHandler(Direction side, boolean filling) {
        return isRemoved() ? null : this;
    }

    @Override
    protected @Nullable GTFluidHandler getFluidCapability(@Nullable Direction side) {
        return this;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.gt6ce.ender_garbage_dump");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInv, Player player) {
        return new GarbageDumpContainerMenu(containerId, playerInv, view) {
            @Override
            public boolean stillValid(Player player) {
                return !isRemoved()
                        && level != null
                        && player.level() == level
                        && level.getBlockEntity(worldPosition) == EnderGarbageDumpBlockEntity.this
                        && player.distanceToSqr(
                                        worldPosition.getX() + .5, worldPosition.getY() + .5, worldPosition.getZ() + .5)
                                <= 64;
            }
        };
    }
}
