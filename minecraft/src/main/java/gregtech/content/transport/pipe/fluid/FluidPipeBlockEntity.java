package gregtech.content.transport.pipe.fluid;

import gregtech.api.machine.BlockFace;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.fluid.FluidCompat;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackCompat;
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
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.FluidTransportEnvironment;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.fluid.PipeIgnition;
import gregtech.engine.machine.PipeSpec;
import gregtech.util.GTEntityHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.level.block.entity.BlockEntity;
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
 * not a fluid pipe with exactly one tank ({@code CoverPressureValve}), and the fluid filter, whose
 * {@code interceptFluidFill}/{@code interceptFluidDrain} are asked from the pipe's own fill path
 * ({@code CoverFilterFluid}). The native cover host follows these rules:</p>
 *
 * <ul>
 *   <li><b>No switch/mode control.</b> The pipe is not a {@code MachineControl.Provider}.
 *       Its separate {@code ProgressSensorSource} reports the native transferred-volume
 *       counter, so progress covers work without inventing machine on/off or running state.
 *       Fluid attachments continue using the host's tank and world interfaces.</li>
 *   <li><b>No inventory.</b> The item retriever moves items into the host's own slots
 *       ({@code CoverUtilityBehaviors.tickRetriever}'s {@code target}); a pipe has no slots, so a
 *       retriever attached to one never acts.</li>
 *   <li><b>Lazily allocated cover state.</b> See the field comments below.</li>
 * </ul>
 *
 * <p>LOCAL exposes physical tanks on connected faces. NETWORK exposes transit channels
 * with no free storage: an external fill is synchronous, a native offer is settled at the
 * end of the level tick. Only already-saved inventory may be withdrawn from a pipe.</p>
 */
public class FluidPipeBlockEntity extends PipeBlockEntity<GTFluidHandler>
        implements GTFluidHandler,
                gregtech.api.sensor.CompressionSensorSource,
                gregtech.api.sensor.TemperatureSource,
                gregtech.api.sensor.ProgressSensorSource {
    private static final Direction[] SIDES = Direction.values();

    @Override
    public long gibblValue(BlockFace side) {
        long total = 0;
        for (var tank : tanks) total += tank.getAmount();
        return total;
    }

    @Override
    public long gibblMaximum(BlockFace side) {
        return FluidNetworkSources.isTarget(this) ? 0 : spec.capacity() * spec.tankCount();
    }

    private final PipeSpec spec;
    private static final FluidTankGT[] EMPTY = new FluidTankGT[0];
    private FluidTankGT[] tanks = EMPTY;
    private final byte[] lastReceivedFrom;
    private long temperature = GregTechConstants.DEF_ENV_TEMP;
    private long transferredAmount;
    private long lastLeakSoundTick = Long.MIN_VALUE;
    /** Set on load; the next server tick repairs half-connections that the load order hid. */
    private boolean reconnectPending = true;

    private long schedulerGeneration = -1;
    private long sleepUntil;
    /** Physical snapshot membership. No network inventory is persisted. */
    private FluidPipeNetwork.Membership membership;

    private boolean observedFluid;
    // One-tick reservations, never inventory. They survive snapshot invalidation within the tick.
    private long trafficTick = Long.MIN_VALUE;
    private int channelsUsed;
    private FluidKey[] carried;
    private long[] spent;

    private static final String NBT_TEMPERATURE = "gt.temperature";
    private static final String NBT_TRANSFERRED = "gt.transferred";
    private static final String NBT_LAST_RECEIVED = "gt.last_received";
    private static final String NBT_TANK_PREFIX = "gt.tank.";

    /**
     * Local counter advanced by the covered tick pass. It is not the original global
     * SERVER_TIME used by CoverDrain and CoverVent and is not persisted by this pipe.
     */
    private long coverTicks;

    private FluidPipeIntake[] intakes;

    public FluidPipeBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.spec = specFromState(state);
        lastReceivedFrom = new byte[spec.tankCount()];
    }

    private void ensureLocalTanks() {
        if (tanks != EMPTY) return;
        tanks = new FluidTankGT[spec.tankCount()];
        for (int i = 0; i < tanks.length; i++) {
            tanks[i] = new FluidTankGT(spec.capacity())
                    .setOnChanged(this::onTankChanged)
                    .setMaxTemperature(spec.maxTemperature());
        }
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

    public static void serverTick(Level level, BlockPos pos, BlockState state, FluidPipeBlockEntity be) {
        if (!level.isClientSide) be.tickServer(state);
    }

    private void tickServer(BlockState state) {
        ensureLocalTanks();
        long temperatureBefore = temperature;
        boolean transferredBefore = transferredAmount != 0;
        boolean receivedBefore = hasInputMask();
        if (!tickChannels(state)) return;
        if (!observedFluid) temperature = FluidPipeSafety.emptyTemperature(temperature, environmentTemperature());
        if (coverStore.hasCovers()) tickCovers();
        if (temperature != temperatureBefore || transferredAmount != 0 || transferredBefore || receivedBefore)
            setChanged();
    }

    private boolean hasInputMask() {
        for (byte mask : lastReceivedFrom) if (mask != 0) return true;
        return false;
    }

    private boolean tickChannels(BlockState state) {
        if (reconnectPending) {
            reconnectPending = false;
            autoConnectOnPlace(null);
        }
        transferredAmount = 0;
        observedFluid = false;
        for (int i = 0; i < tanks.length; i++) {
            FluidAmount fluid = tanks[i].getFluid();
            if (!fluid.isEmpty()) {
                temperature = FluidPipeSafety.observeTemperature(temperature, fluidTemperature(fluid), !observedFluid);
                observedFluid = true;
                if (!checkSafety(fluid, tanks[i])) return false;
            }
            // Original checks each channel, even an empty one retaining heat from the previous tick.
            if (!checkHeat()) return false;
            if (!tanks[i].isEmpty()) distributeChannel(state, tanks[i], i);
            lastReceivedFrom[i] = 0;
        }
        return true;
    }

    private boolean checkHeat() {
        if (temperature <= spec.maxTemperature()) return true;
        PipeIgnition.igniteNeighbors(level, worldPosition);
        if (!overheatDestroysPipe()) return true;
        for (FluidTankGT tank : tanks) tank.setEmpty();
        level.setBlock(worldPosition, net.minecraft.world.level.block.Blocks.FIRE.defaultBlockState(), 3);
        return false;
    }

    static long fluidTemperature(FluidAmount fluid) {
        var entry = GTFluids.entryForFluid(fluid.fluid());
        return entry == null ? FluidCompat.temperature(fluid) : entry.temperature();
    }

    void beginNetworkTick(FluidNetworkSources sources) {
        if (reconnectPending) {
            reconnectPending = false;
            autoConnectOnPlace(null);
        }
        if (tanks != EMPTY) {
            // Pre-NETWORK saves and live mode switches: old inventory is a source, never a destination.
            for (FluidTankGT tank : tanks) sources.local(this, null, tank);
            if (gibblValue(null) == 0) tanks = EMPTY;
        }
        if (coverStore.hasCovers()) tickCovers();
    }

    /** An untyped drain only needs to inspect the first drainable stack if this face has a filter. */
    boolean permitsFlow(Direction face, boolean incoming, @Nullable FluidAmount fluid) {
        if (!hasCovers()) return true;
        ItemStack cover = getCover(face);
        if (cover.isEmpty()) return true;
        if (!ComponentCoverRuntime.allowsFluid(cover, incoming)) return false;
        if (fluid == null && CoverUtilityBehaviors.FILTER_FLUID.equals(CoverItems.behavior(cover))) {
            fluid = drain(Integer.MAX_VALUE, FluidAction.SIMULATE);
        }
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
        if (hazardous && !checkSafety(fluid, null)) return;
        checkHeat();
    }

    void finishNetworkTick() {
        if (saveIntakeBatches()) setChanged();
        if (trafficTick != level.getGameTime()) {
            transferredAmount = 0;
            if (!checkHeat()) return;
            updateNetworkTemperature(FluidPipeSafety.emptyTemperature(temperature, environmentTemperature()));
        }
        if (hasInputMask()) java.util.Arrays.fill(lastReceivedFrom, (byte) 0);
    }

    /** Temperature is sampled directly, not a comparator inventory. The next save reads the latest
     * value of every pipe in this chunk, even if a different pipe marked it dirty first. */
    private void updateNetworkTemperature(long next) {
        if (temperature == next) return;
        temperature = next;
        var chunk = level.getChunkAt(worldPosition);
        if (!chunk.isUnsaved()) chunk.setUnsaved(true);
    }

    /** Stored fluid, backflow state, covers, reconnect and residual heat all keep a pipe awake. */
    public boolean isIdle() {
        if (reconnectPending || coverStore.hasCovers()) return false;
        for (FluidTankGT tank : tanks) if (!tank.isEmpty()) return false;
        if (hasInputMask()) return false;
        return temperature == environmentTemperature();
    }

    long schedulerGeneration() {
        return schedulerGeneration;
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

    final FluidTankGT[] channelTanks() {
        return tanks;
    }

    void schedulerOffered(long generation) {
        schedulerGeneration = generation;
    }

    private void onTankChanged() {
        setChanged();
        // Waking this pipe is enough: its next pass distributes, which wakes the neighbours that
        // actually receive fluid. Avoiding a six-face walk per tank mutation keeps bulk moves cheap.
        wake();
    }

    private long environmentTemperature() {
        return FluidTransportEnvironment.environmentTemperature(level, worldPosition);
    }

    // ── Covers: host API (GT6's fluid pipe as a cover host) ──────────────────

    @Override
    public Family pipeFamily() {
        return Family.FLUID;
    }

    /** A pressure valve operates on a single tank. */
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
        boolean network = FluidNetworkSources.isTarget(this);
        if (!network) intakes = null;
        for (Direction side : SIDES) {
            String id = coverIdOf(side);
            if (id == null) continue;
            switch (id) {
                case CoverItems.PUMP, CoverAttachmentBehaviors.DRAIN -> {
                    boolean drain = CoverAttachmentBehaviors.DRAIN.equals(id);
                    if (!network) {
                        if (drain) CoverAttachmentBehaviors.tickDrain(this, side, this, coverTicks);
                        else ComponentCoverRuntime.tick(this, side, level.getGameTime());
                        continue;
                    }
                    if (intakes == null) intakes = new FluidPipeIntake[SIDES.length];
                    int index = side.ordinal();
                    if (intakes[index] == null) intakes[index] = new FluidPipeIntake(this, side, drain);
                    intakes[index].tick(this, side, coverTicks);
                }
                case CoverItems.CONVEYOR, CoverItems.ROBOT_ARM ->
                    ComponentCoverRuntime.tick(this, side, level.getGameTime());
                case CoverUtilityBehaviors.PRESSURE_VALVE -> {
                    // CoverPressureValve.onTickPost disconnects even an empty tank before release.
                    if (coverTicks > CoverUtilityBehaviors.VALVE_MIN_TICKS)
                        gregtech.content.cover.CoverConnections.update(this, side, false);
                    if (!network)
                        CoverUtilityBehaviors.tickPressureValve(level, worldPosition, side, tanks[0], coverTicks);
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
    private boolean checkSafety(FluidAmount fluid, @Nullable FluidTankGT tank) {
        if (fluid.isEmpty() || level == null) return true;
        Fluid fluidType = fluid.fluid();
        int magicLoss = FluidHazards.magicLoss(fluidType, spec.protections());
        if (magicLoss > 0) {
            leak(tank, magicLoss);
            // Original direct applyPotion has no thermal/chemical armor or creative immunity gate.
            hurtAround(worldPosition, 3.0D, entity -> {
                if (entity instanceof LivingEntity living) {
                    living.addEffect(new MobEffectInstance(MobEffects.POISON, 1200, 1));
                }
            });
            if (magicDestroysPipe()) {
                for (FluidTankGT other : tanks) other.setEmpty();
                // GT6's absent-Thaumcraft fallback is air (IL.block -> ST.block(null) -> CS.NB).
                // A future pollution integration must supply the actual mod's registered block.
                level.removeBlock(worldPosition, false);
                return false;
            }
        }
        var losses = FluidHazards.pipeLosses(fluidType, spec.protections());
        if (losses.gas() > 0) leakHeat(tank, losses.gas());
        if (losses.plasma() > 0) leakHeat(tank, losses.plasma());
        if (losses.acid() > 0) {
            leak(tank, losses.acid());
            hurtAround(
                    worldPosition,
                    1.0D,
                    entity -> GTEntityHelper.applyChemDamage(entity, FluidHazards.PIPE_ACID_DAMAGE));
            if (corrosionDestroysPipe()) {
                // Empty before removal: the block's break callback must not export destroyed contents.
                for (FluidTankGT other : tanks) other.setEmpty();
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

    private void leak(FluidTankGT tank, int amount) {
        if (tank != null) transferredAmount += tank.remove(amount);
        long tick = level.getGameTime();
        if (lastLeakSoundTick == tick) return;
        lastLeakSoundTick = tick;
        level.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 1.0F);
    }

    private void leakHeat(FluidTankGT tank, int amount) {
        leak(tank, amount);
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

    private void distributeChannel(BlockState state, FluidTankGT tank, int channel) {
        // Vanilla cauldrons have no block entity. They take priority over ordinary targets.
        fillCauldrons(state, tank);
        if (tank.isEmpty()) return;
        java.util.List<FluidTankGT> pipes = new java.util.ArrayList<>();
        java.util.List<GTFluidHandler> machines = new java.util.ArrayList<>();
        FluidAmount fluid = tank.getFluid();
        for (Direction side : SIDES) {
            if ((lastReceivedFrom[channel] & (1 << side.ordinal())) != 0
                    || !state.getValue(FluidPipeBlock.propFor(side))
                    || !permitsFlow(side, false, fluid)) continue;
            BlockPos neighborPos = worldPosition.relative(side);
            if (!level.hasChunkAt(neighborPos)) continue;
            BlockEntity be = level.getBlockEntity(neighborPos);
            if (be instanceof FluidPipeBlockEntity neighbor) {
                Direction incoming = side.getOpposite();
                if (!neighbor.getBlockState().getValue(FluidPipeBlock.propFor(incoming))
                        || !neighbor.permitsFlow(incoming, true, fluid)) continue;
                int targetChannel = neighbor.fillableChannel(fluid);
                if (targetChannel < 0) continue;
                FluidTankGT target = neighbor.tanks[targetChannel];
                if (target.getAmount() >= tank.getAmount()) continue;
                // Original GT6 marks eligible channels before distribution, even if capacity blocks the push.
                neighbor.lastReceivedFrom[targetChannel] |= (byte) (1 << incoming.ordinal());
                pipes.add(level.random.nextInt(pipes.size() + 1), target);
            } else {
                GTFluidHandler handler = BlockCapabilities.fluidHandler(level, neighborPos, side.getOpposite());
                if (handler == null) continue;
                FluidAmount probe = fluid.withAmount(1);
                if (handler.fill(probe, FluidAction.SIMULATE) > 0 || handler.fill(fluid, FluidAction.SIMULATE) > 0) {
                    machines.add(level.random.nextInt(machines.size() + 1), handler);
                }
            }
        }
        if (pipes.isEmpty() && machines.isEmpty()) return;
        long[] amounts = new long[pipes.size()];
        for (int i = 0; i < amounts.length; i++) amounts[i] = pipes.get(i).getAmount();
        long targetLevel = FluidPipeChannels.distributionLevel(tank.getAmount(), amounts, machines.size());
        for (FluidTankGT target : pipes) transferToPipe(tank, target, targetLevel - target.getAmount());
        for (GTFluidHandler target : machines) {
            if (tank.isEmpty()) break;
            FluidAmount offered = tank.drain(FluidTankGT.bindInt(targetLevel), FluidAction.SIMULATE);
            int accepted = target.fill(offered, FluidAction.EXECUTE);
            transferredAmount += tank.remove(accepted);
        }
        long pressure = FluidPipeChannels.pressureShare(tank.getAmount(), spec.capacity(), pipes.size());
        if (pressure > 0) for (FluidTankGT target : pipes) transferToPipe(tank, target, pressure);
    }

    /** Selected channels already match full fluid identity; keep internal pipe amounts as longs. */
    private long transferToPipe(FluidTankGT source, FluidTankGT target, long requested) {
        long amount = Math.min(Math.min(requested, source.getAmount()), target.capacity() - target.getAmount());
        if (amount <= 0) return 0;
        if (target.isEmpty()) target.setFluid(source.getFluidLong(), amount);
        else target.add(amount);
        transferredAmount += source.remove(amount);
        return amount;
    }

    static boolean isWater(FluidAmount fluid) {
        if (fluid.fluid() == net.minecraft.world.level.material.Fluids.WATER) return true;
        var entry = GTFluids.entryForFluid(fluid.fluid());
        return entry != null && (entry.flags() & gregtech.content.data.FluidCatalog.FluidFlags.WATER) != 0;
    }

    private void fillCauldrons(BlockState state, FluidTankGT tank) {
        FluidAmount fluid = tank.getFluid();
        if (!isWater(fluid)) return;
        for (Direction side : SIDES) {
            if (!state.getValue(FluidPipeBlock.propFor(side)) || !permitsFlow(side, false, fluid)) continue;
            BlockPos pos = worldPosition.relative(side);
            if (!level.hasChunkAt(pos)) continue;
            int paid = fillCauldron(level, pos, level.getBlockState(pos), tank.getAmount(), FluidAction.EXECUTE);
            if (paid > 0) tank.remove(paid);
        }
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

    /**
     * Original MultiTileEntityPipeFluid.breakBlock: try each connected face while its covers
     * still exist, count only delivered fluid, then discard the residual contents.
     */
    void dumpFluidsToAdjacent() {
        if (level == null || level.isClientSide) return;
        for (Direction side : SIDES) {
            if (!connected(side)) continue;
            BlockPos pos = worldPosition.relative(side);
            if (!level.hasChunkAt(pos)) continue;
            BlockEntity be = level.getBlockEntity(pos);
            if (be == null) continue;
            GTFluidHandler target = null;
            for (FluidTankGT tank : tanks) {
                if (tank.isEmpty() || !permitsFlow(side, false, tank.getFluid())) continue;
                if (target == null) target = BlockCapabilities.fluidHandler(be, side.getOpposite());
                if (target == null) break;
                FluidAmount offered = tank.drain(Integer.MAX_VALUE, GTFluidHandler.FluidAction.SIMULATE);
                int filled = target.fill(offered, GTFluidHandler.FluidAction.EXECUTE);
                transferredAmount += tank.remove(filled);
            }
        }
        // Original GarbageGT.trash(mTanks): residual fluid goes to the existing server-wide dump.
        for (FluidTankGT tank : tanks) {
            if (tank.isEmpty()) continue;
            gregtech.content.world.GarbageData.get(level).trash(tank.getFluid());
            tank.setEmpty();
        }
    }

    void printDebug(Player player) {
        StringBuilder sb = new StringBuilder("Pipe ").append(spec.size()).append(": ");
        for (int i = 0; i < tanks.length; i++) {
            FluidTankGT tank = tanks[i];
            if (tank.isEmpty()) continue;
            sb.append("[")
                    .append(i)
                    .append("] ")
                    .append(tank.getFluidLong().displayName().getString())
                    .append(" ")
                    .append(tank.getAmount())
                    .append(gregtech.engine.fluid.FluidUnits.unit() + ", ");
        }
        player.sendSystemMessage(Component.literal(sb.toString()));
    }

    /** Magnifying glass: show this pipe's contents and total network contents in chat. */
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
        return tank >= 0 && tank < tanks.length ? tanks[tank].getFluid() : FluidAmount.EMPTY;
    }

    @Override
    public int getTankCapacity(int tank) {
        if (tank < 0 || tank >= spec.tankCount()) return 0;
        if (FluidNetworkSources.isTarget(this)) return 0;
        return FluidTankGT.bindInt(spec.capacity());
    }

    @Override
    public boolean isFluidValid(int tank, @NotNull FluidAmount stack) {
        return tank >= 0 && tank < spec.tankCount();
    }

    @Override
    public int fill(FluidAmount resource, FluidAction action) {
        if (resource.isEmpty()) return 0;
        if (FluidNetworkSources.isTarget(this)) return push(null, resource, action);
        int channel = fillableChannel(resource);
        return channel < 0 ? 0 : tanks[channel].fill(resource, action);
    }

    private int push(Direction face, FluidAmount fluid, FluidAction action) {
        var network = FluidPipeNetworks.networkOf(this);
        return network == null ? 0 : network.push(this, face, fluid, action);
    }

    /** GT6 and the wolfram port both reserve an existing fluid channel before any empty one. */
    private int fillableChannel(FluidAmount resource) {
        if (resource.isEmpty()) return -1;
        ensureLocalTanks();
        return FluidPipeChannels.select(
                tanks.length,
                i -> !tanks[i].isEmpty() && tanks[i].getFluidKey().equals(resource.key()),
                i -> tanks[i].isEmpty());
    }

    @NotNull
    @Override
    public FluidAmount drain(FluidAmount resource, FluidAction action) {
        if (resource.isEmpty()) return FluidAmount.EMPTY;
        for (int i = 0; i < tanks.length; i++) {
            FluidAmount existing = tanks[i].getFluid();
            if (!existing.isEmpty() && StackCompat.sameFluid(existing, resource))
                return tanks[i].drain(resource, action);
        }
        return FluidAmount.EMPTY;
    }

    @NotNull
    @Override
    public FluidAmount drain(int maxDrain, FluidAction action) {
        for (int i = 0; i < tanks.length; i++) {
            if (!tanks[i].isEmpty()) return tanks[i].drain(maxDrain, action);
        }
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
        transferredAmount = tag.contains(NBT_TRANSFERRED) ? tag.getLong(NBT_TRANSFERRED) : 0;
        loadManualDisconnects(tag);
        tanks = EMPTY;
        for (int i = 0; i < spec.tankCount(); i++) {
            lastReceivedFrom[i] = tag.getByte(NBT_LAST_RECEIVED + i);
            if (!tag.contains(NBT_TANK_PREFIX + i)) continue;
            CompoundTag contents = tag.getCompound(NBT_TANK_PREFIX + i).copy();
            contents.putLong("Capacity", spec.capacity());
            ensureLocalTanks();
            NbtCompat.readTank(tanks[i], contents, lookup);
        }
        intakes = null;
        coverStore.load(tag, lookup);
        loadCoverRuntime(tag);
    }

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        tag.putLong(NBT_TEMPERATURE, temperature);
        tag.putLong(NBT_TRANSFERRED, transferredAmount);
        saveManualDisconnects(tag);
        for (int i = 0; i < tanks.length; i++) {
            tag.putByte(NBT_LAST_RECEIVED + i, lastReceivedFrom[i]);
            if (FluidNetworkSources.isTarget(this) && tanks[i].isEmpty()) continue;
            CompoundTag tankTag = new CompoundTag();
            NbtCompat.writeTank(tanks[i], tankTag, lookup);
            tag.put(NBT_TANK_PREFIX + i, tankTag);
        }
        coverStore.save(tag, lookup);
        saveCoverRuntime(tag);
    }

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeUpdateTag(tag, lookup);
        tag.putLong(NBT_TEMPERATURE, temperature);
        tag.putLong(NBT_TRANSFERRED, transferredAmount);
        saveManualDisconnects(tag);
        for (int i = 0; i < tanks.length; i++) {
            if (FluidNetworkSources.isTarget(this) && tanks[i].isEmpty()) continue;
            CompoundTag tankTag = new CompoundTag();
            NbtCompat.writeTank(tanks[i], tankTag, lookup);
            tag.put(NBT_TANK_PREFIX + i, tankTag);
        }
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
        return (FluidNetworkSources.isTarget(this) ? spec.bandwidthPerTank() : spec.capacity()) * spec.tankCount();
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

    /** Container transactions use the clicked face, including its connection, filter and backflow rules. */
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
     * Sided capability view: checks current connections and covers on every operation, including
     * calls through a cached handler after a wrench or cover change. Only executed fills mark the
     * receiving channel for backflow prevention. Unsided internal access remains available.
     * Player container interaction uses this same face view.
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
            if (FluidNetworkSources.isTarget(pipe)) return pipe.push(side, resource, action);
            int channel = pipe.fillableChannel(resource);
            long before = channel < 0 ? 0 : pipe.tanks[channel].getAmount();
            int accepted = pipe.fill(resource, action);
            if (accepted > 0 && action.execute() && channel >= 0 && pipe.tanks[channel].getAmount() > before)
                pipe.lastReceivedFrom[channel] |= (byte) (1 << side.ordinal());
            return accepted;
        }

        /** GT6 {@code CoverFilterFluid} {@code interceptFluidDrain}, asked with the stack offered. */
        @NotNull
        @Override
        public FluidAmount drain(FluidAmount resource, FluidAction action) {
            if (!internal && (!pipe.connected(side) || !pipe.permitsFlow(side, false, resource)))
                return FluidAmount.EMPTY;
            return pipe.drain(resource, action);
        }

        /** Fluid filter covers compare against the first stored fluid when the caller names none. */
        @NotNull
        @Override
        public FluidAmount drain(int maxDrain, FluidAction action) {
            if (!internal && (!pipe.connected(side) || !pipe.permitsFlow(side, false, null))) return FluidAmount.EMPTY;
            return pipe.drain(maxDrain, action);
        }
    }
}
