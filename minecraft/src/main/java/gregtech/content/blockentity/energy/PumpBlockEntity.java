package gregtech.content.blockentity.energy;

import gregtech.api.energy.EnergyType;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.block.energy.PumpBlock;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.data.GregTechTags;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.transport.pipe.fluid.FluidNetworkSources;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.machine.EnergyBuffer;
import gregtech.engine.machine.FluidDelivery;
import gregtech.engine.machine.NativeMachinePorts;
import gregtech.engine.machine.PumpSpec;
import java.util.function.BooleanSupplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

/** GT6 rotational pump — accepts RU, drains fluid blocks, outputs to adjacent pipes. */
public class PumpBlockEntity extends MachineBlockEntity implements WithMachineEnergy.Receiver {
    private final PumpSpec spec;
    private final EnergyBuffer energy = new EnergyBuffer(context);
    private int scanCooldown;
    private int pumpX, pumpZ;
    private final FluidTankGT tank;
    private boolean pushing;

    public long storedPumpEnergy() {
        return energy.stored();
    }

    public FluidTankGT tankForInspection() {
        return tank;
    }

    private static final int SCAN_AREA = gregtech.engine.energy.PumpWorkRules.SCAN_AREA;
    private static final int ENERGY_TO_START_DRAIN = gregtech.engine.energy.PumpWorkRules.START_ENERGY;
    private static final int ENERGY_PER_DRAIN = gregtech.engine.energy.PumpWorkRules.DRAIN_ENERGY;

    public PumpBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.PUMP.get(), pos, state, StateFormat.FLAT);
        spec = ((PumpBlock) state.getBlock()).spec();
        tank = new FluidTankGT().setOnChanged(this::setChanged);
        exposeAlreadyGuardedFluids(NativeMachinePorts.fluids(
                () -> !pushing && canRead(), () -> canMutate() && context.revalidate(), side -> tank));
    }

    public void onRemoved() {}

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        energy.load(tag, "energyBuffer");
        scanCooldown = tag.getInt("scanCooldown");
        pumpX = tag.getInt("pumpX");
        pumpZ = tag.getInt("pumpZ");
        NbtCompat.readTank(tank, tag.getCompound("tank"), lookup);
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        energy.save(tag, "energyBuffer");
        tag.putInt("scanCooldown", scanCooldown);
        tag.putInt("pumpX", pumpX);
        tag.putInt("pumpZ", pumpZ);
        CompoundTag tankTag = new CompoundTag();
        NbtCompat.writeTank(tank, tankTag, lookup);
        tag.put("tank", tankTag);
    }

    // --- IEnergyBlock ---

    @Override
    public EnergyType energyType() {
        return GregTechTags.Energy.RU;
    }

    @Override
    public boolean hasEnergySurface(@Nullable Direction side) {
        return side != null
                && side == getBlockState().getValue(PumpBlock.FACING).getOpposite();
    }

    // A pump rejects undersized packets instead of consuming them at the normal GT gate.
    @Override
    public long doEnergyInjection(EnergyType type, @Nullable Direction side, long size, long amount, boolean execute) {
        if (!permitsTransfer(execute) || type != energyType() || !hasEnergySurface(side)) return 0;
        long accepted = gregtech.engine.energy.PumpWorkRules.accepted(energy.stored(), size, amount, spec.inputSpeed());
        return energy.receive(size, accepted, execute);
    }

    @Override
    public long getEnergyDemanded(EnergyType type, @Nullable Direction side, long size) {
        if (!isEnergyAcceptingFrom(type, side, false)) return 0;
        return gregtech.engine.energy.PumpWorkRules.accepted(energy.stored(), size, Long.MAX_VALUE, spec.inputSpeed());
    }

    @Override
    public long getEnergySizeInputMin(EnergyType type, @Nullable Direction side) {
        return 8;
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType type, @Nullable Direction side) {
        return spec.inputSpeed();
    }

    @Override
    public long getEnergySizeInputMax(EnergyType type, @Nullable Direction side) {
        return spec.inputSpeed();
    }

    // --- Tick logic ---

    @Override
    protected void tickServer(ServerLevel level) {
        // GT6 exports existing contents before checking its RU buffer. Fluid left inside
        // prevents another world source from being removed until an output accepts it.
        boolean deferred = false;
        if (!tank.isEmpty()) {
            pushing = true;
            try {
                deferred = pushFluidToNeighbors();
            } finally {
                pushing = false;
            }
        }
        if (!canMutate()) return;
        if (deferred) FluidNetworkSources.afterRouting(this, () -> networkStep(level, this::scan));
        else scan(level);
    }

    private void scan(ServerLevel level) {
        if (energy.stored() < ENERGY_TO_START_DRAIN || !tank.isEmpty()) return;
        if (scanCooldown > 0) {
            scanCooldown--;
            return;
        }

        // Scan for fluid blocks in front of the pump
        Direction facing = getBlockState().getValue(PumpBlock.FACING);
        BlockPos basePos = worldPosition.relative(facing);

        BlockPos checkPos = basePos.offset(pumpX - SCAN_AREA / 2, 0, pumpZ - SCAN_AREA / 2);
        // Scan downward from current X,Z
        for (int dy = gregtech.engine.energy.PumpWorkRules.SCAN_DEPTH;
                dy >= 0 && energy.stored() >= ENERGY_PER_DRAIN;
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
                if (tank.fill(bucket, GTFluidHandler.FluidAction.SIMULATE) == 1000
                        && level.setBlockAndUpdate(fluidPos, Blocks.AIR.defaultBlockState())) {
                    // A neighbour update can remove the pump or occupy the source cell.
                    if (!context.revalidate()) {
                        if (level.hasChunkAt(fluidPos)
                                && level.getBlockState(fluidPos).isAir()) level.setBlockAndUpdate(fluidPos, checkState);
                        return;
                    }
                    int accepted = tank.fill(bucket, GTFluidHandler.FluidAction.EXECUTE);
                    if (accepted != 1000) {
                        if (accepted > 0) tank.drain(accepted, GTFluidHandler.FluidAction.EXECUTE);
                        if (level.getBlockState(fluidPos).isAir()) level.setBlockAndUpdate(fluidPos, checkState);
                        break;
                    }
                    energy.extract(ENERGY_PER_DRAIN, false);
                    setChanged();
                }
                break; // one drain per tick max
            }
        }

        // Move scan position
        pumpZ++;
        if (pumpZ >= SCAN_AREA) {
            pumpZ = 0;
            pumpX++;
            if (pumpX >= SCAN_AREA) {
                pumpX = 0;
            }
        }
        scanCooldown = 2;
    }

    private boolean pushFluidToNeighbors() {
        boolean deferred = false;
        Direction facing = getBlockState().getValue(PumpBlock.FACING);
        BooleanSupplier sameFacing = () -> getBlockState().getValue(PumpBlock.FACING) == facing;
        for (Direction side : Direction.values()) {
            if (tank.isEmpty() || !canMutate() || !sameFacing.getAsBoolean()) break;
            if (side == facing || side == facing.getOpposite()) continue;
            var pos = worldPosition.relative(side);
            if (!level.hasChunkAt(pos)) continue;
            BlockEntity be = level.getBlockEntity(pos);
            if (be == null || be.isRemoved()) continue;
            var open = FluidDelivery.outlet(this, side, tank, sameFacing);
            if (!open.getAsBoolean()) continue;
            if (FluidNetworkSources.offer(this, be, side.getOpposite(), tank, tank.getAmount(), 1000, open)) {
                deferred = true;
                continue;
            }
            FluidDelivery.pushUpTo(
                    context,
                    tank,
                    1000,
                    pos,
                    () -> gregtech.bridge.capability.BlockCapabilities.fluidHandler(be, side.getOpposite()),
                    open);
        }
        return deferred;
    }
}
