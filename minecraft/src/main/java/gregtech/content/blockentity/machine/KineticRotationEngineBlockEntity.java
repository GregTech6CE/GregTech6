package gregtech.content.blockentity.machine;

import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.energy.EnergyType;
import gregtech.api.platform.machine.MachineControl;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.content.block.machine.EngineBlock;
import gregtech.content.data.GregTechTags;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.energy.RotationEngineDispatch;
import gregtech.engine.machine.MachineControls;
import gregtech.engine.machine.RotationEngineSpec;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Bipolar RU -> KU engine. RU enters on the four faces around the shaft; the two shaft ends swap
 * polarity every sixteen ticks. A single connected load receives up to 100 % of the rated RU
 * throughput using at most {@code outputRate} per KU packet (up to two packets per tick); two
 * connected loads split 50 % / 50 %. Per GT6 {@code WASTE_ENERGY} semantics, {@code ruBuffer}
 * drains each tick regardless of downstream acceptance; fuel savings belong to sensor + redstone
 * source control.
 */
public class KineticRotationEngineBlockEntity extends EngineBaseBlockEntity {
    private static final String RU_BUFFER_KEY = "rotationRuBuffer";
    private static final String NEGATIVE_INPUT_KEY = "rotationNegativeInput";
    private static final String STOPPED_KEY = "stopped";

    private final RotationEngineSpec spec;
    boolean active;
    private boolean emitted;
    private boolean stopped;
    private long ruBuffer;
    private boolean negativeInput;
    private int conversionTicks;
    // GT6's startup/idle overcharge protection is transient, not stored in NBT.
    private int overvoltagePrevention;
    private int overvoltageTicks;

    private final MachineControl control = parts.add(
            CONTROL,
            c -> MachineControls.switchable(
                    c, () -> !isStopped(), value -> setStopped(!value), this::isActive, this::isEmitting));

    @Override
    public MachineControl machineControl(Direction side) {
        connect();
        return control;
    }

    public KineticRotationEngineBlockEntity(
            BlockEntityType<?> type, BlockPos pos, BlockState state, RotationEngineSpec spec) {
        super(type, pos, state, spec.outputRate(), FACES);
        this.spec = spec;
    }

    /** GT6's bipolar shaft has no user-editable face mask. */
    @Override
    public FaceConfig getFaceConfig() {
        return defaultFaceConfig();
    }

    @Override
    public void setFaceConfig(FaceConfig unused) {
        super.setFaceConfig(defaultFaceConfig());
    }

    public RotationEngineSpec spec() {
        return spec;
    }

    public boolean isActive() {
        return active;
    }

    public boolean isEmitting() {
        return emitted;
    }

    public boolean isStopped() {
        return stopped;
    }

    public void setStopped(boolean stopped) {
        if (this.stopped != stopped) {
            this.stopped = stopped;
            setChanged();
        }
    }

    public long storedRu() {
        return ruBuffer;
    }

    public boolean negativeInput() {
        return negativeInput;
    }

    public int overvoltagePreventionCount() {
        return overvoltagePrevention;
    }

    private long inputRate() {
        return spec.inputRate();
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType type, @Nullable Direction side) {
        return type == inputEnergyType() ? inputRate() : 0;
    }

    @Override
    protected EnergyType inputEnergyType() {
        return GregTechTags.Energy.RU;
    }

    @Override
    public long getEnergySizeInputMin(EnergyType type, @Nullable Direction side) {
        if (type != GregTechTags.Energy.RU || inputRate() <= 0) return 0;
        return inputRate() <= 16 ? 1 : inputRate() / 2;
    }

    /**
     * Single-packet KU ceiling is capped at {@link #outputRate()} so a single connected load never
     * receives oversized packets; total per-tick throughput reaches {@code 2 * outputRate()} via
     * up to two packets per tick.
     */
    @Override
    public long getEnergySizeOutputMax(EnergyType type, @Nullable Direction side) {
        return type == GregTechTags.Energy.KU ? outputRate() : 0;
    }

    private static final FaceConfig FACES = FaceConfig.builder()
            .energyIn(FaceConfig.TOP, FaceConfig.BOTTOM, FaceConfig.LEFT, FaceConfig.RIGHT)
            .energyOut(FaceConfig.FRONT, FaceConfig.BACK)
            .build();

    /** The physical shaft axis, including vertical placement, determines the faces. */
    @Override
    public boolean isEnergyAcceptingFrom(EnergyType type, @Nullable Direction side, boolean theoretical) {
        return type == GregTechTags.Energy.RU
                && (theoretical || !stopped)
                && (side == null || side.getAxis() != facing().getAxis());
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType type, @Nullable Direction side, boolean theoretical) {
        return type == GregTechTags.Energy.KU && (side == null || side.getAxis() == facing().getAxis());
    }

    @Override
    public long getEnergyDemanded(EnergyType type, @Nullable Direction side, long size) {
        if (!isEnergyAcceptingFrom(type, side, false) || size == 0 || size == Long.MIN_VALUE) return 0;
        long magnitude = Math.abs(size);
        if (magnitude < getEnergySizeInputMin(type, side) || magnitude > inputRate() * 2) return 0;
        return Math.max(0, inputRate() * 2 - ruBuffer) / magnitude;
    }

    @Override
    public long doInject(EnergyType type, @Nullable Direction side, long size, long amount, boolean execute) {
        if (!isEnergyAcceptingFrom(type, side, false) || size == 0 || size == Long.MIN_VALUE || amount <= 0) return 0;
        long magnitude = Math.abs(size);
        long capacity = inputRate() * 2;
        if (magnitude < getEnergySizeInputMin(type, side)) return 0;
        if (magnitude > capacity) {
            // TE_Behavior_Energy_Stats consumes the complete packet count even
            // when a single RU packet exceeds its input maximum. A simulated
            // transfer reports the same consumption without changing the tile.
            if (execute) {
                if (level != null) conversionMeter.input(level.getGameTime(), size, amount);
                negativeInput = size < 0;
                setChanged();
                if (overvoltagePrevention < 100) {
                    overvoltagePrevention++;
                    ruBuffer = 0;
                } else {
                    gregtech.engine.energy.MachineOverload.apply(this, magnitude, type);
                }
            }
            return amount;
        }
        long accepted = Math.min(amount, Math.max(0, capacity - ruBuffer) / magnitude);
        if (execute && accepted > 0) {
            ruBuffer += accepted * magnitude;
            if (level != null) conversionMeter.input(level.getGameTime(), accepted * magnitude);
            negativeInput = size < 0;
            setChanged();
        }
        return accepted;
    }

    @Override
    public long getEnergyStored(EnergyType type, @Nullable Direction side) {
        return type == GregTechTags.Energy.RU ? ruBuffer : 0;
    }

    @Override
    public long getEnergyCapacity(EnergyType type, @Nullable Direction side) {
        return type == GregTechTags.Energy.RU ? inputRate() * 2 : 0;
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeMachine(tag, lookup);
        tag.putLong("kuEnergy", 0);
        tag.putLong(RU_BUFFER_KEY, ruBuffer);
        tag.putBoolean(NEGATIVE_INPUT_KEY, negativeInput);
        tag.putBoolean(STOPPED_KEY, stopped);
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readMachine(tag, lookup);
        // Older port saves could contain a generic one-output screwdriver mask.
        // The physical four-input/two-output axis is always authoritative.
        restoreDefaultFaces();
        ruBuffer = Math.min(inputRate() * 2, Math.max(0, tag.getLong(RU_BUFFER_KEY)));
        negativeInput = tag.getBoolean(NEGATIVE_INPUT_KEY);
        stopped = tag.getBoolean(STOPPED_KEY);
    }

    /** First phase: positive on the back, negative on the front. */
    public static Direction positiveOutputSide(Direction facing, long tick) {
        return (tick & 31) < 16 ? facing.getOpposite() : facing;
    }

    private void pollRuFromNeighbors() {
        if (level == null || inputRate() <= 0) return;
        for (Direction side : Direction.values()) {
            if (!isEnergyAcceptingFrom(GregTechTags.Energy.RU, side, false)) continue;
            long demand = getEnergyDemanded(GregTechTags.Energy.RU, side, inputRate());
            if (demand <= 0) break;
            BlockPos target = worldPosition.relative(side);
            if (!level.hasChunkAt(target)) continue;
            if (!(level.getBlockEntity(target) instanceof EnergyBlock source)) continue;
            Direction sourceSide = side.getOpposite();
            if (!source.isEnergyEmittingTo(GregTechTags.Energy.RU, sourceSide, false)) continue;
            long offered = source.getEnergyOffered(GregTechTags.Energy.RU, sourceSide, inputRate());
            if (offered <= 0) continue;
            long extracted = source.doEnergyExtraction(
                    GregTechTags.Energy.RU, sourceSide, inputRate(), Math.min(offered, demand), true);
            if (!canMutate()) return;
            if (extracted > 0) doInject(GregTechTags.Energy.RU, side, inputRate(), extracted, true);
        }
    }

    private boolean isKuLoadConnected(Direction side) {
        if (level == null) return false;
        BlockPos neighborPos = worldPosition.relative(side);
        if (!level.hasChunkAt(neighborPos)) return false;
        BlockEntity neighbor = level.getBlockEntity(neighborPos);
        if (neighbor == null || neighbor.isRemoved()) return false;
        Direction intoNeighbor = side.getOpposite();
        if (neighbor instanceof EnergyBlock view) {
            return view.isEnergyAcceptingFrom(GregTechTags.Energy.KU, intoNeighbor, false);
        }
        var fe = BlockCapabilities.energyStorage(neighbor, intoNeighbor);
        return fe != null && fe.canReceive();
    }

    @Override
    protected void tickServer(ServerLevel level) {
        pollRuFromNeighbors();
        if (!canMutate()) return;

        Direction positive = positiveOutputSide(facing(), conversionTicks);
        Direction negative = positive.getOpposite();
        boolean canRun = RotationEngineDispatch.canRun(ruBuffer, inputRate(), outputRate());
        var plan = RotationEngineDispatch.plan(
                ruBuffer, inputRate(), outputRate(), isKuLoadConnected(positive), isKuLoadConnected(negative));

        boolean emittedNow = false;
        if (plan.hasEmission()) {
            long front = plan.positivePackets() > 0
                    ? EnergyTransfer.emitEnergyToSide(
                            GregTechTags.Energy.KU, positive, plan.size(), plan.positivePackets(), this)
                    : 0;
            if (!canMutate()) return;
            long back = plan.negativePackets() > 0
                    ? EnergyTransfer.emitEnergyToSide(
                            GregTechTags.Energy.KU, negative, -plan.size(), plan.negativePackets(), this)
                    : 0;
            if (!canMutate()) return;
            long packets = front + back;
            if (packets > 0) {
                emittedNow = true;
                conversionMeter.output(level.getGameTime(), plan.size(), packets);
            }
        }
        emitted = emittedNow;

        // NBT_WASTE_ENERGY=T: even disconnected or undersupplied engines drain their
        // input buffer each tick so upstream sources keep operating until gated by redstone.
        if (ruBuffer != 0) {
            ruBuffer = Math.max(0, ruBuffer - inputRate() * 2);
            setChanged();
        }
        conversionTicks = (conversionTicks + 1) & 31;

        // GT6 reduces one startup-protection incident every 600 idle ticks.
        // The counter is per placed tile and intentionally resets on reload.
        overvoltageTicks = (overvoltageTicks + 1) % 600;
        if (overvoltageTicks == 5 && !canRun && overvoltagePrevention > 0) {
            overvoltagePrevention--;
        }

        if (active != canRun) {
            active = canRun;
            level.setBlock(worldPosition, getBlockState().setValue(EngineBlock.LIT, canRun), 3);
        }
    }
}
