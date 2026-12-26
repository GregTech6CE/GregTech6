package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.api.platform.machine.MachineControl;
import gregtech.api.platform.machine.PartKey;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.content.cover.CoverDrops;
import gregtech.content.data.GregTechTags;
import gregtech.engine.energy.EnergyConversionMeter;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.energy.GTEnergyStorage;
import gregtech.engine.machine.AdjacentEnergyControl;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Push-only engines. Each process owns its input, conversion losses and stroke timing. */
public abstract class EngineBaseBlockEntity extends MachineBlockEntity
        implements WithMachineEnergy, CoverDrops.Machine, MachineControl.Provider, AdjacentEnergyControl.Provider {
    protected static final PartKey<MachineControl> CONTROL = new PartKey<>("gt6ce:control", MachineControl.class);
    private static final PartKey<EnergyConversionMeter> METER =
            new PartKey<>("gt6ce:conversion", EnergyConversionMeter.class);
    protected final EnergyConversionMeter conversionMeter = parts.add(METER, c -> new EnergyConversionMeter());
    private final AdjacentEnergyControl adjacent = enabled -> {
        MachineControl control = machineControl(null);
        return control.enabled() == enabled ? enabled : control.setEnabled(enabled);
    };
    private final FaceConfig defaultFaces;
    private FaceConfig faceConfig;
    private final long outputRate;

    protected EngineBaseBlockEntity(
            BlockEntityType<?> type, BlockPos pos, BlockState state, long outputRate, FaceConfig defaultFaces) {
        super(type, pos, state, StateFormat.FLAT);
        this.outputRate = outputRate;
        this.defaultFaces = defaultFaces;
        this.faceConfig = defaultFaces;
        exposeEnergy(this::energyPort);
    }

    @Override
    public final AdjacentEnergyControl adjacentEnergyControl() {
        return adjacent;
    }

    public final EnergyConversionMeter conversionMeter() {
        return conversionMeter;
    }

    public long lastMeasuredInput() {
        return level == null ? 0 : conversionMeter.input(level.getGameTime());
    }

    public long lastMeasuredOutput() {
        return level == null ? 0 : conversionMeter.output(level.getGameTime());
    }

    private final java.util.Map<Direction, GTEnergyStorage> feOutputs = new java.util.EnumMap<>(Direction.class);

    protected @Nullable GTEnergyStorage energyPort(@Nullable Direction side) {
        if (side == null || !isEnergyEmittingTo(GregTechTags.Energy.KU, side, true)) return null;
        return feOutputs.computeIfAbsent(side, FeOutput::new);
    }

    private final class FeOutput implements GTEnergyStorage {
        private final Direction side;

        FeOutput(Direction side) {
            this.side = side;
        }

        // Advertise the output connection, as GT6's IEnergyHandler did. Only the engine tick
        // spends a stroke: pulling here would bypass its pressure/phase gates or duplicate it.
        @Override
        public int receiveEnergy(int amount, boolean simulate) {
            return 0;
        }

        @Override
        public int extractEnergy(int amount, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored() {
            return 0;
        }

        @Override
        public int getMaxEnergyStored() {
            return 0;
        }

        @Override
        public boolean canReceive() {
            return false;
        }

        @Override
        public boolean canExtract() {
            return !isRemoved() && isEnergyEmittingTo(GregTechTags.Energy.KU, side, true);
        }
    }

    protected final long outputRate() {
        return outputRate;
    }

    protected abstract EnergyType inputEnergyType();

    protected EnergyType outputEnergyType() {
        return GregTechTags.Energy.KU;
    }

    public final FaceConfig defaultFaceConfig() {
        return defaultFaces;
    }

    public FaceConfig getFaceConfig() {
        return faceConfig;
    }

    protected final void restoreDefaultFaces() {
        faceConfig = defaultFaces;
    }

    public void setFaceConfig(FaceConfig fc) {
        this.faceConfig = fc;
        invalidateBlockCapabilities();
        setChanged();
    }

    // ── EnergyBlock — type checks ────────────────────────────────────────

    @Override
    public boolean isEnergyType(EnergyType energyType, @Nullable Direction side, boolean emitting) {
        if (emitting) return energyType == outputEnergyType();
        return energyType == inputEnergyType();
    }

    @Override
    public Collection<EnergyType> getEnergyTypes(@Nullable Direction side) {
        List<EnergyType> types = new ArrayList<>(2);
        types.add(outputEnergyType());
        types.add(inputEnergyType());
        return types;
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType energyType, @Nullable Direction side, boolean theoretical) {
        if (energyType != outputEnergyType()) return false;
        if (side == null) return true;
        int rel = relativeDir(side);
        int outputs = getFaceConfig().energyOutputs();
        if (outputs != 0) return FaceConfig.has(outputs, rel);
        return !FaceConfig.has(getFaceConfig().energyInputs(), rel);
    }

    // ── EnergyBlock — size queries ───────────────────────────────────────

    @Override
    public long getEnergySizeOutputRecommended(EnergyType energyType, @Nullable Direction side) {
        if (energyType != outputEnergyType()) return 0;
        return outputRate();
    }

    // Even if the network rejects a pulse, it cannot be spent again by a puller.
    @Override
    public final long getEnergyOffered(EnergyType type, @Nullable Direction side, long size) {
        return 0;
    }

    @Override
    public final long doExtract(EnergyType type, @Nullable Direction side, long size, long amount, boolean execute) {
        return 0;
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        tag.putInt("fc_energyIn", faceConfig.energyInputs());
        tag.putInt("fc_energyOut", faceConfig.energyOutputs());
        tag.putInt("fc_fluidIn", faceConfig.fluidInputs());
        tag.putInt("fc_fluidOut", faceConfig.fluidOutputs());
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        faceConfig = tag.contains("fc_energyIn")
                ? new FaceConfig(
                        0,
                        0,
                        tag.getInt("fc_fluidIn"),
                        tag.getInt("fc_fluidOut"),
                        tag.getInt("fc_energyIn"),
                        tag.getInt("fc_energyOut"),
                        -1,
                        -1,
                        -1,
                        -1)
                : defaultFaces;
    }

    protected Direction facing() {
        BlockState st = getBlockState();
        if (st.hasProperty(net.minecraft.world.level.block.DirectionalBlock.FACING)) {
            return st.getValue(net.minecraft.world.level.block.DirectionalBlock.FACING);
        }
        return Direction.NORTH;
    }

    @Override
    public void setBlockState(BlockState state) {
        Direction previousFacing = facing();
        super.setBlockState(state);
        if (facing() != previousFacing) {
            invalidateBlockCapabilities();
        }
    }

    // ── Direction transformation (6-way DirectionalBlock) ──────────────────

    /** Convert a world-side {@link Direction} to a machine-relative face index
     *  ({@link FaceConfig#BOTTOM}..{@link FaceConfig#BACK}), accounting for the block's facing. */
    protected int relativeDir(Direction side) {
        return rotateAbsoluteToRelative(facing(), side);
    }

    /** Inverse of the same shared capability-side mapping, including vertical engines. */
    protected Direction relativeToAbsolute(int relDir) {
        return Direction.from3DDataValue(
                gregtech.engine.energy.EngineFaceRotation.toWorld(facing().get3DDataValue(), relDir));
    }

    /** Retains the existing entry-face convention on both platforms. */
    static int rotateAbsoluteToRelative(Direction facing, Direction side) {
        return gregtech.engine.energy.EngineFaceRotation.toRelative(facing.get3DDataValue(), side.get3DDataValue());
    }
}
