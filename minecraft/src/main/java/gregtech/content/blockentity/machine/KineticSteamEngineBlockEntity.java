package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.api.platform.machine.MachineControl;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.data.GregTechTags;
import gregtech.content.registry.GTFluids;
import gregtech.content.transport.pipe.fluid.FluidNetworkSources;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.machine.ControlPanel;
import gregtech.engine.machine.EnergyBuffer;
import gregtech.engine.machine.FluidDelivery;
import gregtech.engine.machine.MachineTanks;
import gregtech.engine.machine.SteamEngineData;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Steam -> KU engine. Implements GT6 steam engine physics: energy storage (mEN),
 *  variable output based on fill level, preheating, and soft shutdown (no explosion). */
public class KineticSteamEngineBlockEntity extends EngineBaseBlockEntity {
    @Override
    public boolean allowCovers(Direction side) {
        // MultiTileEntityEngineSteam: recessed piston bodies only allow covers along the facing axis.
        Direction facing = blockFacing(net.minecraft.world.level.block.DirectionalBlock.FACING);
        return facing == null || side.getAxis() == facing.getAxis();
    }

    private final SteamEngineData spec;
    private final MachineTanks tanks;
    private final FluidTankGT steamTank, distilledWaterTank;
    private final GTFluidHandler steamInputHandler, waterOutputHandler;
    // Capacity is checked after the stroke, not when steam is converted.
    private final EnergyBuffer kuEnergy = new EnergyBuffer(context);
    boolean enabled = true;
    boolean shutdown;
    private boolean emitted, working;
    private final MachineControl control = ControlPanel.switchable(
            context,
            this::isEnabled,
            value -> {
                this.enabled = value;
                setChanged();
            },
            () -> working,
            () -> emitted);

    @Override
    public MachineControl machineControl(Direction side) {
        connect();
        return control;
    }

    private int engineState, piston;
    private long engineTicks;
    // Presentation timer only: unloading resets the grace period; stored steam and KU are unchanged.
    private int ticksWithoutSteam;
    private long previousSteamAmount;

    public boolean isWaitingForSteam() {
        return enabled && !shutdown && !working && ticksWithoutSteam >= 200;
    }

    private net.minecraft.world.level.material.Fluid cachedDistilledWaterFluid;

    public int pressureState() {
        return engineState;
    }

    public KineticSteamEngineBlockEntity(
            BlockEntityType<?> type, BlockPos pos, BlockState state, SteamEngineData spec) {
        super(type, pos, state, spec.outputRate(), FACES);
        this.spec = spec;
        tanks = MachineTanks.pair(
                context, spec.steamCapacity(), spec.steamCapacity(), KineticSteamEngineBlockEntity::isSteam);
        steamTank = tanks.inputs()[0];
        distilledWaterTank = tanks.outputs()[0];
        steamInputHandler = new GTFluidHandler.Delegating() {
            private final GTFluidHandler input = tanks.inputPort();

            @Override
            public GTFluidHandler delegate() {
                return input;
            }

            @Override
            public int fill(FluidAmount fluid, FluidAction action, java.util.function.BooleanSupplier bound) {
                int accepted = input.fill(fluid, action, bound);
                if (accepted > 0 && action.execute()) ticksWithoutSteam = 0;
                return accepted;
            }
        };
        waterOutputHandler = tanks.outputPort();
        exposeFluids(this::fluidPort);
    }

    public SteamEngineData spec() {
        return spec;
    }

    public FluidTankGT steamTank() {
        return steamTank;
    }

    public FluidTankGT distilledWaterTank() {
        return distilledWaterTank;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean v) {
        this.enabled = v;
        if (v) shutdown = false;
        setChanged();
    }

    public boolean isShutdown() {
        return shutdown;
    }

    /** Reset from forced shutdown, clear energy and return to off state. */
    public void resetShutdown() {
        this.shutdown = false;
        this.enabled = false;
        kuEnergy.restore(0);
        setChanged();
    }

    public long getKuEnergy() {
        return kuEnergy.stored();
    }

    @Override
    public long getEnergyStored(EnergyType type, @Nullable Direction side) {
        return type == GregTechTags.Energy.KU ? kuEnergy.stored() : 0;
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType type, @Nullable Direction side) {
        return type == GregTechTags.Energy.STEAM ? 1 : 0;
    }

    @Override
    protected EnergyType inputEnergyType() {
        return GregTechTags.Energy.STEAM;
    }

    public long energyCapacity() {
        return outputRate() * 2000;
    }

    private static final FaceConfig FACES = FaceConfig.builder()
            .fluidIn(FaceConfig.BACK)
            .fluidOut(FaceConfig.LEFT, FaceConfig.RIGHT, FaceConfig.TOP, FaceConfig.BOTTOM)
            .energyOut(FaceConfig.FRONT)
            .build();

    // ---- KU output gating --------------------------------------------------

    /** Original activity condition uses the sampled pressure state and available stroke energy. */
    private boolean isReadyToOutput() {
        if (shutdown || !enabled) return false;
        long cap = energyCapacity();
        if (cap <= 0) return false;
        long output = computeOutput();
        return kuEnergy.stored() > output && output * 2 > outputRate();
    }

    @Override
    public boolean isEnergyAcceptingFrom(EnergyType type, @Nullable Direction side, boolean theoretical) {
        return false;
    }

    @Override
    public long doInject(EnergyType type, @Nullable Direction side, long size, long amount, boolean execute) {
        return 0;
    }

    @Override
    public long getEnergyDemanded(EnergyType type, @Nullable Direction side, long size) {
        return 0;
    }

    @Override
    public long getEnergyCapacity(EnergyType type, @Nullable Direction side) {
        return type == GregTechTags.Energy.KU ? energyCapacity() : 0;
    }

    // ---- Status display ---------------------------------------------------

    public Component statusDescription() {
        if (shutdown) return Component.translatable("message.gt6ce.engine.steam.shutdown");
        if (!enabled) return Component.translatable("message.gt6ce.engine.steam.off");
        long cap = energyCapacity();
        if (cap <= 0) return Component.translatable("message.gt6ce.engine.steam.off");
        long pct = kuEnergy.stored() * 100 / cap;
        if (!isReadyToOutput()) return Component.translatable("message.gt6ce.engine.steam.standby", pct);
        return Component.translatable("message.gt6ce.engine.steam.running", computeOutput(), pct);
    }

    long computeOutput() {
        return spec.outputAtPressure(engineState);
    }

    private static boolean isSteam(FluidAmount fluid) {
        var steam = gregtech.content.registry.GTFluids.still("Steam");
        return !fluid.isEmpty()
                && steam != null
                && GTFluids.isPresent(steam)
                && fluid.fluid().isSame(steam.get());
    }

    // ---- Capabilities -------------------------------------------------------

    private @Nullable GTFluidHandler fluidPort(@Nullable Direction side) {
        FaceConfig fc = getFaceConfig();
        if (side == null || FaceConfig.has(fc.fluidInputs(), relativeDir(side))) return steamInputHandler;
        return FaceConfig.has(fc.fluidOutputs(), relativeDir(side)) ? waterOutputHandler : null;
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeMachine(tag, lookup);
        tanks.savePair(tag, "steamTank", "waterTank", lookup);
        kuEnergy.save(tag, "kuEnergy");
        tag.putLong("outputRate", outputRate());
        tag.putBoolean("enabled", enabled);
        tag.putBoolean("shutdown", shutdown);
        tag.putInt("gt.engine_state", engineState);
        tag.putInt("gt.piston", piston);
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readMachine(tag, lookup);
        tanks.loadPair(tag, "steamTank", "waterTank", lookup);
        kuEnergy.restore(Math.min(energyCapacity(), tag.getLong("kuEnergy")));
        enabled = !tag.contains("enabled") || tag.getBoolean("enabled");
        shutdown = tag.getBoolean("shutdown");
        engineState = Math.max(0, Math.min(31, tag.getInt("gt.engine_state")));
        piston = tag.getInt("gt.piston") & 3;
    }

    // ---- Tick ---------------------------------------------------------------

    @Override
    protected void tickServer(ServerLevel level) {
        long cap = energyCapacity();
        // Also recognize direct tank edits, which bypass the external input port.
        if (steamTank.getAmount() > previousSteamAmount) ticksWithoutSteam = 0;
        else if (ticksWithoutSteam < 200) ticksWithoutSteam++;
        if (enabled && !shutdown && isSteam(steamTank.getFluid())) {
            long ops = steamTank.getAmount() / spec.steamPerOp();
            if (ops > 0) {
                steamTank.remove(ops * spec.steamPerOp());
                kuEnergy.add(ops * spec.efficiency() / 100);
                addDistilledWater((int) ops);
            }
        }
        if (engineTicks++ % 20 == 0) engineState = (int) Math.min(31, kuEnergy.stored() * 32 / cap);
        working = isReadyToOutput();
        emitted = false;
        if (working) {
            long output = computeOutput();
            if (engineTicks % (32 - engineState) == 0) piston = (piston + 1) & 3;
            emitted = EnergyTransfer.emitEnergyToNetwork(GregTechTags.Energy.KU, piston > 1 ? -output : output, 1, this)
                    > 0;
            if (emitted) conversionMeter.output(level.getGameTime(), output, 1);
            kuEnergy.add(-output);
            if (!canMutate()) return;
        }
        if (kuEnergy.stored() >= cap) {
            kuEnergy.restore(cap - 1);
            if (engineState > 30) {
                shutdown = true;
                enabled = false;
                steamTank.setEmpty();
                level.playSound(
                        null,
                        worldPosition,
                        net.minecraft.sounds.SoundEvents.FIRE_EXTINGUISH,
                        net.minecraft.sounds.SoundSource.BLOCKS,
                        1,
                        1);
            } else engineState = 31;
        }
        if (!enabled || shutdown) {
            kuEnergy.add(-Math.max(1, cap / 64));
            if (kuEnergy.stored() == 0) shutdown = false;
        }
        previousSteamAmount = steamTank.getAmount();
        boolean deferred = autoOutputDistilledWater();
        if (!canMutate()) return;
        if (deferred) FluidNetworkSources.afterRouting(this, () -> context.batch(this::finishExhaust));
        else finishExhaust();
    }

    /** GT6 discards condensate only after all outlets have had a chance to recover it. */
    private void finishExhaust() {
        if (!context.revalidate()) return;
        distilledWaterTank.setEmpty();
        // syncMachineToClient also marks the final state dirty; do not notify neighbours twice.
        syncMachineToClient();
    }

    private boolean autoOutputDistilledWater() {
        if (distilledWaterTank.isEmpty()) return false;
        int fluidOuts = getFaceConfig().fluidOutputs();
        boolean deferred = false;
        for (int relDir = 0; relDir < 6; relDir++) {
            if (!canMutate() || distilledWaterTank.isEmpty()) break;
            if (!FaceConfig.has(fluidOuts, relDir)) continue;
            Direction side = relativeToAbsolute(relDir);
            if (!level.hasChunkAt(worldPosition.relative(side))) continue;
            BlockEntity adjBe = level.getBlockEntity(worldPosition.relative(side));
            if (adjBe == null) continue;
            int output = relDir;
            var open = FluidDelivery.outlet(
                    this,
                    side,
                    distilledWaterTank,
                    () -> FaceConfig.has(getFaceConfig().fluidOutputs(), output) && relativeToAbsolute(output) == side);
            if (!open.getAsBoolean()) continue;
            if (FluidNetworkSources.offer(
                    this, adjBe, side.getOpposite(), distilledWaterTank, distilledWaterTank.getAmount(), 1000, open)) {
                deferred = true;
                continue;
            }
            tanks.pushUpTo(
                    adjBe.getBlockPos(),
                    1000,
                    () -> gregtech.bridge.capability.BlockCapabilities.fluidHandler(adjBe, side.getOpposite()),
                    open);
        }
        return deferred;
    }

    void addDistilledWater(int amount) {
        if (amount <= 0) return;
        resolveDistilledWaterFluid();
        if (cachedDistilledWaterFluid == null) return;
        FluidAmount existing = distilledWaterTank.getFluidLong();
        if (existing.isEmpty()) {
            distilledWaterTank.setFluid(FluidAmount.of(cachedDistilledWaterFluid, amount));
        } else if (StackCompat.sameFluid(existing, FluidAmount.of(cachedDistilledWaterFluid, 1))) {
            distilledWaterTank.add(amount);
        }
    }

    /** Resolve the distilled water Fluid using multiple fallback paths, caching the result. */
    private void resolveDistilledWaterFluid() {
        if (cachedDistilledWaterFluid != null) return;
        // Path 1: GTFluids field lookup
        var dwRO = gregtech.content.registry.GTFluids.still("DistW");
        if (dwRO != null && GTFluids.isPresent(dwRO)) {
            cachedDistilledWaterFluid = dwRO.get();
            return;
        }
        // Path 2: direct registry lookup by known registry name
        var id = ResourceLocation.fromNamespaceAndPath("gt6ce", "ic2distilledwater");
        if (Mc.hasFluid(id)) {
            cachedDistilledWaterFluid = Mc.fluid(id);
            return;
        }
        // Path 3: case-insensitive scan of the fluid registry
        for (var entry : Mc.fluids()) {
            if (Mc.fluidId(entry).getPath().equalsIgnoreCase("ic2distilledwater")) {
                cachedDistilledWaterFluid = entry;
                return;
            }
        }
    }
}
