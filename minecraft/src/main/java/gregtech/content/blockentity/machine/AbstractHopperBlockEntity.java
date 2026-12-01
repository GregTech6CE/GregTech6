package gregtech.content.blockentity.machine;

import gregtech.engine.machine.HopperSpec;
import gregtech.engine.machine.ITileEntityAdjacentInventoryUpdatable;
import gregtech.content.blockentity.GTBlockEntity;
import gregtech.content.blockentity.tool.MaterialAnvilBlockEntity;
import gregtech.content.cover.ComponentCoverAccess;
import gregtech.content.cover.PanelCoverHost;
import gregtech.engine.stack.NbtCompat;
import gregtech.engine.stack.StackCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemHandlerHelper;
*///?} else {
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemHandlerHelper;
//?}
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import static net.minecraft.world.level.block.DirectionalBlock.FACING;

/** Inventory, world access and capability lifecycle shared by the two hopper policies. */
public abstract class AbstractHopperBlockEntity extends GTBlockEntity implements IItemHandlerModifiable,
        MenuProvider, gregtech.api.transport.ItemPipeConnectable {

    private static final String NBT_MODE = "gt.mode";
    private static final String NBT_CHECK = "gt.check";
    private static final byte STARTUP_DELAY = 3;

    private final HopperSpec spec;
    private final byte defaultMode;
    final NonNullList<ItemStack> inventory;
    byte mMode;
    boolean mLock;
    boolean inventoryChanged;
    private boolean blockUpdated;
    private byte mCheck = STARTUP_DELAY;
    private byte mSuctionTimer = 20;

//? if <1.21.1 {
    private LazyOptional<IItemHandler> handler = LazyOptional.of(() -> this);
//?}

    AbstractHopperBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, HopperSpec spec,
            int minimumSlots, byte defaultMode) {
        super(type, pos, state);
        this.spec = spec;
        this.defaultMode = defaultMode;
        mMode = defaultMode;
        inventory = NonNullList.withSize(Math.max(minimumSlots, spec.slotCount()), ItemStack.EMPTY);
    }

    public HopperSpec spec() { return spec; }
    public byte getMode() { return mMode; }

    final int invsize() { return inventory.size(); }
    final boolean slotHas(int slot) { return !inventory.get(slot).isEmpty(); }

    public Direction getFacing() {
        BlockState state = getBlockState();
        return state.hasProperty(FACING) ? state.getValue(FACING) : Direction.NORTH;
    }

    final boolean shouldProcess() {
        if (mCheck > 0) {
            mCheck--;
            return false;
        }
        return (mCheck == 0 || inventoryChanged || blockUpdated || level.getGameTime() % 20 == 0)
                && !hasRedstoneIncomingFromNonRail();
    }

    final void finishProcessing(boolean externalTransfer) {
        mCheck = externalTransfer ? STARTUP_DELAY : -1;
        blockUpdated = false;
    }

    final void tickSuction() {
        if (--mSuctionTimer > 0) return;
        boolean moved = !hasRedstoneIncomingFromNonRail() && suckWorldItems() > 0;
        mSuctionTimer = (byte) (moved ? 1 : 20);
        if (moved) notifyAdjacentInventoryUpdatables(getFacing());
    }

    /** GT6: detect incoming redstone from non-rail sides (blocks operation). Ignores rail redstone for minecart support. */
    private boolean hasRedstoneIncomingFromNonRail() {
        if (level == null) return false;
        if (!level.hasNeighborSignal(worldPosition)) return false;
        Direction facing = getFacing();
        return !isRail(worldPosition.relative(facing)) && !isRail(worldPosition.above());
    }

    final @Nullable IItemHandler findOutputTarget(Direction facing) {
        BlockPos target = worldPosition.relative(facing);
        Direction side = facing.getOpposite();
        return isRail(target) ? minecartInventoryAt(target, side) : blockInventoryAt(target, side);
    }

    final @Nullable IItemHandler findInputSource() {
        BlockPos target = worldPosition.above();
        if (isRail(target)) {
            IItemHandler cart = minecartInventoryAt(target, Direction.DOWN);
            if (cart != null) return cart;
        }
        return blockInventoryAt(target, Direction.DOWN);
    }

    private boolean isRail(BlockPos pos) {
        return level.getBlockState(pos).getBlock() instanceof BaseRailBlock;
    }

    private @Nullable IItemHandler minecartInventoryAt(BlockPos pos, Direction side) {
        for (AbstractMinecart cart : level.getEntitiesOfClass(AbstractMinecart.class, new AABB(pos))) {
//? if >=1.21.1 {
            /*IItemHandler handler = cart.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.ENTITY);
*///?} else {
            IItemHandler handler = cart.getCapability(ForgeCapabilities.ITEM_HANDLER, side).orElse(null);
//?}
            if (handler != null) return handler;
        }
        return null;
    }

    private @Nullable IItemHandler blockInventoryAt(BlockPos pos, Direction side) {
        BlockEntity target = level.getBlockEntity(pos);
        if (target == null || (pos.equals(worldPosition.above()) && target instanceof MaterialAnvilBlockEntity)) return null;
//? if >=1.21.1 {
        /*return level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, pos, side);
*///?} else {
        return target.getCapability(ForgeCapabilities.ITEM_HANDLER, side).orElse(null);
//?}
    }

    final void notifyAdjacentInventoryUpdatables(Direction facing) {
        for (Direction side : Direction.values()) {
            if (side == Direction.UP || side == facing) continue;
            BlockEntity neighbor = level.getBlockEntity(worldPosition.relative(side));
            if (neighbor instanceof ITileEntityAdjacentInventoryUpdatable u) {
                u.adjacentInventoryUpdated(side.getOpposite(), worldPosition);
            }
        }
    }

    final boolean allowsTopIntake(ItemStack stack) {
        // The cover mixin provides the same host for hopper tick and capability access.
        return ComponentCoverAccess.allowsItem((PanelCoverHost) this, Direction.UP, stack, true);
    }

    int maxPullAmount() { return 64; }

    private ItemStack insertPulledItem(ItemStack stack, boolean simulate) {
        return allowsTopIntake(stack) ? ItemHandlerHelper.insertItem(this, stack, simulate) : stack;
    }

    /** A source may change its offered stack or the top cover while committing its extraction. */
    final int pullFrom(IItemHandler source) {
        int moved = 0;
        for (int slot = 0; slot < source.getSlots(); slot++) {
            int limit = maxPullAmount();
            if (limit <= 0) break;
            ItemStack probe = source.extractItem(slot, limit, true);
            if (probe.isEmpty()) continue;
            int desired = probe.getCount() - insertPulledItem(probe, true).getCount();
            if (desired <= 0) continue;
            ItemStack extracted = source.extractItem(slot, desired, false);
            if (extracted.isEmpty()) continue;
            ItemStack remainder = insertPulledItem(extracted, false);
            moved += extracted.getCount() - remainder.getCount();
            if (!remainder.isEmpty()) {
                ItemStack rejected = source.insertItem(slot, remainder, false);
                if (!rejected.isEmpty()) level.addFreshEntity(createItemEntity(rejected, worldPosition));
            }
        }
        return moved;
    }

    final int shiftSlot(int from, int to) {
        ItemStack source = inventory.get(from);
        if (source.isEmpty()) return 0;
        ItemStack target = inventory.get(to);
        if (target.isEmpty()) {
            inventory.set(to, source);
            inventory.set(from, ItemStack.EMPTY);
            return source.getCount();
        }
        if (!StackCompat.sameItem(source, target)) return 0;
        int space = Math.min(getSlotLimit(to), target.getMaxStackSize()) - target.getCount();
        if (space <= 0) return 0;
        int moved = Math.min(source.getCount(), space);
        target.grow(moved);
        source.shrink(moved);
        if (source.isEmpty()) inventory.set(from, ItemStack.EMPTY);
        return moved;
    }

    final int dropFromSlot(int slot, BlockPos target, int amount) {
        ItemStack stack = extractItemInternal(slot, amount, false);
        if (stack.isEmpty()) return 0;
        level.addFreshEntity(createItemEntity(stack, target));
        return stack.getCount();
    }

    abstract boolean acceptsInSlot(int slot);

    abstract boolean extractsFromSlot(int slot);

    abstract ItemStack insertFromWorld(ItemStack stack);

    private int suctionTransfer(ItemEntity entity) {
        ItemStack stack = entity.getItem();
        if (entity.isRemoved() || stack.isEmpty() || !allowsTopIntake(stack)) return 0;
        ItemStack remainder = insertFromWorld(stack);
        int moved = stack.getCount() - remainder.getCount();
        if (moved <= 0) return 0;
        if (remainder.isEmpty()) entity.discard();
        else entity.setItem(remainder);
        BlockState state = getBlockState();
        level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_ALL);
        return moved;
    }

    final int suckWorldItems() {
        if (level == null) return 0;
        BlockPos above = worldPosition.above();
        BlockEntity upper = level.getBlockEntity(above);
        // An overlying machine or opaque block prevents world suction. Anvils are exempt.
        if ((upper != null && !(upper instanceof MaterialAnvilBlockEntity))
                || level.getBlockState(above).isSolidRender(level, above)) return 0;
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, new AABB(above))) {
            int moved = suctionTransfer(entity);
            if (moved > 0) return moved;
        }
        return 0;
    }

    /** Create an ItemEntity at the given position with zero velocity (no scatter). */
    private ItemEntity createItemEntity(ItemStack stack, BlockPos pos) {
        ItemEntity entity = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
        entity.setDeltaMovement(0, 0, 0);
        entity.setPickUpDelay(10);
        return entity;
    }

    @Override
    public final int getSlots() { return invsize(); }

    @Override
    public final ItemStack getStackInSlot(int slot) {
        return slot >= 0 && slot < invsize() ? inventory.get(slot) : ItemStack.EMPTY;
    }

    @Override
    public final ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (!isItemValid(slot, stack) || stack.isEmpty()) return stack;
        ItemStack existing = inventory.get(slot);
        if (!existing.isEmpty() && !StackCompat.sameItem(existing, stack)) return stack;
        int space = Math.min(getSlotLimit(slot), stack.getMaxStackSize()) - existing.getCount();
        if (space <= 0) return stack;
        int inserted = Math.min(stack.getCount(), space);
        if (!simulate) {
            if (existing.isEmpty()) inventory.set(slot, stack.copyWithCount(inserted));
            else existing.grow(inserted);
            inventoryChanged();
        }
        return stack.copyWithCount(stack.getCount() - inserted);
    }

    @Override
    public final ItemStack extractItem(int slot, int amount, boolean simulate) {
        return slot >= 0 && slot < invsize() && extractsFromSlot(slot)
                ? extractItemInternal(slot, amount, simulate) : ItemStack.EMPTY;
    }

    final ItemStack extractItemInternal(int slot, int amount, boolean simulate) {
        ItemStack stack = inventory.get(slot);
        if (amount <= 0 || stack.isEmpty()) return ItemStack.EMPTY;
        int toExtract = Math.min(amount, stack.getCount());
        if (simulate) return stack.copyWithCount(toExtract);
        ItemStack result = stack.split(toExtract);
        if (stack.isEmpty()) inventory.set(slot, ItemStack.EMPTY);
        inventoryChanged();
        return result;
    }

    @Override
    public final boolean isItemValid(int slot, ItemStack stack) {
        return slot >= 0 && slot < invsize() && acceptsInSlot(slot);
    }

    @Override
    public final void setStackInSlot(int slot, ItemStack stack) {
        if (slot >= 0 && slot < invsize()) {
            inventory.set(slot, stack);
            inventoryChanged();
        }
    }

    final void inventoryChanged() {
        inventoryChanged = true;
        setChanged();
    }

    int exposedSlots() { return invsize(); }

    int exposedSlot(int slot) { return slot; }

    private final class SidedHandler implements IItemHandler {
        private final Direction side;

        private SidedHandler(Direction side) { this.side = side; }

        @Override public int getSlots() { return exposedSlots(); }
        @Override public ItemStack getStackInSlot(int slot) {
            return AbstractHopperBlockEntity.this.getStackInSlot(exposedSlot(slot));
        }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return isItemValid(slot, stack) ? AbstractHopperBlockEntity.this.insertItem(exposedSlot(slot), stack, simulate) : stack;
        }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return !mLock && side == getFacing() ? ItemStack.EMPTY
                    : AbstractHopperBlockEntity.this.extractItem(exposedSlot(slot), amount, simulate);
        }
        @Override public int getSlotLimit(int slot) {
            int exposed = exposedSlot(slot);
            return exposed >= 0 && exposed < invsize() ? AbstractHopperBlockEntity.this.getSlotLimit(exposed) : 0;
        }
        @Override public boolean isItemValid(int slot, ItemStack stack) {
            return side != getFacing() && AbstractHopperBlockEntity.this.isItemValid(exposedSlot(slot), stack);
        }
    }

//? if >=1.21.1 {
    /*public IItemHandler capabilityHandler(@Nullable Direction side) {
        return side==null?this:sideCaps.computeIfAbsent(side,SidedHandler::new);
*///?} else {
    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ITEM_HANDLER) {
            if (side == null) return handler.cast();
            // Cached per side (memory audit): a fresh LazyOptional per query allocates one object per
            // neighbouring machine per tick, and anything caching the handle keeps it alive.
            return sideCaps.computeIfAbsent(side, s -> LazyOptional.of(() -> new SidedHandler(s))).cast();
        }
        return super.getCapability(cap, side);
//?}
    }

//? if >=1.21.1 {
    /*private final java.util.Map<Direction,IItemHandler> sideCaps =
*///?} else {
    private final java.util.Map<Direction, LazyOptional<IItemHandler>> sideCaps =
//?}
            new java.util.EnumMap<>(Direction.class);

//? if >=1.21.1 {
    /*public void invalidateItemCapabilities() {
        sideCaps.clear();if (level!=null)level.invalidateCapabilities(worldPosition);
*///?} else {
    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        handler.invalidate();
        sideCaps.values().forEach(LazyOptional::invalidate);
        sideCaps.clear();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        handler = LazyOptional.of(() -> this);
//?}
    }

    public void dropContents() {
        if (level == null || level.isClientSide) return;
        for (int i = 0; i < invsize(); i++) {
            ItemStack stack = inventory.get(i);
            if (!stack.isEmpty()) {
                var drop = createItemEntity(stack, worldPosition);
                if (!gregtech.content.tool.PlayerBlockHarvest.captureMachineRemovalDrop(level, worldPosition, drop))
                    level.addFreshEntity(drop);
                inventory.set(i, ItemStack.EMPTY);
            }
        }
    }

    public void onNeighborChanged() {
        blockUpdated = true;
        if (mCheck < 0) mCheck = 0;
    }

    // ── Sync ────────────────────────────────────────────────────────────

    final void syncToClient() {
        if (level == null || level.isClientSide) return;
        BlockState state = getBlockState();
        level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
    }

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeUpdateTag(tag, lookup);
        tag.putByte(NBT_MODE, mMode);
        NbtCompat.saveAllItems(tag, inventory, lookup);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void handleDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt,
            @Nullable HolderLookup.Provider lookup) {
        if (pkt.getTag() != null) readUpdateTag(pkt.getTag(), lookup);
    }

    @Override
    protected void readUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readUpdateTag(tag, lookup);
        if (tag.contains(NBT_MODE)) mMode = tag.getByte(NBT_MODE);
        readInventory(tag, lookup);
    }

    @Override
    public boolean canConnectItemPipe(Direction side) {
        return side == getFacing();
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.gt6ce." + spec.id());
    }

    final boolean menuStillValid(Player viewer) {
        return !isRemoved() && level != null && viewer.level() == level
                && viewer.distanceToSqr(worldPosition.getCenter()) <= 64
                && level.hasChunkAt(worldPosition) && level.getBlockEntity(worldPosition) == this;
    }

    private void readInventory(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        inventory.clear();
        NbtCompat.loadAllItems(tag, inventory, lookup);
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        mMode = tag.contains(NBT_MODE) ? tag.getByte(NBT_MODE) : defaultMode;
        mCheck = tag.contains(NBT_CHECK) ? tag.getByte(NBT_CHECK) : STARTUP_DELAY;
        readInventory(tag, lookup);
    }

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        tag.putByte(NBT_MODE, mMode);
        if (mCheck != STARTUP_DELAY) tag.putByte(NBT_CHECK, mCheck);
        NbtCompat.saveAllItems(tag, inventory, lookup);
    }
}
