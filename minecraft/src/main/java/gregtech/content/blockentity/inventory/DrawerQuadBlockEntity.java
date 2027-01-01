package gregtech.content.blockentity.inventory;

import gregtech.content.block.inventory.DrawerQuadBlock;
import gregtech.content.blockentity.CoveredBlockEntity;
import gregtech.engine.inventory.BlockContents;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemHandlerModifiable;
import gregtech.engine.inventory.GTItemHandlers;
import gregtech.engine.inventory.GTItemStackHandler;
import gregtech.engine.inventory.menu.HopperContainerMenu;
import java.util.*;
import java.util.stream.IntStream;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** Four 36-slot inventories. Side mapping follows GT6 MultiTileEntityDrawerQuad and CS.FACING_ROTATIONS. */
public class DrawerQuadBlockEntity extends CoveredBlockEntity implements BlockContents {
    @Override
    public boolean allowCovers(Direction side) {
        // MultiTileEntityDrawerQuad: every face except the front.
        Direction facing = blockFacing(net.minecraft.world.level.block.DirectionalBlock.FACING);
        return facing == null || side != facing;
    }

    public static final int COMPARTMENTS = gregtech.content.storage.ContainerStorageRules.COMPARTMENTS,
            PAGE_SIZE = gregtech.content.storage.ContainerStorageRules.PAGE_SIZE,
            SLOT_COUNT = gregtech.content.storage.ContainerStorageRules.DRAWER_SLOTS;
    private boolean sidedAccess, loading, refilling;
    // Only used to retain over-capacity contents from the earlier, incorrect bulk implementation.
    private final List<ItemStack> overflow = new ArrayList<>();
    private final GTItemStackHandler inventory = new GTItemStackHandler(SLOT_COUNT) {
        @Override
        protected void onContentsChanged(int slot) {
            inventoryChanged();
        }
    };

    private void inventoryChanged() {
        if (loading) return;
        refillLegacyOverflow();
        setChanged();
        if (level != null && !level.isClientSide)
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
    }

    public DrawerQuadBlockEntity(BlockPos pos, BlockState state) {
        super(gregtech.content.registry.GTBlockEntities.DRAWER_QUAD.get(), pos, state);
    }

    public GTItemStackHandler items() {
        return inventory;
    }

    public boolean sidedAccess() {
        return sidedAccess;
    }

    public void toggleSidedAccess() {
        sidedAccess = !sidedAccess;
        resetCapabilities();
        setChanged();
    }

    private void resetCapabilities() {
        invalidateBlockCapabilities();
    }

    @Override
    public void setBlockState(BlockState state) {
        super.setBlockState(state);
        resetCapabilities();
    }

    public int[] accessibleSlots(@Nullable Direction side) {
        return gregtech.content.storage.ContainerStorageRules.drawerSlots(
                sidedAccess,
                getBlockState().getValue(DrawerQuadBlock.FACING).ordinal(),
                side == null ? -1 : side.ordinal());
    }

    private GTItemHandlerModifiable view(int[] slots) {
        return new GTItemHandlerModifiable() {
            private int actual(int slot) {
                if (slot < 0 || slot >= slots.length) throw new IndexOutOfBoundsException(slot);
                return slots[slot];
            }

            public int getSlots() {
                return slots.length;
            }

            public ItemStack getStackInSlot(int slot) {
                return inventory.getStackInSlot(actual(slot));
            }

            public void setStackInSlot(int slot, ItemStack stack) {
                inventory.setStackInSlot(actual(slot), stack);
            }

            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return inventory.insertItem(actual(slot), stack, simulate);
            }

            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return inventory.extractItem(actual(slot), amount, simulate);
            }

            public int getSlotLimit(int slot) {
                return inventory.getSlotLimit(actual(slot));
            }

            public boolean isItemValid(int slot, ItemStack stack) {
                return inventory.isItemValid(actual(slot), stack);
            }
        };
    }

    public HopperContainerMenu createMenu(int page, int id, Inventory playerInventory) {
        if (page < 0 || page >= COMPARTMENTS) throw new IllegalArgumentException("Invalid drawer page " + page);
        return new gregtech.engine.inventory.menu.StorageContainerMenu(
                id,
                playerInventory,
                view(IntStream.range(page * PAGE_SIZE, (page + 1) * PAGE_SIZE).toArray()),
                this::inventoryChanged) {
            @Override
            public boolean stillValid(Player player) {
                return !isRemoved()
                        && level != null
                        && level.getBlockEntity(worldPosition) == DrawerQuadBlockEntity.this
                        && player.distanceToSqr(
                                        worldPosition.getX() + .5, worldPosition.getY() + .5, worldPosition.getZ() + .5)
                                <= 64;
            }
        };
    }

    @Override
    protected @Nullable GTItemHandler getItemCapability(@Nullable Direction side) {
        return view(accessibleSlots(side));
    }

    private void refillLegacyOverflow() {
        if (refilling || loading || overflow.isEmpty()) return;
        refilling = true;
        try {
            for (int i = overflow.size() - 1; i >= 0; i--) {
                ItemStack rest = GTItemHandlers.insertItemStacked(inventory, overflow.get(i), false);
                if (rest.isEmpty()) overflow.remove(i);
                else overflow.set(i, rest);
            }
        } finally {
            refilling = false;
        }
    }

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        tag.put("Inventory", gregtech.bridge.stack.HandlerNbt.save(inventory, lookup));
        tag.putBoolean("SidedAccess", sidedAccess);
        ListTag extras = new ListTag();
        for (ItemStack stack : overflow) extras.add(gregtech.bridge.stack.NbtCompat.saveItem(stack, lookup));
        tag.put("LegacyOverflow", extras);
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        loading = true;
        try {
            inventory.setSize(SLOT_COUNT);
            overflow.clear();
            sidedAccess = tag.getBoolean("SidedAccess");
            if (tag.contains("Inventory", 10)) {
                CompoundTag data = tag.getCompound("Inventory").copy();
                data.putInt("Size", SLOT_COUNT);
                gregtech.bridge.stack.HandlerNbt.load(inventory, data, lookup);
            } else {
                ListTag old = tag.getList("gt.compartments", 10);
                for (int page = 0; page < Math.min(4, old.size()); page++) {
                    ItemStack item = gregtech.bridge.stack.NbtCompat.readItem(
                            old.getCompound(page).getCompound("item"), lookup);
                    long count =
                            Math.max(0, Math.min(4096, old.getCompound(page).getLong("count")));
                    if (item.isEmpty()) continue;
                    int slot = page * PAGE_SIZE;
                    while (count > 0) {
                        int n = (int) Math.min(count, item.getMaxStackSize());
                        ItemStack stack = item.copyWithCount(n);
                        if (slot < (page + 1) * PAGE_SIZE) inventory.setStackInSlot(slot++, stack);
                        else overflow.add(stack);
                        count -= n;
                    }
                }
            }
            for (var element : tag.getList("LegacyOverflow", 10)) {
                ItemStack stack = gregtech.bridge.stack.NbtCompat.readItem((CompoundTag) element, lookup);
                if (!stack.isEmpty()) overflow.add(stack);
            }
        } finally {
            loading = false;
        }
        resetCapabilities();
        refillLegacyOverflow();
    }

    @Override
    public void dropContents() {
        if (level == null || level.isClientSide) return;
        loading = true;
        try {
            for (int i = 0; i < SLOT_COUNT; i++) {
                BlockContents.drop(this, inventory.getStackInSlot(i).copy());
                inventory.setStackInSlot(i, ItemStack.EMPTY);
            }
            for (ItemStack stack : overflow) BlockContents.drop(this, stack.copy());
            overflow.clear();
        } finally {
            loading = false;
        }
        setChanged();
    }
}
