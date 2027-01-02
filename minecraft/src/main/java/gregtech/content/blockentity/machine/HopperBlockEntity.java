package gregtech.content.blockentity.machine;

import static net.minecraft.world.level.block.DirectionalBlock.FACING;

import gregtech.bridge.stack.StackCompat;
import gregtech.content.block.machine.HopperBlock;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTMenuTypes;
import gregtech.engine.inventory.BlockContents;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemHandlerModifiable;
import gregtech.engine.inventory.GTItemHandlers;
import gregtech.engine.inventory.GTItemStackHandler;
import gregtech.engine.inventory.menu.HopperContainerMenu;
import gregtech.engine.machine.HopperSpec;
import gregtech.engine.machine.ITileEntityAdjacentInventoryUpdatable;
import gregtech.engine.machine.ItemDelivery;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * GT6 hopper block entity ({@code MultiTileEntityHopper}).
 * <p>
 * Parallel-slot inventory: all slots are equal peers. Items enter from top, exit toward facing side.
 * Screwdriver adjusts emission count (mMode 0-64). Monkey wrench toggles exact/divisible mode.
 */
public class HopperBlockEntity extends MachineBlockEntity
        implements GTItemHandlerModifiable, BlockContents, MenuProvider, gregtech.api.transport.ItemPipeConnectable {
    @Override
    public boolean allowCovers(Direction side) {
        // MultiTileEntityHopper: top face only.
        return side == Direction.UP;
    }

    private static final String NBT_MODE = "gt.mode";
    private static final String NBT_EXACT = "gt.exact";
    private static final String NBT_CHECK = "gt.check";

    private final HopperSpec spec;
    private final NonNullList<ItemStack> inventory;
    private byte mMode;
    private boolean mExactMode;
    private final ItemDelivery delivery = new ItemDelivery(context);
    private byte mCheck = 3;

    private boolean inventoryChanged;
    private boolean blockUpdated;
    private byte mSuctionTimer = 20;

    public HopperBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, StateFormat.FLAT);
        exposeItems(this::itemPort);
        this.spec = specFromState(state);
        this.inventory = NonNullList.withSize(spec.slotCount(), ItemStack.EMPTY);
    }

    public HopperBlockEntity(BlockPos pos, BlockState state) {
        this(GTBlockEntities.HOPPER.get(), pos, state);
    }

    private static HopperSpec specFromState(BlockState state) {
        if (state.getBlock() instanceof HopperBlock block) return block.spec();
        throw new IllegalStateException("HopperBlockEntity on non-hopper block");
    }

    public HopperSpec spec() {
        return spec;
    }

    private int invsize() {
        return inventory.size();
    }

    public Direction getFacing() {
        BlockState state = getBlockState();
        if (state.hasProperty(FACING)) return state.getValue(FACING);
        return Direction.NORTH;
    }

    // ── Server tick ──────────────────────────────────────────────────────

    @Override
    protected void tickServer(ServerLevel level) {
        int tMovedItems = 0;
        boolean processed = false;
        if (mCheck > 0) {
            mCheck--;
        } else if ((mCheck == 0 || inventoryChanged || blockUpdated || level.getGameTime() % 20 == 0)
                && !hasRedstoneIncomingFromNonRail()) {
            processed = true;
            Direction facing = getFacing();
            // The same one-stack and 64-item budgets apply to inventories and world ejection.
            var outlet = worldPosition.relative(facing);
            if (facing != Direction.UP && !invEmpty() && level.hasChunkAt(outlet)) {
                var target = delivery.neighbor(facing, true);
                if (!context.revalidate() || getFacing() != facing) return;
                while (tMovedItems + Math.max(1, mMode) <= 64) {
                    if (target == null && (!level.hasChunkAt(outlet) || !level.isEmptyBlock(outlet))) break;
                    int moved = moveTo(target, facing, mMode <= 0 ? 64 - tMovedItems : mMode, Math.max(1, mMode));
                    if (!context.revalidate() || getFacing() != facing) return;
                    if (moved <= 0) break;
                    tMovedItems += moved;
                    if (mExactMode) break;
                }
            }

            // Phase 2: Input — pull items from above (rail → minecart, or block entity, or world suction)
            var source = delivery.neighbor(Direction.UP, true);
            if (!context.revalidate()) return;
            if (source != null) {
                tMovedItems +=
                        delivery.pull(source, filterItems(Direction.UP, itemPort(Direction.UP)), Integer.MAX_VALUE);
            } else {
                suckWorldItems();
            }

            if (!context.revalidate()) return;
            if (tMovedItems > 0) mCheck = 3;
            else mCheck = -1;

            // Phase 3: Defragment inventory (merge partial stacks)
            if (inventoryChanged) {
                int stackLimit = getSlotLimitFor(0);
                for (int i = 0; i < invsize(); i++) {
                    for (int j = i + 1; j < invsize(); j++) {
                        if (!slotHas(j)) continue;
                        int maxSize = Math.min(stackLimit, inventory.get(j).getMaxStackSize());
                        if (slotHas(i)) {
                            if (inventory.get(i).getCount() < maxSize
                                    && StackCompat.sameItem(inventory.get(i), inventory.get(j))) {
                                tMovedItems += moveInternal(j, i);
                                if (inventory.get(i).getCount() >= maxSize) break;
                            }
                        } else {
                            tMovedItems += moveInternal(j, i);
                            if (slotHas(i) && inventory.get(i).getCount() >= maxSize) break;
                        }
                    }
                }
            }

            // Phase 4: Notify adjacent ITileEntityAdjacentInventoryUpdatable neighbors
            if (tMovedItems > 0) {
                notifyAdjacentInventoryUpdatables(facing);
            }
        }
        // Retain work notifications until the cooldown/redstone gate permits processing.
        if (processed) {
            inventoryChanged = false;
            blockUpdated = false;
        }
        if (tMovedItems > 0) {
            if (!context.revalidate()) return;
            setChanged();
        }

        // Suction: idle check every 20t, switch to every-tick active while items present
        if (--mSuctionTimer <= 0) {
            if (!hasRedstoneIncomingFromNonRail() && suckWorldItems()) {
                mSuctionTimer = 1; // active mode: check every tick
            } else {
                mSuctionTimer = 20; // idle mode: check every second
            }
        }
    }

    /** GT6: detect incoming redstone from non-rail sides (blocks operation). Ignores rail redstone for minecart support. */
    private boolean hasRedstoneIncomingFromNonRail() {
        if (level == null) return false;
        if (!level.hasNeighborSignal(worldPosition)) return false;
        Direction facing = getFacing();
        if (level.getBlockState(worldPosition.relative(facing)).getBlock() instanceof BaseRailBlock) return false;
        if (level.getBlockState(worldPosition.above()).getBlock() instanceof BaseRailBlock) return false;
        return true;
    }

    private void notifyAdjacentInventoryUpdatables(Direction facing) {
        for (Direction side : Direction.values()) {
            if (side == Direction.UP || side == facing || !level.hasChunkAt(worldPosition.relative(side))) continue;
            if (!context.revalidate()) return;
            BlockEntity neighbor = level.getBlockEntity(worldPosition.relative(side));
            if (neighbor instanceof ITileEntityAdjacentInventoryUpdatable u) {
                u.adjacentInventoryUpdated(side.getOpposite(), worldPosition);
            }
        }
    }

    private boolean invEmpty() {
        for (ItemStack stack : inventory) if (!stack.isEmpty()) return false;
        return true;
    }

    private boolean slotHas(int slot) {
        return !inventory.get(slot).isEmpty();
    }

    // ── Item movement ────────────────────────────────────────────────────

    /** Move items from this hopper to a target handler.
     * <p>
     * GT6 {@code ST.move} performs one transfer from a single source slot into a single target
     * slot and returns at the first slot pair that can take at least {@code minAmount}. Exact mode
     * relies on that: it stops the outer loop after one such transfer, so one pass emits one source
     * stack into one target stack instead of aggregating across slots.
     */
    private int moveTo(@Nullable ItemDelivery.Peer target, Direction facing, int maxAmount, int minAmount) {
        for (int slot = 0; slot < invsize(); slot++) {
            var stack = inventory.get(slot);
            if (stack.isEmpty() || stack.getCount() < minAmount) continue;
            int moved = target == null
                    ? delivery.eject(stack, worldPosition.relative(facing), maxAmount)
                    : delivery.push(target, stack, maxAmount, minAmount, () -> getFacing() == facing);
            if (!context.revalidate() || getFacing() != facing || target == null && moved == 0) return moved;
            if (moved > 0) {
                if (stack.isEmpty()) inventory.set(slot, ItemStack.EMPTY);
                inventoryChanged = true;
                return moved;
            }
        }
        return 0;
    }

    /** GT6: world suction needs no inventory tile entity above and a non-opaque block above,
     * so a hopper under a machine or anvil never scans for dropped items. */
    private boolean canSuckWorldItems() {
        BlockPos abovePos = worldPosition.above();
        if (level.getBlockEntity(abovePos) != null) return false;
        return !level.getBlockState(abovePos).isSolidRender(level, abovePos);
    }

    /** GT6: suck dropped item stacks out of the block above the hopper. Merges into existing partial stacks first.
     * @return true if at least one item was accepted; partial stacks remain in the world */
    private boolean suckWorldItems() {
        if (level == null || !canSuckWorldItems()) return false;
        AABB area = new AABB(
                worldPosition.getX(),
                worldPosition.getY() + 1.0,
                worldPosition.getZ(),
                worldPosition.getX() + 1.0,
                worldPosition.getY() + 2.0,
                worldPosition.getZ() + 1.0);
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, area)) {
            if (entity.isRemoved()) continue;
            ItemStack stack = entity.getItem();
            if (stack.isEmpty()) continue;
            ItemStack remainder = GTItemHandlers.insertItemStacked(this, stack, false);
            if (remainder.getCount() == stack.getCount()) continue;
            if (remainder.isEmpty()) entity.discard();
            else entity.setItem(remainder);
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
            return true;
        }
        return false;
    }

    /** Move items from one internal slot to another (defragmentation). */
    private int moveInternal(int from, int to) {
        ItemStack src = inventory.get(from);
        ItemStack dst = inventory.get(to);
        if (src.isEmpty()) return 0;
        if (dst.isEmpty()) {
            inventory.set(to, src.copy());
            inventory.set(from, ItemStack.EMPTY);
            int moved = src.getCount();
            return moved;
        }
        if (StackCompat.sameItem(src, dst)) {
            int space = Math.min(getSlotLimitFor(to), dst.getMaxStackSize()) - dst.getCount();
            int moved = Math.min(src.getCount(), space);
            if (moved > 0) {
                dst.grow(moved);
                src.shrink(moved);
                if (src.isEmpty()) inventory.set(from, ItemStack.EMPTY);
                return moved;
            }
        }
        return 0;
    }

    // ── GTItemHandler (slot permissions mirror GT6 ISidedInventory) ────────

    @Override
    public int getSlots() {
        return permitsTransfer(false) ? invsize() : 0;
    }

    @NotNull
    @Override
    public ItemStack getStackInSlot(int slot) {
        return slot >= 0 && slot < invsize() && permitsTransfer(false) ? inventory.get(slot) : ItemStack.EMPTY;
    }

    @NotNull
    @Override
    public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        if (!permitsTransfer(!simulate)) return stack;
        if (slot < 0 || slot >= invsize() || stack.isEmpty()) return stack;
        int limit = getSlotLimitFor(slot);
        ItemStack existing = inventory.get(slot);
        if (!existing.isEmpty()) {
            if (!StackCompat.sameItem(existing, stack)) return stack;
            int space = Math.min(limit, existing.getMaxStackSize()) - existing.getCount();
            if (space <= 0) return stack;
            int toInsert = Math.min(stack.getCount(), space);
            if (!simulate) {
                existing.grow(toInsert);
                setChanged();
                inventoryChanged = true;
            }
            return toInsert >= stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - toInsert);
        }
        int toInsert = Math.min(stack.getCount(), Math.min(limit, stack.getMaxStackSize()));
        if (!simulate) {
            inventory.set(slot, stack.copyWithCount(toInsert));
            setChanged();
            inventoryChanged = true;
        }
        return toInsert >= stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - toInsert);
    }

    @NotNull
    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (slot < 0 || slot >= invsize() || amount <= 0) return ItemStack.EMPTY;
        return extractItemInternal(slot, amount, simulate);
    }

    private ItemStack extractItemInternal(int slot, int amount, boolean simulate) {
        if (delivery.sending() || !permitsTransfer(!simulate)) return ItemStack.EMPTY;
        ItemStack stack = inventory.get(slot);
        if (stack.isEmpty()) return ItemStack.EMPTY;
        int toExtract = Math.min(amount, stack.getCount());
        if (!simulate) {
            ItemStack result = stack.split(toExtract);
            if (stack.isEmpty()) inventory.set(slot, ItemStack.EMPTY);
            inventoryChanged = true;
            setChanged();
            return result;
        }
        return stack.copyWithCount(toExtract);
    }

    @Override
    public int getSlotLimit(int slot) {
        return permitsTransfer(false) ? getSlotLimitFor(slot) : 0;
    }

    private int getSlotLimitFor(int slot) {
        return gregtech.content.transport.HopperControlRules.slotLimit(mMode, false);
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        return slot >= 0 && slot < invsize() && permitsTransfer(false);
    }

    @Override
    public void setStackInSlot(int slot, @NotNull ItemStack stack) {
        if (slot >= 0 && slot < invsize() && !delivery.sending() && permitsTransfer(true)) {
            inventory.set(slot, stack);
            setChanged();
            inventoryChanged = true;
        }
    }

    // ── Side-aware GTItemHandler wrapper ─────────────────────────────────

    /** The internal push never grants the receiver permission to pull through the nozzle. */
    private class SidedHandler implements GTItemHandler {
        private final Direction side;

        SidedHandler(Direction side) {
            this.side = side;
        }

        @Override
        public int getSlots() {
            return HopperBlockEntity.this.getSlots();
        }

        @NotNull
        @Override
        public ItemStack getStackInSlot(int slot) {
            return HopperBlockEntity.this.getStackInSlot(slot);
        }

        @NotNull
        @Override
        public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            // GT6: canInsert = aSide != mFacing
            if (side == getFacing()) return stack;
            return HopperBlockEntity.this.insertItem(slot, stack, simulate);
        }

        @NotNull
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (side == getFacing()) return ItemStack.EMPTY;
            return HopperBlockEntity.this.extractItem(slot, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return HopperBlockEntity.this.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return side != getFacing() && HopperBlockEntity.this.isItemValid(slot, stack);
        }
    }

    // ── Capability ──────────────────────────────────────────────────────

    private final java.util.Map<Direction, GTItemHandler> sideCaps = new java.util.EnumMap<>(Direction.class);

    private @Nullable GTItemHandler itemPort(@Nullable Direction side) {
        return side == null ? this : sideCaps.computeIfAbsent(side, SidedHandler::new);
    }

    // ── Placement: the facing item pipe links to the output face ─────────

    /**
     * GT6 {@code MultiTileEntityHopper.onPlaced}: a hopper set down with its nozzle on an item pipe
     * connects that pipe to itself, so a hopper feeding a line needs no wrench. Only the output face
     * opts in — the other faces still expose the inventory as an ordinary capability endpoint, which
     * a pipe placed against them picks up on its own.
     */
    @Override
    public boolean canConnectItemPipe(Direction side) {
        return side == getFacing();
    }

    // ── Wrench / tool interaction ───────────────────────────────────────

    public void cycleMode(boolean sneak) {
        mMode = gregtech.content.transport.HopperControlRules.cycle(mMode, sneak, false);
        syncMachineConfigToClient();
    }

    public void toggleExactMode() {
        mExactMode = !mExactMode;
        syncMachineConfigToClient();
    }

    public void resetMode() {
        mExactMode = false;
        mMode = 0;
        syncMachineConfigToClient();
    }

    public byte getMode() {
        return mMode;
    }

    public boolean getExactMode() {
        return mExactMode;
    }

    /** GT6: snow golem walking over collects a snowball into any free slot. */
    public void collectSnowball() {
        if (!permitsWorldTransfer(true)) return;
        for (int i = 0; i < invsize(); i++) {
            if (!slotHas(i)) {
                inventory.set(i, new ItemStack(Items.SNOWBALL, 1));
                setChanged();
                return;
            }
        }
    }

    public Component getModeDescription() {
        if (mMode <= 0) {
            return Component.translatable(
                    mExactMode ? "message.gt6ce.hopper.emit_one_stack" : "message.gt6ce.hopper.emit_64_items");
        }
        return Component.translatable(
                mExactMode ? "message.gt6ce.hopper.emit_exact" : "message.gt6ce.hopper.emit_divisible", mMode);
    }

    // ── Inventory helpers ───────────────────────────────────────────────

    @Override
    public void dropContents() {
        if (level == null || level.isClientSide || delivery.deferDrop(this)) return;
        // Removal closes the public slot view before the pending delivery settles.
        for (var stack : BlockContents.take(new GTItemStackHandler(inventory)))
            if (!stack.isEmpty()) ItemDelivery.spawn(level, worldPosition, stack, null);
    }

    public void onNeighborChanged() {
        blockUpdated = true;
        if (mCheck < 0) mCheck = 0;
    }

    // ── Sync ────────────────────────────────────────────────────────────

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        tag.putByte(NBT_MODE, mMode);
        tag.putBoolean(NBT_EXACT, mExactMode);
        gregtech.bridge.stack.NbtCompat.saveAllItems(tag, inventory, lookup);
    }

    @Override
    protected void readUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        if (tag.contains(NBT_MODE)) mMode = tag.getByte(NBT_MODE);
        if (tag.contains(NBT_EXACT)) mExactMode = tag.getBoolean(NBT_EXACT);
        if (tag.contains("Items")) gregtech.bridge.stack.NbtCompat.loadAllItems(tag, inventory, lookup);
    }

    // ── GUI ──────────────────────────────────────────────────────────────

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.gt6ce." + spec.id());
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInv, Player player) {
        return new HopperContainerMenu(GTMenuTypes.forSlotCount(invsize()), containerId, playerInv, this) {
            @Override
            protected void inventorySlotChanged(int index) {
                HopperBlockEntity.this.setChanged();
                inventoryChanged = true;
            }

            @Override
            public boolean stillValid(Player viewer) {
                return !delivery.sending()
                        && permitsWorldTransfer(true)
                        && viewer.level() == level
                        && viewer.distanceToSqr(worldPosition.getCenter()) <= 64;
            }
        };
    }

    // ── NBT ─────────────────────────────────────────────────────────────

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        mMode = tag.getByte(NBT_MODE);
        mExactMode = tag.getBoolean(NBT_EXACT);
        mCheck = tag.contains(NBT_CHECK) ? tag.getByte(NBT_CHECK) : 3;
        gregtech.bridge.stack.NbtCompat.loadAllItems(tag, inventory, lookup);
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        tag.putByte(NBT_MODE, mMode);
        if (mExactMode) tag.putBoolean(NBT_EXACT, true);
        if (mCheck != 3) tag.putByte(NBT_CHECK, mCheck);
        gregtech.bridge.stack.NbtCompat.saveAllItems(tag, inventory, lookup);
    }
}
