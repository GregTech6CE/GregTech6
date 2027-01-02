package gregtech.content.blockentity.inventory;

import gregtech.api.machine.BlockFace;
import gregtech.bridge.stack.BlockEntityData;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.blockentity.CoveredBlockEntity;
import gregtech.content.cover.ComponentCoverAccess;
import gregtech.content.item.behavior.BehaviorDuctTape;
import gregtech.engine.inventory.BlockContents;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemHandlers;
import gregtech.engine.inventory.MassStorageMaterialForms;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Bulk item identity, long count and material fractions share one transaction path.
 * Tape packing, template reset, downward output and the original overflow allowance
 * retain their separate saved mode bits.
 */
public class MassStorageBlockEntity extends CoveredBlockEntity
        implements BehaviorDuctTape.Tapeable,
                gregtech.api.sensor.ProgressSensorSource,
                gregtech.api.sensor.WeightSensorSource {
    public static final long CAPACITY = gregtech.content.storage.OriginalStorageTooltipData.MASS_CAPACITY;
    private final gregtech.engine.inventory.BulkStorageState<ItemStack> storage =
            new gregtech.engine.inventory.BulkStorageState<>(
                    CAPACITY, StackCompat::sameItem, stack -> stack.copyWithCount(1));
    private int mode;
    private boolean inventoryChanged = true;
    /** Material below one stored template item; persisted so nugget insertion never loses matter. */
    private long partialUnits;

    public MassStorageBlockEntity(BlockPos pos, BlockState state) {
        this(gregtech.content.registry.GTBlockEntities.MASS_STORAGE.get(), pos, state);
    }

    protected MassStorageBlockEntity(
            BlockEntityType<? extends MassStorageBlockEntity> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        storage.setCapacity(baseCapacity());
    }

    public ItemStack template() {
        ItemStack result = storage.filter();
        return result == null ? ItemStack.EMPTY : result;
    }

    public long stored() {
        return storage.count();
    }

    @Override
    public long progressValue(BlockFace side) {
        return stored();
    }

    @Override
    public long progressMaximum(BlockFace side) {
        return baseCapacity();
    }

    @Override
    public double weightKilograms(BlockFace side) {
        // Original weightometer reads the full storage slot even while taped shut.
        // Partial material units are not an inventory stack in the original either.
        var item = template();
        return item.isEmpty() ? 0 : gregtech.engine.sensor.PhysicalItemMass.kilograms(item.copyWithCount(1)) * stored();
    }

    public long partialUnits() {
        return partialUnits;
    }

    public boolean isPacked() {
        return (mode & 8) != 0;
    }

    /** True when any cover (including a logistics attachment) occupies {@code side}. */
    public boolean hasCoverOn(Direction side) {
        if (!getCover(side).isEmpty()) return true;
        return this instanceof gregtech.content.logistics.LogisticsCoverHost logistics
                && !logistics.logisticsCovers().get(side).isEmpty();
    }

    /**
     * GT6 {@code MultiTileEntityMassStorage#isFaceVisible}: hides the front item icon and
     * numeral display while taped shut or occluded by an opaque cover on the front face.
     */
    public boolean isFaceVisible() {
        if (isPacked()) return false;
        Direction facing = blockFacing(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING);
        if (facing == null) return false;
        ItemStack frontCover = getCover(facing);
        if (!frontCover.isEmpty() && gregtech.content.cover.CoverItems.isOpaque(frontCover)) return false;
        return !(this instanceof gregtech.content.logistics.LogisticsCoverHost logistics
                && gregtech.content.cover.CoverItems.isOpaque(
                        logistics.logisticsCovers().get(facing)));
    }

    public int mode() {
        return mode;
    }

    public boolean resetsFilter() {
        return (mode & 2) != 0;
    }

    public boolean autoOutput() {
        return (mode & 1) != 0;
    }

    public boolean emitsOverflow() {
        return (mode & 4) != 0;
    }

    public long baseCapacity() {
        return getBlockState().getBlock() instanceof gregtech.content.block.inventory.MassStorageBlock block
                ? block.capacity()
                : CAPACITY;
    }

    public long maximumItems() {
        return baseCapacity() + (emitsOverflow() ? 256 : 0);
    }

    public void toggleAutoOutput() {
        mode ^= 1;
        markUpdated();
    }

    public void toggleOverflow() {
        mode ^= 4;
        storage.setCapacity(maximumItems());
        markUpdated();
    }

    public void toggleFilterReset() {
        mode ^= 2;
        clearFilterIfEmpty();
        markUpdated();
    }

    /** GT6 scissors/knife removes the tape without consuming the stored items. */
    public boolean unseal() {
        if (!isPacked()) return false;
        mode &= ~8;
        markUpdated();
        return true;
    }

    /** GT6 {@code TOOL_ducttape}: one tape use per item, with a minimum cost of 100. */
    @Override
    public long onTape(
            Level level,
            BlockPos pos,
            Direction side,
            @Nullable Player player,
            ItemStack tape,
            long uses,
            long quality,
            boolean sneaking,
            float hitX,
            float hitY,
            float hitZ) {
        if (level.isClientSide || isPacked() || template().isEmpty() || stored() > uses) return 0;
        mode |= 8;
        markUpdated();
        return Math.max(100, stored());
    }

    /** GT6 non-packed harvest spills inventory; packed harvest keeps it inside the block item. */
    public List<ItemStack> looseDrops() {
        List<ItemStack> drops = new ArrayList<>();
        if (!isPacked() && !template().isEmpty()) {
            long remaining = stored();
            ItemStack key = template();
            int limit = Math.max(1, key.getMaxStackSize());
            while (remaining > 0) {
                int amount = (int) Math.min(remaining, limit);
                drops.add(key.copyWithCount(amount));
                remaining -= amount;
            }
        }
        // GT6 breakBlock drops the fractional material even in taped mode.
        drops.addAll(MassStorageMaterialForms.partialDrops(template(), partialUnits));
        return drops;
    }

    private boolean matches(ItemStack stack) {
        if (stack.isEmpty()) return false;
        ItemStack key = template();
        return key.isEmpty()
                || StackCompat.sameItem(key, stack)
                || MassStorageMaterialForms.compatibleUnits(key, stack) > 0;
    }

    public int insert(ItemStack stack) {
        return (int) insert(stack, false);
    }

    private long insert(ItemStack stack, boolean simulate) {
        if (stack.isEmpty() || isPacked()) return 0;
        ItemStack key = template();
        if (key.isEmpty()) {
            long accepted = storage.insert(stack, stack.getCount(), simulate);
            if (!simulate && accepted > 0) markUpdated();
            return accepted;
        }
        boolean exact = StackCompat.sameItem(key, stack);
        long templateUnits = MassStorageMaterialForms.templateUnits(key);
        if (exact && templateUnits == 0) {
            long accepted = storage.insert(stack, stack.getCount(), simulate);
            if (!simulate && accepted > 0) markUpdated();
            return accepted;
        }
        long offeredUnits = exact ? templateUnits : MassStorageMaterialForms.compatibleUnits(key, stack);
        if (offeredUnits <= 0 || templateUnits <= 0) return 0;
        long availableUnits = Math.max(0, maximumItems() - stored()) * templateUnits - partialUnits;
        if (availableUnits < offeredUnits) return 0;
        long accepted = Math.min(stack.getCount(), availableUnits / offeredUnits);
        if (!simulate && accepted > 0) {
            long totalUnits = partialUnits + accepted * offeredUnits;
            long completeItems = totalUnits / templateUnits;
            if (completeItems > 0) storage.insert(key, completeItems, false);
            partialUnits = totalUnits % templateUnits;
            markUpdated();
        }
        return accepted;
    }

    public ItemStack extractStack() {
        return extract(Integer.MAX_VALUE, false);
    }

    public ItemStack extractAmount(int amount) {
        return extract(amount, false);
    }

    private ItemStack extract(int amount, boolean simulate) {
        if (isPacked()) return ItemStack.EMPTY;
        ItemStack key = template();
        if (key.isEmpty() || amount <= 0) return ItemStack.EMPTY;
        int taken = (int) storage.extract(Math.min(amount, key.getMaxStackSize()), simulate);
        if (taken == 0) return ItemStack.EMPTY;
        if (!simulate) {
            clearFilterIfEmpty();
            markUpdated();
        }
        return key.copyWithCount(taken);
    }

    private void clearFilterIfEmpty() {
        // GT6 keeps a zero-count template while partial material remains, even
        // when the reset-when-empty screwdriver mode is enabled.
        if (resetsFilter() && stored() == 0 && partialUnits == 0) storage.restore(null, 0);
    }

    private static void checkSlot(int slot) {
        if (slot != 0) throw new IllegalArgumentException("Bulk storage slot: " + slot);
    }

    private void markUpdated() {
        inventoryChanged = true;
        setChanged();
        if (level != null && !level.isClientSide)
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    // ── Item capability ──────────────────────────────────────────────────────

    private final GTItemHandler handler = new GTItemHandler() {
        @Override
        public int getSlots() {
            return 1;
        }

        /**
         * Reports the whole bulk amount, as the original's content slot does, unless the storage is
         * sealed with duct tape. AE2's storage bus and other oversized-stack handlers read the slot
         * count; {@link #extractItem} still hands out at most one ordinary stack per call.
         */
        @Override
        public ItemStack getStackInSlot(int slot) {
            checkSlot(slot);
            if (isPacked()) return ItemStack.EMPTY;
            ItemStack key = template();
            long amount = Math.min(stored(), Integer.MAX_VALUE);
            return key.isEmpty() || amount <= 0 ? ItemStack.EMPTY : key.copyWithCount((int) amount);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            checkSlot(slot);
            int accepted = (int) insert(stack, simulate);
            return stack.copyWithCount(stack.getCount() - accepted);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            checkSlot(slot);
            return extract(amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            checkSlot(slot);
            return (int) maximumItems();
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            checkSlot(slot);
            return !isPacked() && matches(stack);
        }
    };

    private final GTItemHandler bottomHandler = new GTItemHandler() {
        public int getSlots() {
            return handler.getSlots();
        }

        public ItemStack getStackInSlot(int slot) {
            return handler.getStackInSlot(slot);
        }

        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return autoOutput() ? stack : handler.insertItem(slot, stack, simulate);
        }

        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return handler.extractItem(slot, amount, simulate);
        }

        public int getSlotLimit(int slot) {
            return handler.getSlotLimit(slot);
        }

        public boolean isItemValid(int slot, ItemStack stack) {
            return !autoOutput() && handler.isItemValid(slot, stack);
        }
    };

    public void tickAutomaticOutput() {
        if (level == null || level.isClientSide || isPacked()) return;
        if (!inventoryChanged && level.getGameTime() % 100 != 0) return;
        inventoryChanged = false;
        if (!autoOutput() && (!emitsOverflow() || stored() <= baseCapacity())) return;
        BlockPos below = worldPosition.below();
        if (!level.hasChunkAt(below)) return;
        var receiver = level.getBlockEntity(below);
        GTItemHandler target = gregtech.bridge.capability.BlockCapabilities.itemHandler(level, below, Direction.UP);
        var bottom = filterItems(Direction.DOWN, bottomHandler);
        if (target == null) {
            ejectIntoSpaceBelow(below, bottom);
            return;
        }
        do {
            boolean automatic = autoOutput();
            ItemStack offered = bottom.extractItem(0, outputLimit(), true);
            if (offered.isEmpty()) return;
            BooleanSupplier open = () -> !isPacked()
                    && automatic == autoOutput()
                    && (automatic || emitsOverflow())
                    && level.hasChunkAt(below)
                    && level.getBlockEntity(below) == receiver
                    && ComponentCoverAccess.allowsItem(this, Direction.DOWN, offered, false);
            ItemStack rest = GTItemHandlers.insertItem(target, offered.copy(), true, open);
            int accepted = offered.getCount() - rest.getCount();
            if (accepted <= 0 || !open.getAsBoolean() || !StackCompat.sameItem(template(), offered)) return;
            ItemStack removed = bottom.extractItem(0, Math.min(accepted, outputLimit()), false);
            if (removed.isEmpty()) return;
            ItemStack returned = GTItemHandlers.insertItem(target, removed, false, open);
            if (!returned.isEmpty()) {
                int restored = isRemoved() ? 0 : insert(returned);
                if (restored < returned.getCount())
                    BlockContents.drop(this, returned.copyWithCount(returned.getCount() - restored));
            }
            if (returned.getCount() >= removed.getCount() || automatic || !open.getAsBoolean()) return;
        } while (stored() > baseCapacity());
    }

    private int outputLimit() {
        long available = autoOutput() ? stored() : emitsOverflow() ? stored() - baseCapacity() : 0;
        return (int) Math.min(64, Math.max(0, available));
    }

    /**
     * GT6 {@code ST.put} on the bottom face: with no inventory there, one stack lands in the centre
     * of the block below unless that block has a collision shape. Lava and fire are not special-cased;
     * the dropped entity burns like any other.
     */
    private void ejectIntoSpaceBelow(BlockPos below, GTItemHandler bottom) {
        if (!level.getBlockState(below).getCollisionShape(level, below).isEmpty()) return;
        do {
            ItemStack stack = bottom.extractItem(0, outputLimit(), false);
            if (stack.isEmpty()) return;
            gregtech.util.GTItemDrops.dropItemStack(
                    level, below.getX() + 0.5, below.getY() + 0.5, below.getZ() + 0.5, stack);
        } while (!autoOutput() && stored() > baseCapacity());
    }

    @Override
    public void refreshPortAccess() {
        super.refreshPortAccess();
        inventoryChanged = true;
    }

    @Override
    public boolean consumesTool(ItemStack tool) {
        return gregtech.content.cover.PanelCoverHost.blockConsumesTool(this, tool)
                || gregtech.content.block.inventory.MassStorageBlock.handlesTool(this, tool);
    }

    @Override
    protected @Nullable GTItemHandler getItemCapability(@Nullable Direction side) {
        return side == Direction.DOWN ? bottomHandler : handler;
    }

    // ── NBT + client sync (renderer shows content + amount) ─────────────────

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        saveContents(tag, lookup);
        tag.putLong("gt.partial_units", partialUnits);
    }

    public CompoundTag saveItemData(@Nullable HolderLookup.Provider lookup, boolean clone) {
        var tag = new CompoundTag();
        if (clone || isPacked()) {
            saveContents(tag, lookup);
            // Fractions drop separately even when taped; creative pick retains them.
            if (clone) tag.putLong("gt.partial_units", partialUnits);
        } else if ((mode & 7) != 0) {
            tag.putInt("gt.mode", mode & 7);
        }
        return tag;
    }

    private void saveContents(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        tag.putLong("gt.stored", stored());
        tag.putInt("gt.mode", mode);
        if (!template().isEmpty()) tag.put("gt.template", NbtCompat.saveItem(template(), lookup));
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        mode = tag.contains("gt.mode") ? tag.getInt("gt.mode") : (tag.contains("gt.stored") ? 2 : 0);
        storage.setCapacity(maximumItems());
        inventoryChanged = true;
        // BulkStorageState's automatic reset only sees whole items. Keep reset
        // under this class's control so it cannot erase fractional contents.
        storage.setResetWhenEmpty(false);
        ItemStack key = tag.contains("gt.template")
                ? NbtCompat.readItem(tag.getCompound("gt.template"), lookup)
                : ItemStack.EMPTY;
        storage.restore(key.isEmpty() ? null : key, tag.getLong("gt.stored"));
        partialUnits = key.isEmpty() ? 0 : Math.max(0, tag.getLong("gt.partial_units"));
        clearFilterIfEmpty();
    }

    /** Applies item-carried tape, template, and count on the client placement frame before server sync arrives. */
    public void previewClientContents(ItemStack stack, @Nullable HolderLookup.Provider lookup) {
        if (level == null || !level.isClientSide) return;
        CompoundTag data = BlockEntityData.read(stack);
        if (data == null) return;
        if (!data.contains("gt.mode") && !data.contains("gt.stored") && !data.contains("gt.template")) return;
        CompoundTag merged = NbtCompat.saveWithoutMetadata(this, lookup);
        merged.merge(data);
        loadData(merged, lookup);
        requestModelDataUpdate();
        BlockState state = getBlockState();
        level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
    }

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        saveEntityAdditional(tag, lookup);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
