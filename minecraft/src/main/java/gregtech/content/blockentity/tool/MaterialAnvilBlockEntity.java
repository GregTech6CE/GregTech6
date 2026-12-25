package gregtech.content.blockentity.tool;

import gregtech.content.block.tool.MaterialAnvilBlock;
import gregtech.content.blockentity.GTBlockEntity;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.tool.AnvilDomainRules;
import gregtech.content.tool.AnvilRules;
import gregtech.engine.capability.BlockCapabilities;
import gregtech.engine.recipe.*;
import gregtech.engine.stack.NbtCompat;
import gregtech.engine.stack.StackCompat;
import gregtech.engine.tool.*;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
*///?} else {
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
//?}

/**
 * Two workpieces, a 2-slot automated output buffer, 6-face directional I/O, and persisted GT6
 * durability units. Failed or backpressured strikes never consume inputs or durability.
 */
public final class MaterialAnvilBlockEntity extends GTBlockEntity
        implements gregtech.engine.inventory.BlockContents, PoweredToolTarget {
    private final ItemStack[] work = {ItemStack.EMPTY, ItemStack.EMPTY};
    private final ItemStack[] output = {ItemStack.EMPTY, ItemStack.EMPTY};
    private long durability;
    private boolean outputDirty;

    public long remainingDurability() {
        return durability;
    }

    private boolean isWorkItemValid(ItemStack stack) {
        return !stack.isEmpty()
                && !gregtech.content.tool.AnvilHammerDisplay.isHammer(work[0])
                && !gregtech.content.tool.AnvilHammerDisplay.isHammer(work[1])
                && (MachineRecipeMaps.Anvil.containsInput(stack)
                        || MachineRecipeMaps.AnvilBendSmall.containsInput(stack)
                        || MachineRecipeMaps.AnvilBendBig.containsInput(stack));
    }

    private int availableWorkSpace(int slot, ItemStack stack) {
        if (slot < 0 || slot >= 2 || !isWorkItemValid(stack)) return 0;
        if (!work[slot].isEmpty() && !StackCompat.sameItem(stack, work[slot])) return 0;
        return Math.max(0, Math.min(64, stack.getMaxStackSize()) - work[slot].getCount());
    }

    private ItemStack insertIntoWorkSlot(int slot, ItemStack stack, int maxAmount, boolean simulate) {
        int space = availableWorkSpace(slot, stack);
        int count = Math.min(Math.min(stack.getCount(), maxAmount), space);
        if (count <= 0) return stack.copy();
        if (!simulate) {
            if (work[slot].isEmpty()) work[slot] = stack.copyWithCount(count);
            else work[slot].grow(count);
            markUpdated();
        }
        return count >= stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - count);
    }

    private ItemStack extractFromOutputSlot(int slot, int amount, boolean simulate) {
        if (slot < 0 || slot >= 2 || amount <= 0 || output[slot].isEmpty()) return ItemStack.EMPTY;
        int toTake = Math.min(amount, output[slot].getCount());
        if (simulate) return output[slot].copyWithCount(toTake);
        ItemStack extracted = output[slot].split(toTake);
        if (output[slot].isEmpty()) output[slot] = ItemStack.EMPTY;
        markUpdated();
        return extracted;
    }

    private final IItemHandler unsidedHandler = new IItemHandler() {
        @Override
        public int getSlots() {
            return 4;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            if (slot >= 0 && slot < 2) return workpiece(slot);
            if (slot >= 2 && slot < 4) return outputSlot(slot - 2);
            return ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return slot >= 0 && slot < 4 ? 64 : 0;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot >= 0 && slot < 2 && isWorkItemValid(stack);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return slot >= 0 && slot < 2
                    ? insertIntoWorkSlot(slot, stack, stack.getCount(), simulate)
                    : stack.copy();
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return slot >= 2 && slot < 4 ? extractFromOutputSlot(slot - 2, amount, simulate) : ItemStack.EMPTY;
        }
    };

    private final IItemHandler bottomOutputHandler = new IItemHandler() {
        @Override
        public int getSlots() {
            return 2;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return outputSlot(slot);
        }

        @Override
        public int getSlotLimit(int slot) {
            return slot >= 0 && slot < 2 ? 64 : 0;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return false;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return stack.copy();
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return extractFromOutputSlot(slot, amount, simulate);
        }
    };

    private final IItemHandler balancedInputHandler = new IItemHandler() {
        @Override
        public int getSlots() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return slot == 0 ? 64 : 0;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot == 0 && isWorkItemValid(stack);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (slot != 0 || !isWorkItemValid(stack)) return stack.copy();
            int space0 = availableWorkSpace(0, stack);
            int space1 = availableWorkSpace(1, stack);
            var split = AnvilDomainRules.balancedInsertBatch(
                    stack.getCount(), work[0].getCount(), space0, work[1].getCount(), space1);
            int total = split.total();
            if (total <= 0) return stack.copy();
            if (!simulate) {
                if (split.toSlot0() > 0) insertIntoWorkSlot(0, stack, split.toSlot0(), false);
                if (split.toSlot1() > 0) insertIntoWorkSlot(1, stack, split.toSlot1(), false);
            }
            return total >= stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - total);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }
    };

    private final Map<AnvilDomainRules.IoRole, IItemHandler> inputHandlers =
            new EnumMap<>(AnvilDomainRules.IoRole.class);

    private IItemHandler handlerForRole(AnvilDomainRules.IoRole role) {
        if (role == AnvilDomainRules.IoRole.BOTTOM_OUTPUT) return bottomOutputHandler;
        if (role == AnvilDomainRules.IoRole.BALANCED_INPUT) return balancedInputHandler;
        return inputHandlers.computeIfAbsent(role, InputSideHandler::new);
    }

    private final class InputSideHandler implements IItemHandler {
        private final AnvilDomainRules.IoRole role;

        InputSideHandler(AnvilDomainRules.IoRole role) {
            this.role = role;
        }

        @Override
        public int getSlots() {
            return 2;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return workpiece(slot);
        }

        @Override
        public int getSlotLimit(int slot) {
            return slot >= 0 && slot < 2 ? 64 : 0;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            if (!isWorkItemValid(stack)) return false;
            return switch (role) {
                case SMALL_END_SLOT0 -> slot == 0;
                case BIG_END_SLOT1 -> slot == 1;
                case BALANCED_INPUT, BOTTOM_OUTPUT -> false;
            };
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (!isItemValid(slot, stack)) return stack.copy();
            return insertIntoWorkSlot(slot, stack, stack.getCount(), simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }
    }

    @Override
    protected @Nullable IItemHandler getItemCapability(@Nullable Direction side) {
        if (side == null) return unsidedHandler;
        Direction facing = getBlockState().getValue(MaterialAnvilBlock.FACING);
        return handlerForRole(AnvilRules.ioRole(facing, side));
    }

    @Override
    public void setBlockState(BlockState state) {
        Direction oldFacing = getBlockState().hasProperty(MaterialAnvilBlock.FACING)
                ? getBlockState().getValue(MaterialAnvilBlock.FACING)
                : Direction.NORTH;
        super.setBlockState(state);
        Direction newFacing = state.hasProperty(MaterialAnvilBlock.FACING)
                ? state.getValue(MaterialAnvilBlock.FACING)
                : Direction.NORTH;
        if (oldFacing != newFacing) {
            invalidateBlockCapabilities();
        }
    }

    public MaterialAnvilBlockEntity(BlockPos pos, BlockState state) {
        super(gregtech.content.registry.GTBlockEntities.MATERIAL_ANVIL.get(), pos, state);
        durability = ((MaterialAnvilBlock) state.getBlock()).durability();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, MaterialAnvilBlockEntity anvil) {
        if (anvil.output[0].isEmpty() && anvil.output[1].isEmpty()) {
            anvil.outputDirty = false;
            return;
        }
        if (!anvil.outputDirty && level.getGameTime() % 4 != 0) return;
        anvil.outputDirty = false;
        anvil.pushOutputDown(level, pos);
    }

    private void pushOutputDown(Level level, BlockPos pos) {
        BlockPos belowPos = pos.below();
        if (!level.hasChunkAt(belowPos)) return;
        var belowBe = level.getBlockEntity(belowPos);
        if (belowBe == null || belowBe.isRemoved()) return;
        IItemHandler target = BlockCapabilities.itemHandler(belowBe, Direction.UP);
        if (target == null) return;
        boolean moved = false;
        for (int i = 0; i < output.length; i++) {
            if (output[i].isEmpty()) continue;
            ItemStack remainder = ItemHandlerHelper.insertItemStacked(target, output[i], false);
            if (remainder.getCount() != output[i].getCount()) {
                output[i] = remainder.isEmpty() ? ItemStack.EMPTY : remainder;
                moved = true;
            }
        }
        if (moved) markUpdated();
    }

    /** Place the GT6 workshop's initial hammer without bypassing the two-slot anvil rules. */
    public boolean setDungeonHammer(ItemStack hammer) {
        if (!gregtech.content.tool.AnvilHammerDisplay.isHammer(hammer) || !work[0].isEmpty() || !work[1].isEmpty())
            return false;
        work[0] = hammer.copyWithCount(1);
        markUpdated();
        return true;
    }

    public void interact(Player player, InteractionHand hand, BlockHitResult hit) {
        if (level == null || level.isClientSide || !AnvilRules.canInteract(hit)) return;
        ItemStack held = player.getItemInHand(hand);
        Direction facing = getBlockState().getValue(MaterialAnvilBlock.FACING);
        var target = AnvilRules.target(facing, hit);
        boolean top = target.surface() == AnvilRules.Surface.TOP;
        boolean storedHammer = gregtech.content.tool.AnvilHammerDisplay.isHammer(work[0])
                || gregtech.content.tool.AnvilHammerDisplay.isHammer(work[1]);
        if (storedHammer) {
            if (!top) return;
            int occupied = work[0].isEmpty() ? 1 : 0;
            give(player, work[occupied]);
            work[occupied] = ItemStack.EMPTY;
            markUpdated();
            return;
        }
        if (GTToolHelper.matchesTool(held, GTToolType.HARD_HAMMER)) {
            if (top && work[0].isEmpty() && work[1].isEmpty()) {
                work[target.slot()] = held.copy();
                if (!player.getAbilities().instabuild) held.setCount(0);
                markUpdated();
            } else hammer(player, held, target.surface(), Long.MAX_VALUE);
            return;
        }
        if (!top) {
            splitWork(player);
            return;
        }
        if (!held.isEmpty()
                && !MachineRecipeMaps.Anvil.containsInput(held)
                && !MachineRecipeMaps.AnvilBendSmall.containsInput(held)
                && !MachineRecipeMaps.AnvilBendBig.containsInput(held)) return;
        int slot = target.slot();
        if (held.isEmpty()) {
            // Source falls through to the side split when the aimed half has nothing to take.
            if (work[slot].isEmpty()) {
                if (!work[1 - slot].isEmpty()) {
                    splitWork(player);
                    return;
                }
                if (!output[0].isEmpty() || !output[1].isEmpty()) {
                    for (int i = 0; i < output.length; i++) {
                        if (!output[i].isEmpty()) {
                            give(player, output[i]);
                            output[i] = ItemStack.EMPTY;
                        }
                    }
                    markUpdated();
                }
                return;
            }
            give(player, work[slot]);
            work[slot] = ItemStack.EMPTY;
        } else if (work[slot].isEmpty()) {
            work[slot] = held.copy();
            if (!player.getAbilities().instabuild) held.setCount(0);
        } else if (StackCompat.sameItem(held, work[slot])) {
            int amount = Math.min(held.getCount(), work[slot].getMaxStackSize() - work[slot].getCount());
            work[slot].grow(amount);
            if (!player.getAbilities().instabuild) held.shrink(amount);
        }
        markUpdated();
    }

    /** GT6 side interaction: divide the single occupied slot evenly, returning an odd remainder. */
    private void splitWork(Player player) {
        if (work[0].isEmpty() == work[1].isEmpty()) return;
        int source = work[0].isEmpty() ? 1 : 0;
        if ((work[source].getCount() & 1) != 0) give(player, work[source].split(1));
        if (work[source].getCount() > 1) {
            work[source].setCount(work[source].getCount() / 2);
            work[1 - source] = work[source].copy();
        }
        if (work[source].isEmpty()) work[source] = ItemStack.EMPTY;
        markUpdated();
    }

    @Override
    public boolean supportsPoweredHammer(Direction side) {
        return true;
    }

    @Override
    public long usePoweredHammer(Direction side, long budget, int quality) {
        if (level == null || level.isClientSide) return 0;
        var facing = getBlockState().getValue(MaterialAnvilBlock.FACING);
        return usePoweredHammer(AnvilRules.surface(facing, side, .5, true), budget, quality);
    }

    public long usePoweredHammer(AnvilRules.Surface surface, long budget, int quality) {
        if (level == null || level.isClientSide) return 0;
        return hammer(null, ItemStack.EMPTY, surface, budget);
    }

    private record AnvilMatch(Recipe recipe, ItemStack[] remaining, long baseWear) {}

    /** Wear needed by the first ready automated recipe on {@code surface}, or 0 if idle/backpressured. */
    public long requiredPoweredHammerWear(AnvilRules.Surface surface) {
        if (level == null) return 0;
        AnvilMatch match = findMatchingRecipe(surface, Long.MAX_VALUE, true);
        return match == null ? 0 : match.baseWear();
    }

    /**
     * Shared candidate-narrowed recipe selector for both pre-strike demand checks and actual hammer
     * strikes. Uses {@link RecipeMap#admissionCandidates} instead of scanning all rows while
     * preserving mirrored workpieces, empty-slot markers, catalysts, and output backpressure.
     */
    @Nullable
    private AnvilMatch findMatchingRecipe(AnvilRules.Surface surface, long budget, boolean checkOutputSpace) {
        if (durability == 0 || (work[0].isEmpty() && work[1].isEmpty())) return null;
        RecipeMap map = recipeMapFor(surface);
        if (work[0].isEmpty()) {
            return matchCandidates(map.admissionCandidates(work[1]), null, budget, checkOutputSpace);
        }
        List<Recipe> first = map.admissionCandidates(work[0]);
        AnvilMatch match = matchCandidates(first, null, budget, checkOutputSpace);
        if (match != null || work[1].isEmpty() || StackCompat.sameItem(work[0], work[1])) {
            return match;
        }
        return matchCandidates(map.admissionCandidates(work[1]), first, budget, checkOutputSpace);
    }

    @Nullable
    private AnvilMatch matchCandidates(
            List<Recipe> candidates, @Nullable List<Recipe> alreadyChecked, long budget, boolean checkOutputSpace) {
        for (Recipe recipe : candidates) {
            if (alreadyChecked != null && containsIdentity(alreadyChecked, recipe)) continue;
            if (!recipe.enabled
                    || recipe.fakeRecipe
                    || recipe.fluidInputs.length != 0
                    || recipe.fluidOutputs.length != 0) continue;
            long baseWear = AnvilRules.wear(recipe.energyPerTick, recipe.durationTicks, 0, 0);
            if (baseWear > budget) continue;
            ItemStack[] remaining = consume(recipe);
            if (remaining == null) continue;
            if (checkOutputSpace && !canFitOutputs(recipe)) continue;
            return new AnvilMatch(recipe, remaining, baseWear);
        }
        return null;
    }

    private static boolean containsIdentity(List<Recipe> list, Recipe target) {
        for (int i = 0, size = list.size(); i < size; i++) {
            if (list.get(i) == target) return true;
        }
        return false;
    }

    private static RecipeMap recipeMapFor(AnvilRules.Surface surface) {
        return switch (surface) {
            case TOP -> MachineRecipeMaps.Anvil;
            case SMALL -> MachineRecipeMaps.AnvilBendSmall;
            case BIG -> MachineRecipeMaps.AnvilBendBig;
        };
    }

    private boolean canFitOutputs(Recipe recipe) {
        ItemStack[] sim = {output[0].copy(), output[1].copy()};
        for (int i = 0; i < recipe.itemOutputs.length; i++) {
            ItemStack candidate = recipe.getOutput(i);
            if (candidate.isEmpty()) continue;
            if (insertIntoSlots(sim, candidate) > 0) return false;
        }
        return true;
    }

    /** Inserts as much of {@code stack} as fits into {@code slots} and returns the remaining count. */
    private static int insertIntoSlots(ItemStack[] slots, ItemStack stack) {
        int remaining = stack.getCount();
        int maxStack = Math.min(64, stack.getMaxStackSize());
        for (int i = 0; i < slots.length && remaining > 0; i++) {
            if (!slots[i].isEmpty() && StackCompat.sameItem(slots[i], stack)) {
                int add = Math.min(remaining, maxStack - slots[i].getCount());
                if (add > 0) {
                    slots[i].grow(add);
                    remaining -= add;
                }
            }
        }
        for (int i = 0; i < slots.length && remaining > 0; i++) {
            if (slots[i].isEmpty()) {
                int add = Math.min(remaining, maxStack);
                slots[i] = stack.copyWithCount(add);
                remaining -= add;
            }
        }
        return remaining;
    }

    public void insertIntoOutput(ItemStack stack) {
        if (stack.isEmpty()) return;
        int remaining = insertIntoSlots(output, stack);
        if (remaining < stack.getCount()) {
            outputDirty = true;
        }
        if (remaining > 0) {
            gregtech.engine.inventory.BlockContents.drop(this, stack.copyWithCount(remaining));
        }
    }

    private long hammer(Player player, ItemStack hammer, AnvilRules.Surface surface, long budget) {
        AnvilMatch match = findMatchingRecipe(surface, budget, player == null);
        if (match == null) return 0;
        Recipe recipe = match.recipe();
        work[0] = match.remaining()[0];
        work[1] = match.remaining()[1];
        for (int i = 0; i < recipe.itemOutputs.length; i++) {
            long count = recipe.rollOutputCount(i, 1, level.random::nextInt);
            if (count == 0) continue;
            ItemStack produced = recipe.getOutput(i);
            produced.setCount((int) count);
            if (player == null) insertIntoOutput(produced);
            else give(player, produced);
        }
        var fatigue = player == null ? null : player.getEffect(net.minecraft.world.effect.MobEffects.DIG_SLOWDOWN);
        var haste = player == null ? null : player.getEffect(net.minecraft.world.effect.MobEffects.DIG_SPEED);
        double power = Math.abs((double) recipe.energyPerTick) * recipe.durationTicks;
        long wear = AnvilRules.wear(
                recipe.energyPerTick,
                recipe.durationTicks,
                fatigue == null ? 0 : fatigue.getAmplifier() + 1,
                haste == null ? 0 : haste.getAmplifier() + 1);
        durability = Math.max(0, durability - Math.min(durability, wear));
        if (player != null)
            GTToolHelper.damageForUse(
                    hammer, (int) Math.min(Integer.MAX_VALUE, Math.max(1, (wear + 9999.0) / 10000)), player);
        if (player != null) player.causeFoodExhaustion((float) Math.min(Float.MAX_VALUE, power / 5000));
        level.playSound(
                null,
                worldPosition,
                net.minecraft.sounds.SoundEvents.ANVIL_USE,
                net.minecraft.sounds.SoundSource.BLOCKS,
                1,
                1);
        markUpdated();
        if (durability == 0) {
            for (int i = 0; i < work.length; i++) {
                give(player, work[i]);
                work[i] = ItemStack.EMPTY;
            }
            for (int i = 0; i < output.length; i++) {
                give(player, output[i]);
                output[i] = ItemStack.EMPTY;
            }
            var material = ((MaterialAnvilBlock) getBlockState().getBlock()).material();
            give(
                    player,
                    gregtech.content.registry.GTItems.getStack(
                            gregtech.content.data.MaterialPrefix.scrapGt, material, 48 + level.random.nextInt(16)));
            level.removeBlock(worldPosition, false);
        }
        return wear;
    }

    public ItemStack workpiece(int slot) {
        return slot >= 0 && slot < 2 ? work[slot].copy() : ItemStack.EMPTY;
    }

    public ItemStack outputSlot(int slot) {
        return slot >= 0 && slot < 2 ? output[slot].copy() : ItemStack.EMPTY;
    }

    private void markUpdated() {
        super.setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        writeWithoutMetadata(tag, lookup);
    }

    @Override
    public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    private ItemStack[] consume(Recipe recipe) {
        return gregtech.content.tool.AnvilWorkInputs.consume(work, recipe);
    }

    private void give(Player player, ItemStack item) {
        if (player == null) gregtech.engine.inventory.BlockContents.drop(this, item);
        else if (!item.isEmpty() && !player.addItem(item)) player.drop(item, false);
    }

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        tag.putLong("gt.durability", durability);
        for (int i = 0; i < 2; i++) tag.put("gt.work" + i, NbtCompat.saveItem(work[i], lookup));
        for (int i = 0; i < 2; i++) tag.put("gt.out" + i, NbtCompat.saveItem(output[i], lookup));
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        if (tag.contains("gt.durability"))
            durability = Math.max(
                    0, Math.min(((MaterialAnvilBlock) getBlockState().getBlock()).durability(), tag.getLong("gt.durability")));
        for (int i = 0; i < 2; i++) work[i] = NbtCompat.readItem(tag.getCompound("gt.work" + i), lookup);
        for (int i = 0; i < 2; i++)
            output[i] = tag.contains("gt.out" + i)
                    ? NbtCompat.readItem(tag.getCompound("gt.out" + i), lookup)
                    : ItemStack.EMPTY;
        outputDirty = !output[0].isEmpty() || !output[1].isEmpty();
    }

    @Override
    public void dropContents() {
        if (level == null || level.isClientSide) return;
        for (int i = 0; i < work.length; i++) {
            gregtech.engine.inventory.BlockContents.drop(this, work[i]);
            work[i] = ItemStack.EMPTY;
        }
        for (int i = 0; i < output.length; i++) {
            gregtech.engine.inventory.BlockContents.drop(this, output[i]);
            output[i] = ItemStack.EMPTY;
        }
        setChanged();
    }
}
