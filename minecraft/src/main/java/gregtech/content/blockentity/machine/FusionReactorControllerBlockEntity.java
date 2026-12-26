package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.content.block.machine.*;
import gregtech.content.data.GregTechTags;
import gregtech.content.multiblock.*;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.machine.MachineEnergyPort.StartupCharge;
import gregtech.engine.multiblock.*;
import gregtech.engine.multiblock.tracking.PatternMatch;
import gregtech.engine.multiblock.tracking.StructureClaims;
import gregtech.engine.multiblock.tracking.StructureTracking;
import gregtech.engine.recipe.*;
import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Dedicated GT6 fusion executor: input reservation, LU startup, timed EU output and retained products. */
public class FusionReactorControllerBlockEntity extends LargeRecipeMachineBlockEntity {
    private final PartBindings<BlockPos, MultiblockLayout.Role> fusionBindings = new PartBindings<>();
    private static final long MAX_LU_PACKET = 16384;
    private final StartupCharge charge = new StartupCharge(MAX_LU_PACKET);
    private long progress, duration, outputEU;
    private MachineWorkOutputs products;

    @Override
    public java.util.List<ItemStack> inspectionPendingItems() {
        return products == null ? java.util.List.of() : products.inspectionItems(24);
    }

    @Override
    public java.util.List<FluidAmount> inspectionPendingFluids() {
        return products == null ? java.util.List.of() : products.inspectionFluids(16);
    }

    @Override
    public int inspectionPendingItemCount() {
        return products == null ? 0 : products.pendingItemStacks();
    }

    private Recipe continuousRecipe;
    private boolean running;

    public FusionReactorControllerBlockEntity(
            net.minecraft.world.level.block.entity.BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        setSpec(((BasicMachineBlock) state.getBlock()).basicSpec());
    }

    @Override
    public boolean applyStructure(PatternMatch match) {
        if (level == null || isRemoved()) return false;
        var candidates = new LinkedHashMap<BlockPos, MultiblockLayout.Role>();
        for (var fixed : match.fixedCells()) {
            var cell = fixed.cell();
            if (cell.role() != MultiblockLayout.Role.AIR) candidates.put(fixed.pos(), cell.role());
        }
        return StructureClaims.update(
                        this,
                        fusionBindings,
                        candidates,
                        p -> ((MultiblockPortBlockEntity) level.getBlockEntity(p)).canBind(worldPosition),
                        (p, r) -> ((MultiblockPortBlockEntity) level.getBlockEntity(p)).bind(worldPosition, r),
                        this::releaseFusionPart)
                != StructureClaims.Result.FAILED;
    }

    @Override
    public void applyIncompleteStructure(PatternMatch match) {
        if (level == null || isRemoved()) return;
        var candidates = new LinkedHashMap<BlockPos, MultiblockLayout.Role>();
        for (var fixed : match.fixedCells()) {
            if (fixed.cell().role() != MultiblockLayout.Role.AIR
                    && level.getBlockEntity(fixed.pos()) instanceof MultiblockPortBlockEntity part
                    && part.canBind(worldPosition))
                candidates.put(fixed.pos(), fixed.cell().role());
        }
        StructureClaims.update(
                this,
                fusionBindings,
                candidates,
                p -> ((MultiblockPortBlockEntity) level.getBlockEntity(p)).canBind(worldPosition),
                (p, r) -> ((MultiblockPortBlockEntity) level.getBlockEntity(p)).bind(worldPosition, r),
                this::releaseFusionPart);
    }

    @Override
    public void releaseStructureClaims() {
        fusionBindings.clear(this::releaseFusionPart);
        StructureClaims.cleared(this);
    }

    private void releaseFusionPart(BlockPos pos) {
        if (level != null
                && level.hasChunkAt(pos)
                && level.getBlockEntity(pos) instanceof MultiblockPortBlockEntity part) part.release(worldPosition);
    }

    @Override
    public void setRemoved() {
        if (!StructureTracking.unloading(this)) fusionBindings.clear(this::releaseFusionPart);
        super.setRemoved();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, FusionReactorControllerBlockEntity be) {
        be.beginMachineChanges();
        try {
            be.tickFusion();
        } finally {
            be.endMachineChanges();
        }
    }

    private void tickFusion() {
        if (level == null || level.isClientSide || isRemoved()) return;
        boolean wasPassive = activity.running(), wasProcessing = activity.active();
        beginCoverTick();
        boolean formed = structureOk();
        boolean allowed = sampleControls(formed);
        running = false;
        activity.stop();
        try {
            if (!allowed) {
                continuousRecipe = null;
                return;
            }
            activity.run(false);
            if (products == null && !startRecipe()) return;
            if (!charge.ready()) return;
            activity.run(true);
            if (progress < duration) {
                running = true;
                if (outputEU > 0) emitFusionEnergy();
                if (isRemoved()) return;
                progress++;
            }
            if (progress >= duration && products.flush(inventory(), inputSlots(), getTanksOutput())) {
                activity.complete();
                products = null;
                duration = 0;
                progress = 0;
                outputEU = 0;
                // A continuously supplied, identical reaction retains its startup charge.
                startRecipe();
            }
            setChanged();
        } finally {
            if (!isRemoved()) {
                if (activity.running() != wasPassive || activity.active() != wasProcessing) setChanged();
                updateActivity();
                if (formed && !isRemoved()) tickCovers(level, worldPosition);
                updateCoverSignals();
            }
        }
    }

    private Recipe availableRecipe() {
        var items = inventoryStorage().inputItems();
        var fluids = inventoryStorage().inputFluids();
        var recipe = recipeMap().findRecipe(items, fluids, false, inputSlots(), 0);
        return recipe != null && recipe.energyPerTick <= 0 && recipe.energyPerTick != Long.MIN_VALUE ? recipe : null;
    }

    @Override
    public gregtech.content.cover.MachineCoverSpec.State coverState() {
        return activity.state(products != null || level != null && availableRecipe() != null);
    }

    @Override
    protected long controlProgress() {
        return progress;
    }

    @Override
    protected long controlProgressMax() {
        return duration;
    }

    @Override
    protected long controlProgressPerTick() {
        return products != null && charge.ready() && progress < duration ? 1 : 0;
    }

    @Override
    protected void onControlStopped() {
        running = false;
        activity.clearCompletion();
    }

    @Override
    protected void resetProcessingWithTool() {
        super.resetProcessingWithTool();
        products = null;
        continuousRecipe = null;
        charge.begin(0, false);
        progress = duration = outputEU = 0;
        running = false;
        activity.clearCompletion();
        updateActivity();
    }

    private boolean startRecipe() {
        if (!toolModeAllowsStart()) return false;
        var items = inventoryStorage().inputItems();
        var fluids = inventoryStorage().inputFluids();
        var recipe = recipeMap().findRecipe(items, fluids, false, inputSlots(), 0);
        if (recipe == null || recipe.energyPerTick > 0 || recipe.energyPerTick == Long.MIN_VALUE) {
            continuousRecipe = null;
            return false;
        }
        var remaining = RecipeInputs.consume(recipe, items, fluids, 1);
        if (remaining == null) {
            continuousRecipe = null;
            return false;
        }
        products = MachineWorkOutputs.roll(recipe, 1, level.random::nextInt);
        for (int i = 0; i < items.size(); i++)
            inventory().setStackInSlot(i, remaining.items().get(i));
        inventoryStorage().consumeFluids(fluids, remaining.fluids(), false);
        charge.begin(recipe.specialValue, continuousRecipe == recipe);
        continuousRecipe = recipe;
        progress = 0;
        duration = recipe.durationTicks;
        outputEU = -recipe.energyPerTick;
        setChanged();
        return true;
    }

    private void emitFusionEnergy() {
        var center = worldPosition.relative(
                getBlockState().getValue(BasicMachineBlock.FACING).getOpposite(), 2);
        for (var direction : Direction.Plane.HORIZONTAL) {
            var port = center.relative(direction, 9);
            if (gregtech.engine.multiblock.StructurePortHandlers.emitEnergy(
                            this, port, direction, GregTechTags.Energy.EU, outputEU, 1)
                    > 0) break;
        }
    }

    private void updateActivity() {
        var state = getBlockState();
        boolean active = products != null;
        if (state.getValue(BasicMachineBlock.RUNNING) != active || state.getValue(BasicMachineBlock.LIT) != running) {
            level.setBlock(
                    worldPosition,
                    state.setValue(BasicMachineBlock.RUNNING, active).setValue(BasicMachineBlock.LIT, running),
                    3);
            StructureTracking.refreshDesigns(this);
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public double getProgressFraction() {
        return duration > 0 ? Math.max(0, Math.min(1, (double) progress / duration)) : 0;
    }

    @Override
    public int getProgressPercent() {
        return duration > 0 ? (int) Math.min(100, 100.0 * progress / duration) : 0;
    }

    public long chargeRemaining() {
        return charge.remaining();
    }

    public long outputEU() {
        return outputEU;
    }

    @Override
    public Collection<EnergyType> getEnergyTypes(Direction side) {
        return List.of();
    }

    @Override
    public boolean isEnergyType(EnergyType type, Direction side, boolean emitting) {
        return false;
    }

    @Override
    public boolean isEnergyAcceptingFrom(EnergyType type, Direction side, boolean theoretical) {
        return false;
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType type, Direction side, boolean theoretical) {
        return false;
    }

    @Override
    public long doInject(EnergyType type, Direction side, long size, long amount, boolean execute) {
        return 0;
    }

    @Override
    public Collection<EnergyType> portEnergyTypes(MultiblockLayout.Role role) {
        return role == MultiblockLayout.Role.ENERGY_INPUT
                ? List.of(GregTechTags.Energy.LU)
                : role == MultiblockLayout.Role.ENERGY_OUTPUT ? List.of(GregTechTags.Energy.EU) : List.of();
    }

    @Override
    public boolean emitsPortEnergy(MultiblockLayout.Role role, EnergyType type) {
        return role == MultiblockLayout.Role.ENERGY_OUTPUT && type == GregTechTags.Energy.EU;
    }

    @Override
    public long portEnergyOutputSize(MultiblockLayout.Role role, EnergyType type) {
        return emitsPortEnergy(role, type) ? 8192 : 0;
    }
    /** Recipe acceptance stays on the TU rule. The spec maximum is the port and tooltip cap. */
    @Override
    protected long inputMinimum() {
        return 1;
    }

    @Override
    protected long inputMaximum() {
        return 16;
    }

    @Override
    public long portEnergyInputRecommended(MultiblockLayout.Role role, EnergyType type) {
        return 8192;
    }

    @Override
    public long portEnergyInputMin(MultiblockLayout.Role role, EnergyType type) {
        return 1;
    }

    @Override
    public long portEnergyInputMax(MultiblockLayout.Role role, EnergyType type) {
        return MAX_LU_PACKET;
    }

    @Override
    public long portEnergyStored(MultiblockLayout.Role role, EnergyType type) {
        return charge.paid();
    }

    @Override
    public long portEnergyCapacity(MultiblockLayout.Role role, EnergyType type) {
        return charge.required();
    }

    @Override
    public long portEnergyDemanded(MultiblockLayout.Role role, EnergyType type, long size) {
        return role == MultiblockLayout.Role.ENERGY_INPUT && type == GregTechTags.Energy.LU ? charge.demand(size) : 0;
    }

    @Override
    public long injectPortEnergy(MultiblockLayout.Role role, EnergyType type, long size, long amount, boolean execute) {
        if (amount < 1
                || portEnergyDemanded(role, type, size) == 0
                || isRemoved()
                || level == null
                || level.isClientSide
                || !isStructureOk()) return 0;
        long accepted = charge.accept(size, amount, execute);
        if (execute && accepted > 0) setChanged();
        return accepted;
    }

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        var job = new CompoundTag();
        job.putLong("charge", charge.remaining());
        job.putLong("totalCharge", charge.required());
        job.putLong("progress", progress);
        job.putLong("duration", duration);
        job.putLong("outputEU", outputEU);
        job.putBoolean("passive", activity.running());
        job.putBoolean("processing", activity.active());
        if (products != null) job.put("products", products.save(lookup));
        tag.put("gt.fusion", job);
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        var job = tag.getCompound("gt.fusion");
        charge.restore(job.getLong("totalCharge"), job.getLong("charge"));
        duration = Math.max(0, job.getLong("duration"));
        progress = Math.max(0, Math.min(duration, job.getLong("progress")));
        outputEU = Math.max(0, job.getLong("outputEU"));
        products = job.contains("products") ? MachineWorkOutputs.load(job.getCompound("products"), lookup) : null;
        continuousRecipe = null;
        running = false;
        activity.stop();
        // Restore only an explicit saved latch. The next tick rechecks the actual structure.
        if (machineControl(null).enabled() && products != null && duration > 0 && job.getBoolean("passive")) {
            activity.run(charge.ready() && job.getBoolean("processing"));
        }
    }
}
