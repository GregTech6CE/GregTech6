package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.api.platform.machine.MachineControl;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.data.GregTechTags;
import gregtech.content.registry.GTFluids;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.machine.MachineControls;
import gregtech.engine.machine.SteamEngineData;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Steam -> KU engine. Implements GT6 steam engine physics: energy storage (mEN),
 *  variable output based on fill level, preheating, and soft shutdown (no explosion). */
public class KineticSteamEngineBlockEntity extends EngineBaseBlockEntity {

    private final SteamEngineData spec;
    private final ProcessTanks tanks;
    private final FluidTankGT steamTank, distilledWaterTank;
    private final GTFluidHandler steamInputHandler, waterOutputHandler;
    private long kuEnergy;
    boolean enabled = true;
    boolean shutdown;
    private boolean emitted, working;
    private final MachineControl control = parts.add(
            CONTROL,
            c -> MachineControls.switchable(
                    c,
                    this::isEnabled,
                    value -> {
                        this.enabled = value;
                        setChanged();
                    },
                    () -> working,
                    () -> emitted));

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
        tanks = parts.add(ProcessTanks.KEY, c -> new ProcessTanks(c, spec.steamCapacity(), spec.steamCapacity()));
        steamTank = tanks.input;
        distilledWaterTank = tanks.output;
        steamInputHandler = steamInput();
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
        this.kuEnergy = 0;
        setChanged();
    }

    public long getKuEnergy() {
        return kuEnergy;
    }

    @Override
    public long getEnergyStored(EnergyType type, @Nullable Direction side) {
        return type == GregTechTags.Energy.KU ? kuEnergy : 0;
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
        return kuEnergy > output && output * 2 > outputRate();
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
        return spec.outputAtPressure(engineState);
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

    private @Nullable GTFluidHandler fluidPort(@Nullable Direction side) {
        FaceConfig fc = getFaceConfig();
        if (side == null || FaceConfig.has(fc.fluidInputs(), relativeDir(side))) return steamInputHandler;
        return FaceConfig.has(fc.fluidOutputs(), relativeDir(side)) ? waterOutputHandler : null;
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeMachine(tag, lookup);
        tanks.write(tag, "steamTank", "waterTank", lookup);
        tag.putLong("kuEnergy", kuEnergy);
        tag.putLong("outputRate", outputRate());
        tag.putBoolean("enabled", enabled);
        tag.putBoolean("shutdown", shutdown);
        tag.putInt("gt.engine_state", engineState);
        tag.putInt("gt.piston", piston);
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readMachine(tag, lookup);
        tanks.read(tag, "steamTank", "waterTank", lookup);
        kuEnergy = Math.max(0, Math.min(energyCapacity(), tag.getLong("kuEnergy")));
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
                kuEnergy += ops * spec.efficiency() / 100;
                addDistilledWater((int) ops);
            }
        }
        if (engineTicks++ % 20 == 0) engineState = (int) Math.min(31, kuEnergy * 32 / cap);
        working = isReadyToOutput();
        emitted = false;
        if (working) {
            long output = computeOutput();
            if (engineTicks % (32 - engineState) == 0) piston = (piston + 1) & 3;
            emitted = EnergyTransfer.emitEnergyToNetwork(GregTechTags.Energy.KU, piston > 1 ? -output : output, 1, this)
                    > 0;
            if (emitted) conversionMeter.output(level.getGameTime(), output, 1);
            kuEnergy -= output;
            if (!canMutate()) return;
        }
        if (kuEnergy >= cap) {
            kuEnergy = cap - 1;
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
            kuEnergy = Math.max(0, kuEnergy - Math.max(1, cap / 64));
            if (kuEnergy == 0) shutdown = false;
        }
        previousSteamAmount = steamTank.getAmount();
        autoOutputDistilledWater();
        // GT6 emits recoverable exhaust to adjacent tanks, then discards unrecovered condensate.
        distilledWaterTank.setEmpty();
        // syncMachineToClient also marks the final state dirty; do not notify neighbours twice.
        syncMachineToClient();
    }

    private void autoOutputDistilledWater() {
        if (distilledWaterTank.isEmpty()) return;
        int fluidOuts = getFaceConfig().fluidOutputs();
        if (fluidOuts == 0) return;
        for (int relDir = 0; relDir < 6; relDir++) {
            if (!canMutate()) return;
            if (!FaceConfig.has(fluidOuts, relDir)) continue;
            Direction side = relativeToAbsolute(relDir);
            if (!level.hasChunkAt(worldPosition.relative(side))) continue;
            BlockEntity adjBe = level.getBlockEntity(worldPosition.relative(side));
            if (adjBe == null) continue;
            GTFluidHandler target =
                    gregtech.bridge.capability.BlockCapabilities.fluidHandler(adjBe, side.getOpposite());
            if (target != null) tanks.pushUpTo(target, 1000);
        }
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
