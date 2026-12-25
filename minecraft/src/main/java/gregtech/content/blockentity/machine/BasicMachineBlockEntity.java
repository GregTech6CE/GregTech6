package gregtech.content.blockentity.machine;

import gregtech.GregTechConfig;
import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.energy.EnergyType;
import gregtech.api.machine.BlockFace;
import gregtech.api.platform.machine.MachineControl;
import gregtech.api.sensor.CompressionSensorSource;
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
import gregtech.engine.energy.MachineOverload;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.FluidToolTarget;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.BlockContents;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.inventory.GTItemHandlerModifiable;
import gregtech.engine.inventory.GTItemStackHandler;
import gregtech.engine.inventory.menu.BasicMachineContainerMenu;
import gregtech.engine.machine.AdjacentEnergyControl;
import gregtech.engine.machine.BasicMachineSpec;
import gregtech.engine.machine.MachineAutoIO;
import gregtech.engine.machine.MachineDirections;
import gregtech.engine.machine.MachineEnergyPort;
import gregtech.engine.machine.MachineInventory;
import gregtech.engine.machine.MachineItemHandler;
import gregtech.engine.machine.MachineToolSettings.Transfer;
import gregtech.engine.machine.RecipeProcessor;
import gregtech.engine.multiblock.BoundMachinePort;
import gregtech.engine.multiblock.tracking.ClientFormedSync;
import gregtech.engine.multiblock.tracking.StructureTracking;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import gregtech.engine.stack.HandlerNbt;
import gregtech.engine.stack.NbtCompat;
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
import net.minecraft.world.level.block.entity.BlockEntity;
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
                PanelCoverHost,
                CoverStore.Hooks,
                ManualToolBehaviorAccess.Ignitable,
                CompressionSensorSource,
                MachineEnergyPort.Host,
                MachineAutoIO.Host {
    private static final String NBT_INVENTORY = "gt.inventory";
    private static final String NBT_TANKS_IN = "gt.tanks_input";
    private static final String NBT_TANKS_OUT = "gt.tanks_output";
    private static final String NBT_ENERGY = "gt.energy";
    private static final String NBT_POTION_INPUT = "gt.potion_input";
    private static final String NBT_AUTOCRAFTING_PROGRAM = "gt.autocrafting.program";
    private static final String NBT_AUX_ENERGY = "gt.aux_energy";
    private static final String NBT_STARTUP_ENERGY = "gt.startup_energy";

    private BasicMachineSpec spec;
    private RecipeMap recipeMap;
    private FaceConfig faceConfig = FaceConfig.ALL_SIDES;
    private MachineInventory inventory;
    private boolean needsSpecValidation;
    private boolean inventoryDirty = true;

    private final MachineAutoIO autoIO;
    private final BasicMachineIOPorts ioPorts = new BasicMachineIOPorts(this);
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
    private final MachineEnergyPort energyPort = new MachineEnergyPort();
    private final RecipeProcessor processor = createRecipeProcessor();
    private final BasicMachineCovers covers = new BasicMachineCovers(this);

    private boolean active;
    private boolean running;
    private int ignitionTicks;
    private boolean adjacentEnergySourcesChanged = true;
    private Direction adjacentEnergyFacing;
    private int adjacentEnergyInputs = -1;

    public BasicMachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.autoIO = new MachineAutoIO(this);
    }

    public void setSpec(BasicMachineSpec spec) {
        this.spec = spec;
        adjacentEnergySourcesChanged();
        this.recipeMap = spec.recipeMap();
        processor.invalidate();
        this.faceConfig = spec.faceConfig();
        this.inventory = new MachineInventory(recipeMap, spec.parallelLimit(), this::inventoryChanged);
        ioPorts.rebuildItemView();
        this.inventory.items().setEmptyInputsOnly(tools::emptyInputsOnly);
        if (needsSpecValidation) sanitizeForSpec();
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
        if (!usesAuxiliaryInput(type, side)) energyPort.recordInsufficient(level);
    }

    public boolean isRunning() {
        return running;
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

    private RecipeProcessor createRecipeProcessor() {
        var config = new RecipeProcessor.Config() {
            public RecipeMap recipeMap() {
                return BasicMachineBlockEntity.this.recipeMap;
            }

            public boolean searchOutputTanks() {
                return spec != null && spec.searchOutputTanks();
            }

            public boolean exclusiveOutputs() {
                return spec != null && spec.exclusiveOutputs();
            }

            public boolean requireEmptyOutputs() {
                return tools.emptyOutputsOnly();
            }

            public int parallelLimit() {
                return spec == null ? 1 : spec.parallelLimit();
            }

            public boolean limitFluidOutputAccumulation() {
                return usesOriginalFluidBuffers();
            }

            public boolean parallelScalesDuration() {
                return BasicMachineBlockEntity.this.parallelScalesDuration();
            }

            public boolean cheapOverclocking() {
                return BasicMachineBlockEntity.this.cheapOverclocking();
            }

            public boolean usesTimeEnergy() {
                return BasicMachineBlockEntity.this.usesTimeEnergy();
            }

            public int efficiency() {
                return BasicMachineBlockEntity.this.efficiency();
            }

            public long inputMinimum() {
                return BasicMachineBlockEntity.this.inputMinimum();
            }

            public long inputMaximum() {
                return BasicMachineBlockEntity.this.inputMaximum();
            }

            public long nominalEnergyInput() {
                return spec == null ? 0 : spec.energyIn();
            }

            public long startupEnergyFor(Recipe recipe) {
                var auxiliary = spec == null ? null : spec.auxiliaryEnergy();
                return auxiliary != null && auxiliary.startup() && recipe.specialValue > 0 ? recipe.specialValue : 0;
            }
        };
        var io = new RecipeProcessor.IO() {
            public MachineInventory inventory() {
                return BasicMachineBlockEntity.this.inventory;
            }

            public Level level() {
                return BasicMachineBlockEntity.this.level;
            }

            public ItemStack autocraftingProgram() {
                return autocraftingProgram.getStackInSlot(0);
            }

            public void setStartupEnergy(long value) {
                energyPort.setStartup(value);
            }

            public void clearStartupEnergy() {
                energyPort.clearStartup();
            }

            public void markJobStarted() {
                setChanged();
            }

            public BlockEntity owner() {
                return BasicMachineBlockEntity.this;
            }
        };
        var gate = new RecipeProcessor.Gate() {
            public boolean structureComplete() {
                return BasicMachineBlockEntity.this.structureComplete();
            }

            public boolean switchesAllowRunning() {
                return BasicMachineBlockEntity.this.switchesAllowRunning();
            }

            public boolean recipeStartAllowed() {
                return BasicMachineBlockEntity.this.recipeStartAllowed();
            }

            public boolean lightAllowsStart() {
                return BasicMachineBlockEntity.this.lightAllowsStart();
            }
        };
        return new RecipeProcessor(config, io, gate);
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

    protected boolean parallelScalesDuration() {
        return spec == null || spec.parallelScalesDuration();
    }

    protected boolean cheapOverclocking() {
        return spec != null && spec.cheapOverclocking();
    }

    protected int efficiency() {
        return spec == null ? 10000 : spec.processingEfficiency();
    }

    protected boolean requiresConstantEnergy() {
        return GregTechConfig.Rule.CONSTANT_ENERGY.enabled()
                && !usesTimeEnergy()
                && (spec == null || spec.constantEnergy());
    }

    /** Multiblock controllers override this to require a valid structure. */
    protected boolean structureComplete() {
        return true;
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
        return !requiresIgnition() || ignitionTicks > 0 || active;
    }

    protected void onProcessFinished() {
        if (requiresIgnition()) ignitionTicks = OriginalBasicMachineRules.IGNITION_TICKS;
    }

    /** Mirrors {@code World.getBlockLightValue} in 1.7.10 by ignoring nighttime sky darkening. */
    private boolean lightAllowsStart() {
        int minimum = spec == null ? 0 : spec.minimumLightAbove();
        if (minimum <= 0 || level == null) return true;
        BlockPos above = worldPosition.above();
        if (!level.hasChunkAt(above)) return false;
        return level.getRawBrightness(above, 0) >= minimum;
    }

    // Server tick

    public static void serverTick(Level level, BlockPos pos, BlockState state, BasicMachineBlockEntity be) {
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

        long nominalInput = spec.energyIn();
        long minimumInput = inputMinimum();
        long maximumInput = inputMaximum();
        if (usesTimeEnergy() && switchesAllowRunning()) energyPort.addPackets(inputMaximum(), 1, 1);

        boolean wasRunning = running;
        boolean wasActive = active;
        if (running || inventoryDirty || level.getGameTime() % 12 == 0) {
            pollEnergy(level, pos, nominalInput);
        }
        tickProcessing(level, pos, minimumInput, maximumInput);
        energyPort.drain(maximumInput);

        if (covers.successful()) {
            inventoryDirty = true;
            covers.refreshWorkPossible(this.level, processor, inventoryDirty);
        }
        inventoryDirty = false;
        tickCovers(level, pos);
        if (running != wasRunning || active != wasActive) {
            updateBlockStates(running, active);
        }
        updateCoverSignals();
        if (running && !(this instanceof TrackedMultiblock)) {
            MachineEnvironmentalChecks.tick(this);
        }
    }

    private boolean prepareProcessing(Level level, BlockPos pos) {
        if (!structureComplete()) {
            covers.clearWorkState();
            stopRunning();
            return false;
        }

        covers.refreshWorkPossible(this.level, processor, inventoryDirty);
        // Automatic redstone switches read the previous tick's completion before it is cleared.
        boolean allowed = switchesAllowRunning();
        covers.setSuccessful(false);
        if (allowed) return true;

        energyPort.clearStored();
        stopRunning();
        tickCovers(level, pos);
        return false;
    }

    private void stopRunning() {
        if (!active && !running) return;
        active = false;
        running = false;
        updateBlockStates(false, false);
    }

    private void tickProcessing(Level level, BlockPos pos, long minimumInput, long maximumInput) {
        // A finished job retries blocked outputs even without fresh energy.
        if (processor.hasJob() && processor.progress() >= processor.totalWork()) {
            processJob(level, pos, 0);
            active = false;
            running = false;
            return;
        }

        if (energyPort.stored() < minimumInput || energyPort.stored() < processor.minimumEnergy()) {
            if (requiresConstantEnergy() && processor.hasJob() && processor.progress() > 0) {
                processor.loseProgress();
                markMachineDataChanged();
            }
            active = false;
            running = false;
            return;
        }

        if (!processor.hasJob()) tryStartRecipe();
        active = processor.hasJob();
        running = true;
        if (active) {
            processJob(level, pos, Math.min(maximumInput, energyPort.stored()));
        } else {
            autoIO(level, pos);
        }
    }

    private void tryStartRecipe() {
        if (processor.startJob() == RecipeProcessor.StartResult.NO_RECIPE) {
            energyPort.clearStartup();
        }
    }

    private void processJob(Level level, BlockPos pos, long suppliedEnergy) {
        if (energyPort.startup() > 0) {
            energyPort.payStartup();
            if (energyPort.startup() > 0) {
                markMachineDataChanged();
                return;
            }
        }
        if (processor.advance(suppliedEnergy)) {
            boolean finished = processor.flushOutputs();
            setChanged();
            if (finished) {
                covers.setSuccessful(true);
                onProcessFinished();
                processor.reset();
                energyPort.clearStartup();
                if (suppliedEnergy > 0 && !processor.hasJob()) tryStartRecipe();
            } else {
                processor.holdAtTotal();
            }
        }
        autoIO(level, pos);
        markMachineDataChanged();
    }

    private void updateBlockStates(boolean running, boolean active) {
        if (level == null || level.isClientSide) return;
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
        adjacentEnergySourcesChanged = true;
    }

    protected void updateAdjacentToggleableEnergySources() {
        if (level == null || level.isClientSide || spec == null || isRemoved()) return;
        for (var side : Direction.values()) {
            if (!isEnergyAcceptingFrom(spec.energyTag(), side, true)) continue;
            var target = worldPosition.relative(side);
            if (level.hasChunkAt(target)) {
                AdjacentEnergyControl.update(
                        level.getBlockEntity(target), spec.energyTag(), side.getOpposite(), !covers.stopped());
            }
        }
    }

    private void refreshAdjacentEnergySources() {
        var facing = getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        if (adjacentEnergySourcesChanged
                || adjacentEnergyFacing != facing
                || adjacentEnergyInputs != faceConfig.energyInputs()) {
            adjacentEnergySourcesChanged = false;
            adjacentEnergyFacing = facing;
            adjacentEnergyInputs = faceConfig.energyInputs();
            updateAdjacentToggleableEnergySources();
        }
    }

    private void pollEnergy(Level level, BlockPos pos, long size) {
        if (faceConfig.energyInputs() == 0) return;
        var type = spec.energyTag();
        for (int dir = 0; dir <= 5; dir++) {
            if (!FaceConfig.has(faceConfig.energyInputs(), dir)) continue;
            Direction side = relativeToAbsolute(dir);
            EnergyBlock source = energySource(level, pos, side, type);
            if (source == null) continue;
            long offered = source.getEnergyOffered(type, side.getOpposite(), size);
            if (offered <= 0) continue;
            long requested = energyPort.accepted(size, offered, inputMaximum());
            if (requested <= 0) continue;
            long extracted = source.doEnergyExtraction(type, side.getOpposite(), size, requested, true);
            if (extracted > 0) energyPort.addReceived(size, extracted, inputMaximum(), level);
        }

        var auxiliary = spec.auxiliaryEnergy();
        if (auxiliary == null) return;
        var auxTag = auxiliary.type();
        long auxSize = auxiliary.inputPerTick();
        long auxCap = auxiliary.capacity();
        for (int dir = 0; dir <= 5; dir++) {
            if (!FaceConfig.has(auxiliary.faceMask(), dir)) continue;
            Direction side = relativeToAbsolute(dir);
            EnergyBlock source = energySource(level, pos, side, auxTag);
            if (source == null) continue;
            long offered = source.getEnergyOffered(auxTag, side.getOpposite(), auxSize);
            if (offered <= 0) continue;
            long requested = energyPort.auxAccepted(auxSize, offered, auxCap);
            if (requested <= 0) continue;
            long extracted = source.doEnergyExtraction(auxTag, side.getOpposite(), auxSize, requested, true);
            if (extracted > 0) {
                energyPort.addAux(auxSize, extracted, auxCap);
                energyPort.payStartup();
            }
        }
    }

    @Nullable
    private EnergyBlock energySource(Level level, BlockPos pos, Direction side, EnergyType type) {
        BlockPos neighbor = pos.relative(side);
        if (!level.hasChunkAt(neighbor)) return null;
        BlockEntity entity = level.getBlockEntity(neighbor);
        if (entity instanceof BoundMachinePort part && part.isBoundTo(worldPosition)) return null;
        return entity instanceof EnergyBlock source && source.isEnergyEmittingTo(type, side.getOpposite(), false)
                ? source
                : null;
    }

    // Machine control

    private final MachineControl control = new MachineControl() {
        public boolean available() {
            return !isRemoved();
        }

        public boolean enabled() {
            return available() && !covers.stopped();
        }

        public boolean setEnabled(boolean enabled) {
            if (!available()) return false;
            if (level != null && level.isClientSide) return !covers.stopped();
            boolean changed = covers.setStopped(!enabled);
            inventoryDirty = true;
            if (changed) updateAdjacentToggleableEnergySources();
            if (!enabled) {
                energyPort.clearStored();
                active = false;
                running = false;
                onControlStopped();
                updateBlockStates(false, false);
            }
            setChanged();
            return !covers.stopped();
        }

        public boolean running() {
            return available() && controlRunning();
        }

        public boolean active() {
            return available() && controlActive();
        }

        public long progress() {
            return available() ? controlProgress() : 0;
        }

        public long progressMax() {
            return available() ? controlProgressMax() : 0;
        }

        public long energy() {
            return available() ? energyPort.stored() : 0;
        }

        public long energyCapacity() {
            return available() ? inputMaximum() : 0;
        }

        public long progressPerTick() {
            return available() ? controlProgressPerTick() : 0;
        }

        public int externalSignal(Direction side) {
            return available() && side != null ? covers.externalSignal(side) : 0;
        }

        public boolean setExternalSignal(Direction side, int level) {
            if (!available() || side == null || level < 0 || level > 15) return false;
            covers.setExternalSignal(side, level);
            return true;
        }
    };

    @Override
    public MachineControl machineControl(Direction side) {
        return control;
    }

    /** Dedicated executors override read state without duplicating switch/external-signal ownership. */
    protected boolean controlRunning() {
        return running;
    }

    protected boolean controlActive() {
        return active;
    }

    protected long controlProgress() {
        return covers.successful() ? 1 : processor.progress();
    }

    protected long controlProgressMax() {
        return covers.successful() ? 1 : processor.totalWork();
    }

    protected long controlProgressPerTick() {
        return active ? Math.min(inputMaximum(), energyPort.stored()) : 0;
    }

    protected void onControlStopped() {}

    // Covers

    @Override
    public PanelCoverRuntime panels() {
        return covers.panels();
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
        covers.releaseControl(cover);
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
        return covers.signal(output);
    }

    public int getStrongRedstoneSignal(Direction output) {
        return covers.strongSignal(output);
    }

    public MachineCoverSpec.State coverState() {
        return covers.state(running, active, processor.totalWork());
    }

    final boolean coverPowered() {
        return running;
    }

    protected final void updateCoverSignals() {
        covers.updateSignals(level, worldPosition);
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
        return covers.switchesAllowRunning(level, worldPosition);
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

    /** Deduct only deliveries confirmed by the shared transfer engine. */
    protected final void pushOutputItems(GTItemHandler target, Direction side) {
        autoIO.pushOutputItems(target, side);
    }

    /** A changed source/target must not make an already extracted item disappear. */
    protected void returnOrDrop(ItemStack leftover, GTItemHandler origin) {
        autoIO.returnOrDrop(leftover, origin);
    }

    /** A declared item-output cell. Face auto-output stays on {@link #autoOutputItems}. */
    protected void positionedItemOutput() {}

    /** A declared item-input cell. Face auto-input stays on {@link #autoInputItems}. */
    protected void positionedItemInput() {}

    /** A declared fluid-input cell. Face auto-input stays on {@link #autoInputFluids}. */
    protected void positionedFluidInput() {}

    private void autoIO(Level level, BlockPos pos) {
        tools.autoIO(level, pos, faceConfig);
    }

    protected boolean automaticTransferEnabled(Transfer transfer) {
        return tools.enabled(transfer);
    }

    protected boolean toolModeAllowsStart() {
        return tools.allowsRecipeStart(inventory);
    }

    /** A reset cancels consumed work, but never removes items already in the machine's slots. */
    protected void resetProcessingWithTool() {
        processor.cancelJob();
        covers.clearWorkState();
        active = false;
        running = false;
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

    @Override
    public MachineInventory autoIOInventory() {
        return inventory;
    }

    @Override
    public Direction autoIORelativeToAbsolute(int relDir) {
        return relativeToAbsolute(relDir);
    }

    @Override
    public boolean autoIOShutters(Direction side) {
        return isFaceShuttered(side);
    }

    @Override
    public boolean autoIOAllowsItemTraffic(Direction side, ItemStack stack, boolean inserting) {
        return BasicMachineIOPorts.allowsItemTraffic(this, side, stack, inserting);
    }

    @Override
    public boolean autoIOAllowsFluidTraffic(Direction side, FluidAmount stack, boolean filling) {
        return ioPorts.allowsFluidTraffic(side, stack, filling);
    }

    @Override
    public boolean autoIOAcceptsInput(int slot, ItemStack stack) {
        return canInsertAutomatically(slot, stack);
    }

    @Override
    public GTFluidHandler autoIOFluidOutputTarget(Level level, BlockPos pos, Direction absolute) {
        return automaticFluidOutputTarget(level, pos, absolute);
    }

    @Override
    public BlockEntity autoIOOwner() {
        return this;
    }

    protected void autoInputItems(Level level, BlockPos pos, int relDir) {
        autoIO.inputItems(level, pos, relDir);
    }

    protected void autoOutputItems(Level level, BlockPos pos, int relDir) {
        autoIO.outputItems(level, pos, relDir);
    }

    protected void autoInputFluids(Level level, BlockPos pos, int relDir) {
        autoIO.inputFluids(level, pos, relDir);
    }

    protected void autoOutputFluids(Level level, BlockPos pos, int relDir) {
        autoIO.outputFluids(level, pos, relDir);
    }

    /** Dedicated controllers may output beneath their structure rather than the main block. */
    protected GTFluidHandler automaticFluidOutputTarget(Level level, BlockPos pos, Direction absolute) {
        return autoIO.defaultFluidOutputTarget(level, pos, absolute);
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

    final int relativeDir(Direction absolute) {
        return MachineDirections.relative(facing(), absolute);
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

    private MachineItemHandler itemHandler() {
        return inventory == null ? null : inventory.items();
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

    /**
     * GT6 {@code MultiTileEntityBasicMachine.canInsertItem2}: automatic transfer reaches input
     * slots only, admits recipe inputs (or potions in their own slot), and keeps one stack per slot.
     */
    protected boolean canInsertAutomatically(int viewSlot, ItemStack stack) {
        if (inventory == null || viewSlot < 0 || viewSlot >= visibleInputSlots()) return false;
        if (viewSlot >= inputSlots())
            return inventory.potionInput() != null && inventory.potionInput().isItemValid(0, stack);
        return acceptsAutomaticInput(stack) && inventory.items().automationSlotAccepts(viewSlot, stack);
    }

    @Override
    public GTItemHandler componentItems(Direction side) {
        return ioPorts.componentItems();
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
        return ioPorts.itemView();
    }

    @Override
    public void dropContents() {
        if (level == null || level.isClientSide) return;
        BlockContents.drop(this, itemHandler());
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
    public boolean isFluidValid(int tank, @NotNull FluidAmount stack) {
        return inventory != null && inventory.isFluidValid(tank, stack);
    }

    @Override
    public int fill(FluidAmount resource, FluidAction action) {
        return inventory == null ? 0 : inventory.fill(resource, action);
    }

    @Override
    public @NotNull FluidAmount drain(FluidAmount resource, FluidAction action) {
        return inventory == null ? FluidAmount.EMPTY : inventory.drain(resource, action);
    }

    @Override
    public @NotNull FluidAmount drain(int maxDrain, FluidAction action) {
        return inventory == null ? FluidAmount.EMPTY : inventory.drain(maxDrain, action);
    }

    /**
     * Funnel and nozzle access is separate from the facing capability: funnels only fill the
     * input tanks, taps and nozzles drain outputs first and then fall back to the inputs.
     */
    @Override
    public GTFluidHandler fluidToolHandler(Direction side, boolean filling) {
        if (isRemoved() || inventory == null) return null;
        return filling ? inventory.toolFillHandler() : inventory.toolDrainHandler();
    }

    // Energy access

    @Override
    public boolean isEnergyType(EnergyType energyType, @Nullable Direction side, boolean emitting) {
        return energyPort.isEnergyType(this, energyType, side, emitting);
    }

    @Override
    public Collection<EnergyType> getEnergyTypes(@Nullable Direction side) {
        return energyPort.getEnergyTypes(this, side);
    }

    @Override
    public boolean isEnergyAcceptingFrom(EnergyType energyType, @Nullable Direction side, boolean theoretical) {
        if (!isEnergyType(energyType, side, false) || (!theoretical && covers.stopped())) return false;
        if (side == null) return true;
        return (spec.energyTag() == energyType && FaceConfig.has(faceConfig.energyInputs(), relativeDir(side)))
                || usesAuxiliaryInput(energyType, side);
    }

    /** Disjoint faces distinguish two inputs of the same type; unsided calls retain auxiliary priority. */
    @Override
    public boolean usesAuxiliaryInput(EnergyType energyType, @Nullable Direction side) {
        var auxiliary = spec == null ? null : spec.auxiliaryEnergy();
        return auxiliary != null
                && auxiliary.type() == energyType
                && (side == null || FaceConfig.has(auxiliary.faceMask(), relativeDir(side)));
    }

    @Override
    public @Nullable EnergyType auxiliaryTag() {
        var auxiliary = spec == null ? null : spec.auxiliaryEnergy();
        return auxiliary == null ? null : auxiliary.type();
    }

    @Override
    public long energyInputMaximum() {
        return inputMaximum();
    }

    @Override
    public void markEnergyDataChanged() {
        markMachineDataChanged();
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType energyType, @Nullable Direction side, boolean theoretical) {
        return energyPort.isEnergyEmittingTo(this, energyType, side, theoretical);
    }

    @Override
    public long doInject(EnergyType energyType, @Nullable Direction side, long size, long amount, boolean doInject) {
        return energyPort.doInject(this, energyType, side, size, amount, doInject);
    }

    /** Original root overload policy, shared by EU, RU, KU and other machine inputs. */
    @Override
    public void overloadEnergy(long size, EnergyType energyType) {
        energyPort.recordOverload(level);
        MachineOverload.apply(this, size, energyType);
    }

    @Override
    public long doExtract(EnergyType energyType, @Nullable Direction side, long size, long amount, boolean doExtract) {
        return energyPort.doExtract(this, energyType, side, size, amount, doExtract);
    }

    @Override
    public long getEnergyDemanded(EnergyType energyType, @Nullable Direction side, long size) {
        return energyPort.getEnergyDemanded(this, energyType, side, size);
    }

    @Override
    public long getEnergyOffered(EnergyType energyType, @Nullable Direction side, long size) {
        return energyPort.getEnergyOffered(this, energyType, side, size);
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType energyType, @Nullable Direction side) {
        return energyPort.getEnergySizeInputRecommended(this, energyType, side);
    }

    @Override
    public long getEnergySizeInputMin(EnergyType energyType, @Nullable Direction side) {
        return energyPort.getEnergySizeInputMin(this, energyType, side);
    }

    @Override
    public long getEnergySizeInputMax(EnergyType energyType, @Nullable Direction side) {
        return energyPort.getEnergySizeInputMax(this, energyType, side);
    }

    @Override
    public long getEnergySizeOutputRecommended(EnergyType energyType, @Nullable Direction side) {
        return energyPort.getEnergySizeOutputRecommended(this, energyType, side);
    }

    @Override
    public long getEnergySizeOutputMin(EnergyType energyType, @Nullable Direction side) {
        return energyPort.getEnergySizeOutputMin(this, energyType, side);
    }

    @Override
    public long getEnergySizeOutputMax(EnergyType energyType, @Nullable Direction side) {
        return energyPort.getEnergySizeOutputMax(this, energyType, side);
    }

    // Sided capabilities

    @Override
    protected @Nullable GTItemHandler getItemCapability(@Nullable Direction side) {
        return inventory != null ? ioPorts.itemCapability(side, faceConfig) : null;
    }

    @Override
    protected @Nullable GTFluidHandler getFluidCapability(@Nullable Direction side) {
        return inventory != null ? ioPorts.fluidCapability(side, faceConfig) : null;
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
        covers.saveControl(tag);

        tag.put(NBT_INVENTORY, HandlerNbt.save(inventory.items(), lookup));
        if (inventory.potionInput() != null) {
            tag.put(NBT_POTION_INPUT, HandlerNbt.save(inventory.potionInput(), lookup));
        }
        if (recipeMap == MachineRecipeMaps.Autocrafter
                || !autocraftingProgram.getStackInSlot(0).isEmpty()) {
            tag.put(NBT_AUTOCRAFTING_PROGRAM, HandlerNbt.save(autocraftingProgram, lookup));
        }

        tag.putLong(NBT_ENERGY, energyPort.stored());
        processor.save(tag, lookup);
        if (spec != null && spec.auxiliaryEnergy() != null) {
            tag.putLong(NBT_AUX_ENERGY, energyPort.auxStored());
            tag.putLong(NBT_STARTUP_ENERGY, energyPort.startup());
        }

        saveTanks(tag, NBT_TANKS_IN, inventory.tanksInput(), lookup);
        saveTanks(tag, NBT_TANKS_OUT, inventory.tanksOutput(), lookup);
        covers.save(tag, lookup);
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        if (tag.contains(NBT_AUTOCRAFTING_PROGRAM, Tag.TAG_COMPOUND)) {
            CompoundTag savedProgram = tag.getCompound(NBT_AUTOCRAFTING_PROGRAM).copy();
            savedProgram.putInt("Size", 1);
            HandlerNbt.load(autocraftingProgram, savedProgram, lookup);
        }
        ignitionTicks = Math.max(0, tag.getByte(OriginalBasicMachineRules.IGNITION_NBT));
        tools.load(tag);
        covers.loadControl(tag);
        adjacentEnergySourcesChanged();
        inventoryDirty = true;

        if (tag.contains(NBT_ENERGY)) energyPort.setStored(tag.getLong(NBT_ENERGY));
        processor.load(tag, lookup);
        var auxiliary = spec == null ? null : spec.auxiliaryEnergy();
        energyPort.setAuxStored(auxiliary == null ? 0 : clamp(tag.getLong(NBT_AUX_ENERGY), 0, auxiliary.capacity()));
        energyPort.setStartup(auxiliary == null ? 0 : Math.max(0, tag.getLong(NBT_STARTUP_ENERGY)));
        if (!processor.hasJob()) energyPort.clearStartup();

        if (inventory != null) {
            if (tag.contains(NBT_INVENTORY)) {
                HandlerNbt.load(inventory.items(), tag.getCompound(NBT_INVENTORY), lookup);
            }
            if (inventory.potionInput() != null && tag.contains(NBT_POTION_INPUT)) {
                HandlerNbt.load(inventory.potionInput(), tag.getCompound(NBT_POTION_INPUT), lookup);
            }
            loadTanks(tag, NBT_TANKS_IN, inventory.tanksInput(), lookup);
            loadTanks(tag, NBT_TANKS_OUT, inventory.tanksOutput(), lookup);
        }
        covers.load(tag, lookup);
        sanitizeForSpec();
    }

    private static void saveTanks(
            CompoundTag tag, String prefix, FluidTankGT[] tanks, @Nullable HolderLookup.Provider lookup) {
        for (int i = 0; i < tanks.length; i++) {
            CompoundTag data = new CompoundTag();
            NbtCompat.writeTank(tanks[i], data, lookup);
            tag.put(prefix + i, data);
        }
    }

    private static void loadTanks(
            CompoundTag tag, String prefix, FluidTankGT[] tanks, @Nullable HolderLookup.Provider lookup) {
        for (int i = 0; i < tanks.length; i++) {
            String key = prefix + i;
            if (tag.contains(key)) NbtCompat.readTank(tanks[i], tag.getCompound(key), lookup);
        }
    }

    /** Re-derive or bound every value that a save or {@code /data merge block} could have forged. */
    private void sanitizeForSpec() {
        if (spec == null) {
            needsSpecValidation = true;
            return;
        }
        needsSpecValidation = false;
        if (inventory != null) inventory.restoreConfiguredTankCapacities();
        energyPort.setStored(clamp(energyPort.stored(), 0, inputMaximum()));
        processor.sanitize();
        if (!processor.hasPendingOutputs() || !processor.hasJob()) energyPort.clearStartup();
    }

    private static long clamp(long value, long minimum, long maximum) {
        return Math.max(minimum, Math.min(maximum, value));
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
