package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.api.machine.BlockFace;
import gregtech.api.platform.machine.MachineControl;
import gregtech.api.sensor.CompressionSensorSource;
import gregtech.content.block.machine.*;
import gregtech.content.cover.CoverUtilityBehaviors.FilterAction;
import gregtech.content.cover.PanelCoverRuntime;
import gregtech.content.data.GregTechTags;
import gregtech.content.multiblock.*;
import gregtech.content.registry.MultiblockRegistration;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.BlockContents;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemHandlerModifiable;
import gregtech.engine.inventory.menu.BasicMachineContainerMenu;
import gregtech.engine.inventory.menu.MachineMenuHost;
import gregtech.engine.machine.BasicMachineSpec;
import gregtech.engine.machine.ControlPanel;
import gregtech.engine.machine.MachineEnergyPort.StartupCharge;
import gregtech.engine.machine.MachineInventory;
import gregtech.engine.machine.MachineObservation;
import gregtech.engine.machine.MachinePorts;
import gregtech.engine.machine.MachineToolSettings;
import gregtech.engine.machine.RecipeProcessor;
import gregtech.engine.multiblock.*;
import gregtech.engine.multiblock.tracking.ClientFormedSync;
import gregtech.engine.multiblock.tracking.LayoutStructures;
import gregtech.engine.multiblock.tracking.PatternMatch;
import gregtech.engine.multiblock.tracking.StructureDefinition;
import gregtech.engine.multiblock.tracking.StructureLink;
import gregtech.engine.multiblock.tracking.StructureTracking;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import gregtech.engine.recipe.*;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Dedicated GT6 fusion executor: input reservation, LU startup, timed EU output and retained products. */
public class FusionReactorControllerBlockEntity extends MachineBlockEntity
        implements MachineMenuHost,
                MachineControl.Provider,
                CompressionSensorSource,
                RecipePanels,
                BlockContents,
                MultiblockPortOwner,
                TrackedMultiblock,
                MultiblockToolTarget {
    private final BasicMachineSpec spec;
    private final StructureLink structure = installStructure(this);
    private final MachineInventory inventory;
    private final MachineToolSettings.Mode mode = new MachineToolSettings.Mode();
    private final MachinePorts ioPorts;
    private final ControlPanel.Activity activity = new ControlPanel.Activity();
    private final ControlPanel control;
    private final BasicMachineCovers covers;
    private boolean structureFormed;
    private static final long MAX_LU_PACKET = 16384;
    private final StartupCharge charge = new StartupCharge(MAX_LU_PACKET);
    private long progress, duration, outputEU;
    private MachineWorkOutputs products;

    private Recipe continuousRecipe;
    private boolean running;

    public FusionReactorControllerBlockEntity(
            BlockEntityType<?> type, BlockPos pos, BlockState state, BasicMachineSpec spec) {
        super(type, pos, state, StateFormat.FLAT_LOCAL);
        this.spec = spec;
        inventory = new MachineInventory(spec.recipeMap(), spec.parallelLimit(), this::inventoryChanged);
        inventory.items().setEmptyInputsOnly(mode::emptyInputsOnly);
        ioPorts = new MachinePorts(
                context,
                inventory,
                spec.faceConfig(),
                () -> getBlockState().getValue(BasicMachineBlock.FACING),
                spec.recipeMap()::containsInput,
                () -> structureFormed,
                this,
                MachinePorts.Access.UNSIDED);
        control = new ControlPanel(
                context,
                activity,
                new ControlPanel.Meters(() -> progress, () -> duration, this::controlProgressPerTick, () -> 0, () -> 0),
                this::setChanged,
                this::stop);
        covers = new BasicMachineCovers(this, control);
        ProtocolSlot.bindRecipe(this, ioPorts, new MachineObservation(context, this, inventory, control) {
            @Override
            protected MachineWorkOutputs pending() {
                return products;
            }
        });
    }

    @Override
    public boolean applyStructure(PatternMatch match) {
        return structure.bind(match, StructureDefinition.ClaimPolicy.ATOMIC);
    }

    @Override
    protected void tickServer(ServerLevel level) {
        boolean wasPassive = activity.running(), wasProcessing = activity.active();
        covers.beginTick();
        boolean formed = structureFormed;
        boolean allowed = control.beginWork(this, activity, formed);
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
                if (!advanceReaction()) return;
            }
            if (progress >= duration && products.flush(inventory(), inputSlots(), inventory.tanksOutput())) {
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
            if (canMutate()) {
                if (activity.running() != wasPassive || activity.active() != wasProcessing) setChanged();
                updateActivity(activity.running() && products != null);
                if (formed && structureFormed && canMutate()) covers.tick(level, worldPosition);
                if (canMutate()) panels().afterTick();
            }
        }
    }

    private Recipe availableRecipe() {
        var items = inventory.matchingInputItems();
        var fluids = inventory.inputFluids();
        var recipe = spec.recipeMap().findRecipe(items, fluids, false, inputSlots(), 0);
        return recipe != null && recipe.energyPerTick <= 0 && recipe.energyPerTick != Long.MIN_VALUE ? recipe : null;
    }

    @Override
    public gregtech.content.cover.MachineCoverSpec.State coverState() {
        return activity.state(products != null || level != null && availableRecipe() != null);
    }

    private long controlProgressPerTick() {
        return products != null && charge.ready() && progress < duration ? 1 : 0;
    }

    private void stop() {
        running = false;
        activity.stop();
        activity.clearCompletion();
        updateActivity(false);
    }

    @Override
    public boolean consumesTool(ItemStack tool) {
        return MachineRecipeTools.consumes(this, tool);
    }

    @Override
    public InteractionResult useMachineTool(Player player, InteractionHand hand, BlockHitResult hit) {
        return MachineRecipeTools.use(this, inventory, mode, this::resetReaction, player, hand, hit);
    }

    private void resetReaction() {
        products = null;
        continuousRecipe = null;
        charge.begin(0, false);
        progress = duration = outputEU = 0;
        stop();
    }

    private boolean startRecipe() {
        if (mode.emptyOutputsOnly() && (inventory.hasItemOutput() || inventory.hasFluidOutput())) return false;
        var items = inventory.matchingInputItems();
        var fluids = inventory.inputFluids();
        var recipe = spec.recipeMap().findRecipe(items, fluids, false, inputSlots(), 0);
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
        inventory.consumeFluids(fluids, remaining.fluids(), false);
        charge.begin(recipe.specialValue, continuousRecipe == recipe);
        continuousRecipe = recipe;
        progress = 0;
        duration = recipe.durationTicks;
        outputEU = -recipe.energyPerTick;
        setChanged();
        return true;
    }

    private boolean advanceReaction() {
        if (!canMutate()) return false;
        if (outputEU > 0) {
            var job = products;
            var center = worldPosition.relative(
                    getBlockState().getValue(BasicMachineBlock.FACING).getOpposite(), 2);
            for (var direction : Direction.Plane.HORIZONTAL) {
                var port = center.relative(direction, 9);
                long sent =
                        StructurePortHandlers.emitEnergy(this, port, direction, GregTechTags.Energy.EU, outputEU, 1);
                // A delivered step belongs to the original reaction, even when its chunk just unloaded.
                if (sent > 0 && products == job) progress++;
                if (!context.revalidate() || products != job) return false;
                if (!control.allows(structureFormed)) {
                    continuousRecipe = null;
                    running = false;
                    activity.stop();
                    setChanged();
                    return false;
                }
                if (sent > 0) return true;
            }
        }
        // Unclaimed output dissipates on a normal reaction tick.
        progress++;
        return true;
    }

    private void updateActivity(boolean active) {
        if (!canMutate()) return;
        var state = getBlockState();
        if (state.getValue(BasicMachineBlock.RUNNING) != active || state.getValue(BasicMachineBlock.LIT) != running) {
            level.setBlock(
                    worldPosition,
                    state.setValue(BasicMachineBlock.RUNNING, active).setValue(BasicMachineBlock.LIT, running),
                    3);
            if (context.revalidate()) StructureTracking.refreshDesigns(this);
        }
    }

    public boolean isRunning() {
        return running;
    }

    @Override
    public double getProgressFraction() {
        return duration > 0 ? Math.max(0, Math.min(1, (double) progress / duration)) : 0;
    }

    public long chargeRemaining() {
        return charge.remaining();
    }

    public long outputEU() {
        return outputEU;
    }

    public StructureDefinition.Declarative createStructureDefinition() {
        return LayoutStructures.definition(this, () -> MultiblockRegistration.layout(this), spec::machineName);
    }

    @Override
    public void structureFormedChanged(boolean formed) {
        structureFormed = formed;
    }

    @Override
    public boolean isStructureOk() {
        return structure.formed();
    }

    @Override
    public int structureDesign(LargeMachineLayouts.Cell cell, BlockPos pos) {
        return LayoutStructures.recipeDesign(this, spec.machineName(), cell);
    }

    @Override
    public void onStructureBroken() {
        structure.broken();
    }

    @Override
    public void applyIncompleteStructure(PatternMatch match) {
        structure.bindForTools(match);
    }

    @Override
    public boolean containsToolPosition(BlockPos pos) {
        return worldPosition.equals(pos)
                || structureDefinition().declaredFootprint(this).contains(pos);
    }

    @Override
    public long useMultiblockTool(UseOnContext context, List<Component> messages) {
        if (level == null || level.isClientSide || isRemoved() || !containsToolPosition(context.getClickedPos()))
            return 0;
        if (GTToolHelper.matchesTool(context.getItemInHand(), GTToolType.BUILDER_WAND)) {
            return gregtech.engine.multiblock.MultiblockTools.buildTracked(context, this);
        }
        if (GTToolHelper.matchesTool(context.getItemInHand(), GTToolType.MAGNIFYING_GLASS)) {
            MachineRecipeTools.MODE.emit(mode, messages::add);
            messages.add(
                    Component.translatable(MultiblockToolRules.structureMessage(structureFormed, isStructureOk())));
            if (!structureFormed) MultiblockTools.appendDiagnosis(this, messages);
            return MultiblockToolRules.MAGNIFIER_COST;
        }
        return 0;
    }

    @Override
    public void releaseStructureClaims() {
        structure.releaseClaims();
    }

    @Override
    public GTItemHandler portItems(MultiblockLayout.Role role) {
        connect();
        return ioPorts.structureItems(role);
    }

    @Override
    public GTFluidHandler portFluids(MultiblockLayout.Role role) {
        connect();
        return ioPorts.structureFluids(role);
    }

    @Override
    public GTFluidHandler portFluidTank(MultiblockLayout.Role role, int tank) {
        connect();
        return ioPorts.structureTank(role, tank);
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

    private static boolean startupPort(MultiblockLayout.Role role, EnergyType type) {
        return role == MultiblockLayout.Role.ENERGY_INPUT && type == GregTechTags.Energy.LU;
    }

    @Override
    public long portEnergyInputRecommended(MultiblockLayout.Role role, EnergyType type) {
        return startupPort(role, type) ? 8192 : 0;
    }

    @Override
    public long portEnergyInputMin(MultiblockLayout.Role role, EnergyType type) {
        return startupPort(role, type) ? 1 : 0;
    }

    @Override
    public long portEnergyInputMax(MultiblockLayout.Role role, EnergyType type) {
        return startupPort(role, type) ? MAX_LU_PACKET : 0;
    }

    @Override
    public long portEnergyStored(MultiblockLayout.Role role, EnergyType type) {
        return startupPort(role, type) ? charge.paid() : 0;
    }

    @Override
    public long portEnergyCapacity(MultiblockLayout.Role role, EnergyType type) {
        return startupPort(role, type) ? charge.required() : 0;
    }

    @Override
    public long portEnergyDemanded(MultiblockLayout.Role role, EnergyType type, long size) {
        return startupPort(role, type) ? charge.demand(size) : 0;
    }

    @Override
    public long injectPortEnergy(MultiblockLayout.Role role, EnergyType type, long size, long amount, boolean execute) {
        connect();
        if (amount < 1
                || !(execute ? canMutate() : canRead())
                || portEnergyDemanded(role, type, size) == 0
                || !isStructureOk()
                || execute && !context.revalidate()) return 0;
        long accepted = charge.accept(size, amount, execute);
        if (execute && accepted > 0) setChanged();
        return accepted;
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        inventory.save(tag, lookup);
        mode.save(tag);
        control.save(tag);
        covers.save(tag, lookup);
        // Preserve the legacy empty balance. Only the LU charge in gt.fusion funds a reaction.
        tag.putLong("gt.energy", 0);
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
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        inventory.load(tag, lookup);
        mode.load(tag);
        control.load(tag);
        covers.load(tag, lookup);
        activity.clearCompletion();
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
        if (!control.stopped() && products != null && duration > 0 && job.getBoolean("passive")) {
            activity.run(charge.ready() && job.getBoolean("processing"));
        }
    }

    @Override
    public void setBlockState(BlockState state) {
        var old = getBlockState().getValue(BasicMachineBlock.FACING);
        super.setBlockState(state);
        if (old != state.getValue(BasicMachineBlock.FACING)) refreshPortAccess();
    }

    @Override
    public MachineControl machineControl(Direction side) {
        connect();
        return control.view();
    }

    @Override
    public long gibblValue(BlockFace side) {
        return inventory.tanks().gibblValue(side);
    }

    @Override
    public long gibblMaximum(BlockFace side) {
        return inventory.tanks().gibblMaximum(side);
    }

    @Override
    public BasicMachineSpec spec() {
        return spec;
    }

    public int inputSlots() {
        return inventory.inputCount();
    }

    @Override
    public GTItemHandlerModifiable inventory() {
        return inventory.items();
    }

    @Override
    public void inventoryChanged() {
        setChanged();
    }

    @Override
    public FluidAmount getFluidInTank(int tank) {
        return inventory.getFluidInTank(tank);
    }

    @Override
    public long getTankCapacityLong(int tank) {
        return inventory.getTankCapacityLong(tank);
    }

    @Override
    public long fluidOutputDisplayCapacity(int tank) {
        return RecipeProcessor.idleOutputDisplayCapacity(inventory, tank, spec.parallelLimit());
    }

    @Override
    public void dropContents() {
        if (level == null || level.isClientSide) return;
        BlockContents.drop(this, inventory.items());
        covers.drop();
    }

    @Override
    public GTItemHandler componentItems(Direction side) {
        connect();
        return ioPorts.componentItems();
    }

    @Override
    public GTFluidHandler componentFluids(Direction side) {
        connect();
        return ioPorts.fluidCapability(null);
    }

    @Override
    public PanelCoverRuntime panels() {
        return covers.panels();
    }

    @Override
    public boolean coverSuccess(Direction side) {
        return activity.completed();
    }

    @Override
    public ItemStack getCover(Direction side) {
        return covers.get(side);
    }

    /** Attaches a cover (one item from the stack); false if the face is occupied. */
    public boolean attachCover(Direction side, ItemStack stack) {
        return covers.attach(side, stack);
    }

    /** Removes and returns the cover on a face (EMPTY if none). */
    public ItemStack removeCover(Direction side) {
        return covers.remove(side);
    }

    @Override
    public void attached(Direction side, ItemStack stack) {
        coverChanged();
    }

    @Override
    public void removed(Direction side, ItemStack cover) {
        coverChanged();
    }

    private void coverChanged() {
        refreshPortAccess();
        if (level instanceof ServerLevel && !context.revalidate()) return;
        covers.syncCover(level, worldPosition);
        if (canMutate()) panels().afterTick();
    }

    public boolean clickFilterCover(Direction side, ItemStack held) {
        return covers.clickFilter(side, held, level, worldPosition);
    }

    public boolean configureFilterCover(Direction side, FilterAction action) {
        return covers.configureFilter(side, action, level, worldPosition);
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInv, Player player) {
        return new BasicMachineContainerMenu(containerId, playerInv, this);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    // Client updates carry covers and structure state. Menus synchronize the inventory and progress.

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        covers.save(tag, lookup);
        ClientFormedSync.write(this, tag);
    }

    @Override
    protected void readUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        covers.load(tag, lookup);
        ClientFormedSync.read(this, tag);
    }
}
