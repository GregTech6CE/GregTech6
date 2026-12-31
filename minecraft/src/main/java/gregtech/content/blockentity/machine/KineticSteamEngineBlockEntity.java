package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.data.GregTechTags;
import gregtech.content.registry.GTFluids;
import gregtech.content.transport.pipe.fluid.FluidNetworkSources;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.machine.SteamEngineData;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Steam -> KU engine. Implements GT6 steam engine physics: energy storage (mEN),
 *  variable output based on fill level, preheating, and soft shutdown (no explosion). */
public class KineticSteamEngineBlockEntity extends EngineBaseBlockEntity
        implements gregtech.api.platform.machine.MachineControl.Provider,
                gregtech.engine.machine.AdjacentEnergyControl.Provider {

    SteamEngineData spec;
    FluidTankGT steamTank;
    FluidTankGT distilledWaterTank;

    @Nullable
    private GTFluidHandler steamInputHandler;

    @Nullable
    private GTFluidHandler waterOutputHandler;

    boolean enabled = true;
    boolean shutdown;
    private boolean emitted, working;
    private final gregtech.api.platform.machine.MachineControl control =
            gregtech.engine.machine.MachineControls.switchable(
                    this,
                    this::isEnabled,
                    value -> {
                        this.enabled = value;
                        setChanged();
                    },
                    () -> working,
                    () -> emitted);

    @Override
    public gregtech.api.platform.machine.MachineControl machineControl(Direction side) {
        return control;
    }

    @Override
    public gregtech.engine.machine.AdjacentEnergyControl adjacentEnergyControl() {
        return value -> {
            if (!isRemoved() && (level == null || !level.isClientSide) && enabled != value) {
                enabled = value;
                setChanged();
            }
            return enabled;
        };
    }

    private int engineState, piston;
    private long engineTicks;
    // Presentation timer only: unloading resets the grace period; stored steam and KU are unchanged.
    private int ticksWithoutSteam;
    private long previousSteamAmount;

    public boolean isWaitingForSteam() {
        return enabled && !shutdown && !working && ticksWithoutSteam >= 200;
    }

    long clientOutputRate;

    /** Pre-resolved distilled water Fluid, cached at setSpec() time. */
    private net.minecraft.world.level.material.Fluid cachedDistilledWaterFluid;

    public int pressureState() {
        return engineState;
    }

    public KineticSteamEngineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public void setSpec(SteamEngineData spec) {
        this.spec = spec;
        this.clientOutputRate = spec.outputRate();
        this.steamTank = new FluidTankGT(spec.steamCapacity()).setOnChanged(this::setChanged);
        this.distilledWaterTank = new FluidTankGT(spec.steamCapacity()).setOnChanged(this::setChanged);
        this.steamInputHandler = null;
        this.waterOutputHandler = null;
        this.faceConfig = defaultFaceConfig();
        invalidateBlockCapabilities();
    }

    public SteamEngineData spec() {
        return spec;
    }

    @Nullable
    public FluidTankGT steamTank() {
        return steamTank;
    }

    @Nullable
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
        this.kuEnergy = 0;
        setChanged();
    }

    @Override
    protected long outputRate() {
        return spec != null ? spec.outputRate() : clientOutputRate;
    }

    @Override
    protected long inputRate() {
        return 0;
    }

    @Override
    protected EnergyType inputEnergyType() {
        return GregTechTags.Energy.STEAM;
    }

    public long energyCapacity() {
        return outputRate() * 2000;
    }

    @Override
    public FaceConfig defaultFaceConfig() {
        return FaceConfig.builder()
                .fluidIn(FaceConfig.BACK)
                .fluidOut(FaceConfig.LEFT, FaceConfig.RIGHT, FaceConfig.TOP, FaceConfig.BOTTOM)
                .energyOut(FaceConfig.FRONT)
                .build();
    }

    // ---- KU output gating --------------------------------------------------

    /** Original activity condition uses the sampled pressure state and available stroke energy. */
    @Override
    protected boolean isReadyToOutput() {
        if (shutdown || !enabled) return false;
        long cap = energyCapacity();
        if (cap <= 0) return false;
        long output = computeOutput();
        return kuEnergy > output && output * 2 > outputRate();
    }

    /** Limit per-tick output to {@code computeOutput()} — GT6 variable-output
     *  range (0.5×–2× rated), never the full buffer.  Prevents external
     *  pullers from instantly draining the thermal mass. */
    @Override
    protected long maxKuOutputPerTick() {
        return computeOutput();
    }

    @Override
    public long getEnergySizeOutputRecommended(EnergyType type, @Nullable Direction side) {
        return type == GregTechTags.Energy.KU ? outputRate() : 0;
    }
    // The original steam engine actively pushes one piston stroke and spends it even if rejected.
    @Override
    public long getEnergyOffered(EnergyType type, @Nullable Direction side, long size) {
        return 0;
    }

    @Override
    public long doExtract(EnergyType type, @Nullable Direction side, long size, long amount, boolean execute) {
        return 0;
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

    public String statusDescription() {
        if (shutdown) return "SHUTDOWN — Over Capacity";
        if (!enabled) return "OFF";
        long cap = energyCapacity();
        if (cap <= 0) return "OFF";
        long pct = kuEnergy * 100 / cap;
        if (!isReadyToOutput()) return "STANDBY — Preheating (" + pct + "%)";
        return "RUNNING — Output " + computeOutput() + " KU/t (" + pct + "%)";
    }

    long computeOutput() {
        return spec == null ? outputRate() * (engineState + 1) / 16 : spec.outputAtPressure(engineState);
    }

    private static boolean isSteam(FluidAmount fluid) {
        var steam = gregtech.content.registry.GTFluids.still("Steam");
        return !fluid.isEmpty()
                && steam != null
                && GTFluids.isPresent(steam)
                && fluid.fluid().isSame(steam.get());
    }

    private GTFluidHandler steamInput() {
        return new GTFluidHandler() {
            public int getTanks() {
                return 1;
            }

            public FluidAmount getFluidInTank(int slot) {
                return steamTank.getFluid();
            }

            public int getTankCapacity(int slot) {
                return (int) steamTank.capacity();
            }

            public boolean isFluidValid(int slot, FluidAmount fluid) {
                return isSteam(fluid);
            }

            public int fill(FluidAmount fluid, FluidAction action) {
                int accepted = !isRemoved() && isSteam(fluid) ? steamTank.fill(fluid, action) : 0;
                if (accepted > 0 && action.execute()) ticksWithoutSteam = 0;
                return accepted;
            }

            public FluidAmount drain(FluidAmount fluid, FluidAction action) {
                return FluidAmount.EMPTY;
            }

            public FluidAmount drain(int amount, FluidAction action) {
                return FluidAmount.EMPTY;
            }
        };
    }

    // ---- Capabilities -------------------------------------------------------

    @Override
    protected @Nullable GTFluidHandler getFluidCapability(@Nullable Direction side) {
        FaceConfig fc = resolvedFaceConfig();
        if (steamTank != null && (side == null || FaceConfig.has(fc.fluidInputs(), relativeDir(side)))) {
            if (steamInputHandler == null) {
                steamInputHandler = steamInput();
            }
            return steamInputHandler;
        }
        if (distilledWaterTank != null && (side == null || FaceConfig.has(fc.fluidOutputs(), relativeDir(side)))) {
            if (waterOutputHandler == null) {
                waterOutputHandler = new gregtech.engine.fluid.FluidPort(distilledWaterTank, false, true);
            }
            return waterOutputHandler;
        }
        return null;
    }
    // ---- NBT ----------------------------------------------------------------

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        if (steamTank != null) {
            CompoundTag t = new CompoundTag();
            NbtCompat.writeTank(steamTank, t, lookup);
            tag.put("steamTank", t);
        }
        if (distilledWaterTank != null) {
            CompoundTag t = new CompoundTag();
            NbtCompat.writeTank(distilledWaterTank, t, lookup);
            tag.put("waterTank", t);
        }
        tag.putLong("outputRate", clientOutputRate);
        tag.putBoolean("enabled", enabled);
        tag.putBoolean("shutdown", shutdown);
        tag.putInt("gt.engine_state", engineState);
        tag.putInt("gt.piston", piston);
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        if (tag.contains("steamTank") && steamTank != null) {
            NbtCompat.readTank(steamTank, tag.getCompound("steamTank"), lookup);
        }
        if (tag.contains("waterTank") && distilledWaterTank != null) {
            NbtCompat.readTank(distilledWaterTank, tag.getCompound("waterTank"), lookup);
        }
        clientOutputRate = tag.getLong("outputRate");
        enabled = !tag.contains("enabled") || tag.getBoolean("enabled");
        shutdown = tag.getBoolean("shutdown");
        engineState = Math.max(0, Math.min(31, tag.getInt("gt.engine_state")));
        piston = tag.getInt("gt.piston") & 3;
        kuEnergy = Math.max(0, Math.min(energyCapacity(), kuEnergy));
        if (spec != null) steamTank.setCapacity(spec.steamCapacity());
    }

    // ---- Tick ---------------------------------------------------------------

    public static void serverTick(Level level, BlockPos pos, BlockState state, KineticSteamEngineBlockEntity be) {
        if (level.isClientSide || be.spec == null || be.steamTank == null) return;
        long cap = be.energyCapacity();
        // Also recognize direct tank edits, which bypass the external input port.
        if (be.steamTank.getAmount() > be.previousSteamAmount) be.ticksWithoutSteam = 0;
        else if (be.ticksWithoutSteam < 200) be.ticksWithoutSteam++;
        if (be.enabled && !be.shutdown && isSteam(be.steamTank.getFluid())) {
            long ops = be.steamTank.getAmount() / be.spec.steamPerOp();
            if (ops > 0) {
                be.steamTank.remove(ops * be.spec.steamPerOp());
                be.kuEnergy += ops * be.spec.efficiency() / 100;
                be.addDistilledWater((int) ops);
            }
        }
        if (be.engineTicks++ % 20 == 0) be.engineState = (int) Math.min(31, be.kuEnergy * 32 / cap);
        be.working = be.isReadyToOutput();
        be.emitted = false;
        if (be.working) {
            long output = be.computeOutput();
            if (be.engineTicks % (32 - be.engineState) == 0) be.piston = (be.piston + 1) & 3;
            be.emitted =
                    EnergyTransfer.emitEnergyToNetwork(GregTechTags.Energy.KU, be.piston > 1 ? -output : output, 1, be)
                            > 0;
            if (be.emitted) be.conversionMeter.output(level.getGameTime(), output, 1);
            be.kuEnergy -= output;
        }
        if (be.kuEnergy >= cap) {
            be.kuEnergy = cap - 1;
            if (be.engineState > 30) {
                be.shutdown = true;
                be.enabled = false;
                be.steamTank.setEmpty();
                level.playSound(
                        null,
                        pos,
                        net.minecraft.sounds.SoundEvents.FIRE_EXTINGUISH,
                        net.minecraft.sounds.SoundSource.BLOCKS,
                        1,
                        1);
            } else be.engineState = 31;
        }
        if (!be.enabled || be.shutdown) {
            be.kuEnergy = Math.max(0, be.kuEnergy - Math.max(1, cap / 64));
            if (be.kuEnergy == 0) be.shutdown = false;
        }
        be.previousSteamAmount = be.steamTank.getAmount();
        if (autoOutputDistilledWater(level, be)) FluidNetworkSources.afterRouting(be, be::finishExhaust);
        else be.finishExhaust();
    }

    /** GT6 discards condensate only after all outlets have had a chance to recover it. */
    private void finishExhaust() {
        distilledWaterTank.setEmpty();
        // syncToClient also marks the final state dirty; do not notify neighbours twice.
        syncToClient();
    }

    private static boolean autoOutputDistilledWater(Level level, KineticSteamEngineBlockEntity be) {
        if (level.isClientSide || be.distilledWaterTank == null || be.distilledWaterTank.isEmpty()) return false;
        int fluidOuts = be.resolvedFaceConfig().fluidOutputs();
        boolean deferred = false;
        for (int relDir = 0; relDir < 6; relDir++) {
            if (!FaceConfig.has(fluidOuts, relDir)) continue;
            Direction side = be.relativeToAbsolute(relDir);
            if (!level.hasChunkAt(be.worldPosition.relative(side))) continue;
            BlockEntity adjBe = level.getBlockEntity(be.worldPosition.relative(side));
            if (adjBe == null) continue;
            if (FluidNetworkSources.offer(
                    be, adjBe, side.getOpposite(), be.distilledWaterTank, be.distilledWaterTank.getAmount(), 1000)) {
                deferred = true;
                continue;
            }
            GTFluidHandler target =
                    gregtech.bridge.capability.BlockCapabilities.fluidHandler(adjBe, side.getOpposite());
            if (target == null) continue;
            FluidAmount drained = be.distilledWaterTank.drain(1000, GTFluidHandler.FluidAction.SIMULATE);
            if (drained.isEmpty()) continue;
            int filled = target.fill(drained, GTFluidHandler.FluidAction.SIMULATE);
            if (filled <= 0) continue;
            FluidAmount toSend = drained.withAmount(Math.min(drained.amountInt(), filled));
            int accepted = target.fill(toSend, GTFluidHandler.FluidAction.EXECUTE);
            be.distilledWaterTank.remove(Math.max(0, Math.min(accepted, toSend.amountInt())));
        }
        return deferred;
    }

    void addDistilledWater(int amount) {
        if (amount <= 0 || distilledWaterTank == null) return;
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
