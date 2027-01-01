package gregtech.content.blockentity.machine;

import gregtech.api.energy.EnergyType;
import gregtech.api.platform.machine.MachineControl;
import gregtech.content.block.machine.EngineBlock;
import gregtech.content.data.GregTechTags;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.energy.GTEnergyStorage;
import gregtech.engine.energy.MachineEnvironmentalChecks;
import gregtech.engine.machine.ControlPanel;
import gregtech.engine.machine.ElectricEngineSpec;
import gregtech.engine.machine.FluxEngineSpec;
import gregtech.engine.machine.PistonEngineState;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** GT6 electric/flux piston engine: back input, front signed output, 32 power settings. */
public final class PistonEngineBlockEntity extends EngineBaseBlockEntity {
    @Override
    public boolean allowCovers(Direction side) {
        // MultiTileEntityEngine{Electric,Flux}: recessed piston bodies only allow covers along the facing axis.
        Direction facing = blockFacing(net.minecraft.world.level.block.DirectionalBlock.FACING);
        return facing == null || side.getAxis() == facing.getAxis();
    }

    private static final FaceConfig FACES = FaceConfig.builder()
            .energyIn(FaceConfig.BACK)
            .energyOut(FaceConfig.FRONT)
            .build();
    private final EnergyType input;
    private final long inputRate;
    private final PistonEngineState pistonState = new PistonEngineState();
    private boolean emitted;
    private final MachineControl control = ControlPanel.switchable(
            context,
            () -> !pistonState.stopped(),
            value -> {
                pistonState.setStopped(!value);
                syncMachineToClient();
            },
            () -> pistonState.active(),
            () -> emitted,
            () -> pistonState.controlMode(),
            value -> {
                pistonState.setControlMode(value);
                syncMachineToClient();
            });

    @Override
    public MachineControl machineControl(Direction side) {
        connect();
        return control;
    }

    private long engineTimer;
    private final java.util.Map<Direction, GTEnergyStorage> fluxPorts = new java.util.EnumMap<>(Direction.class);

    public PistonEngineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, ElectricEngineSpec spec) {
        super(type, pos, state, spec.outputRate(), FACES);
        input = GregTechTags.Energy.EU;
        inputRate = spec.inputRate();
    }

    public PistonEngineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, FluxEngineSpec spec) {
        super(type, pos, state, spec.outputRate(), FACES);
        input = GregTechTags.Energy.RF;
        inputRate = spec.inputRate();
    }

    @Override
    protected EnergyType inputEnergyType() {
        return input;
    }

    @Override
    public FaceConfig getFaceConfig() {
        return FACES;
    }

    @Override
    public boolean isEnergyAcceptingFrom(EnergyType type, Direction side, boolean theoretical) {
        return type == inputEnergyType() && side == facing().getOpposite() && (theoretical || !pistonState.stopped());
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType type, Direction side, boolean theoretical) {
        return type == GregTechTags.Energy.KU && side == facing();
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType type, Direction side) {
        return type == inputEnergyType() ? inputRate : 0;
    }

    @Override
    public long getEnergyDemanded(EnergyType type, Direction side, long size) {
        if (!isEnergyAcceptingFrom(type, side, false)) return 0;
        return pistonState.accept(size, Long.MAX_VALUE, inputRate * 2, false);
    }

    @Override
    public long doInject(EnergyType type, Direction side, long size, long amount, boolean execute) {
        if (!isEnergyAcceptingFrom(type, side, false) || size == 0 || size == Long.MIN_VALUE || amount <= 0) return 0;
        if (Math.abs(size) > inputRate * 2) {
            if (execute) gregtech.engine.energy.MachineOverload.apply(this, Math.abs(size), type);
            return amount;
        }
        long accepted = pistonState.accept(size, amount, inputRate * 2, execute);
        if (execute && accepted > 0) {
            if (level != null) conversionMeter.input(level.getGameTime(), Math.abs(size) * accepted);
            setChanged();
        }
        return accepted;
    }

    @Override
    public long getEnergyStored(EnergyType type, Direction side) {
        return type == inputEnergyType() ? pistonState.energy() : 0;
    }

    @Override
    public long getEnergyCapacity(EnergyType type, Direction side) {
        return type == inputEnergyType() ? inputRate * 2 : 0;
    }

    @Override
    protected @Nullable GTEnergyStorage energyPort(@Nullable Direction side) {
        if (inputEnergyType() != GregTechTags.Energy.RF || side == null || side != facing().getOpposite()) {
            return super.energyPort(side);
        }
        return fluxPorts.computeIfAbsent(side, face -> new GTEnergyStorage() {
            @Override
            public int receiveEnergy(int amount, boolean simulate) {
                return (int) doInject(GregTechTags.Energy.RF, face, 1, amount, !simulate);
            }

            @Override
            public int extractEnergy(int amount, boolean simulate) {
                return 0;
            }

            @Override
            public int getEnergyStored() {
                return (int) Math.min(Integer.MAX_VALUE, pistonState.energy());
            }

            @Override
            public int getMaxEnergyStored() {
                return (int) Math.min(Integer.MAX_VALUE, inputRate * 2);
            }

            @Override
            public boolean canExtract() {
                return false;
            }

            @Override
            public boolean canReceive() {
                return isEnergyAcceptingFrom(GregTechTags.Energy.RF, face, false);
            }
        });
    }

    public void cyclePower() {
        pistonState.cycleMode();
        syncMachineToClient();
    }

    public void toggleStopped() {
        pistonState.toggleStopped();
        syncMachineToClient();
    }

    public long operatingInput() {
        return pistonState.input(inputRate);
    }

    public long operatingOutput() {
        return pistonState.output(outputRate());
    }

    public int coreColor() {
        return pistonState.coreColor();
    }

    @Override
    protected void readUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readUpdateTag(tag, lookup);
        if (level != null && level.isClientSide)
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 8);
    }

    public net.minecraft.network.chat.Component statusDescription() {
        return net.minecraft.network.chat.Component.translatable(
                "message.gt6ce.engine.piston.status",
                pistonState.mode() + 1,
                operatingInput(),
                inputEnergyType().name(),
                operatingOutput(),
                net.minecraft.network.chat.Component.translatable("message.gt6ce.engine.piston."
                        + (pistonState.stopped() ? "stopped" : pistonState.active() ? "running" : "idle")));
    }

    @Override
    protected void tickServer(ServerLevel level) {
        boolean wasActive = pistonState.active();
        long packet = pistonState.tick(++engineTimer, inputRate, outputRate());
        emitted = packet != 0 && EnergyTransfer.emitEnergyToSide(GregTechTags.Energy.KU, facing(), packet, 1, this) > 0;
        if (!canMutate()) return;
        if (emitted) conversionMeter.output(level.getGameTime(), packet, 1);
        if (wasActive != pistonState.active()) {
            level.setBlockAndUpdate(worldPosition, getBlockState().setValue(EngineBlock.LIT, pistonState.active()));
            syncMachineToClient();
        }
        if (packet != 0) setChanged();
        if (pistonState.active()) MachineEnvironmentalChecks.tick(this);
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.writeMachine(tag, lookup);
        tag.putLong("kuEnergy", 0);
        tag.putLong("piston.inputEnergy", pistonState.energy());
        tag.putInt("piston.mode", pistonState.mode());
        tag.putInt("piston.phase", pistonState.piston());
        tag.putBoolean("piston.active", pistonState.active());
        tag.putBoolean("piston.stopped", pistonState.stopped());
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.readMachine(tag, lookup);
        // Old kuEnergy actually stored unconverted input. Retain it as input once.
        pistonState.restore(
                tag.contains("piston.inputEnergy") ? tag.getLong("piston.inputEnergy") : tag.getLong("kuEnergy"),
                tag.contains("piston.mode") ? tag.getInt("piston.mode") : 15,
                tag.getInt("piston.phase"),
                tag.getBoolean("piston.active"),
                tag.getBoolean("piston.stopped"));
    }
}
