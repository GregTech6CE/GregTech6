package gregtech.content.blockentity.machine;

import gregtech.GregTechConfig;
import gregtech.api.energy.EnergyType;
import gregtech.api.machine.BlockFace;
import gregtech.api.platform.machine.Change;
import gregtech.api.platform.machine.MachineControl;
import gregtech.api.sensor.CompressionSensorSource;
import gregtech.bridge.stack.HandlerNbt;
import gregtech.content.block.machine.BasicMachineBlock;
import gregtech.content.block.machine.GTFacingMachineBlock;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.content.cover.CoverDrops;
import gregtech.content.cover.CoverStore;
import gregtech.content.cover.CoverUtilityBehaviors.FilterAction;
import gregtech.content.cover.MachineCoverSpec;
import gregtech.content.cover.PanelCoverHost;
import gregtech.content.cover.PanelCoverRuntime;
import gregtech.content.data.GregTechTags;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.item.behavior.ItemBehaviors;
import gregtech.content.item.behavior.ManualToolBehaviorAccess;
import gregtech.content.machine.OriginalBasicMachineRules;
import gregtech.content.recipe.AutocraftingRecipes;
import gregtech.engine.energy.EnergyBlockDefaults;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.energy.MachineEnvironmentalChecks;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.FluidToolTarget;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.BlockContents;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemHandlerModifiable;
import gregtech.engine.inventory.GTItemStackHandler;
import gregtech.engine.inventory.menu.BasicMachineContainerMenu;
import gregtech.engine.inventory.menu.RecipeMenuHost;
import gregtech.engine.machine.BasicMachineSpec;
import gregtech.engine.machine.ControlPanel;
import gregtech.engine.machine.MachineAutoIO;
import gregtech.engine.machine.MachineDirections;
import gregtech.engine.machine.MachineEnergyPort;
import gregtech.engine.machine.MachineInventory;
import gregtech.engine.machine.MachinePorts;
import gregtech.engine.machine.MachineToolSettings.Transfer;
import gregtech.engine.machine.RecipeInspection;
import gregtech.engine.machine.RecipeLine;
import gregtech.engine.machine.RecipeProcessor;
import gregtech.engine.multiblock.tracking.ClientFormedSync;
import gregtech.engine.multiblock.tracking.StructureTracking;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import gregtech.engine.recipe.MachineWorkOutputs;
import gregtech.engine.recipe.RecipeMap;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Coordinates recipe processing, energy and cover updates for single blocks and recipe controllers. */
public class BasicMachineBlockEntity extends MachineBlockEntity
        implements WithMachineEnergy,
                CoverDrops.Machine,
                RecipeMenuHost,
                RecipeInspection,
                GTFluidHandler,
                FluidToolTarget,
                BlockContents,
                MachineControl.Provider,
                PanelCoverHost.Controlled,
                CoverStore.Hooks,
                ManualToolBehaviorAccess.Ignitable,
                CompressionSensorSource {
    private static final String NBT_AUTOCRAFTING_PROGRAM = "gt.autocrafting.program";

    protected enum Workflow {
        SINGLE,
        STRUCTURED,
        DEDICATED
    }

    private final BasicMachineSpec spec;
    private final RecipeMap recipeMap;
    private final FaceConfig faceConfig;
    private final MachineInventory inventory;
    private final boolean standalone;
    private boolean inventoryDirty = true;

    protected final MachineAutoIO autoIO;
    protected MachineAutoIO.Routes routes;
    protected final MachinePorts ioPorts;
    private final GTItemStackHandler autocraftingProgram = new GTItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return AutocraftingRecipes.isProgram(stack);
        }

        @Override
        protected void onContentsChanged(int slot) {
            inventoryChanged();
        }
    };
    private final BasicMachineTools tools = new BasicMachineTools(this, this::markMachineDataChanged);
    private final MachineEnergyPort energyPort;
    protected final ControlPanel.Activity activity = new ControlPanel.Activity();

    @Nullable
    private final RecipeLine line;

    private final ControlPanel control;
    private final BasicMachineCovers covers;
    private int ignitionTicks;

    public BasicMachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, BasicMachineSpec spec) {
        this(type, pos, state, spec, Workflow.SINGLE);
    }

    protected BasicMachineBlockEntity(
            BlockEntityType<?> type, BlockPos pos, BlockState state, BasicMachineSpec spec, Workflow workflow) {
        super(type, pos, state, StateFormat.FLAT_LOCAL);
        this.spec = spec;
        recipeMap = spec.recipeMap();
        faceConfig = spec.faceConfig();
        standalone = workflow == Workflow.SINGLE;

        inventory = new MachineInventory(recipeMap, spec.parallelLimit(), this::inventoryChanged);
        inventory.items().setEmptyInputsOnly(tools::emptyInputsOnly);
        ioPorts = new MachinePorts(
                context, inventory, faceConfig, this::facing, this::acceptsAutomaticInput, this::structureOk, this);
        parts.expose(ITEMS, ioPorts::itemCapability);
        parts.expose(FLUIDS, ioPorts::fluidCapability);
        autoIO = new MachineAutoIO(ioPorts, this::automaticTransferEnabled);
        routes = autoIO.adjacent();

        energyPort = new MachineEnergyPort(
                context,
                this::facing,
                this::stopped,
                this::inputMaximum,
                spec.energy(),
                faceConfig.energyInputs(),
                spec.auxiliaryEnergy());
        control = new ControlPanel(
                context,
                activity,
                new ControlPanel.Meters(
                        this::controlProgress,
                        this::controlProgressMax,
                        this::controlProgressPerTick,
                        energyPort::stored,
                        this::inputMaximum),
                this::switchChanged,
                this::stopImmediately);
        covers = new BasicMachineCovers(this, control);

        // Dedicated controllers own their job and persistence; there is no dormant second processor.
        line = workflow == Workflow.DEDICATED
                ? null
                : new RecipeLine(
                        context,
                        spec,
                        inventory,
                        energyPort,
                        activity,
                        new RecipeLine.Rules(
                                this::structureComplete,
                                this::switchesAllowRunning,
                                this::recipeStartAllowed,
                                this::onProcessFinished,
                                tools::emptyOutputsOnly,
                                () -> autocraftingProgram.getStackInSlot(0)),
                        !standalone && "gt6ce".equals(spec.namespace()),
                        () -> autoIO.run(routes));
    }

    protected final void markMachineDataChanged() {
        changed(Change.SAVE);
    }

    protected final boolean stopped() {
        return control.stopped();
    }

    public final BasicMachineSpec spec() {
        return spec;
    }

    public RecipeMap recipeMap() {
        return recipeMap;
    }

    public final FaceConfig faceConfig() {
        return faceConfig;
    }

    public FluidTankGT[] getTanksInput() {
        return tanksInput();
    }

    public FluidTankGT[] getTanksOutput() {
        return inventory.tanksOutput();
    }

    @Override
    public long gibblValue(BlockFace side) {
        return Arrays.stream(tanksInput()).mapToLong(FluidTankGT::getAmount).sum();
    }

    @Override
    public long gibblMaximum(BlockFace side) {
        return Arrays.stream(tanksInput()).mapToLong(FluidTankGT::capacity).sum();
    }

    /** Output accumulation threshold shown in the GUI and during inspection. */
    public long fluidOutputDisplayCapacity(int tankIndex) {
        return line == null
                ? RecipeProcessor.idleOutputDisplayCapacity(inventory, tankIndex, spec.parallelLimit())
                : line.processor().fluidOutputDisplayCapacity(tankIndex);
    }

    public long getEnergyTick() {
        return energyPort.stored();
    }

    /** Per-tick cost of the current job, or zero when idle. */
    public long minimumEnergy() {
        return line == null ? 0 : line.processor().minimumEnergy();
    }

    /** Clamped batch size of the current job. */
    public int parallelCount() {
        return line == null ? 1 : line.processor().parallelCount();
    }

    @Nullable
    public RecipeProcessor.RecipeDetails recipeDetails() {
        return line == null ? null : line.processor().recipeDetails();
    }

    public double averageEnergyInput() {
        return energyPort.average(level);
    }

    public boolean isEnergyOverloaded() {
        return energyPort.overloaded(level);
    }

    public boolean isEnergyInsufficient() {
        return energyPort.insufficient(level);
    }

    @Override
    public void onInsufficientEnergy(EnergyType type, @Nullable Direction side) {
        energyPort.recordInsufficient(type, side);
    }

    public boolean isRunning() {
        return activity.running();
    }

    public int getProgressPercent() {
        return (int) (getProgressFraction() * 100);
    }

    public double getProgressFraction() {
        long max = controlProgressMax();
        return max <= 0 ? 0 : Math.max(0, Math.min(1, (double) controlProgress() / max));
    }

    @Override
    public RecipeInspection.Items inspectionItems() {
        return RecipeInspection.Items.copyOf(itemView(), visibleInputSlots(), autocraftingProgram());
    }

    @Override
    public RecipeInspection.Status inspectionStatus() {
        if (!machineControl(null).available()) return new RecipeInspection.Status(false, false, 0, 0);
        boolean completed = activity.completed();
        return new RecipeInspection.Status(
                !stopped(), activity.active(), completed ? 1 : controlProgress(), completed ? 1 : controlProgressMax());
    }

    @Nullable
    protected MachineWorkOutputs pendingOutputs() {
        return line == null ? null : line.processor().pendingOutputs();
    }

    public List<ItemStack> inspectionPendingItems() {
        var pending = pendingOutputs();
        return pending == null ? List.of() : pending.inspectionItems(24);
    }

    public List<FluidAmount> inspectionPendingFluids() {
        var pending = pendingOutputs();
        return pending == null ? List.of() : pending.inspectionFluids(16);
    }

    public int inspectionPendingItemCount() {
        var pending = pendingOutputs();
        return pending == null ? 0 : pending.pendingItemStacks();
    }

    protected boolean usesTimeEnergy() {
        return spec.energyTag() == GregTechTags.Energy.TU;
    }

    protected long inputRecommended() {
        return spec.energy().inputPerTick();
    }

    protected long inputMinimum() {
        return spec.energyInMin();
    }

    protected long inputMaximum() {
        return spec.energyInMax();
    }

    protected boolean requiresConstantEnergy() {
        return GregTechConfig.Rule.CONSTANT_ENERGY.enabled() && !usesTimeEnergy() && spec.constantEnergy();
    }

    /** A shell can accept materials even when an additional work condition is unpaid. */
    protected boolean structureOk() {
        return true;
    }

    protected boolean structureComplete() {
        return structureOk();
    }

    protected void beforeMachineTick() {}

    private boolean requiresIgnition() {
        return OriginalBasicMachineRules.requiresIgnition(spec.machineName(), spec.tier());
    }

    @Override
    public long onIgnite(
            Level level,
            BlockPos pos,
            Direction side,
            Player player,
            ItemStack igniter,
            boolean sneaking,
            float hitX,
            float hitY,
            float hitZ) {
        if (!requiresIgnition()) return 0;
        if (!level.isClientSide) {
            ignitionTicks = OriginalBasicMachineRules.IGNITION_TICKS;
            inventoryDirty = true;
            setChanged();
        }
        return 10000;
    }

    protected boolean recipeStartAllowed() {
        return !requiresIgnition() || ignitionTicks > 0 || activity.active();
    }

    protected void onProcessFinished() {
        if (requiresIgnition()) ignitionTicks = OriginalBasicMachineRules.IGNITION_TICKS;
    }

    // Server tick

    @Override
    protected void tickServer(ServerLevel level) {
        if (line == null) throw new IllegalStateException("Dedicated controller requires its own server step");
        var pos = worldPosition;
        refreshAdjacentEnergySources();
        if (!canMutate()) return;
        if (requiresIgnition() && ignitionTicks > 0) {
            ignitionTicks--;
            markMachineDataChanged();
        }
        beforeMachineTick();
        if (!canMutate()) return;
        beginCoverTick();

        if (!prepareProcessing(level, pos)) {
            updateCoverSignals();
            return;
        }

        line.step(level, inventoryDirty, requiresConstantEnergy());
        if (!canMutate()) return;
        if (activity.completed()) line.refreshPossible(covers.needsWorkProbe(), true);
        inventoryDirty = false;
        tickCovers(level, pos);
        updateBlockStates(activity.running(), activity.active());
        updateCoverSignals();
        if (standalone && activity.running() && canMutate()) {
            MachineEnvironmentalChecks.tick(this);
        }
    }

    private boolean prepareProcessing(Level level, BlockPos pos) {
        boolean formed = structureComplete();
        line.refreshPossible(formed && covers.needsWorkProbe(), inventoryDirty);
        if (sampleControls(formed)) return true;
        if (formed) energyPort.clearStored();
        activity.stop();
        updateBlockStates(false, false);
        if (formed && canMutate()) tickCovers(level, pos);
        return false;
    }

    protected final boolean sampleControls(boolean formed) {
        return control.beginWork(this, activity, formed);
    }

    private void updateBlockStates(boolean running, boolean active) {
        // The block may still be lit after a full reload reset the transient activity.
        BlockState current = getBlockState();
        BlockState state = current;
        if (state.hasProperty(BasicMachineBlock.RUNNING)) {
            state = state.setValue(BasicMachineBlock.RUNNING, running);
        }
        if (state.hasProperty(GTFacingMachineBlock.LIT)) {
            state = state.setValue(GTFacingMachineBlock.LIT, active);
        }
        if (state == current || !canMutate()) return;
        level.setBlock(worldPosition, state, 3);
        if (this instanceof TrackedMultiblock tracked && canMutate()) {
            StructureTracking.refreshDesigns(tracked);
        }
    }

    // Adjacent energy sources

    public void adjacentEnergySourcesChanged() {
        energyPort.adjacentSourcesChanged();
    }

    protected void updateAdjacentToggleableEnergySources() {
        energyPort.updateAdjacentSources();
    }

    private void refreshAdjacentEnergySources() {
        if (energyPort.needsSourceRefresh()) updateAdjacentToggleableEnergySources();
    }

    // Machine control

    private void switchChanged() {
        inventoryDirty = true;
        updateAdjacentToggleableEnergySources();
        setChanged();
    }

    private void stopImmediately() {
        energyPort.clearStored();
        activity.stop();
        onControlStopped();
        updateBlockStates(false, false);
    }

    @Override
    public MachineControl machineControl(Direction side) {
        connect();
        return control.view();
    }

    protected long controlProgress() {
        return line == null ? 0 : line.processor().progress();
    }

    protected long controlProgressMax() {
        return line == null ? 0 : line.processor().totalWork();
    }

    protected long controlProgressPerTick() {
        return Math.min(inputMaximum(), energyPort.stored());
    }

    protected void onControlStopped() {}

    // Covers

    @Override
    public PanelCoverRuntime panels() {
        return covers.panels();
    }

    @Override
    public boolean coverSuccess(Direction side) {
        return activity.completed();
    }

    @Override
    public boolean coverSupportsPossible() {
        return true;
    }

    @Override
    public boolean coverPossible(Direction side) {
        return coverState().possible();
    }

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
        inventoryDirty = true;
        invalidateBlockCapabilities();
        covers.syncCover(level, worldPosition);
        updateCoverSignals();
    }

    /** Dedicated controllers can tick covers independently of the basic recipe loop. */
    protected final void beginCoverTick() {
        covers.beginTick();
    }

    protected final void tickCovers(Level level, BlockPos pos) {
        covers.tick(level, pos);
    }

    public boolean hasRedstoneCover() {
        return covers.hasRedstoneCover();
    }

    public int getRedstoneSignal() {
        int signal = 0;
        for (Direction side : Direction.values()) signal = Math.max(signal, getRedstoneSignal(side));
        return signal;
    }

    public int getRedstoneSignal(Direction output) {
        return panels().signal(output);
    }

    public int getStrongRedstoneSignal(Direction output) {
        return panels().strongSignal(output);
    }

    @Override
    public MachineCoverSpec.State coverState() {
        return activity.state(line != null && line.possible());
    }

    protected final void updateCoverSignals() {
        if (canMutate()) panels().afterTick();
    }

    public boolean configureControlCover(Direction side, boolean cutter) {
        return covers.configureControl(side, cutter, level, worldPosition);
    }

    /** The attached selector's recipe tag, or -2 when no selector is attached. */
    public int getTagSelectorCircuit() {
        return covers.tagSelectorCircuit();
    }

    /** Shutter covers seal the face against item and fluid transfer. */
    public boolean isFaceShuttered(Direction side) {
        return panels().shuttered(side);
    }

    /** The last controller in side order owns the switch. */
    protected boolean switchesAllowRunning() {
        return control.sample(this);
    }

    public boolean coverFilterPermits(Direction side, ItemStack candidate) {
        return covers.itemFilterPermits(side, candidate, level);
    }

    public boolean coverFluidFilterPermits(Direction side, FluidAmount candidate) {
        return covers.fluidFilterPermits(side, candidate, level);
    }

    public ItemStack coverItemFilter(Direction side) {
        return covers.itemFilter(side, level);
    }

    public FluidAmount coverFluidFilter(Direction side) {
        return covers.fluidFilter(side, level);
    }

    public boolean clickFilterCover(Direction side, ItemStack held) {
        return covers.clickFilter(side, held, level, worldPosition);
    }

    public boolean configureFilterCover(Direction side, FilterAction action) {
        return covers.configureFilter(side, action, level, worldPosition);
    }

    // Tools and automatic transfer

    protected boolean automaticTransferEnabled(Transfer transfer) {
        return tools.enabled(transfer);
    }

    protected boolean toolModeAllowsStart() {
        return tools.allowsRecipeStart(inventory);
    }

    /** A reset cancels consumed work, but never removes items already in the machine's slots. */
    protected void resetProcessingWithTool() {
        if (line != null) {
            line.processor().cancelJob();
            line.refreshPossible(false, false);
        }
        activity.clearCompletion();
        activity.stop();
        updateBlockStates(false, false);
    }

    @Override
    public boolean consumesTool(ItemStack tool) {
        return tools.consumes(tool) || (requiresIgnition() && ItemBehaviors.isIgniter(tool));
    }

    public InteractionResult useMachineTool(Player player, InteractionHand hand, BlockHitResult hit) {
        return tools.use(player, hand, hit, faceConfig);
    }

    protected void appendMachineInspection(List<Component> messages) {
        tools.appendInspection(messages, faceConfig);
    }

    public MachineInventory autoIOInventory() {
        return inventory;
    }

    private Direction facing() {
        BlockState state = getBlockState();
        return state.hasProperty(HorizontalDirectionalBlock.FACING)
                ? state.getValue(HorizontalDirectionalBlock.FACING)
                : Direction.NORTH;
    }

    @Override
    public void setBlockState(BlockState state) {
        Direction oldFacing = facing();
        super.setBlockState(state);
        if (facing() != oldFacing) {
            invalidateBlockCapabilities();
        }
    }

    /** Maps a machine-relative face to a world direction using the current facing. */
    protected Direction relativeToAbsolute(int relDir) {
        return MachineDirections.absolute(facing(), relDir);
    }

    // Inventory and fluid access

    @Override
    public GTItemHandlerModifiable potionInput() {
        return inventory.potionInput();
    }

    @Override
    public GTItemHandlerModifiable autocraftingProgram() {
        return autocraftingProgram;
    }

    final MachineInventory inventoryStorage() {
        return inventory;
    }

    private FluidTankGT[] tanksInput() {
        return inventory.tanksInput();
    }

    protected boolean acceptsAutomaticInput(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (recipeMap.containsInput(stack)) return true;
        return recipeMap == MachineRecipeMaps.Autocrafter
                && level != null
                && AutocraftingRecipes.containsInput(level, this, autocraftingProgram.getStackInSlot(0), stack);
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

    public GTItemHandlerModifiable inventory() {
        return inventory.items();
    }

    /** Normal handler changes and GUI live-stack merges both invalidate the inventory work state. */
    public void inventoryChanged() {
        inventoryDirty = true;
        if (line != null) line.processor().invalidate();
        setChanged();
    }

    public int inputSlots() {
        return recipeMap.itemInputSlots;
    }

    public int potionSlots() {
        return recipeMap.potionInputSlots;
    }

    /** The composite view places potion slots after the ordinary inputs. */
    public int visibleInputSlots() {
        return inputSlots() + potionSlots();
    }

    public int outputSlots() {
        return recipeMap.itemOutputSlots;
    }

    /** Output slots in this view start at {@link #visibleInputSlots()}. */
    public GTItemHandler itemView() {
        return inventory.itemView();
    }

    @Override
    public void dropContents() {
        if (level == null || level.isClientSide) return;
        autoIO.dropContents();
        if (inventory.potionInput() != null) {
            BlockContents.drop(this, inventory.potionInput());
        }
        BlockContents.drop(this, autocraftingProgram);
        covers.drop();
        setChanged();
    }

    @Override
    public int getTanks() {
        return inventory.getTanks();
    }

    @Override
    public @NotNull FluidAmount getFluidInTank(int tank) {
        return inventory.getFluidInTank(tank);
    }

    @Override
    public int getTankCapacity(int tank) {
        return inventory.getTankCapacity(tank);
    }

    @Override
    public long getTankCapacityLong(int tank) {
        return inventory.getTankCapacityLong(tank);
    }

    @Override
    public boolean isFluidValid(int tank, @NotNull FluidAmount stack) {
        return inventory.isFluidValid(tank, stack);
    }

    @Override
    public int fill(FluidAmount resource, FluidAction action) {
        connect();
        return ioPorts.fluidCapability(null).fill(resource, action);
    }

    @Override
    public @NotNull FluidAmount drain(FluidAmount resource, FluidAction action) {
        connect();
        return ioPorts.fluidCapability(null).drain(resource, action);
    }

    @Override
    public @NotNull FluidAmount drain(int maxDrain, FluidAction action) {
        connect();
        return ioPorts.fluidCapability(null).drain(maxDrain, action);
    }

    /**
     * Funnel and nozzle access is separate from the facing capability: funnels only fill the
     * input tanks, taps and nozzles drain outputs first and then fall back to the inputs.
     */
    @Override
    public GTFluidHandler fluidToolHandler(Direction side, boolean filling) {
        connect();
        if (isRemoved() || level != null && !canRead()) return null;
        return ioPorts.tool(filling);
    }

    // Energy access

    @Override
    public boolean isEnergyType(EnergyType energyType, @Nullable Direction side, boolean emitting) {
        return energyPort.supports(energyType);
    }

    @Override
    public Collection<EnergyType> getEnergyTypes(@Nullable Direction side) {
        return energyPort.types();
    }

    @Override
    public boolean isEnergyAcceptingFrom(EnergyType energyType, @Nullable Direction side, boolean theoretical) {
        if (!theoretical) {
            if (level != null) connect();
            else if (!permitsTransfer(true)) return false;
        }
        return energyPort.accepts(energyType, side, theoretical);
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType energyType, @Nullable Direction side, boolean theoretical) {
        return false;
    }

    @Override
    public synchronized long doEnergyInjection(
            EnergyType type, @Nullable Direction side, long size, long amount, boolean execute) {
        // The gate asks isEnergyAcceptingFrom, which already checks the host even for undersized packets.
        return EnergyBlockDefaults.doEnergyInjection(this, type, side, size, amount, execute);
    }

    @Override
    public long doInject(EnergyType energyType, @Nullable Direction side, long size, long amount, boolean doInject) {
        return energyPort.inject(energyType, side, size, amount, doInject);
    }

    protected final synchronized long injectPrimaryEnergy(EnergyType type, long size, long amount, boolean execute) {
        return energyPort.injectPrimary(type, size, amount, execute);
    }

    @Override
    public long getEnergyDemanded(EnergyType energyType, @Nullable Direction side, long size) {
        return energyPort.demanded(energyType, side, size);
    }

    @Override
    public long getEnergyOffered(EnergyType energyType, @Nullable Direction side, long size) {
        return 0;
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType energyType, @Nullable Direction side) {
        return energyPort.recommended(energyType, side, inputRecommended());
    }

    @Override
    public long getEnergySizeInputMin(EnergyType energyType, @Nullable Direction side) {
        return energyPort.minimum(energyType, side);
    }

    @Override
    public long getEnergySizeInputMax(EnergyType energyType, @Nullable Direction side) {
        return energyPort.maximum(energyType, side);
    }

    @Override
    public long getEnergySizeOutputRecommended(EnergyType energyType, @Nullable Direction side) {
        return 1;
    }

    @Override
    public long getEnergySizeOutputMin(EnergyType energyType, @Nullable Direction side) {
        return 1;
    }

    @Override
    public long getEnergySizeOutputMax(EnergyType energyType, @Nullable Direction side) {
        return 1;
    }

    // Menu

    @Override
    public Component getDisplayName() {
        return Component.translatable("block." + spec.namespace() + "." + spec.id());
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInv, Player player) {
        return new BasicMachineContainerMenu(containerId, playerInv, this);
    }

    // Persistence

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        if (requiresIgnition()) tag.putByte(OriginalBasicMachineRules.IGNITION_NBT, (byte) ignitionTicks);
        tools.save(tag);
        control.save(tag);

        inventory.save(tag, lookup);
        autoIO.save(tag, lookup);
        if (recipeMap == MachineRecipeMaps.Autocrafter
                || !autocraftingProgram.getStackInSlot(0).isEmpty()) {
            tag.put(NBT_AUTOCRAFTING_PROGRAM, HandlerNbt.save(autocraftingProgram, lookup));
        }

        energyPort.save(tag);
        if (line != null) line.processor().save(tag, lookup);

        covers.save(tag, lookup);
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        if (tag.contains(NBT_AUTOCRAFTING_PROGRAM, Tag.TAG_COMPOUND))
            HandlerNbt.load(tag, NBT_AUTOCRAFTING_PROGRAM, autocraftingProgram, lookup);
        else autocraftingProgram.setSize(1);
        ignitionTicks = Math.max(0, tag.getByte(OriginalBasicMachineRules.IGNITION_NBT));
        tools.load(tag);
        control.load(tag);
        activity.clearCompletion();
        activity.stop();
        inventoryDirty = true;

        energyPort.load(tag);
        if (line != null) {
            line.refreshPossible(false, false);
            line.processor().load(tag, lookup);
        }

        inventory.load(tag, lookup);
        autoIO.load(tag, lookup);
        covers.load(tag, lookup);
        if (line != null) line.processor().sanitize();
        energyPort.sanitize(line != null
                && line.processor().hasPendingOutputs()
                && line.processor().hasJob());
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
