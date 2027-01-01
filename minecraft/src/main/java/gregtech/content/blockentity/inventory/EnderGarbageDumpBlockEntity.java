package gregtech.content.blockentity.inventory;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.content.blockentity.CoveredBlockEntity;
import gregtech.content.transport.pipe.fluid.FluidNetworkSources;
import gregtech.content.world.GarbageData;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandlerModifiable;
import gregtech.engine.inventory.menu.GarbageDumpContainerMenu;
import gregtech.engine.machine.ItemDelivery;
import java.util.function.BooleanSupplier;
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
            var data = garbage();
            return data == null ? ItemStack.EMPTY : data.viewItem(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            var data = garbage();
            return data == null ? ItemStack.EMPTY : data.extractItem(slot, amount, simulate);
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
        if (level.isClientSide
                || !gregtech.content.storage.GarbageStorageRules.dumpDue(level.getGameTime())
                || !current(level, pos, dump)) return;
        var belowPos = pos.below();
        var below = level.getBlockEntity(belowPos);
        // Never feed garbage back into a bin.
        if (below == null || below instanceof EnderGarbageBlockEntity) return;
        BooleanSupplier live =
                () -> current(level, pos, dump) && !below.isRemoved() && level.getBlockEntity(belowPos) == below;
        var garbage = dump.garbage();
        if (garbage == null) return;
        garbage.pushItem(64, offered -> {
            var target = ItemDelivery.Peer.bind(live, () -> BlockCapabilities.itemHandler(below, Direction.UP));
            return target == null ? 0 : target.insertStacked(offered, live);
        });
        if (!live.getAsBoolean()) return;
        var fluidTarget = BlockCapabilities.fluidHandler(below, Direction.UP);
        if (fluidTarget == null || !live.getAsBoolean()) return;
        if (FluidNetworkSources.isTarget(below)) {
            FluidNetworkSources.offerFrom(dump, below, Direction.UP, garbage.drain(16_000, true), garbage::trash);
        } else {
            garbage.pushFluid(fluidTarget, 16_000);
        }
    }

    private static boolean current(Level level, BlockPos pos, EnderGarbageDumpBlockEntity dump) {
        return !dump.isRemoved() && level.hasChunkAt(pos) && level.getBlockEntity(pos) == dump;
    }

    // ── Fluid retrieval ──────────────────────────────────────────────────

    @Nullable
    GarbageData garbage() {
        return level == null || level.isClientSide || !current(level, worldPosition, this)
                ? null
                : GarbageData.get(level);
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
                return level != null
                        && player.level() == level
                        && current(level, worldPosition, EnderGarbageDumpBlockEntity.this)
                        && player.distanceToSqr(
                                        worldPosition.getX() + .5, worldPosition.getY() + .5, worldPosition.getZ() + .5)
                                <= 64;
            }
        };
    }
}
