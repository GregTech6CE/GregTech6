package gregtech.content.blockentity.machine;

import gregtech.engine.machine.HopperSpec;
import gregtech.content.block.machine.HopperBlock;
import gregtech.engine.inventory.menu.HopperContainerMenu;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTMenuTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
*///?} else {
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
//?}
import org.jetbrains.annotations.Nullable;

/**
 * GT6 hopper block entity ({@code MultiTileEntityHopper}).
 * <p>
 * Parallel-slot inventory: all slots are equal peers. Items enter from top, exit toward facing side.
 * Screwdriver adjusts emission count (mMode 0-64). Monkey wrench toggles exact/divisible mode.
 */
public class HopperBlockEntity extends AbstractHopperBlockEntity {
    private static final String NBT_EXACT = "gt.exact";
    private boolean mExactMode;

    public HopperBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, specFromState(state), 0, (byte) 0);
    }

    public HopperBlockEntity(BlockPos pos, BlockState state) {
        this(GTBlockEntities.HOPPER.get(), pos, state);
    }

    private static HopperSpec specFromState(BlockState state) {
        if (state.getBlock() instanceof HopperBlock block) return block.spec();
        throw new IllegalStateException("HopperBlockEntity on non-hopper block");
    }

    // ── Server tick ──────────────────────────────────────────────────────

    public static void serverTick(Level level, BlockPos pos, BlockState state, HopperBlockEntity be) {
        if (!level.isClientSide) be.tickServer();
    }

    private void tickServer() {
        if (shouldProcess()) {
            Direction facing = getFacing();
            int moved = output(facing);
            IItemHandler source = findInputSource();
            moved += source == null ? suckWorldItems() : pullFrom(source);
            finishProcessing(moved > 0);

            if (inventoryChanged) {
                moved += defragment();
                inventoryChanged = false;
            }
            if (moved > 0) {
                setChanged();
                notifyAdjacentInventoryUpdatables(facing);
            }
        }
        tickSuction();
    }

    private int output(Direction facing) {
        if (facing == Direction.UP || invEmpty()) return 0;
        IItemHandler target = findOutputTarget(facing);
        BlockPos targetPos = worldPosition.relative(facing);
        if (target == null && !level.isEmptyBlock(targetPos)) return 0;
        int moved = 0;
        int minimum = Math.max(1, mMode);
        while (moved + minimum <= 64) {
            int maximum = mMode <= 0 ? 64 - moved : mMode;
            int transferred;
            if (target == null) {
                transferred = dropToWorld(targetPos, maximum, minimum);
            } else {
                mLock = true;
                try {
                    transferred = moveTo(target, maximum, minimum);
                } finally {
                    mLock = false;
                }
            }
            if (transferred <= 0) break;
            moved += transferred;
            if (mExactMode) break;
        }
        return moved;
    }

    private int defragment() {
        int moved = 0;
        for (int dest = 0; dest < invsize(); dest++) {
            for (int src = dest + 1; src < invsize(); src++) {
                if (!slotHas(src)) continue;
                moved += shiftSlot(src, dest);
                ItemStack stack = inventory.get(dest);
                if (!stack.isEmpty() && stack.getCount() >= Math.min(getSlotLimit(dest), stack.getMaxStackSize())) break;
            }
        }
        return moved;
    }

    private boolean invEmpty() {
        for (ItemStack stack : inventory) if (!stack.isEmpty()) return false;
        return true;
    }

    // ── Item movement ────────────────────────────────────────────────────

    /** Move items from this hopper to a target handler.
     * <p>
     * GT6 {@code ST.move} performs one transfer from a single source slot into a single target
     * slot and returns at the first slot pair that can take at least {@code minAmount}. Exact mode
     * relies on that: it stops the outer loop after one such transfer, so one pass emits one source
     * stack into one target stack instead of aggregating across slots.
     */
    private int moveTo(IItemHandler target, int maxAmount, int minAmount) {
        for (int slot = 0; slot < invsize(); slot++) {
            ItemStack stack = inventory.get(slot);
            if (stack.isEmpty() || stack.getCount() < minAmount) continue;
            int probe = Math.min(stack.getCount(), Math.min(64, stack.getMaxStackSize()));
            for (int targetSlot = 0; targetSlot < target.getSlots(); targetSlot++) {
                ItemStack simulatedRemainder = target.insertItem(targetSlot, stack.copyWithCount(probe), true);
                int space = probe - simulatedRemainder.getCount();
                int toMove = Math.min(maxAmount, space);
                if (toMove < minAmount) continue;

                ItemStack extracted = extractItemInternal(slot, toMove, false);
                if (extracted.isEmpty()) continue;
                ItemStack remainder = target.insertItem(targetSlot, extracted, false);
                int accepted = extracted.getCount() - remainder.getCount();
                if (accepted < extracted.getCount()) {
                    ItemStack source = inventory.get(slot);
                    if (source.isEmpty()) inventory.set(slot, remainder);
                    else source.grow(remainder.getCount());
                    setChanged();
                }
                if (accepted > 0) return accepted;
            }
        }
        return 0;
    }

    /** Drop items through the output face into the world (air only). Spawns ItemEntity with zero velocity.
     * GT6 {@code ST.put}: one source slot per call, at most {@code maxAmount} items. */
    private int dropToWorld(BlockPos target, int maxAmount, int minAmount) {
        for (int slot = 0; slot < invsize(); slot++) {
            if (inventory.get(slot).getCount() >= minAmount) return dropFromSlot(slot, target, maxAmount);
        }
        return 0;
    }

    @Override
    public int getSlotLimit(int slot) {
        return gregtech.content.transport.HopperControlRules.slotLimit(mMode, false);
    }

    @Override
    boolean acceptsInSlot(int slot) { return true; }

    @Override
    boolean extractsFromSlot(int slot) { return true; }

    @Override
    ItemStack insertFromWorld(ItemStack stack) {
        return ItemHandlerHelper.insertItemStacked(this, stack, false);
    }

    // ── Wrench / tool interaction ───────────────────────────────────────

    public void cycleMode(boolean sneak) {
        mMode=gregtech.content.transport.HopperControlRules.cycle(mMode,sneak,false);setChanged();syncToClient();
    }

    public void toggleExactMode() {
        mExactMode = !mExactMode;
        setChanged();
        syncToClient();
    }

    public void resetMode() {
        mExactMode = false;
        mMode = 0;
        setChanged();
        syncToClient();
    }

    public boolean getExactMode() { return mExactMode; }

    /** GT6: snow golem walking over collects a snowball into any free slot. */
    public void collectSnowball() {
        var snowball = new ItemStack(Items.SNOWBALL);
        if (!allowsTopIntake(snowball)) return;
        for (int i = 0; i < invsize(); i++) {
            if (!slotHas(i)) {
                inventory.set(i, snowball);
                setChanged();
                return;
            }
        }
    }

    public String getModeDescription() {
        if (mMode <= 0) return mExactMode ? "Emits up to 1 Stack" : "Emits up to 64 Items";
        return (mExactMode ? "Emits exact Stacksize of: " : "Emits divisible Stacksize of: ") + mMode;
    }

    // ── GUI ──────────────────────────────────────────────────────────────

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInv, Player player) {
        return new HopperContainerMenu(GTMenuTypes.forSlotCount(invsize()), containerId, playerInv, this) {
            @Override protected void inventorySlotChanged(int index) {
                HopperBlockEntity.this.inventoryChanged();
            }
            @Override
            public boolean stillValid(Player viewer) {
                return menuStillValid(viewer);
            }
        };
    }

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeUpdateTag(tag, lookup);
        tag.putBoolean(NBT_EXACT, mExactMode);
    }

    @Override
    protected void readUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readUpdateTag(tag, lookup);
        if (tag.contains(NBT_EXACT)) mExactMode = tag.getBoolean(NBT_EXACT);
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        mExactMode = tag.getBoolean(NBT_EXACT);
    }

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        if (mExactMode) tag.putBoolean(NBT_EXACT, true);
    }
}
