package gregtech.content.blockentity.inventory;

import gregtech.content.world.GarbageData;
import gregtech.engine.fluid.FluidEndpoint;
import gregtech.engine.fluid.FluidTransferSource;
import gregtech.engine.inventory.menu.GarbageDumpContainerMenu;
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
//? if >=1.21.1 {

/*import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemHandlerHelper;
*///?} else {
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemHandlerHelper;
//?}

import javax.annotation.Nullable;

/**
 * GT6 Ender Garbage Dump: accesses the global {@link GarbageData} garbage piles.
 * Shows them in a chest-like GUI and continuously pushes retrieved trash into
 * the inventory/tank below (never into another bin).
 */
public class EnderGarbageDumpBlockEntity extends BlockEntity
        implements MenuProvider, FluidTransferSource, gregtech.engine.fluid.FluidToolTarget {

    /** Slots shown in the GUI (a double-chest page of the garbage piles). */
    public static final int VIEW_SLOTS = gregtech.content.storage.GarbageStorageRules.VIEW_SLOTS;

    public EnderGarbageDumpBlockEntity(BlockPos pos, BlockState state) {
        super(gregtech.content.registry.GTBlockEntities.ENDER_GARBAGE_DUMP.get(), pos, state);
    }

    /** Extract-only live view over the global garbage piles. */
    public final class GarbageView implements IItemHandlerModifiable {

        @Override
        public int getSlots() {
            return VIEW_SLOTS;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return level == null || level.isClientSide ? ItemStack.EMPTY : GarbageData.get(level).viewItem(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return level == null || level.isClientSide
                    ? ItemStack.EMPTY : GarbageData.get(level).extractItem(slot, amount, simulate);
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
//? if >=1.21.1 {
        /*var itemTarget = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, pos.below(), Direction.UP);
        if (itemTarget != null) {
*///?} else {
        below.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP).ifPresent(itemTarget -> {
//?}
            GarbageData garbage = GarbageData.get(level);
            ItemStack taken = garbage.extractItem(0, 64, true);
//? if >=1.21.1 {
            /*if (!taken.isEmpty()) {
*///?} else {
            if (taken.isEmpty()) return;
//?}
            ItemStack leftover = ItemHandlerHelper.insertItemStacked(itemTarget, taken.copy(), false);
            int moved = taken.getCount() - leftover.getCount();
            if (moved > 0) garbage.extractItem(0, moved, false);
//? if >=1.21.1 {
            /*}
        }
*///?} else {
        });
//?}
        if (dump.isRemoved() || below.isRemoved() || level.getBlockEntity(pos.below()) != below) return;
        var endpoint = FluidEndpoint.capture(level, pos.below(), Direction.UP);
        var fluidTarget = endpoint == null ? null : endpoint.resolve();
        if (fluidTarget == null || dump.isRemoved()) return;
        var delivery = new FluidTransferSource.Delivery();
        delivery.complete(dump, Direction.DOWN, endpoint,
                () -> GarbageData.get(level).transferFirst(16_000, offer -> delivery.execute(offer, fluidTarget)));
    }

    // ── Fluid retrieval ──────────────────────────────────────────────────

    private GarbageData garbage() {
        return level == null || level.isClientSide ? null : GarbageData.get(level);
    }

    @Override
    public int getTanks() {
        GarbageData data = garbage();
        return data == null ? 0 : data.fluidCount();
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        GarbageData data = garbage();
        return data == null ? FluidStack.EMPTY : data.viewFluid(tank);
    }

    @Override
    public int getTankCapacity(int tank) {
        return tank >= 0 && tank < getTanks() ? Integer.MAX_VALUE : 0;
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        return false;
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        return 0;
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        GarbageData data = garbage();
        if (data == null || resource.isEmpty()) return FluidStack.EMPTY;
        for (int i = 0; i < data.fluidCount(); i++) {
            FluidStack stored = data.viewFluid(i);
            if (!stored.isEmpty() && gregtech.engine.stack.StackCompat.sameFluid(stored, resource))
                return data.drainAt(i, resource.getAmount(), action.simulate());
        }
        return FluidStack.EMPTY;
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        GarbageData data = garbage();
        return data == null ? FluidStack.EMPTY : data.drain(maxDrain, action.simulate());
    }

    @Override
    public int transferOut(FluidStack resource, java.util.function.ToIntFunction<FluidStack> receive) {
        var data = garbage();
        return isRemoved() || data == null || resource.isEmpty() ? 0 : data.transfer(resource, resource.getAmount(), receive);
    }

    /** The dump has no funnel path; taps and nozzles read the garbage fluids. */
    @Override
    public IFluidHandler fluidToolHandler(Direction side, boolean filling) {
        return isRemoved() ? null : this;
    }

//? if >=1.21.1 {
//?} else {
    private net.minecraftforge.common.util.LazyOptional<IFluidHandler> fluids =
            net.minecraftforge.common.util.LazyOptional.of(() -> this);

    @Override
    public <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(
            net.minecraftforge.common.capabilities.Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.FLUID_HANDLER) return fluids.cast();
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        fluids.invalidate();
    }
//?}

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
                return !isRemoved() && level != null && player.level() == level
                        && level.getBlockEntity(worldPosition) == EnderGarbageDumpBlockEntity.this
                        && player.distanceToSqr(worldPosition.getX() + .5,
                                worldPosition.getY() + .5, worldPosition.getZ() + .5) <= 64;
            }
        };
    }
}
