package gregtech.content.blockentity.machine;

import gregtech.engine.machine.HopperSpec;
import gregtech.content.block.machine.QueueHopperBlock;
import gregtech.engine.inventory.menu.HopperContainerMenu;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTMenuTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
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
 * GT6 queuehopper block entity ({@code MultiTileEntityQueueHopper}).
 * <p>
 * Automated transfers use a strict FIFO queue: slot 0 is input-only, last slot is output-only.
 * The manual GUI permits organizing every slot independently of that automation policy.
 * Items cascade-shift internally toward the output end.
 * Screwdriver adjusts per-slot capacity (mMode 1-64).
 */
public class QueueHopperBlockEntity extends AbstractHopperBlockEntity {

    public QueueHopperBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, specFromState(state), 2, (byte) 64);
    }

    public QueueHopperBlockEntity(BlockPos pos, BlockState state) {
        this(GTBlockEntities.QUEUE_HOPPER.get(), pos, state);
    }

    private static HopperSpec specFromState(BlockState state) {
        if (state.getBlock() instanceof QueueHopperBlock block) return block.spec();
        throw new IllegalStateException("QueueHopperBlockEntity on non-queuehopper block");
    }

    private int lastSlot() { return invsize() - 1; }

    // ── Server tick ──────────────────────────────────────────────────────

    public static void serverTick(Level level, BlockPos pos, BlockState state, QueueHopperBlockEntity be) {
        if (!level.isClientSide) be.tickServer();
    }

    private void tickServer() {
        if (shouldProcess()) {
            Direction facing = getFacing();
            int limit = getSlotLimit(lastSlot());
            int output = output(facing, limit);
            int input = 0;
            if (maxPullAmount() > 0) {
                IItemHandler source = findInputSource();
                input = source == null ? suckWorldItems() : pullFrom(source);
            }
            finishProcessing(output > 0 || input > 0);

            int shifted = 0;
            if (inventoryChanged) {
                inventoryChanged = false;
                shifted = cascade();
            }

            // The original container retry shares the movement budget with input and cascading.
            // Air output follows the same rule so a pass never emits more than the selected limit.
            output += output(facing, limit - output - input - shifted);
            if (output > 0 || input > 0 || shifted > 0) {
                setChanged();
                notifyAdjacentInventoryUpdatables(facing);
            }
        }
        tickSuction();
    }

    private int output(Direction facing, int remaining) {
        if (remaining <= 0 || facing == Direction.UP || !slotHas(lastSlot())) return 0;
        IItemHandler target = findOutputTarget(facing);
        if (target == null) {
            BlockPos targetPos = worldPosition.relative(facing);
            return level.isEmptyBlock(targetPos) ? dropFromSlot(lastSlot(), targetPos, remaining) : 0;
        }

        int moved = 0;
        mLock = true;
        try {
            while (moved < remaining) {
                int accepted = pushFromSlot(lastSlot(), target, remaining - moved);
                if (accepted <= 0) break;
                moved += accepted;
            }
        } finally {
            mLock = false;
        }
        return moved;
    }

    private int cascade() {
        int moved = 0;
        int pass;
        do {
            pass = 0;
            for (int dest = lastSlot(); dest > 0; dest--) {
                pass += shiftSlot(dest - 1, dest);
            }
            moved += pass;
        } while (pass > 0);
        return moved;
    }

    @Override
    int maxPullAmount() {
        ItemStack entry = inventory.get(0);
        int limit = getSlotLimit(0);
        return entry.isEmpty() ? limit : Math.min(limit, entry.getMaxStackSize()) - entry.getCount();
    }

    // ── Item movement ────────────────────────────────────────────────────

    /** Push items from a specific slot to a target handler, limited to maxTransfer. */
    private int pushFromSlot(int slot, IItemHandler target, int maxTransfer) {
        ItemStack stack = inventory.get(slot);
        if (stack.isEmpty()) return 0;
        int toPush = Math.min(stack.getCount(), maxTransfer);
        ItemStack remainder = ItemHandlerHelper.insertItem(target, stack.copyWithCount(toPush), false);
        int accepted = toPush - remainder.getCount();
        if (accepted > 0) {
            stack.shrink(accepted);
            if (stack.isEmpty()) inventory.set(slot, ItemStack.EMPTY);
            inventoryChanged = true;
            setChanged();
        }
        return accepted;
    }

    /** GT6: snow golem walking over collects a snowball into the last slot. */
    public void collectSnowball() {
        var snowball = new ItemStack(Items.SNOWBALL);
        if (!allowsTopIntake(snowball)) return;
        int last = lastSlot();
        if (!slotHas(last)) {
            inventory.set(last, snowball);
            setChanged();
        }
    }

    @Override
    public int getSlotLimit(int slot) {
        return gregtech.content.transport.HopperControlRules.slotLimit(mMode, true);
    }

    @Override
    boolean acceptsInSlot(int slot) { return slot == 0; }

    @Override
    boolean extractsFromSlot(int slot) { return slot == lastSlot(); }

    @Override
    ItemStack insertFromWorld(ItemStack stack) {
        return insertItem(0, stack, false);
    }

    @Override
    int exposedSlots() { return 2; }

    @Override
    int exposedSlot(int slot) {
        return switch (slot) {
            case 0 -> 0;
            case 1 -> lastSlot();
            default -> -1;
        };
    }

    // ── Wrench / tool interaction ───────────────────────────────────────

    public void cycleMode(boolean sneak) {
        mMode=gregtech.content.transport.HopperControlRules.cycle(mMode,sneak,true);setChanged();syncToClient();
    }

    public void resetMode() {
        mMode = 64;
        setChanged();
        syncToClient();
    }


    public String getModeDescription() {
        return "Slot Size: " + (mMode <= 0 ? 64 : mMode);
    }

    // ── GUI ──────────────────────────────────────────────────────────────

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInv, Player player) {
        return new HopperContainerMenu(GTMenuTypes.forSlotCount(invsize()), containerId, playerInv, this) {
            @Override protected Slot createInventorySlot(IItemHandler handler, int index, int x, int y) {
                return new InventorySlot(handler, index, x, y) {
                    @Override public boolean mayPlace(ItemStack stack) {
                        return true;
                    }
                    @Override public boolean mayPickup(Player viewer) {
                        return hasItem();
                    }
                    @Override public ItemStack remove(int amount) {
                        // Original manual GUI extraction does not use the automation exit gate.
                        return QueueHopperBlockEntity.this.extractItemInternal(index, amount, false);
                    }
                    @Override public int getMaxStackSize(ItemStack stack) {
                        // Forge's default probes automation insertion by clearing/restoring the
                        // slot: it both dirties the owner and reports zero for non-entry slots.
                        return Math.min(stack.getMaxStackSize(), handler.getSlotLimit(index));
                    }
                };
            }
            @Override protected void inventorySlotChanged(int index) {
                QueueHopperBlockEntity.this.inventoryChanged();
            }
            @Override
            public boolean stillValid(Player viewer) {
                return menuStillValid(viewer);
            }
        };
    }
}
