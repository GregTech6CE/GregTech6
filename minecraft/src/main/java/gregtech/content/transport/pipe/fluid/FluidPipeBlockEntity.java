package gregtech.content.transport.pipe.fluid;

import gregtech.api.machine.BlockFace;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.fluid.FluidCompat;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.cover.ComponentCoverRuntime;
import gregtech.content.cover.CoverAttachmentBehaviors;
import gregtech.content.cover.CoverItems;
import gregtech.content.cover.CoverUtilityBehaviors;
import gregtech.content.cover.PanelCoverRuntime;
import gregtech.content.data.GregTechConstants;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTFluids;
import gregtech.content.transport.pipe.PipeAutoConnections;
import gregtech.content.transport.pipe.PipeBlockEntity;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidContainerInteraction;
import gregtech.engine.fluid.FluidHazards;
import gregtech.engine.fluid.FluidKey;
import gregtech.engine.fluid.FluidPipeChannels;
import gregtech.engine.fluid.FluidPipeSafety;
import gregtech.engine.fluid.FluidTransportEnvironment;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.fluid.PipeIgnition;
import gregtech.engine.machine.PipeSpec;
import gregtech.util.GTEntityHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * GT6 fluid pipe tile entity. Single class handles all sizes via {@link PipeSpec}.
 *
 * <h2>Covers: a fluid pipe is a cover host, the way GT6's own pipe is</h2>
 *
 * <p>GT6 attaches covers to <em>tiles</em>, and two of its covers are pipe covers first and machine
 * covers second: the pressure valve, whose {@code interceptCoverPlacement} refuses any host that is
 * not a fluid pipe with exactly one channel ({@code CoverPressureValve}), and the fluid filter, whose
 * {@code interceptFluidFill}/{@code interceptFluidDrain} are asked from the pipe's own fill path
 * ({@code CoverFilterFluid}). The native cover host follows these rules:</p>
 *
 * <ul>
 *   <li><b>No switch/mode control.</b> The pipe is not a {@code MachineControl.Provider}.
 *       Its separate {@code ProgressSensorSource} reports the native transferred-volume
 *       counter, so progress covers work without inventing machine on/off or running state.</li>
 *   <li><b>No inventory.</b> The item retriever moves items into the host's own slots
 *       ({@code CoverUtilityBehaviors.tickRetriever}'s {@code target}); a pipe has no slots, so a
 *       retriever attached to one never acts.</li>
 *   <li><b>Lazily allocated cover state.</b> See the field comments below.</li>
 * </ul>
 *
 * <p>Channels carry fluid without storing it. External fills are synchronous; native offers
 * settle at the end of the level tick.</p>
 */
public class FluidPipeBlockEntity extends PipeBlockEntity<GTFluidHandler>
        implements GTFluidHandler,
                gregtech.api.sensor.CompressionSensorSource,
                gregtech.api.sensor.TemperatureSource,
                gregtech.api.sensor.ProgressSensorSource {
    private static final Direction[] SIDES = Direction.values();

    @Override
    public long gibblValue(BlockFace side) {
        return 0;
    }

    @Override
    public long gibblMaximum(BlockFace side) {
        return 0;
    }

    private final PipeSpec spec;
    private long temperature = GregTechConstants.DEF_ENV_TEMP;
    private long transferredAmount;
    private long lastLeakSoundTick = Long.MIN_VALUE;
    /** Set on load; the next server tick repairs half-connections that the load order hid. */
    private boolean reconnectPending = true;

    private long sleepUntil;
    /** Physical snapshot membership. No network inventory is persisted. */
    private FluidPipeNetwork.Membership membership;

    // One-tick reservations, never inventory. They survive snapshot invalidation within the tick.
    private long trafficTick = Long.MIN_VALUE;
    private int channelsUsed;
    private FluidKey[] carried;
    private long[] spent;

    private static final String NBT_TEMPERATURE = "gt.temperature";
    private static final String NBT_TRANSFERRED = "gt.transferred";

    /**
     * Local counter advanced by the covered tick pass. It is not the original global
     * SERVER_TIME used by CoverDrain and CoverVent and is not persisted by this pipe.
     */
    private long coverTicks;

    private FluidPipeIntake[] intakes;

    public FluidPipeBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.spec = specFromState(state);
    }

    public FluidPipeBlockEntity(BlockPos pos, BlockState state) {
        this(GTBlockEntities.FLUID_PIPE.get(), pos, state);
    }

    private static PipeSpec specFromState(BlockState state) {
        if (state.getBlock() instanceof FluidPipeBlock pipe) return pipe.spec();
        throw new IllegalStateException("FluidPipeBlockEntity on non-pipe block");
    }

    public PipeSpec spec() {
        return spec;
    }

    public FluidPipeNetwork network() {
        return membership == null ? null : membership.network();
    }

    void membership(FluidPipeNetwork.Membership membership) {
        this.membership = membership;
    }

    private boolean checkHeat() {
        if (temperature <= spec.maxTemperature()) return true;
        PipeIgnition.igniteNeighbors(level, worldPosition);
        if (!overheatDestroysPipe()) return true;
        level.setBlock(worldPosition, net.minecraft.world.level.block.Blocks.FIRE.defaultBlockState(), 3);
        return false;
    }

    static long fluidTemperature(FluidAmount fluid) {
        var entry = GTFluids.entryForFluid(fluid.fluid());
        return entry == null ? FluidCompat.temperature(fluid) : entry.temperature();
    }

    void beginNetworkTick() {
        if (reconnectPending) {
            reconnectPending = false;
            autoConnectOnPlace(null);
        }
        if (coverStore.hasCovers()) tickCovers();
    }

    boolean permitsFlow(Direction face, boolean incoming, FluidAmount fluid) {
        if (!hasCovers()) return true;
        ItemStack cover = getCover(face);
        if (cover.isEmpty()) return true;
        if (!ComponentCoverRuntime.allowsFluid(cover, incoming)) return false;
        return coverFluidFilterPermits(face, fluid);
    }

    boolean canRelieve() {
        return coverTicks > CoverUtilityBehaviors.VALVE_MIN_TICKS && !coverStore.stopped();
    }

    /** The same variant cannot spend a second channel to evade its per-tick rate. */
    int channel(FluidKey fluid, long tick) {
        if (trafficTick != tick) return 0;
        for (int i = 0; i < channelsUsed; i++) {
            if (carried[i].equals(fluid)) return i;
        }
        return channelsUsed < carried.length ? channelsUsed : -1;
    }

    long remaining(int channel, long tick) {
        return channel < 0
                ? 0
                : spec.bandwidthPerTank() - (trafficTick == tick && channel < channelsUsed ? spent[channel] : 0);
    }

    /** Apply environmental effects only once per flowing channel, not once per decomposed path. */
    void recordFlow(FluidAmount fluid, long amount, int channel, long tick, long kelvin, boolean hazardous) {
        if (trafficTick != tick) {
            if (carried == null) {
                carried = new FluidKey[spec.tankCount()];
                spent = new long[carried.length];
            }
            trafficTick = tick;
            channelsUsed = 0;
            transferredAmount = 0;
            wake();
        }
        transferredAmount += amount;
        if (channel < channelsUsed) {
            spent[channel] += amount;
            return;
        }
        // Newly occupied channels form a prefix. No need to clear both arrays every tick.
        channelsUsed++;
        carried[channel] = fluid.key();
        spent[channel] = amount;
        updateNetworkTemperature(FluidPipeSafety.observeTemperature(temperature, kelvin, transferredAmount == amount));
        if (hazardous && !checkSafety(fluid)) return;
        checkHeat();
    }

    void finishNetworkTick() {
        if (saveIntakeBatches()) setChanged();
        if (trafficTick != level.getGameTime()) {
            channelsUsed = 0;
            transferredAmount = 0;
            if (!checkHeat()) return;
            updateNetworkTemperature(FluidPipeSafety.emptyTemperature(temperature, environmentTemperature()));
        }
    }

    /** Temperature is sampled directly, not a comparator inventory. The next save reads the latest
     * value of every pipe in this chunk, even if a different pipe marked it dirty first. */
    private void updateNetworkTemperature(long next) {
        if (temperature == next) return;
        temperature = next;
        var chunk = level.getChunkAt(worldPosition);
        if (!chunk.isUnsaved()) chunk.setUnsaved(true);
    }

    public boolean isIdle() {
        return !reconnectPending && !coverStore.hasCovers() && temperature == environmentTemperature();
    }

    boolean due(long now) {
        return now >= sleepUntil;
    }

    void sleepUntil(long tick) {
        sleepUntil = tick;
    }

    void wake() {
        sleepUntil = 0;
    }

    FluidAmount channelFlow(int channel) {
        return channel < channelsUsed ? FluidAmount.of(carried[channel], spent[channel]) : FluidAmount.EMPTY;
    }

    private long environmentTemperature() {
        return FluidTransportEnvironment.environmentTemperature(level, worldPosition);
    }

    // ── Covers: host API (GT6's fluid pipe as a cover host) ──────────────────

    @Override
    public Family pipeFamily() {
        return Family.FLUID;
    }

    /** Pressure valves are restricted to single-channel pipes. */
    @Override
    public boolean supportsPressureValve() {
        return spec.tankCount() == 1;
    }

    @Override
    public void attached(Direction side, ItemStack stack) {
        coverChanged(side, stack, false);
    }

    /** The signals a pipe face can emit are the panel ones; {@code afterTick} publishes them. */
    @Override
    public void removed(Direction side, ItemStack stack) {
        if (intakes != null && intakes[side.ordinal()] != null) intakes[side.ordinal()].save(this);
        coverChanged(side, stack, true);
    }

    @Override
    public void dropCovers() {
        // A hazard can destroy the pipe in the middle of dispatch, before finishNetworkTick.
        saveIntakeBatches();
        super.dropCovers();
    }

    private boolean saveIntakeBatches() {
        if (intakes == null) return false;
        boolean changed = false;
        for (var intake : intakes) if (intake != null) changed |= intake.save(this);
        return changed;
    }

    private void coverChanged(Direction side, ItemStack stack, boolean removed) {
        invalidatePipeFace(side);
        if (intakes != null) intakes[side.ordinal()] = null;
        // A valve adds a local overflow destination even on a physically disconnected face.
        var snapshot = network();
        if (snapshot != null && CoverUtilityBehaviors.PRESSURE_VALVE.equals(CoverItems.behavior(stack))) {
            snapshot.invalidate();
        }
        if (removed) panels().afterTick();
        syncCovers();
        FluidPipeTickPhases.wakeAround(this);
    }

    /** Refresh the controller before its pause gate, then dispatch valid covers with source cadence. */
    private void tickCovers() {
        PanelCoverRuntime runtime = panels();
        coverTicks++;
        runtime.beforeTick();
        if (runtime.stopped()) {
            runtime.afterTick();
            return;
        }
        for (Direction side : SIDES) {
            String id = coverIdOf(side);
            if (id == null) continue;
            switch (id) {
                case CoverItems.PUMP, CoverAttachmentBehaviors.DRAIN -> {
                    boolean drain = CoverAttachmentBehaviors.DRAIN.equals(id);
                    if (intakes == null) intakes = new FluidPipeIntake[SIDES.length];
                    int index = side.ordinal();
                    if (intakes[index] == null) intakes[index] = new FluidPipeIntake(this, side, drain);
                    intakes[index].tick(this, side, coverTicks);
                }
                case CoverItems.CONVEYOR, CoverItems.ROBOT_ARM ->
                    ComponentCoverRuntime.tick(this, side, level.getGameTime());
                case CoverUtilityBehaviors.PRESSURE_VALVE -> {
                    // CoverPressureValve.onTickPost disconnects even when there is no flow.
                    if (coverTicks > CoverUtilityBehaviors.VALVE_MIN_TICKS)
                        gregtech.content.cover.CoverConnections.update(this, side, false);
                }
                case CoverAttachmentBehaviors.AIR_VENT ->
                    CoverAttachmentBehaviors.tickVent(level, worldPosition, side, this, coverTicks);
                default -> {}
            }
        }
        runtime.afterTick();
    }

    @Override
    public boolean supportsFilterCover(String behavior) {
        return CoverUtilityBehaviors.FILTER_ITEM.equals(behavior)
                || CoverUtilityBehaviors.FILTER_FLUID.equals(behavior);
    }

    @Override
    public void wakeAfterFilterChange() {
        FluidPipeTickPhases.wakeAround(this);
    }

    /** GT6 runs magic, gas, plasma and acid independently against the original channel fluid. */
    private boolean checkSafety(FluidAmount fluid) {
        Fluid fluidType = fluid.fluid();
        if (FluidHazards.magicLoss(fluidType, spec.protections()) > 0) {
            leakSound();
            // Original direct applyPotion has no thermal/chemical armor or creative immunity gate.
            hurtAround(worldPosition, 3.0D, entity -> {
                if (entity instanceof LivingEntity living) {
                    living.addEffect(new MobEffectInstance(MobEffects.POISON, 1200, 1));
                }
            });
            if (magicDestroysPipe()) {
                // GT6's absent-Thaumcraft fallback is air (IL.block -> ST.block(null) -> CS.NB).
                // A future pollution integration must supply the actual mod's registered block.
                level.removeBlock(worldPosition, false);
                return false;
            }
        }
        var losses = FluidHazards.pipeLosses(fluidType, spec.protections());
        if (losses.gas() > 0) leakHeat();
        if (losses.plasma() > 0) leakHeat();
        if (losses.acid() > 0) {
            leakSound();
            hurtAround(
                    worldPosition,
                    1.0D,
                    entity -> GTEntityHelper.applyChemDamage(entity, FluidHazards.PIPE_ACID_DAMAGE));
            if (corrosionDestroysPipe()) {
                level.removeBlock(worldPosition, false);
                return false;
            }
        }
        return true;
    }

    /** Random decision isolated so world tests can exercise both corrosion outcomes deterministically. */
    protected boolean corrosionDestroysPipe() {
        return level.random.nextInt(FluidHazards.PIPE_ACID_DESTROY_CHANCE) == 0;
    }

    /** One percent per overheated channel, as in original onServerTickPre. */
    protected boolean overheatDestroysPipe() {
        return level.random.nextInt(100) == 0;
    }

    protected boolean magicDestroysPipe() {
        return level.random.nextInt(FluidHazards.PIPE_MAGIC_DESTROY_CHANCE) == 0;
    }

    private void leakSound() {
        long tick = level.getGameTime();
        if (lastLeakSoundTick == tick) return;
        lastLeakSoundTick = tick;
        level.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 1.0F);
    }

    private void leakHeat() {
        leakSound();
        hurtAround(
                worldPosition,
                2.0D,
                entity -> GTEntityHelper.applyTemperatureDamage(
                        entity,
                        temperature,
                        FluidHazards.PIPE_TEMPERATURE_MULTIPLIER,
                        FluidHazards.PIPE_TEMPERATURE_CAP));
    }

    /**
     * Everything within {@code inflate} blocks of the pipe, hurt by {@code action}. GT6's
     * {@code box(...)} bounds are inclusive on the lower and exclusive on the upper corner, which is
     * what an inflated {@link AABB} around the pipe's own block already is - so {@code inflate(1.0D)}
     * is GT6's 3x3x3 and {@code inflate(2.0D)} its 5x5x5.
     *
     * <p>Only called on the hazard path, never for a pipe whose flags accept its fluid, so the one
     * list allocation per offending tick is not on the ordinary transfer path.
     */
    private void hurtAround(BlockPos pos, double inflate, java.util.function.Consumer<Entity> action) {
        for (Entity entity : level.getEntitiesOfClass(Entity.class, new AABB(pos).inflate(inflate))) {
            action.accept(entity);
        }
    }

    private static final PipeAutoConnections<FluidPipeBlockEntity> AUTO_CONNECTIONS = new PipeAutoConnections<>(
            FluidPipeBlockEntity.class,
            FluidPipeBlock::propFor,
            FluidPipeBlockEntity::isFaceManuallyDisconnected,
            FluidPipeBlockEntity::isConnectableNeighbor,
            FluidPipeBlockEntity::isNativePlacementEndpoint);

    void autoConnectOnPlace(@Nullable Direction clickedFace) {
        AUTO_CONNECTIONS.onPlace(this, clickedFace);
    }

    boolean tryConnectTo(Direction side) {
        return AUTO_CONNECTIONS.tryConnect(this, side);
    }

    /** Ordinary capability endpoints connect only when explicitly clicked during placement. */
    private boolean isNativePlacementEndpoint(Direction side) {
        BlockPos target = worldPosition.relative(side);
        if (level == null || !level.hasChunkAt(target)) return false;
        GTFluidHandler handler = BlockCapabilities.fluidHandler(level, target, side.getOpposite());
        return handler != null && handler.getTanks() > 0;
    }

    private boolean isConnectableNeighbor(Direction side) {
        BlockPos neighborPos = worldPosition.relative(side);
        BlockState neighborState = level.getBlockState(neighborPos);
        Direction neighborSide = side.getOpposite();
        if (neighborState.getBlock() instanceof gregtech.api.transport.FluidPipeConnectable block
                && block.canConnectFluidPipe(neighborSide)) return true;
        return level.getBlockEntity(neighborPos) instanceof gregtech.api.transport.FluidPipeConnectable host
                && host.canConnectFluidPipe(neighborSide);
    }

    @Override
    protected void manualDisconnectChanged() {
        FluidPipeTickPhases.wakeAround(this);
    }

    static boolean isWater(FluidAmount fluid) {
        if (fluid.fluid() == net.minecraft.world.level.material.Fluids.WATER) return true;
        var entry = GTFluids.entryForFluid(fluid.fluid());
        return entry != null && (entry.flags() & gregtech.content.data.FluidCatalog.FluidFlags.WATER) != 0;
    }

    /** -1 means use an ordinary endpoint. A recognized cauldron that cannot take a whole step returns zero. */
    static int fillCauldron(Level level, BlockPos pos, BlockState cauldron, long available, FluidAction action) {
        int current;
        if (cauldron.is(Blocks.CAULDRON)) current = 0;
        else if (cauldron.is(Blocks.WATER_CAULDRON)) current = cauldron.getValue(LayeredCauldronBlock.LEVEL);
        else return -1;
        int cost = FluidPipeChannels.cauldronCost(current, available);
        if (cost == 0 || action.simulate()) return cost;
        BlockState filled = Blocks.WATER_CAULDRON
                .defaultBlockState()
                .setValue(LayeredCauldronBlock.LEVEL, current + cost * 3 / 1000);
        return level.setBlockAndUpdate(pos, filled) ? cost : 0;
    }

    public void printNetworkInfo(Player player) {
        FluidPipeContents.describe(this).forEach(player::sendSystemMessage);
    }

    // === GTFluidHandler ===

    @Override
    public int getTanks() {
        return spec.tankCount();
    }

    @NotNull
    @Override
    public FluidAmount getFluidInTank(int tank) {
        return FluidAmount.EMPTY;
    }

    @Override
    public int getTankCapacity(int tank) {
        return 0;
    }

    @Override
    public boolean isFluidValid(int tank, @NotNull FluidAmount stack) {
        return tank >= 0 && tank < spec.tankCount();
    }

    @Override
    public int fill(FluidAmount resource, FluidAction action) {
        return push(null, resource, action);
    }

    private int push(@Nullable Direction face, FluidAmount fluid, FluidAction action) {
        if (fluid.isEmpty()) return 0;
        var network = FluidPipeNetworks.networkOf(this);
        return network == null ? 0 : network.push(this, face, fluid, action);
    }

    @NotNull
    @Override
    public FluidAmount drain(FluidAmount resource, FluidAction action) {
        return FluidAmount.EMPTY;
    }

    @NotNull
    @Override
    public FluidAmount drain(int maxDrain, FluidAction action) {
        return FluidAmount.EMPTY;
    }

    @Override
    protected GTFluidHandler unsidedPipeHandler() {
        return this;
    }

    @Override
    protected GTFluidHandler createFaceHandler(Direction side) {
        return new FaceFluidHandler(this, side);
    }

    @Override
    protected @Nullable GTFluidHandler getFluidCapability(@Nullable Direction side) {
        return capabilityHandler(side);
    }

    final boolean connected(Direction side) {
        return !isRemoved() && getBlockState().getValue(FluidPipeBlock.propFor(side));
    }

    /**
     * GT6 {@code CoverFilterFluid} asked about the cover on {@code side}; the pipe's
     * counterpart of {@link BasicMachineBlockEntity#coverFluidFilterPermits(Direction, FluidAmount)}.
     * {@code true} means "may pass", which is the inverse of the original's
     * {@code interceptFluidFill} / {@code interceptFluidDrain}.
     *
     * <p>A face with <b>no cover at all</b> and a face whose cover is not a fluid filter both permit:
     * {@code CoverItems.behavior(ItemStack.EMPTY)} is {@code null}, so the {@code FILTER_FLUID} test
     * in {@link CoverUtilityBehaviors#fluidFilterPermits} fails and the candidate is never looked at.
     * An <em>empty filter stack on a real fluid filter cover</em> is the other case and is not
     * permissive: it returns {@code MachineCoverSpec.inverted(cover)}, false in the default whitelist
     * mode and true only in the inverted one — GT6 {@code CoverFilterFluid}
     * {@code return aData.mVisuals[aCoverSide] == 0;}. A suspended cover (a controller cover holding
     * the pipe) refuses everything.</p>
     */
    boolean coverFluidFilterPermits(Direction side, @Nullable FluidAmount candidate) {
        return !coverStore.shuttered(side)
                && CoverUtilityBehaviors.fluidFilterPermits(
                        getCover(side), coverStore.stopped(), candidate, level.registryAccess());
    }

    // === NBT ===

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        temperature = tag.contains(NBT_TEMPERATURE) ? tag.getLong(NBT_TEMPERATURE) : GregTechConstants.DEF_ENV_TEMP;
        loadManualDisconnects(tag);
        intakes = null;
        coverStore.load(tag, lookup);
        loadCoverRuntime(tag);
    }

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        writePipeState(tag, lookup);
    }

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeUpdateTag(tag, lookup);
        writePipeState(tag, lookup);
        tag.putLong(NBT_TRANSFERRED, transferredAmount);
    }

    @Override
    protected void readUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readUpdateTag(tag, lookup);
        transferredAmount = tag.getLong(NBT_TRANSFERRED);
    }

    private void writePipeState(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        tag.putLong(NBT_TEMPERATURE, temperature);
        saveManualDisconnects(tag);
        coverStore.save(tag, lookup);
        saveCoverRuntime(tag);
    }

    // Counter lifetime is the existing native pipe tick interval, not tank occupancy.
    @Override
    public long progressValue(BlockFace side) {
        return transferredAmount;
    }

    @Override
    public long progressMaximum(BlockFace side) {
        return spec.bandwidthPerTank() * spec.tankCount();
    }

    long getTransferredAmount() {
        return transferredAmount;
    }

    @Override
    public long temperatureK(BlockFace side) {
        return temperature;
    }

    @Override
    public long maximumK(BlockFace side) {
        return spec.maxTemperature();
    }

    long getTemperature() {
        return temperature;
    }

    /** Container transactions use the clicked face, including its connection and filter. */
    net.minecraft.world.InteractionResult handleUse(
            Player player, net.minecraft.world.InteractionHand hand, Direction side) {
        if (level == null || !FluidContainerInteraction.canInteract(player, hand))
            return net.minecraft.world.InteractionResult.PASS;
        if (level.isClientSide) return net.minecraft.world.InteractionResult.SUCCESS;
        GTFluidHandler face = externalPipeHandler(side);
        if (FluidContainerInteraction.use(player, hand, face)) setChanged();
        return net.minecraft.world.InteractionResult.CONSUME;
    }

    @Override
    protected double neighborHalf(BlockState state, Direction side) {
        return gregtech.engine.machine.PipeGeometry.connectedFluidNeighborHalf(state, side);
    }

    @Override
    protected int connectionMask(BlockState state) {
        return AUTO_CONNECTIONS.connectionMask(state);
    }

    @Override
    protected void joinedLevel() {
        FluidPipeTickPhases.joined(this);
    }

    @Override
    protected void leftLevel() {
        FluidPipeTickPhases.left(this);
        FluidPipeNetworks.left(this);
    }

    @Override
    protected void connectionsChanged() {
        FluidPipeTickPhases.wakeAround(this);
        FluidPipeNetworks.invalidate(this);
    }

    // ── The face-aware view a fluid filter needs ─────────────────────────────

    /**
     * Sided fills check current connections and covers, even through a cached handler after
     * a wrench or cover change. Player container interaction uses this same face view.
     */
    @Override
    public GTFluidHandler componentFluids(Direction side) {
        return new FaceFluidHandler(this, side, true);
    }

    private static final class FaceFluidHandler implements GTFluidHandler {
        private final boolean internal;
        private final FluidPipeBlockEntity pipe;
        private final Direction side;

        FaceFluidHandler(FluidPipeBlockEntity pipe, Direction side) {
            this(pipe, side, false);
        }

        FaceFluidHandler(FluidPipeBlockEntity pipe, Direction side, boolean internal) {
            this.pipe = pipe;
            this.side = side;
            this.internal = internal;
        }

        @Override
        public int getTanks() {
            return pipe.getTanks();
        }

        @NotNull
        @Override
        public FluidAmount getFluidInTank(int tank) {
            return pipe.getFluidInTank(tank);
        }

        @Override
        public int getTankCapacity(int tank) {
            return pipe.getTankCapacity(tank);
        }

        @Override
        public boolean isFluidValid(int tank, @NotNull FluidAmount stack) {
            return pipe.isFluidValid(tank, stack);
        }

        /** GT6 {@code CoverFilterFluid} {@code interceptFluidFill}: refuse, do not partially fill. */
        @Override
        public int fill(FluidAmount resource, FluidAction action) {
            if (!internal && (!pipe.connected(side) || !pipe.permitsFlow(side, true, resource))) return 0;
            return pipe.push(side, resource, action);
        }

        @NotNull
        @Override
        public FluidAmount drain(FluidAmount resource, FluidAction action) {
            return pipe.drain(resource, action);
        }

        @NotNull
        @Override
        public FluidAmount drain(int maxDrain, FluidAction action) {
            return pipe.drain(maxDrain, action);
        }
    }
}
