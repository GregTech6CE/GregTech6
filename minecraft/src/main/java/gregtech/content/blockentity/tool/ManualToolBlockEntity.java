package gregtech.content.blockentity.tool;

import gregtech.bridge.blockentity.GTBlockEntity;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.machine.NativeMachinePorts;
import gregtech.engine.machine.runtime.SidedPort;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeInputs;
import gregtech.engine.recipe.RecipeMap;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Manual tool stations (GT6 mortar / grind stone / sifting table): one work
 * slot for sifting; mortar and grindstone process the item in the player's hand.
 */
public class ManualToolBlockEntity extends GTBlockEntity {

    public enum Kind {
        MORTAR("Mortar"),
        GRINDSTONE("Sharpening"),
        SIFTING("Sifting");

        final String map;

        Kind(String map) {
            this.map = map;
        }

        public RecipeMap recipeMap() {
            return switch (this) {
                case MORTAR -> MachineRecipeMaps.Mortar;
                case GRINDSTONE -> MachineRecipeMaps.Sharpening;
                case SIFTING -> MachineRecipeMaps.Sifting;
            };
        }
    }

    private final net.minecraft.core.NonNullList<ItemStack> outputs =
            net.minecraft.core.NonNullList.withSize(gregtech.engine.tool.ManualWorkRules.OUTPUTS, ItemStack.EMPTY);
    private int stoneUses;
    private ItemStack lastHeld = ItemStack.EMPTY;
    private java.util.UUID siftingPlayer;

    private final Kind kind;
    private ItemStack work = ItemStack.EMPTY;
    private int progress;
    private final @Nullable SidedPort<GTItemHandler> automation;
    private boolean attached, suspended, loading;

    public int workProgress() {
        return progress;
    }

    public java.util.List<ItemStack> outputSnapshot() {
        return outputs.stream().map(ItemStack::copy).toList();
    }

    /**
     * GT6's sifting table inventory: slot 0 is the input, slots 1-12 hold one craft's outputs.
     * Automation may only fill the input and drain the outputs; the manual path keeps its own
     * stack-sized insertion.
     */
    private final class AutomationHandler implements GTItemHandler {
        @Override
        public int getSlots() {
            return 1 + outputs.size();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            if (slot == 0) return work;
            return slot > 0 && slot <= outputs.size() ? outputs.get(slot - 1) : ItemStack.EMPTY;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (kind != Kind.SIFTING || slot != 0 || stack.isEmpty() || !work.isEmpty() || !isItemValid(slot, stack)) {
                return stack;
            }
            if (!simulate) {
                work = stack.copyWithCount(1);
                progress = 0;
                markUpdated();
            }
            return stack.copyWithCount(stack.getCount() - 1);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (slot < 1 || slot > outputs.size() || amount <= 0) return ItemStack.EMPTY;
            ItemStack stored = outputs.get(slot - 1);
            if (stored.isEmpty()) return ItemStack.EMPTY;
            ItemStack taken = stored.copyWithCount(Math.min(amount, stored.getCount()));
            if (!simulate) {
                if (taken.getCount() >= stored.getCount()) outputs.set(slot - 1, ItemStack.EMPTY);
                else stored.shrink(taken.getCount());
                markUpdated();
            }
            return taken;
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot == 0 && !stack.isEmpty() && recipe(stack.copyWithCount(1)) != null;
        }
    }

    public ManualToolBlockEntity(BlockPos pos, BlockState state) {
        super(gregtech.content.registry.GTBlockEntities.MANUAL_TOOL.get(), pos, state);
        this.kind = state.getBlock() instanceof gregtech.content.block.tool.ManualToolBlock tool
                ? tool.kind()
                : Kind.MORTAR;
        if (kind == Kind.SIFTING) {
            var slots = new AutomationHandler();
            automation = NativeMachinePorts.items(
                    this::accessible, () -> level instanceof ServerLevel && checkBinding(), side -> slots);
        } else automation = null;
    }

    public Kind kind() {
        return kind;
    }

    private boolean accessible() {
        if (loading
                || suspended
                || isRemoved()
                || level == null
                || level instanceof ServerLevel server && !server.getServer().isSameThread()) return false;
        // Placement may query the table before onLoad, but setLevel alone is not a binding.
        return attached || checkBinding();
    }

    private boolean checkBinding() {
        attached = level.hasChunkAt(worldPosition) && level.getBlockEntity(worldPosition) == this;
        return attached;
    }

    @Override
    protected @Nullable GTItemHandler getItemCapability(@Nullable Direction side) {
        return automation != null && accessible() ? automation.view(side) : null;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (automation == null || isRemoved()) return;
        reviveBlockCapabilities();
        suspended = false;
        attached = false;
        invalidateBlockCapabilities();
    }

    @Override
    public void onChunkUnloaded() {
        suspended = true;
        try {
            if (automation != null) invalidateBlockCapabilities();
        } finally {
            super.onChunkUnloaded();
        }
    }

    @Override
    public void setRemoved() {
        suspended = true;
        super.setRemoved();
    }

    public ItemStack work() {
        return work;
    }

    /** GT6's workshop grindstone starts with 1..4 abrasive uses (its NBT_STATE). */
    public boolean setDungeonGrindstoneUses(int uses) {
        if (kind != Kind.GRINDSTONE || uses < 1 || uses > 4 || stoneUses != 0) return false;
        stoneUses = uses;
        markUpdated();
        return true;
    }

    public int stoneUses() {
        return stoneUses;
    }

    private RecipeMap map() {
        return kind.recipeMap();
    }

    /** Keep old saved work retrievable while replacing the former generic four-click machine. */
    public ItemStack retrieve() {
        ItemStack out = work;
        work = ItemStack.EMPTY;
        siftingPlayer = null;
        progress = 0;
        markUpdated();
        return out;
    }

    enum SiftAction {
        NONE,
        COLLECT_OUTPUTS,
        RETRIEVE_WORK,
        LOAD_AND_START,
        RESUME
    }

    record SiftStep(int progress, boolean complete) {}

    static SiftAction siftAction(
            boolean hasOutputs,
            boolean sneaking,
            boolean heldEmpty,
            boolean hasWork,
            net.minecraft.core.Direction side,
            boolean siftable) {
        if (hasOutputs) return SiftAction.COLLECT_OUTPUTS;
        if (sneaking && heldEmpty && hasWork) return SiftAction.RETRIEVE_WORK;
        if (side != net.minecraft.core.Direction.UP) return SiftAction.NONE;
        if (!hasWork) return siftable ? SiftAction.LOAD_AND_START : SiftAction.NONE;
        return SiftAction.RESUME;
    }

    @Nullable
    static java.util.UUID nextSiftingPlayerAfterCollect(
            net.minecraft.core.Direction side, boolean sneaking, boolean hasWork, java.util.UUID playerId) {
        return side == net.minecraft.core.Direction.UP && !sneaking && hasWork ? playerId : null;
    }

    static SiftStep stepSift(int currentProgress, boolean instabuild, int hasteAmplifier, int fatigueAmplifier) {
        int next = currentProgress + gregtech.engine.tool.ManualWorkRules.siftIncrement(hasteAmplifier);
        int threshold = gregtech.engine.tool.ManualWorkRules.siftThreshold(fatigueAmplifier);
        return new SiftStep(next, instabuild || next >= threshold);
    }

    private boolean hasOutputs() {
        for (ItemStack stack : outputs) if (!stack.isEmpty()) return true;
        return false;
    }

    private void collectOutputs(Player player) {
        for (int i = 0; i < outputs.size(); i++) {
            give(player, outputs.get(i));
            outputs.set(i, ItemStack.EMPTY);
        }
        markUpdated();
    }

    public void interact(Player player, net.minecraft.world.InteractionHand hand, net.minecraft.core.Direction side) {
        if (level == null || level.isClientSide) return;
        ItemStack held = player.getItemInHand(hand);
        if (kind == Kind.SIFTING) {
            boolean occupiedOutputs = hasOutputs();
            boolean occupiedWork = !work.isEmpty();
            boolean siftable = !occupiedOutputs
                    && !occupiedWork
                    && side == net.minecraft.core.Direction.UP
                    && recipe(held) != null;
            switch (siftAction(
                    occupiedOutputs, player.isShiftKeyDown(), held.isEmpty(), occupiedWork, side, siftable)) {
                case COLLECT_OUTPUTS -> {
                    collectOutputs(player);
                    siftingPlayer = nextSiftingPlayerAfterCollect(
                            side, player.isShiftKeyDown(), !work.isEmpty(), player.getUUID());
                }
                case RETRIEVE_WORK -> give(player, retrieve());
                case LOAD_AND_START -> {
                    work = held.copy();
                    if (!player.getAbilities().instabuild) held.setCount(0);
                    progress = 0;
                    siftingPlayer = player.getUUID();
                    markUpdated();
                }
                case RESUME -> siftingPlayer = player.getUUID();
                case NONE -> {}
            }
            return;
        }
        if (player.isShiftKeyDown() && held.isEmpty() && !work.isEmpty()) {
            give(player, retrieve());
            return;
        }
        if (kind == Kind.GRINDSTONE) {
            if (held.isEmpty()) {
                progress = 0;
                return;
            }
            if (stoneUses <= 0) {
                stoneUses = abrasiveUses(held);
                if (stoneUses > 0) {
                    if (!player.getAbilities().instabuild) held.shrink(1);
                    progress = 0;
                    markUpdated();
                }
                return;
            }
            if (!StackCompat.sameItem(lastHeld, held)) {
                progress = 0;
                lastHeld = held.copyWithCount(1);
            }
            if (!player.getAbilities().instabuild && ++progress < gregtech.engine.tool.ManualWorkRules.GRIND_CLICKS)
                return;
            int enchantmentXp = removableEnchantmentXp(held);
            if (enchantmentXp > 0) {
                ItemStack result = held.copyWithCount(1);
                int xp = enchantmentXp;
                gregtech.bridge.stack.EnchantmentCompat.clear(result);
                if (!player.getAbilities().instabuild) held.shrink(1);
                give(player, result);
                if (xp > 0 && level instanceof net.minecraft.server.level.ServerLevel server)
                    net.minecraft.world.entity.ExperienceOrb.award(
                            server,
                            net.minecraft.world.phys.Vec3.atCenterOf(worldPosition)
                                    .add(0, .75, 0),
                            xp);
                player.causeFoodExhaustion(.5F);
                progress = 0;
                markUpdated();
                return;
            }
        }
        craft(player, held, false);
    }

    private static int removableEnchantmentXp(ItemStack held) {
        // GT6 excludes its own material-enchanted tools/ammo and refuses cursed items; books use a different tag.
        if (gregtech.engine.tool.ToolRepairGuard.blocksDisenchant(held)
                || !held.isEnchanted()
                || held.is(net.minecraft.world.item.Items.ENCHANTED_BOOK)) return 0;
        if (gregtech.bridge.stack.EnchantmentCompat.hasCurse(held)) return 0;
        int sum = gregtech.bridge.stack.EnchantmentCompat.minCostSum(held);
        return (sum + 1) / 2;
    }

    public void tickSifting() {
        if (kind != Kind.SIFTING
                || !(level instanceof ServerLevel)
                || !accessible()
                || siftingPlayer == null
                || !gregtech.engine.tool.ManualWorkRules.siftDue(level.getGameTime())) return;
        Player player = level.getPlayerByUUID(siftingPlayer);
        if (player == null
                || player.distanceToSqr(worldPosition.getX() + .5, worldPosition.getY() + .5, worldPosition.getZ() + .5)
                        > 64
                || !(player.pick(5, 1, false) instanceof net.minecraft.world.phys.BlockHitResult hit)
                || !hit.getBlockPos().equals(worldPosition)
                || hit.getDirection() != net.minecraft.core.Direction.UP) {
            siftingPlayer = null;
            return;
        }
        if (work.isEmpty() || hasOutputs()) return;
        var haste = player.getEffect(net.minecraft.world.effect.MobEffects.DIG_SPEED);
        var fatigue = player.getEffect(net.minecraft.world.effect.MobEffects.DIG_SLOWDOWN);
        SiftStep step = stepSift(
                progress,
                player.getAbilities().instabuild,
                haste == null ? -1 : haste.getAmplifier(),
                fatigue == null ? -1 : fatigue.getAmplifier());
        progress = step.progress();
        player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        if (step.complete()) {
            craft(player, work, true);
        } else {
            level.playSound(null, worldPosition, SoundEvents.SAND_HIT, SoundSource.BLOCKS, 0.5F, 1.0F);
            markUpdated();
        }
    }

    private static int abrasiveUses(ItemStack stack) {
        var form = ItemMaterialForms.nativeItemForm(stack);
        if (form != null && form.name().equals("stone"))
            return gregtech.engine.tool.ManualWorkRules.abrasiveUses(
                    form.material().getName());
        return stack.is(gregtech.bridge.platform.Mc.sandstoneItemsTag()) ? 8 : 0;
    }

    private record Batch(Recipe recipe, int remaining) {}

    private Batch recipe(ItemStack input) {
        if (input.isEmpty()) return null;
        var items = List.of(input);
        return map().planRecipe(items, List.of(), row -> {
            if (row.energyPerTick < -gregtech.engine.tool.ManualWorkRules.MAX_GU
                    || row.energyPerTick > gregtech.engine.tool.ManualWorkRules.MAX_GU
                    || row.itemInputs.length != 1) return null;
            var rest = RecipeInputs.consume(row, items, List.of(), 1);
            if (rest == null || rest.items().get(0).getCount() == input.getCount()) return null;
            return new Batch(row, rest.items().get(0).getCount());
        });
    }

    private void craft(Player player, ItemStack input, boolean retainOutputs) {
        var batch = recipe(input);
        progress = 0;
        if (batch == null) {
            if (kind == Kind.SIFTING) siftingPlayer = null;
            markUpdated();
            return;
        }
        Recipe recipe = batch.recipe();
        // Installed sifter input is inventory, even when its current operator is creative.
        if (retainOutputs || !player.getAbilities().instabuild) input.setCount(batch.remaining());
        for (int i = 0; i < recipe.itemOutputs.length; i++) {
            long count = recipe.rollOutputCount(i, 1, level.random::nextInt);
            if (count == 0) continue;
            ItemStack out = recipe.getOutput(i);
            out.setCount((int) count);
            if (retainOutputs && i < outputs.size()) outputs.set(i, out);
            else give(player, out);
        }
        if (kind == Kind.GRINDSTONE && !player.getAbilities().instabuild) stoneUses--;
        double divisor = gregtech.engine.tool.ManualWorkRules.exhaustionDivisor(kind.name());
        player.causeFoodExhaustion((float) (Math.abs((double) recipe.energyPerTick) * recipe.durationTicks / divisor));
        level.playSound(
                null,
                worldPosition,
                kind == Kind.SIFTING ? SoundEvents.SAND_BREAK : SoundEvents.STONE_HIT,
                SoundSource.BLOCKS,
                1F,
                1F);
        markUpdated();
    }

    private static void give(Player player, ItemStack stack) {
        if (!stack.isEmpty() && !player.addItem(stack)) player.drop(stack, false);
    }

    private void markUpdated() {
        setChanged();
        if (level != null && !level.isClientSide) {
            if (kind == Kind.GRINDSTONE) {
                var state = getBlockState();
                var property = gregtech.content.block.tool.ManualToolBlock.STONE;
                if (state.getValue(property) != (stoneUses > 0))
                    level.setBlockAndUpdate(worldPosition, state.setValue(property, stoneUses > 0));
            }
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    public void dropContents() {
        // onRemove runs before native removal, and spawning an item can reenter a retained handler.
        suspended = true;
        if (level == null || level.isClientSide) return;
        var input = work;
        work = ItemStack.EMPTY;
        var drops = outputSnapshot();
        outputs.clear();
        var center = net.minecraft.world.phys.Vec3.atCenterOf(worldPosition);
        for (var stack : drops) gregtech.util.GTItemDrops.dropItemStack(level, center.x, center.y, center.z, stack);
        gregtech.util.GTItemDrops.dropItemStack(level, center.x, center.y, center.z, input);
    }

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        tag.putInt("gt.progress", progress);
        tag.putInt("gt.stone_uses", stoneUses);
        NbtCompat.saveAllItems(tag, outputs, lookup);
        if (!work.isEmpty()) tag.put("gt.work", NbtCompat.saveItem(work, lookup));
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        loading = true;
        try {
            progress = tag.getInt("gt.progress");
            stoneUses = Math.max(0, tag.getInt("gt.stone_uses"));
            NbtCompat.loadAllItems(tag, outputs, lookup);
            work = tag.contains("gt.work") ? NbtCompat.readItem(tag.getCompound("gt.work"), lookup) : ItemStack.EMPTY;
        } finally {
            loading = false;
        }
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        saveEntityAdditional(tag, lookup);
    }
}
