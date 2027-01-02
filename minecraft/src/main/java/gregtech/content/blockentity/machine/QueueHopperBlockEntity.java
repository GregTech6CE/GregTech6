package gregtech.content.blockentity.machine;

import static net.minecraft.world.level.block.DirectionalBlock.FACING;

import gregtech.bridge.stack.StackCompat;
import gregtech.content.block.machine.QueueHopperBlock;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTMenuTypes;
import gregtech.engine.inventory.BlockContents;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemHandlerModifiable;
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
import net.minecraft.world.inventory.Slot;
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
 * GT6 queuehopper block entity ({@code MultiTileEntityQueueHopper}).
 * <p>
 * Automated transfers use a strict FIFO queue: slot 0 is input-only, last slot is output-only.
 * The manual GUI permits organizing every slot independently of that automation policy.
 * Items cascade-shift internally toward the output end.
 * Screwdriver adjusts per-slot capacity (mMode 1-64).
 */
public class QueueHopperBlockEntity extends MachineBlockEntity
        implements GTItemHandlerModifiable, BlockContents, MenuProvider, gregtech.api.transport.ItemPipeConnectable {
    @Override
    public boolean allowCovers(Direction side) {
        // MultiTileEntityQueueHopper: top face only.
        return side == Direction.UP;
    }

    private static final String NBT_MODE = "gt.mode";
    private static final String NBT_CHECK = "gt.check";

    private final HopperSpec spec;
    private final NonNullList<ItemStack> inventory;
    private byte mMode = 64;
    private final ItemDelivery delivery = new ItemDelivery(context);
    private byte mCheck = 3;

    private boolean inventoryChanged;
    private boolean blockUpdated;
    private byte mSuctionTimer = 20;

    public QueueHopperBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, StateFormat.FLAT);
        exposeItems(this::itemPort);
        this.spec = specFromState(state);
        this.inventory = NonNullList.withSize(Math.max(2, spec.slotCount()), ItemStack.EMPTY);
    }

    public QueueHopperBlockEntity(BlockPos pos, BlockState state) {
        this(GTBlockEntities.QUEUE_HOPPER.get(), pos, state);
    }

    private static HopperSpec specFromState(BlockState state) {
        if (state.getBlock() instanceof QueueHopperBlock block) return block.spec();
        throw new IllegalStateException("QueueHopperBlockEntity on non-queuehopper block");
    }

    public HopperSpec spec() {
        return spec;
    }

    private int invsize() {
        return inventory.size();
    }

    private int lastSlot() {
        return invsize() - 1;
    }

    public Direction getFacing() {
        BlockState state = getBlockState();
        if (state.hasProperty(FACING)) return state.getValue(FACING);
        return Direction.NORTH;
    }

    /**
     * GT6 {@code MultiTileEntityQueueHopper.onPlaced}: a hopper set down with its nozzle on an item
     * pipe connects that pipe to itself. Only the output face opts in; a pipe placed against any
     * other face finds the inventory as an ordinary capability endpoint.
     */
    @Override
    public boolean canConnectItemPipe(Direction side) {
        return side == getFacing();
    }

    // ── Server tick ──────────────────────────────────────────────────────

    @Override
    protected void tickServer(ServerLevel level) {
        int tMovedItems = 0;
        if (mCheck > 0) {
            mCheck--;
        } else if ((mCheck == 0 || inventoryChanged || blockUpdated || level.getGameTime() % 20 == 0)
                && !hasRedstoneIncomingFromNonRail()) {
            blockUpdated = false;
            Direction facing = getFacing();
            int last = lastSlot();

            // Never retry an outlet replaced or blocked by the first pass in this same tick.
            boolean hadOutput = slotHas(last);
            if (hadOutput) {
                tMovedItems += emit(facing, mMode);
                if (!context.revalidate() || getFacing() != facing) return;
            }

            // Phase 2: Input — pull from above (rail → minecart, or BE, or world suction)
            if (!slotFull(0)) {
                var source = delivery.neighbor(Direction.UP, true);
                if (!context.revalidate()) return;
                if (source != null) {
                    tMovedItems += delivery.pull(
                            source,
                            filterItems(Direction.UP, itemPort(Direction.UP)),
                            getSlotLimitFor(0) - inventory.get(0).getCount());
                } else if (canSuckWorldItems()) {
                    suckWorldItems();
                }
                if (!context.revalidate() || getFacing() != facing) return;
            }

            // Phase 3: Cascade shift — continuously move items toward output end
            if (inventoryChanged) {
                inventoryChanged = false;
                int oMovedItems = -1;
                while (oMovedItems != tMovedItems) {
                    oMovedItems = tMovedItems;
                    int limit = getSlotLimitFor(0);
                    for (int i = last; i > 0; i--) {
                        if (!slotHas(i - 1)) continue;
                        ItemStack src = inventory.get(i - 1);
                        if (!slotHas(i)) {
                            tMovedItems += moveInternal(i - 1, i);
                        } else if (StackCompat.sameItem(src, inventory.get(i))) {
                            int space = Math.min(limit, inventory.get(i).getMaxStackSize())
                                    - inventory.get(i).getCount();
                            if (space > 0) {
                                int toMove = Math.min(src.getCount(), space);
                                if (toMove > 0) {
                                    inventory.get(i).grow(toMove);
                                    src.shrink(toMove);
                                    if (src.isEmpty()) inventory.set(i - 1, ItemStack.EMPTY);
                                    tMovedItems += toMove;
                                }
                            }
                        }
                    }
                }
            }

            if (!hadOutput && slotHas(last)) {
                tMovedItems += emit(facing, mMode);
                if (!context.revalidate()) return;
            }

            mCheck = (byte) (tMovedItems > 0 ? 3 : -1);

            // Phase 4: Notify adjacent ITileEntityAdjacentInventoryUpdatable neighbors
            if (tMovedItems > 0) {
                notifyAdjacentInventoryUpdatables(facing);
            }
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

    private boolean slotHas(int slot) {
        return !inventory.get(slot).isEmpty();
    }

    private boolean slotFull(int slot) {
        ItemStack stack = inventory.get(slot);
        if (stack.isEmpty()) return false;
        return stack.getCount() >= Math.min(getSlotLimitFor(slot), stack.getMaxStackSize());
    }

    // ── Item movement ────────────────────────────────────────────────────

    private int emit(Direction facing, int limit) {
        int last = lastSlot();
        if (limit <= 0 || !slotHas(last) || facing == Direction.UP || !level.hasChunkAt(worldPosition.relative(facing)))
            return 0;
        var target = delivery.neighbor(facing, true);
        if (!context.revalidate() || getFacing() != facing) return 0;
        if (target == null)
            return level.isEmptyBlock(worldPosition.relative(facing)) ? dropLastToWorld(facing, limit) : 0;
        int moved = 0;
        while (moved < limit && slotHas(last)) {
            int accepted = delivery.push(target, inventory.get(last), limit - moved, 0, () -> getFacing() == facing);
            if (accepted <= 0) break;
            moved += accepted;
            if (!context.revalidate() || getFacing() != facing) break;
            if (!slotHas(last)) inventory.set(last, ItemStack.EMPTY);
            inventoryChanged = true;
        }
        return moved;
    }

    /** GT6: snow golem walking over collects a snowball into the last slot. */
    public void collectSnowball() {
        if (!permitsWorldTransfer(true)) return;
        int last = lastSlot();
        if (!slotHas(last)) {
            inventory.set(last, new ItemStack(Items.SNOWBALL, 1));
            setChanged();
        }
    }

    private int dropLastToWorld(Direction facing, int limit) {
        int last = lastSlot();
        ItemStack stack = inventory.get(last);
        int moved = delivery.eject(stack, worldPosition.relative(facing), limit);
        if (stack.isEmpty()) inventory.set(last, ItemStack.EMPTY);
        if (moved > 0) inventoryChanged = true;
        return moved;
    }

    /** GT6: world suction needs no inventory tile entity above and a non-opaque block above,
     * so a hopper under a machine or anvil never scans for dropped items. */
    private boolean canSuckWorldItems() {
        BlockPos abovePos = worldPosition.above();
        if (level.getBlockEntity(abovePos) != null) return false;
        return !level.getBlockState(abovePos).isSolidRender(level, abovePos);
    }

    /** GT6: suck dropped item stacks from the block above into slot 0. Merges into existing stack of same type.
     * @return true if at least one item was accepted; partial entity stacks remain in the world */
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
            ItemStack remainder = insertItem(0, stack, false);
            if (remainder.getCount() == stack.getCount()) continue;
            if (remainder.isEmpty()) entity.discard();
            else entity.setItem(remainder);
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
            return true;
        }
        return false;
    }

    private int moveInternal(int from, int to) {
        ItemStack src = inventory.get(from);
        if (src.isEmpty()) return 0;
        inventory.set(to, src.copy());
        inventory.set(from, ItemStack.EMPTY);
        int moved = src.getCount();
        return moved;
    }

    // ── GTItemHandler ────────────────────────────────────────────────────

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
        // Only slot 0 accepts new items (FIFO entry point)
        if (slot != 0) return stack;
        int limit = getSlotLimitFor(slot);
        ItemStack existing = inventory.get(0);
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
            inventory.set(0, stack.copyWithCount(toInsert));
            setChanged();
            inventoryChanged = true;
        }
        return toInsert >= stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - toInsert);
    }

    @NotNull
    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (slot < 0 || slot >= invsize() || amount <= 0) return ItemStack.EMPTY;
        // Only last slot allows extraction (FIFO exit point)
        if (slot != lastSlot()) return ItemStack.EMPTY;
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

    /** GT6: mMode directly sets per-slot capacity (min 1, max 64, default 64). */
    private int getSlotLimitFor(int slot) {
        return gregtech.content.transport.HopperControlRules.slotLimit(mMode, true);
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        return slot == 0 && permitsTransfer(false);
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

    private class SidedHandler implements GTItemHandler {
        private final Direction side;

        SidedHandler(Direction side) {
            this.side = side;
        }

        @Override
        public int getSlots() {
            return permitsTransfer(false) ? 2 : 0;
        } // Only slots 0 and last are accessible

        @NotNull
        @Override
        public ItemStack getStackInSlot(int slot) {
            if (slot == 0) return QueueHopperBlockEntity.this.getStackInSlot(0);
            if (slot == 1) return QueueHopperBlockEntity.this.getStackInSlot(lastSlot());
            return ItemStack.EMPTY;
        }

        @NotNull
        @Override
        public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            // GT6: canInsert = slot == 0 && side != facing
            if (side == getFacing()) return stack;
            if (slot == 0) return QueueHopperBlockEntity.this.insertItem(0, stack, simulate);
            return stack;
        }

        @NotNull
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (side == getFacing() || slot != 1) return ItemStack.EMPTY;
            return QueueHopperBlockEntity.this.extractItem(lastSlot(), amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return QueueHopperBlockEntity.this.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return side != getFacing() && QueueHopperBlockEntity.this.isItemValid(slot, stack);
        }
    }

    // ── Capability ──────────────────────────────────────────────────────

    private final java.util.Map<Direction, GTItemHandler> sideCaps = new java.util.EnumMap<>(Direction.class);

    private @Nullable GTItemHandler itemPort(@Nullable Direction side) {
        return side == null ? this : sideCaps.computeIfAbsent(side, SidedHandler::new);
    }

    // ── Wrench / tool interaction ───────────────────────────────────────

    public void cycleMode(boolean sneak) {
        mMode = gregtech.content.transport.HopperControlRules.cycle(mMode, sneak, true);
        syncMachineConfigToClient();
    }

    public void resetMode() {
        mMode = 64;
        syncMachineConfigToClient();
    }

    public byte getMode() {
        return mMode;
    }

    public Component getModeDescription() {
        return Component.translatable("message.gt6ce.queue_hopper.slot_size", mMode <= 0 ? 64 : mMode);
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
        gregtech.bridge.stack.NbtCompat.saveAllItems(tag, inventory, lookup);
    }

    @Override
    protected void readUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        if (tag.contains(NBT_MODE)) mMode = tag.getByte(NBT_MODE);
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
            protected Slot createInventorySlot(GTItemHandler handler, int index, int x, int y) {
                return new InventorySlot(handler, index, x, y) {
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        // Manual sorting is not limited to the automation inlet.
                        return !stack.isEmpty() && !delivery.sending() && permitsTransfer(false);
                    }

                    @Override
                    public boolean mayPickup(Player viewer) {
                        return !delivery.sending() && hasItem();
                    }

                    @Override
                    public ItemStack remove(int amount) {
                        // Original manual GUI extraction does not use the automation exit gate.
                        return amount <= 0
                                ? ItemStack.EMPTY
                                : QueueHopperBlockEntity.this.extractItemInternal(index, amount, false);
                    }

                    @Override
                    public int getMaxStackSize(ItemStack stack) {
                        // Forge's default probes automation insertion by clearing/restoring the
                        // slot: it both dirties the owner and reports zero for non-entry slots.
                        return Math.min(stack.getMaxStackSize(), handler.getSlotLimit(index));
                    }
                };
            }

            @Override
            protected void inventorySlotChanged(int index) {
                QueueHopperBlockEntity.this.setChanged();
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
        mMode = tag.contains(NBT_MODE) ? tag.getByte(NBT_MODE) : 64;
        mCheck = tag.contains(NBT_CHECK) ? tag.getByte(NBT_CHECK) : 3;
        gregtech.bridge.stack.NbtCompat.loadAllItems(tag, inventory, lookup);
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        tag.putByte(NBT_MODE, mMode);
        if (mCheck != 3) tag.putByte(NBT_CHECK, mCheck);
        gregtech.bridge.stack.NbtCompat.saveAllItems(tag, inventory, lookup);
    }
}
