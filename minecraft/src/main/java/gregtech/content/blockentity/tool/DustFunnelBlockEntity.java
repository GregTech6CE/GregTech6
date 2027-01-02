package gregtech.content.blockentity.tool;

import gregtech.api.material.*;
import gregtech.content.block.tool.DustFunnelBlock;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.blockentity.machine.SmeltingCrucibleBlockEntity;
import gregtech.content.data.MaterialPrefix;
import gregtech.engine.inventory.BlockContents;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemHandlers;
import gregtech.engine.inventory.GTItemStackHandler;
import gregtech.engine.machine.ItemDelivery;
import gregtech.engine.machine.crucible.CrucibleItemInput;
import gregtech.engine.machine.crucible.CrucibleMaterialStack;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * GT6 Dust Funnel: combines dust fractions into a selected size, pulling from
 * above and pushing its output below. A crucible is also a valid receiver.
 */
public class DustFunnelBlockEntity extends MachineBlockEntity implements BlockContents {
    @Override
    public boolean allowCovers(Direction side) {
        // MultiTileEntityDustFunnel: top face only.
        return side == Direction.UP;
    }

    private gregtech.api.material.GTMaterial material;
    private long amount;
    private final ItemDelivery delivery = new ItemDelivery(context);
    private boolean inventoryChanged = true;
    /** NBT mode from a save written before the block state carried it; applied on the next server tick. */
    private int pendingModeSync = -1;

    private final Buffer buffer = new Buffer();

    private final class Buffer extends GTItemStackHandler {
        Buffer() {
            super(2);
        }

        // Only the funnel owns these mutable stacks. Ports lend read-only references.
        ItemStack stock(int slot) {
            return stacks.get(slot);
        }

        @Override
        protected void onContentsChanged(int slot) {
            inventoryChanged = true;
            setChanged();
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot == 0 && accepts(stack);
        }

        @Override
        public ItemStack extractItem(int slot, int count, boolean simulate) {
            return slot == 1 && !delivery.sending() ? super.extractItem(slot, count, simulate) : ItemStack.EMPTY;
        }
    }

    public DustFunnelBlockEntity(BlockPos pos, BlockState state) {
        super(gregtech.content.registry.GTBlockEntities.DUST_FUNNEL.get(), pos, state, StateFormat.FLAT_LOCAL);
        exposeItems(this::itemPort);
    }

    public static boolean isDust(ItemStack stack) {
        return CrucibleItemInput.isDust(stack);
    }

    /** @return how many items were taken from the held stack */
    public int insert(ItemStack held) {
        if (!accepts(held)) return 0;
        ItemStack leftover = buffer.insertItem(0, held.copy(), false);
        return held.getCount() - leftover.getCount();
    }

    public ItemStack retrieve() {
        if (delivery.sending()) return ItemStack.EMPTY;
        for (int slot : new int[] {1, 0})
            if (!buffer.getStackInSlot(slot).isEmpty()) {
                var out = buffer.getStackInSlot(slot);
                buffer.setStackInSlot(slot, ItemStack.EMPTY);
                return out;
            }
        return retrieveFraction();
    }

    /** GT6 pincers empty the material reservoir, leaving both ordinary slots alone. */
    public ItemStack retrieveFraction() {
        var plan = material == null ? null : gregtech.content.recipe.MaterialRecoveryRules.dustSlotPlan(amount);
        var out = material == null ? ItemStack.EMPTY : gregtech.util.OM.dust(material, amount);
        if (!out.isEmpty()) {
            amount -= plan.representedUnits();
            if (amount <= 0) {
                amount = 0;
                material = null;
            }
            inventoryChanged = true;
            setChanged();
        }
        return out;
    }

    public int mode() {
        return pendingModeSync >= 0 ? pendingModeSync : stateMode();
    }

    private int stateMode() {
        return getBlockState().getOptionalValue(DustFunnelBlock.MODE).orElse(0);
    }

    public long retainedAmount() {
        return amount;
    }

    public boolean needsMoreDust() {
        return amount > 0 && amount < outputAmount();
    }

    @Nullable
    public gregtech.api.material.GTMaterial retainedMaterial() {
        return material;
    }

    public void cycleMode(boolean reverse) {
        int next = Math.floorMod(mode() + (reverse ? -1 : 1), 5);
        if (!setMode(next)) return;
        inventoryChanged = true;
        setChanged();
    }

    private boolean setMode(int mode) {
        BlockState state = getBlockState();
        if (level == null || !state.hasProperty(DustFunnelBlock.MODE)) return false;
        BlockState updated = state.setValue(DustFunnelBlock.MODE, mode);
        if (updated != state && !level.setBlock(worldPosition, updated, Block.UPDATE_ALL)) return false;
        pendingModeSync = -1;
        return true;
    }

    private long outputAmount() {
        return mode() == 0
                ? 9 * gregtech.api.material.GTValues.U
                : outputPrefix().getMaterialWeight();
    }

    private MaterialPrefix outputPrefix() {
        return new MaterialPrefix[] {
                    MaterialPrefix.dust,
                    MaterialPrefix.dust,
                    MaterialPrefix.dustSmall,
                    MaterialPrefix.dustTiny,
                    MaterialPrefix.dustDiv72
                }
                [mode()];
    }

    private ItemStack output(gregtech.api.material.GTMaterial mat) {
        return mode() == 0
                ? gregtech.content.registry.GTBlocks.getStack(gregtech.engine.prefix.BlockMaterialPrefix.blockDust, mat)
                : gregtech.content.registry.GTItems.getStack(outputPrefix(), mat, 1);
    }

    public ItemStack inputForInspection() {
        return buffer.getStackInSlot(0).copy();
    }

    public ItemStack outputForInspection() {
        return buffer.getStackInSlot(1).copy();
    }

    private boolean accepts(ItemStack stack) {
        if (!isDust(stack)) return false;
        var parts = CrucibleItemInput.parse(stack.copyWithCount(1));
        return parts.size() == 1
                && parts.get(0).amount > 0
                && !output(parts.get(0).material).isEmpty()
                && (material == null
                        || amount == 0
                        || material.resolve() == parts.get(0).material.resolve());
    }

    @Override
    protected void tickServer(ServerLevel level) {
        if (pendingModeSync >= 0) {
            setMode(pendingModeSync);
            if (!context.revalidate()) return;
        }
        boolean transfer = inventoryChanged || level.getGameTime() % 100 == 0;
        inventoryChanged = false;
        if (transfer && buffer.getStackInSlot(0).isEmpty()) {
            var above = delivery.neighbor(Direction.UP, false);
            if (above != null) delivery.pullFirst(above, filterItems(Direction.UP, itemPort(Direction.UP)));
            if (!context.revalidate()) return;
        }
        ItemStack stack = buffer.stock(0);
        if (!stack.isEmpty() && amount < outputAmount()) {
            var parts = CrucibleItemInput.parse(stack.copyWithCount(1));
            if (!parts.isEmpty()) {
                var part = parts.get(0);
                if (material == null || amount == 0 || material.resolve() == part.material.resolve()) {
                    long count = Math.min(stack.getCount(), (outputAmount() - amount + part.amount - 1) / part.amount);
                    material = part.material.resolve();
                    amount += count * part.amount;
                    stack.shrink((int) count);
                    buffer.setStackInSlot(0, stack);
                    transfer = true;
                }
            }
        }
        if (material != null
                && amount >= outputAmount()
                && buffer.getStackInSlot(1).isEmpty()) {
            var output = output(material);
            if (!output.isEmpty()) {
                buffer.setStackInSlot(1, output);
                amount -= outputAmount();
                if (amount == 0) material = null;
                transfer = true;
            }
        }
        if (!transfer || buffer.getStackInSlot(1).isEmpty()) return;
        BlockPos belowPos = worldPosition.below();
        var below = delivery.neighbor(Direction.DOWN, false);
        if (!context.revalidate() || !level.hasChunkAt(belowPos)) return;
        var output = buffer.stock(1);
        if (output.isEmpty()) return;
        if (below != null) {
            int moved = delivery.push(below, output, output.getCount(), 0, () -> true);
            if (context.revalidate() && moved > 0)
                buffer.setStackInSlot(1, output.isEmpty() ? ItemStack.EMPTY : output);
            return;
        }
        if (level.getBlockEntity(belowPos) instanceof SmeltingCrucibleBlockEntity crucible) {
            List<CrucibleMaterialStack> incoming = CrucibleItemInput.parse(output.copyWithCount(1));
            if (incoming.isEmpty()) return;
            int moved = delivery.settle(
                    output, () -> crucible.addMaterialStacks(incoming, crucible.getTemperature()) ? 1 : 0);
            if (context.revalidate() && moved > 0)
                buffer.setStackInSlot(1, output.isEmpty() ? ItemStack.EMPTY : output);
            return;
        }
        // GT6 MultiTileEntityDustFunnel.java:126 -> ST.move/ST.put: eject into non-colliding space below (not onto
        // rails).
        BlockState belowState = level.getBlockState(belowPos);
        if (belowState.getBlock() instanceof BaseRailBlock
                || !belowState.getCollisionShape(level, belowPos).isEmpty()) return;
        int moved = delivery.eject(output, belowPos, output.getCount());
        if (context.revalidate() && moved > 0) buffer.setStackInSlot(1, ItemStack.EMPTY);
    }

    @Override
    public void dropContents() {
        if (level == null || level.isClientSide || delivery.deferDrop(this)) return;
        var drops = BlockContents.take(buffer);
        BlockContents.drop(this, drops[1]);
        BlockContents.drop(this, drops[0]);
        ItemStack stack;
        while (!(stack = retrieveFraction()).isEmpty()) BlockContents.drop(this, stack);
    }

    private final GTItemHandler bottom = GTItemHandlers.range(buffer, 1, 2);

    private @Nullable GTItemHandler itemPort(@Nullable Direction side) {
        return side == Direction.DOWN ? bottom : buffer;
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        tag.put("Buffer", gregtech.bridge.stack.HandlerNbt.save(buffer, lookup));
        saveProcess(tag);
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        if (tag.contains("Buffer", Tag.TAG_COMPOUND))
            gregtech.bridge.stack.HandlerNbt.load(tag, "Buffer", buffer, lookup);
        else buffer.setSize(2);
        loadProcess(tag);
    }

    private void saveProcess(CompoundTag tag) {
        tag.putInt(DustFunnelBlock.MODE_TAG, mode());
        tag.putLong("gt.amount", amount);
        if (material != null) tag.putString("gt.material", material.getName());
    }

    private void loadProcess(CompoundTag tag) {
        int storedMode = tag.contains(DustFunnelBlock.MODE_TAG, Tag.TAG_INT) ? tag.getInt(DustFunnelBlock.MODE_TAG) : 0;
        pendingModeSync = stateMode() == 0
                        && storedMode > 0
                        && DustFunnelBlock.MODE.getPossibleValues().contains(storedMode)
                ? storedMode
                : -1;
        long loadedAmount = Math.max(0L, tag.getLong("gt.amount"));
        GTMaterial loadedMaterial = loadedAmount > 0L && tag.contains("gt.material")
                ? gregtech.engine.material.GTMaterialRegistry.get(tag.getString("gt.material"))
                : null;
        if (loadedMaterial != null && loadedMaterial.isValid()) {
            material = loadedMaterial;
            amount = loadedAmount;
        } else {
            material = null;
            amount = 0L;
        }
        inventoryChanged = true;
    }
}
