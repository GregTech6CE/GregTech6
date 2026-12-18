package gregtech.content.blockentity.energy;

import gregtech.api.machine.BlockFace;
import gregtech.content.block.energy.AxleBlock;
import gregtech.content.blockentity.GTBlockEntity;
import gregtech.content.data.GregTechTags;
import gregtech.content.registry.GTAxles;
import gregtech.engine.energy.AxleSpec;
import gregtech.engine.energy.EnergyBlockViews;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.energy.IEnergyBlock;
import gregtech.engine.energy.IEnergyConductor;
import gregtech.engine.transport.PipeConnections;
import gregtech.platform.ModelValues;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** GT6 rotational axle block entity — RU conductor, pipe-style connection grid. */
public class AxleBlockEntity extends GTBlockEntity
        implements IEnergyConductor, IEnergyBlock, gregtech.api.sensor.ProgressSensorSource {
    // Sample the existing transfer accumulator between entity ticks; never substitute energy.
    @Override
    public long progressValue(BlockFace side) {
        return transferredPower();
    }

    @Override
    public long progressMaximum(BlockFace side) {
        return maxPower();
    }

    public static final ModelValues.Key<Integer> ROTATION = ModelValues.key();
    private long timer, transferredSpeed, transferredPower, transferredEnergy, transferredLast;
    private int rotationDir, previousRotationDir;
    private boolean placedByItem;
    private boolean chunkUnloading;

    public int rotationDirection() {
        return rotationDir;
    }

    public long transferredLast() {
        return transferredLast;
    }

    public long transferredPower() {
        return transferredPower;
    }

    public AxleBlockEntity(BlockPos pos, BlockState state) {
        super(GTAxles.AXLE.get(), pos, state);
    }

    private AxleSpec axleSpec() {
        BlockState st = getBlockState();
        if (st.getBlock() instanceof AxleBlock ab) return ab.spec();
        return new AxleSpec("wood", null, 1, 16, 1, 1);
    }

    public long maxSpeed() {
        return axleSpec().maxSpeed();
    }

    public long maxPower() {
        return axleSpec().maxPower();
    }

    public long lossPerBlock() {
        return 0;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && level.isClientSide) {
            requestModelDataUpdate();
            gregtech.engine.machine.PipeModelData.refreshOnLoad(
                    level, worldPosition, PipeConnections.activeFaces(getBlockState(), AxleBlock::propFor));
        }
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        chunkUnloading = false;
    }

    @Override
    public void setRemoved() {
        if (!isRemoved() && !chunkUnloading && level != null && level.isClientSide) {
            gregtech.engine.machine.PipeModelData.refreshNeighbors(
                    level, worldPosition, PipeConnections.activeFaces(getBlockState(), AxleBlock::propFor));
        }
        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        chunkUnloading = true;
        super.onChunkUnloaded();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void setBlockState(BlockState state) {
        BlockState previous = getBlockState();
        int changed = PipeConnections.activeFaces(previous, AxleBlock::propFor)
                ^ PipeConnections.activeFaces(state, AxleBlock::propFor);
        super.setBlockState(state);
        if (level != null && level.isClientSide && state != previous) {
            requestModelDataUpdate();
            gregtech.engine.machine.PipeModelData.refreshNeighbors(level, worldPosition, changed);
        }
    }

    public void markPlacedByItem() {
        placedByItem = true;
    }

    public boolean consumePlacedByItem() {
        boolean was = placedByItem;
        placedByItem = false;
        return was;
    }

    private static boolean canConnectTo(BlockEntity entity, Direction side) {
        IEnergyBlock energy = EnergyBlockViews.view(entity);
        return energy != null
                && (energy.isEnergyAcceptingFrom(GregTechTags.Energy.RU, side, true)
                        || energy.isEnergyEmittingTo(GregTechTags.Energy.RU, side, true));
    }

    public void autoConnectOnPlace(@Nullable Direction clickedFace) {
        if (level == null) return;

        // Determine the connection axis from the clicked face. Axles only connect
        // in straight lines (max 2 connections on the same axis).
        if (clickedFace != null) {
            Direction toNeighbor = clickedFace.getOpposite();
            BlockPos neighborPos = worldPosition.relative(toNeighbor);
            if (level.hasChunkAt(neighborPos)) {
                BlockEntity be = level.getBlockEntity(neighborPos);

                BlockState state = getBlockState();
                if (be instanceof AxleBlockEntity neighborAxle) {
                    // Connect to the clicked neighbor, but only if the neighbor's
                    // resulting state is a valid straight line.
                    BlockState neighborCandidate =
                            neighborAxle.getBlockState().setValue(AxleBlock.propFor(clickedFace), true);
                    if (!AxleBlock.isValidConnectionState(neighborCandidate)) {
                        return;
                    }
                    state = state.setValue(AxleBlock.propFor(toNeighbor), true);
                    level.setBlockAndUpdate(worldPosition, state);
                    level.setBlockAndUpdate(neighborPos, neighborCandidate);
                } else if (canConnectTo(be, clickedFace)) {
                    state = state.setValue(AxleBlock.propFor(toNeighbor), true);
                    level.setBlockAndUpdate(worldPosition, state);
                }
            }

            // Also check the opposite direction on the same axis for through-connection
            Direction opposite = toNeighbor.getOpposite();
            BlockPos oppositePos = worldPosition.relative(opposite);
            if (level.hasChunkAt(oppositePos)) {
                BlockEntity oppositeBe = level.getBlockEntity(oppositePos);
                if (oppositeBe instanceof AxleBlockEntity oppositeAxle) {
                    BlockState currentState = getBlockState();
                    BlockState ourCandidate = currentState.setValue(AxleBlock.propFor(opposite), true);
                    BlockState oppositeCandidate =
                            oppositeAxle.getBlockState().setValue(AxleBlock.propFor(opposite.getOpposite()), true);
                    if (AxleBlock.isValidConnectionState(ourCandidate)
                            && AxleBlock.isValidConnectionState(oppositeCandidate)) {
                        level.setBlockAndUpdate(worldPosition, ourCandidate);
                        level.setBlockAndUpdate(oppositePos, oppositeCandidate);
                    }
                } else if (canConnectTo(oppositeBe, opposite.getOpposite())) {
                    BlockState currentState = getBlockState();
                    if (AxleBlock.isValidConnectionState(currentState.setValue(AxleBlock.propFor(opposite), true))) {
                        level.setBlockAndUpdate(
                                worldPosition, currentState.setValue(AxleBlock.propFor(opposite), true));
                    }
                }
            }
        } else {
            // No clicked face: scan all directions but only auto-connect along one axis
            for (Direction dir : Direction.values()) {
                BlockPos neighborPos = worldPosition.relative(dir);
                if (!level.hasChunkAt(neighborPos)) continue;
                BlockEntity be = level.getBlockEntity(neighborPos);
                if (!(be instanceof AxleBlockEntity neighborAxle)) continue;

                BlockState neighborState = neighborAxle.getBlockState();
                if (neighborState.getValue(AxleBlock.propFor(dir.getOpposite()))) {
                    BlockState state = getBlockState();
                    BlockState candidate = state.setValue(AxleBlock.propFor(dir), true);
                    if (AxleBlock.isValidConnectionState(candidate)) {
                        level.setBlockAndUpdate(worldPosition, candidate);
                        break; // only one auto-connection without a clicked face
                    }
                }
            }
        }
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        rotationDir = Math.max(0, Math.min(2, tag.getByte("Rotation")));
    }

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        tag.putByte("Rotation", (byte) rotationDir);
    }

    // --- IEnergyBlock ---

    @Override
    public boolean isEnergyType(GregTechTags.Tag energyType, @Nullable Direction side, boolean emitting) {
        return energyType == GregTechTags.Energy.RU;
    }

    @Override
    public Collection<GregTechTags.Tag> getEnergyTypes(@Nullable Direction side) {
        return GregTechTags.Energy.RU.asList();
    }

    @Override
    public boolean isEnergyAcceptingFrom(GregTechTags.Tag energyType, @Nullable Direction side, boolean theoretical) {
        return energyType == GregTechTags.Energy.RU
                && !isRemoved()
                && side != null
                && AxleBlock.isValidConnectionState(getBlockState())
                && getBlockState().getValue(AxleBlock.propFor(side));
    }

    @Override
    public boolean isEnergyEmittingTo(GregTechTags.Tag energyType, @Nullable Direction side, boolean theoretical) {
        return isEnergyAcceptingFrom(energyType, side, theoretical);
    }

    @Override
    public long doEnergyInjection(
            GregTechTags.Tag energyType, @Nullable Direction side, long size, long amount, boolean doInject) {
        if (level == null
                || level.isClientSide
                || size == 0
                || size == Long.MIN_VALUE
                || amount <= 0
                || !isEnergyAcceptingFrom(energyType, side, false)) return 0;
        return doInject ? transferRotation(side, size, amount, new HashSet<>()) : amount;
    }

    @Override
    public long getEnergyDemanded(GregTechTags.Tag energyType, @Nullable Direction side, long size) {
        return 0;
    }

    @Override
    public long doEnergyExtraction(
            GregTechTags.Tag energyType, @Nullable Direction side, long size, long amount, boolean doExtract) {
        return 0;
    }

    @Override
    public long getEnergyOffered(GregTechTags.Tag energyType, @Nullable Direction side, long size) {
        return 0;
    }

    @Override
    public long getEnergySizeInputMin(GregTechTags.Tag energyType, @Nullable Direction side) {
        return 0;
    }

    @Override
    public long getEnergySizeOutputMin(GregTechTags.Tag energyType, @Nullable Direction side) {
        return 0;
    }

    @Override
    public long getEnergySizeInputRecommended(GregTechTags.Tag energyType, @Nullable Direction side) {
        return maxSpeed();
    }

    @Override
    public long getEnergySizeOutputRecommended(GregTechTags.Tag energyType, @Nullable Direction side) {
        return maxSpeed();
    }

    @Override
    public long getEnergySizeInputMax(GregTechTags.Tag energyType, @Nullable Direction side) {
        return maxSpeed();
    }

    @Override
    public long getEnergySizeOutputMax(GregTechTags.Tag energyType, @Nullable Direction side) {
        return maxSpeed();
    }

    public boolean isConducting() {
        return !isRemoved() && rotationDir != 0;
    }

    public void serverTick() {
        if (level == null || level.isClientSide || isRemoved()) return;
        timer++;
        if (timer > 5 && transferredSpeed == 0) rotationDir = 0;
        transferredLast = transferredEnergy;
        transferredSpeed = transferredPower = transferredEnergy = 0;
        if (rotationDir != previousRotationDir) {
            setChanged();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
        previousRotationDir = rotationDir;
    }

    /** A stopped axle consumes the first input interval to spin up; only the opposite end emits. */
    public long transferRotation(Direction fromSide, long speed, long power, Set<BlockPos> visited) {
        if (level == null
                || level.isClientSide
                || isRemoved()
                || timer < 1
                || speed == 0
                || speed == Long.MIN_VALUE
                || power <= 0
                || !isEnergyAcceptingFrom(GregTechTags.Energy.RU, fromSide, false)
                || !visited.add(worldPosition)) return 0;
        int next = speed < 0 ? 1 + (fromSide.ordinal() & 1) : 2 - (fromSide.ordinal() & 1);
        if (rotationDir != next) {
            rotationDir = next;
            setChanged();
        }
        if (previousRotationDir == 0) return recordTransfer(speed, power, power);
        Direction output = fromSide.getOpposite();
        long used = 0;
        if (isEnergyEmittingTo(GregTechTags.Energy.RU, output, false)) {
            BlockPos target = worldPosition.relative(output);
            if (level.hasChunkAt(target) && !visited.contains(target)) {
                BlockEntity neighbor = level.getBlockEntity(target);
                if (neighbor instanceof AxleBlockEntity axle) {
                    if (axle.isEnergyAcceptingFrom(GregTechTags.Energy.RU, fromSide, false))
                        used = axle.transferRotation(fromSide, speed, power, visited);
                } else {
                    visited.add(target);
                    used = EnergyTransfer.insertEnergyInto(GregTechTags.Energy.RU, fromSide, speed, power, neighbor);
                }
            }
        }
        return recordTransfer(speed, power, used);
    }

    private long recordTransfer(long speed, long offered, long used) {
        transferredSpeed = saturatedAdd(transferredSpeed, speed);
        transferredPower = saturatedAdd(transferredPower, used);
        long magnitude = Math.abs(speed);
        long energy = used > 0 && magnitude > Long.MAX_VALUE / used ? Long.MAX_VALUE : magnitude * used;
        transferredEnergy = saturatedAdd(transferredEnergy, energy);
        if (magnitude > maxSpeed() || transferredPower > maxPower()) {
            level.playSound(
                    null,
                    worldPosition,
                    net.minecraft.sounds.SoundEvents.ITEM_BREAK,
                    net.minecraft.sounds.SoundSource.BLOCKS,
                    1,
                    1);
            // Original popOff drops the axle once, then removes it.
            level.destroyBlock(worldPosition, true);
            return offered;
        }
        return used;
    }

    private static long saturatedAdd(long left, long right) {
        try {
            return Math.addExact(left, right);
        } catch (ArithmeticException overflow) {
            return right < 0 ? Long.MIN_VALUE : Long.MAX_VALUE;
        }
    }

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        tag.putByte("Rotation", (byte) rotationDir);
    }

    @Override
    public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void readUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        loadFromTag(tag, lookup);
        requestModelDataUpdate();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void handleDataPacket(
            net.minecraft.network.Connection connection,
            net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket packet,
            @Nullable HolderLookup.Provider lookup) {
        if (packet.getTag() != null) readUpdateTag(packet.getTag(), lookup);
    }

    // --- IEnergyConductor ---

    @Override
    public boolean isEnergyConducting(GregTechTags.Tag energyType) {
        return energyType == GregTechTags.Energy.RU;
    }

    @Override
    public long getEnergyMaxSize(GregTechTags.Tag energyType) {
        return energyType == GregTechTags.Energy.RU ? maxSpeed() : 0;
    }

    @Override
    public long getEnergyMaxPackets(GregTechTags.Tag energyType) {
        return energyType == GregTechTags.Energy.RU ? maxPower() : 0;
    }

    @Override
    public long getEnergyLossPerMeter(GregTechTags.Tag energyType) {
        return energyType == GregTechTags.Energy.RU ? lossPerBlock() : 0;
    }

    // --- Client model data ---

    @Override
    protected ModelValues buildModelData() {
        float[] halves = new float[6];
        for (Direction d : Direction.values()) {
            halves[d.ordinal()] = level == null
                    ? (float) gregtech.engine.machine.PipeGeometry.NONE
                    : (float) gregtech.engine.machine.PipeGeometry.connectedAxleHalfOf(
                            level.getBlockState(worldPosition.relative(d)), d);
        }
        return ModelValues.builder()
                .with(gregtech.engine.machine.PipeModelData.NEIGHBOR_HALVES, halves)
                .with(ROTATION, rotationDir)
                .build();
    }
}
