package gregtech.content.blockentity.energy;

import gregtech.api.energy.EnergyType;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.block.energy.PumpBlock;
import gregtech.content.blockentity.GTEnergyBlockEntity;
import gregtech.content.data.GregTechTags;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.transport.pipe.fluid.FluidNetworkSources;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.machine.PumpSpec;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

/** GT6 rotational pump — accepts RU, drains fluid blocks, outputs to adjacent pipes. */
public class PumpBlockEntity extends GTEnergyBlockEntity {
    private PumpSpec spec;
    private long energyBuffer;
    private int scanCooldown;
    private int pumpX, pumpZ;
    private final FluidTankGT tank;

    public long storedPumpEnergy() {
        return energyBuffer;
    }

    public FluidTankGT tankForInspection() {
        return tank;
    }

    private static final int SCAN_AREA = gregtech.engine.energy.PumpWorkRules.SCAN_AREA;
    private static final int ENERGY_TO_START_DRAIN = gregtech.engine.energy.PumpWorkRules.START_ENERGY;
    private static final int ENERGY_PER_DRAIN = gregtech.engine.energy.PumpWorkRules.DRAIN_ENERGY;

    public PumpBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.PUMP.get(), pos, state);
        this.tank = new FluidTankGT().setOnChanged(this::setChanged);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (getBlockState().getBlock() instanceof PumpBlock pb) {
            this.spec = pb.spec();
        }
        if (level != null && !level.isClientSide) {
            // Register for ticking via the block entity ticker
        }
    }

    private PumpSpec spec() {
        if (spec == null && getBlockState().getBlock() instanceof PumpBlock pb) {
            spec = pb.spec();
        }
        return spec != null ? spec : new PumpSpec("bronze", null, 32, 1);
    }

    public void onRemoved() {}

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.loadData(tag, lookup);
        energyBuffer = Math.max(0, tag.getLong("energyBuffer"));
        scanCooldown = tag.getInt("scanCooldown");
        pumpX = tag.getInt("pumpX");
        pumpZ = tag.getInt("pumpZ");
        NbtCompat.readTank(tank, tag.getCompound("tank"), lookup);
    }

    @Override
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        super.saveData(tag, lookup);
        tag.putLong("energyBuffer", energyBuffer);
        tag.putInt("scanCooldown", scanCooldown);
        tag.putInt("pumpX", pumpX);
        tag.putInt("pumpZ", pumpZ);
        CompoundTag tankTag = new CompoundTag();
        NbtCompat.writeTank(tank, tankTag, lookup);
        tag.put("tank", tankTag);
    }

    @Override
    protected @Nullable GTFluidHandler getFluidCapability(@Nullable Direction side) {
        return tank;
    }

    // --- IEnergyBlock ---

    @Override
    public boolean isEnergyType(EnergyType energyType, @Nullable Direction side, boolean emitting) {
        return energyType == GregTechTags.Energy.RU;
    }

    @Override
    public java.util.Collection<EnergyType> getEnergyTypes(@Nullable Direction side) {
        return List.of(EnergyType.RU);
    }

    @Override
    public boolean isEnergyAcceptingFrom(EnergyType energyType, @Nullable Direction side, boolean theoretical) {
        if (energyType != GregTechTags.Energy.RU || side == null) return false;
        Direction facing = getBlockState().getValue(PumpBlock.FACING);
        return side == facing.getOpposite();
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType energyType, @Nullable Direction side, boolean theoretical) {
        return false;
    }

    @Override
    public long doEnergyInjection(
            EnergyType energyType, @Nullable Direction side, long size, long amount, boolean doInject) {
        if (side == null
                || energyType != GregTechTags.Energy.RU
                || amount <= 0
                || size == Long.MIN_VALUE
                || !isEnergyAcceptingFrom(energyType, side, false)) return 0;
        long packet = Math.abs(size);
        long absorbed = gregtech.engine.energy.PumpWorkRules.accepted(
                energyBuffer, size, amount, getEnergySizeInputMax(energyType, side));
        if (doInject && absorbed > 0) {
            energyBuffer += packet * absorbed;
            setChanged();
        }
        return absorbed;
    }

    @Override
    public long doEnergyExtraction(
            EnergyType energyType, @Nullable Direction side, long size, long amount, boolean doExtract) {
        return 0;
    }

    @Override
    public long getEnergyDemanded(EnergyType energyType, @Nullable Direction side, long size) {
        if (!isEnergyAcceptingFrom(energyType, side, false)) return 0;
        return gregtech.engine.energy.PumpWorkRules.accepted(
                energyBuffer, size, Long.MAX_VALUE, getEnergySizeInputMax(energyType, side));
    }

    @Override
    public long getEnergyOffered(EnergyType energyType, @Nullable Direction side, long size) {
        return 0;
    }

    @Override
    public long getEnergySizeInputMin(EnergyType energyType, @Nullable Direction side) {
        return 8;
    }

    @Override
    public long getEnergySizeOutputMin(EnergyType energyType, @Nullable Direction side) {
        return 0;
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType energyType, @Nullable Direction side) {
        return spec().inputSpeed();
    }

    @Override
    public long getEnergySizeOutputRecommended(EnergyType energyType, @Nullable Direction side) {
        return 0;
    }

    @Override
    public long getEnergySizeInputMax(EnergyType energyType, @Nullable Direction side) {
        return spec().inputSpeed();
    }

    @Override
    public long getEnergySizeOutputMax(EnergyType energyType, @Nullable Direction side) {
        return 0;
    }

    // --- Tick logic ---

    public static void serverTick(Level level, BlockPos pos, BlockState state, PumpBlockEntity pump) {
        if (level.isClientSide) return;
        // GT6 exports existing contents before checking its RU buffer. Fluid left inside
        // prevents another world source from being removed until an output accepts it.
        boolean deferred = pump.pushFluidToNeighbors();
        if (deferred) FluidNetworkSources.afterRouting(pump, () -> scan(level, pos, state, pump));
        else scan(level, pos, state, pump);
    }

    private static void scan(Level level, BlockPos pos, BlockState state, PumpBlockEntity pump) {
        if (pump.energyBuffer < ENERGY_TO_START_DRAIN || !pump.tank.isEmpty()) return;
        if (pump.scanCooldown > 0) {
            pump.scanCooldown--;
            return;
        }

        // Scan for fluid blocks in front of the pump
        Direction facing = state.getValue(PumpBlock.FACING);
        BlockPos basePos = pos.relative(facing);

        BlockPos checkPos = basePos.offset(pump.pumpX - SCAN_AREA / 2, 0, pump.pumpZ - SCAN_AREA / 2);
        // Scan downward from current X,Z
        for (int dy = gregtech.engine.energy.PumpWorkRules.SCAN_DEPTH;
                dy >= 0 && pump.energyBuffer >= ENERGY_PER_DRAIN;
                dy--) {
            BlockPos fluidPos = checkPos.atY(checkPos.getY() - dy);
            if (!level.hasChunkAt(fluidPos)) continue;

            BlockState checkState = level.getBlockState(fluidPos);
            // Waterlogged blocks also expose a source fluid; only a fluid block can be replaced with air.
            if (!(checkState.getBlock() instanceof LiquidBlock)) continue;
            FluidState fluidState = checkState.getFluidState();

            if (!fluidState.isEmpty() && fluidState.isSource()) {
                net.minecraft.world.level.material.Fluid fluid = fluidState.getType();
                var bucket = FluidAmount.of(fluid, 1000);
                // A world source is indivisible: never remove it for a partial fill,
                // and do not mint a bucket if the block cannot be removed.
                if (pump.tank.fill(bucket, GTFluidHandler.FluidAction.SIMULATE) == 1000
                        && level.setBlockAndUpdate(fluidPos, Blocks.AIR.defaultBlockState())) {
                    int accepted = pump.tank.fill(bucket, GTFluidHandler.FluidAction.EXECUTE);
                    if (accepted != 1000) {
                        if (accepted > 0) pump.tank.drain(accepted, GTFluidHandler.FluidAction.EXECUTE);
                        level.setBlockAndUpdate(fluidPos, checkState);
                        break;
                    }
                    pump.energyBuffer -= ENERGY_PER_DRAIN;
                    pump.setChanged();
                }
                break; // one drain per tick max
            }
        }

        // Move scan position
        pump.pumpZ++;
        if (pump.pumpZ >= SCAN_AREA) {
            pump.pumpZ = 0;
            pump.pumpX++;
            if (pump.pumpX >= SCAN_AREA) {
                pump.pumpX = 0;
            }
        }
        pump.scanCooldown = 2;
    }

    private boolean pushFluidToNeighbors() {
        if (level == null || tank.isEmpty()) return false;
        boolean deferred = false;
        Direction facing = getBlockState().getValue(PumpBlock.FACING);
        for (Direction side : Direction.values()) {
            if (side == facing || side == facing.getOpposite() || tank.isEmpty()) continue;
            if (!level.hasChunkAt(worldPosition.relative(side))) continue;
            BlockEntity be = level.getBlockEntity(worldPosition.relative(side));
            if (be == null) continue;
            if (FluidNetworkSources.offer(this, be, side.getOpposite(), tank, tank.getAmount(), 1000)) {
                deferred = true;
                continue;
            }
            GTFluidHandler handler = gregtech.bridge.capability.BlockCapabilities.fluidHandler(be, side.getOpposite());
            if (handler == null) continue;
            var offer = tank.drain(1000, GTFluidHandler.FluidAction.SIMULATE);
            if (offer.isEmpty()) continue;
            int capacity = handler.fill(offer, GTFluidHandler.FluidAction.SIMULATE);
            if (capacity <= 0) continue;
            var toSend = offer.withAmount(Math.min(offer.amountInt(), capacity));
            int received = handler.fill(toSend, GTFluidHandler.FluidAction.EXECUTE);
            if (received > 0) tank.drain(Math.min(received, toSend.amountInt()), GTFluidHandler.FluidAction.EXECUTE);
        }
        return deferred;
    }
}
