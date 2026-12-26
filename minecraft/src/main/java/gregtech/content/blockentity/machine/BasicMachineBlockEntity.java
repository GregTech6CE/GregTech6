package gregtech.content.blockentity.machine;

import gregtech.GregTechConfig;
import gregtech.api.energy.EnergyType;
import gregtech.api.machine.BlockFace;
import gregtech.api.platform.machine.MachineControl;
import gregtech.api.sensor.CompressionSensorSource;
import gregtech.bridge.stack.HandlerNbt;
import gregtech.content.block.machine.BasicMachineBlock;
import gregtech.content.block.machine.GTFacingMachineBlock;
import gregtech.content.blockentity.GTEnergyBlockEntity;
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
import gregtech.engine.machine.BasicMachineSpec;
import gregtech.engine.machine.ControlPanel;
import gregtech.engine.machine.MachineAutoIO;
import gregtech.engine.machine.MachineDirections;
import gregtech.engine.machine.MachineEnergyPort;
import gregtech.engine.machine.MachineInventory;
import gregtech.engine.machine.MachinePorts;
import gregtech.engine.machine.MachineToolSettings.Transfer;
import gregtech.engine.machine.RecipeLine;
import gregtech.engine.machine.RecipeProcessor;
import gregtech.engine.multiblock.tracking.ClientFormedSync;
import gregtech.engine.multiblock.tracking.StructureTracking;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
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
public class BasicMachineBlockEntity extends GTEnergyBlockEntity
        implements MenuProvider,
                GTFluidHandler,
                FluidToolTarget,
                BlockContents,
                MachineControl.Provider,
                PanelCoverHost.Controlled,
                CoverStore.Hooks,
                ManualToolBehaviorAccess.Ignitable,
                CompressionSensorSource {
    private static final String NBT_AUTOCRAFTING_PROGRAM = "gt.autocrafting.program";

    private BasicMachineSpec spec;
    private RecipeMap recipeMap;
    private FaceConfig faceConfig = FaceConfig.ALL_SIDES;
    private MachineInventory inventory;
    private boolean needsSpecValidation;
    private boolean inventoryDirty = true;

    protected MachineAutoIO autoIO;
    protected MachineAutoIO.Routes routes;
    protected MachinePorts ioPorts;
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
    private final MachineEnergyPort energyPort = new MachineEnergyPort(
            this, this::facing, () -> this.control.stopped(), this::inputMaximum, this::markMachineDataChanged);
    protected final ControlPanel.Activity activity = new ControlPanel.Activity();
    private final RecipeLine line = new RecipeLine(
            this,
            energyPort,
            activity,
            new RecipeLine.Rules(
                    this::structureComplete,
                    this::switchesAllowRunning,
                    this::recipeStartAllowed,
                    this::onProcessFinished,
                    tools::emptyOutputsOnly,
                    () -> autocraftingProgram.getStackInSlot(0)),
            () -> autoIO.run(routes),
            this::markMachineDataChanged);
    private final RecipeProcessor processor = line.processor();
    private final ControlPanel control = new ControlPanel(
            this,
            activity,
            new ControlPanel.Meters(
                    this::controlProgress,
                    this::controlProgressMax,
                    this::controlProgressPerTick,
                    energyPort::stored,
                    this::inputMaximum),
            this::switchChanged,
            this::stopImmediately);
    private final BasicMachineCovers covers = new BasicMachineCovers(this, control);

    private int ignitionTicks;

    public BasicMachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public void setSpec(BasicMachineSpec spec) {
        this.spec = spec;
        this.recipeMap = spec.recipeMap();
        this.faceConfig = spec.faceConfig();
        energyPort.configure(spec.energy(), faceConfig.energyInputs(), spec.auxiliaryEnergy());
        if (ioPorts != null) ioPorts.suspend();
        inventory = new MachineInventory(recipeMap, spec.parallelLimit(), this::inventoryChanged);
        inventory.items().setEmptyInputsOnly(tools::emptyInputsOnly);
        ioPorts = new MachinePorts(
                this, inventory, faceConfig, this::facing, this::acceptsAutomaticInput, this::structureOk, this);
        autoIO = new MachineAutoIO(ioPorts, this::automaticTransferEnabled);
        routes = autoIO.adjacent();
        line.configure(spec, inventory, usesOriginalFluidBuffers());
        if (needsSpecValidation) sanitizeForSpec();
        invalidateBlockCapabilities();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (ioPorts != null) ioPorts.resume();
    }

    @Override
    public void onChunkUnloaded() {
        if (ioPorts != null) ioPorts.suspend();
        super.onChunkUnloaded();
    }

    public BasicMachineSpec spec() {
        return spec;
    }

    public RecipeMap recipeMap() {
        return recipeMap;
    }

    public FaceConfig faceConfig() {
        return faceConfig;
    }

    public FluidTankGT[] getTanksInput() {
        return tanksInput();
    }

    public FluidTankGT[] getTanksOutput() {
        return inventory == null ? null : inventory.tanksOutput();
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
        return processor.fluidOutputDisplayCapacity(tankIndex);
    }

    public long getEnergyTick() {
        return energyPort.stored();
    }

    /** Per-tick cost of the current job, or zero when idle. */
    public long minimumEnergy() {
        return processor.minimumEnergy();
    }

    /** Clamped batch size of the current job. */
    public int parallelCount() {
        return processor.parallelCount();
    }

    @Nullable
    public RecipeProcessor.RecipeDetails recipeDetails() {
        return processor.recipeDetails();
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
        if (!processor.hasJob()) return 0;
        return Math.max(0, Math.min(1, (double) processor.progress() / processor.totalWork()));
    }

    public List<ItemStack> inspectionPendingItems() {
        var pending = processor.pendingOutputs();
        return pending == null ? List.of() : pending.inspectionItems(24);
    }

    public List<FluidAmount> inspectionPendingFluids() {
        var pending = processor.pendingOutputs();
        return pending == null ? List.of() : pending.inspectionFluids(16);
    }

    public int inspectionPendingItemCount() {
        var pending = processor.pendingOutputs();
        return pending == null ? 0 : pending.pendingItemStacks();
    }

    private boolean usesOriginalFluidBuffers() {
        return spec != null && "gt6ce".equals(spec.namespace()) && this instanceof TrackedMultiblock;
    }

    protected boolean usesTimeEnergy() {
        return spec != null && spec.energyTag() == GregTechTags.Energy.TU;
    }

    protected long inputMinimum() {
        return spec.energyInMin();
    }

    protected long inputMaximum() {
        return spec.energyInMax();
    }

    protected boolean requiresConstantEnergy() {
        return GregTechConfig.Rule.CONSTANT_ENERGY.enabled()
                && !usesTimeEnergy()
                && (spec == null || spec.constantEnergy());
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
        return spec != null && OriginalBasicMachineRules.requiresIgnition(spec.machineName(), spec.tier());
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

    public static void serverTick(Level level, BlockPos pos, BlockState state, BasicMachineBlockEntity be) {
        if (level.isClientSide || be.isRemoved()) return;
        be.beginMachineChanges();
        try {
            be.tickServer(level, pos);
        } finally {
            be.endMachineChanges();
        }
    }

    private void tickServer(Level level, BlockPos pos) {
        if (faceConfig == null || spec == null) return;
        refreshAdjacentEnergySources();
        if (requiresIgnition() && ignitionTicks > 0) ignitionTicks--;
        beforeMachineTick();
        beginCoverTick();

        if (!prepareProcessing(level, pos)) {
            updateCoverSignals();
            return;
        }

        boolean wasRunning = activity.running();
        boolean wasActive = activity.active();
        line.step(level, inventoryDirty, requiresConstantEnergy());
        if (isRemoved()) return;
        if (activity.completed()) line.refreshPossible(covers.needsWorkProbe(), true);
        inventoryDirty = false;
        tickCovers(level, pos);
        if (isRemoved()) return;
        if (activity.running() != wasRunning || activity.active() != wasActive) {
            updateBlockStates(activity.running(), activity.active());
        }
        updateCoverSignals();
        if (!isRemoved() && activity.running() && !(this instanceof TrackedMultiblock)) {
            MachineEnvironmentalChecks.tick(this);
        }
    }

    private boolean prepareProcessing(Level level, BlockPos pos) {
        boolean formed = structureComplete();
        line.refreshPossible(formed && covers.needsWorkProbe(), inventoryDirty);
        if (sampleControls(formed)) return true;
        if (formed) energyPort.clearStored();
        if (activity.stop()) updateBlockStates(false, false);
        if (formed) tickCovers(level, pos);
        return false;
    }

    protected final boolean sampleControls(boolean formed) {
        return control.beginWork(this, activity, formed);
    }

    private void updateBlockStates(boolean running, boolean active) {
        if (level == null || level.isClientSide || isRemoved()) return;
        BlockState state = getBlockState();
        if (state.hasProperty(BasicMachineBlock.RUNNING)) {
            state = state.setValue(BasicMachineBlock.RUNNING, running);
        }
        if (state.hasProperty(GTFacingMachineBlock.LIT)) {
            state = state.setValue(GTFacingMachineBlock.LIT, active);
        }
        level.setBlock(worldPosition, state, 3);
        if (this instanceof TrackedMultiblock tracked) {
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
        return control.view();
    }

    protected long controlProgress() {
        return processor.progress();
    }

    protected long controlProgressMax() {
        return processor.totalWork();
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
        return activity.state(line.possible());
    }

    protected final void updateCoverSignals() {
        if (!isRemoved()) panels().afterTick();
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
        processor.cancelJob();
        line.refreshPossible(false, false);
        activity.clearCompletion();
        activity.stop();
        updateBlockStates(false, false);
    }

    @Override
    public boolean consumesTool(ItemStack tool) {
        return tools.consumes(tool) || (requiresIgnition() && ItemBehaviors.isIgniter(tool));
    }

    public InteractionResult useMachineTool(Player player, InteractionHand hand, BlockHitResult hit) {
        return tools.use(player, hand, hit, faceConfig, spec != null);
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

    public GTItemHandler autocraftingProgram() {
        return autocraftingProgram;
    }

    final MachineInventory inventoryStorage() {
        return inventory;
    }

    private FluidTankGT[] tanksInput() {
        return inventory == null ? null : inventory.tanksInput();
    }

    protected boolean acceptsAutomaticInput(ItemStack stack) {
        if (recipeMap == null || stack.isEmpty()) return false;
        if (recipeMap.containsInput(stack)) return true;
        return recipeMap == MachineRecipeMaps.Autocrafter
                && level != null
                && AutocraftingRecipes.containsInput(level, this, autocraftingProgram.getStackInSlot(0), stack);
    }

    @Override
    public GTItemHandler componentItems(Direction side) {
        return ioPorts == null ? null : ioPorts.componentItems();
    }

    @Override
    public GTFluidHandler componentFluids(Direction side) {
        return ioPorts == null ? null : ioPorts.fluidCapability(null);
    }

    public GTItemHandlerModifiable inventory() {
        return inventory == null ? null : inventory.items();
    }

    /** Normal handler changes and GUI live-stack merges both invalidate the inventory work state. */
    public void inventoryChanged() {
        setChanged();
        inventoryDirty = true;
        processor.invalidate();
    }

    public int inputSlots() {
        return recipeMap != null ? recipeMap.itemInputSlots : 0;
    }

    public int potionSlots() {
        return recipeMap != null ? recipeMap.potionInputSlots : 0;
    }

    /** The composite view places potion slots after the ordinary inputs. */
    public int visibleInputSlots() {
        return inputSlots() + potionSlots();
    }

    public int outputSlots() {
        return recipeMap != null ? recipeMap.itemOutputSlots : 0;
    }

    /** Output slots in this view start at {@link #visibleInputSlots()}. */
    public GTItemHandler itemView() {
        return inventory == null ? null : inventory.itemView();
    }

    @Override
    public void dropContents() {
        if (level == null || level.isClientSide) return;
        BlockContents.drop(this, inventory());
        if (inventory != null && inventory.potionInput() != null) {
            BlockContents.drop(this, inventory.potionInput());
        }
        BlockContents.drop(this, autocraftingProgram);
        covers.drop();
        setChanged();
    }

    @Override
    public int getTanks() {
        return inventory == null ? 0 : inventory.getTanks();
    }

    @Override
    public @NotNull FluidAmount getFluidInTank(int tank) {
        return inventory == null ? FluidAmount.EMPTY : inventory.getFluidInTank(tank);
    }

    @Override
    public int getTankCapacity(int tank) {
        return inventory == null ? 0 : inventory.getTankCapacity(tank);
    }

    @Override
    public long getTankCapacityLong(int tank) {
        return inventory == null ? 0L : inventory.getTankCapacityLong(tank);
    }

    @Override
    public boolean isFluidValid(int tank, @NotNull FluidAmount stack) {
        return inventory != null && inventory.isFluidValid(tank, stack);
    }

    @Override
    public int fill(FluidAmount resource, FluidAction action) {
        return ioPorts == null ? 0 : ioPorts.fluidCapability(null).fill(resource, action);
    }

    @Override
    public @NotNull FluidAmount drain(FluidAmount resource, FluidAction action) {
        return ioPorts == null
                ? FluidAmount.EMPTY
                : ioPorts.fluidCapability(null).drain(resource, action);
    }

    @Override
    public @NotNull FluidAmount drain(int maxDrain, FluidAction action) {
        return ioPorts == null
                ? FluidAmount.EMPTY
                : ioPorts.fluidCapability(null).drain(maxDrain, action);
    }

    /**
     * Funnel and nozzle access is separate from the facing capability: funnels only fill the
     * input tanks, taps and nozzles drain outputs first and then fall back to the inputs.
     */
    @Override
    public GTFluidHandler fluidToolHandler(Direction side, boolean filling) {
        if (isRemoved() || inventory == null) return null;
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
        return energyPort.accepts(energyType, side, theoretical);
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType energyType, @Nullable Direction side, boolean theoretical) {
        return false;
    }

    @Override
    public long doInject(EnergyType energyType, @Nullable Direction side, long size, long amount, boolean doInject) {
        return energyPort.inject(energyType, side, size, amount, doInject);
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
        return energyPort.recommended(energyType, side);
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

    // Sided capabilities

    @Override
    protected @Nullable GTItemHandler getItemCapability(@Nullable Direction side) {
        return ioPorts == null ? null : ioPorts.itemCapability(side);
    }

    @Override
    protected @Nullable GTFluidHandler getFluidCapability(@Nullable Direction side) {
        return ioPorts == null ? null : ioPorts.fluidCapability(side);
    }

    // Menu

    @Override
    public Component getDisplayName() {
        String namespace = spec != null ? spec.namespace() : "gt6ce";
        String id = spec != null ? spec.id() : "basic_machine";
        return Component.translatable("block." + namespace + "." + id);
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInv, Player player) {
        return new BasicMachineContainerMenu(containerId, playerInv, this);
    }

    // Persistence

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        if (requiresIgnition()) tag.putByte(OriginalBasicMachineRules.IGNITION_NBT, (byte) ignitionTicks);
        tools.save(tag);
        control.save(tag);

        if (inventory != null) inventory.save(tag, lookup);
        if (recipeMap == MachineRecipeMaps.Autocrafter
                || !autocraftingProgram.getStackInSlot(0).isEmpty()) {
            tag.put(NBT_AUTOCRAFTING_PROGRAM, HandlerNbt.save(autocraftingProgram, lookup));
        }

        energyPort.save(tag);
        processor.save(tag, lookup);

        covers.save(tag, lookup);
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        if (tag.contains(NBT_AUTOCRAFTING_PROGRAM, Tag.TAG_COMPOUND))
            HandlerNbt.load(tag, NBT_AUTOCRAFTING_PROGRAM, autocraftingProgram, lookup);
        else autocraftingProgram.setSize(1);
        ignitionTicks = Math.max(0, tag.getByte(OriginalBasicMachineRules.IGNITION_NBT));
        tools.load(tag);
        control.load(tag);
        activity.clearCompletion();
        line.refreshPossible(false, false);
        inventoryDirty = true;

        energyPort.load(tag);
        processor.load(tag, lookup);

        if (inventory != null) inventory.load(tag, lookup);
        covers.load(tag, lookup);
        sanitizeForSpec();
    }

    /** Re-derive or bound every value that a save or {@code /data merge block} could have forged. */
    private void sanitizeForSpec() {
        if (spec == null) {
            needsSpecValidation = true;
            return;
        }
        needsSpecValidation = false;
        processor.sanitize();
        energyPort.sanitize(processor.hasPendingOutputs() && processor.hasJob());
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
