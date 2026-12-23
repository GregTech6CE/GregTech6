package gregtech.content.blockentity.energy;

import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.energy.EnergyType;
import gregtech.content.block.energy.ElectricWireBlock;
import gregtech.content.blockentity.GTEnergyBlockEntity;
import gregtech.content.data.GregTechTags;
import gregtech.content.registry.GTBlockEntities;
import gregtech.engine.energy.LaserPacketRouter;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.level.block.state.BlockState;

/** Lossless LU packet routing. Iterative traversal prevents stack overflow and revisiting cycles. */
public final class LaserFiberBlockEntity extends GTEnergyBlockEntity {
    /** GT6 MultiTileEntityWireLaser.mTransferred / mTransferredLast: LU sent through this fiber. */
    private long transferred;

    private long transferredLast;

    public LaserFiberBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.LASER_FIBER.get(), pos, state);
    }

    public long transferredLast() {
        return transferredLast;
    }
    /** GT6 onTick2 moves this tick's transfer count into the sensor-visible previous-tick value. */
    public void rollTransferWindow() {
        transferredLast = transferred;
        transferred = 0;
    }

    private void recordTransfer(long size, long packets) {
        transferred = LaserPacketRouter.recordedUnits(transferred, size, packets);
    }

    private boolean connected(Direction side) {
        // onPlace may update connections before LevelChunk finishes assigning the entity's initial state.
        // The world state also immediately reflects cutter edits; never route using the stale initial cache.
        var state = level == null ? getBlockState() : level.getBlockState(worldPosition);
        return !isRemoved()
                && state.getBlock() instanceof gregtech.content.block.energy.LaserFiberBlock
                && (side == null || state.getValue(ElectricWireBlock.propFor(side)));
    }

    @Override
    public boolean isEnergyType(EnergyType type, Direction side, boolean emitting) {
        return type == GregTechTags.Energy.LU;
    }

    @Override
    public Collection<EnergyType> getEnergyTypes(Direction side) {
        return List.of(GregTechTags.Energy.LU);
    }

    @Override
    public boolean isEnergyAcceptingFrom(EnergyType type, Direction side, boolean theoretical) {
        return type == GregTechTags.Energy.LU && connected(side);
    }

    @Override
    public boolean isEnergyEmittingTo(EnergyType type, Direction side, boolean theoretical) {
        return isEnergyAcceptingFrom(type, side, theoretical);
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType type, Direction side) {
        return type == GregTechTags.Energy.LU ? Long.MAX_VALUE : 0;
    }

    @Override
    public long getEnergySizeOutputRecommended(EnergyType type, Direction side) {
        return getEnergySizeInputRecommended(type, side);
    }

    @Override
    public long getEnergySizeInputMin(EnergyType type, Direction side) {
        return 0;
    }

    @Override
    public long getEnergySizeOutputMin(EnergyType type, Direction side) {
        return 0;
    }

    @Override
    public long getEnergySizeInputMax(EnergyType type, Direction side) {
        return getEnergySizeInputRecommended(type, side);
    }

    @Override
    public long getEnergySizeOutputMax(EnergyType type, Direction side) {
        return getEnergySizeInputRecommended(type, side);
    }

    @Override
    public long getEnergyOffered(EnergyType type, Direction side, long size) {
        return 0;
    }

    @Override
    public long getEnergyDemanded(EnergyType type, Direction side, long size) {
        return isEnergyAcceptingFrom(type, side, false) ? Long.MAX_VALUE : 0;
    }

    @Override
    public synchronized long doEnergyInjection(
            EnergyType type, Direction side, long size, long amount, boolean execute) {
        if (level == null
                || size == 0
                || size == Long.MIN_VALUE
                || amount <= 0
                || !isEnergyAcceptingFrom(type, side, false)) return 0;
        return LaserPacketRouter.route(
                worldPosition,
                side == null ? -1 : side.ordinal(),
                size,
                amount,
                execute,
                new LaserPacketRouter.Network<BlockPos>() {
                    public BlockPos neighbor(BlockPos node, int direction) {
                        return node.relative(Direction.values()[direction]);
                    }

                    public boolean loaded(BlockPos node) {
                        return level.hasChunkAt(node);
                    }

                    public boolean fiber(BlockPos node) {
                        return level.getBlockEntity(node) instanceof LaserFiberBlockEntity;
                    }

                    public boolean connected(BlockPos node, int direction) {
                        return level.getBlockEntity(node) instanceof LaserFiberBlockEntity fiber
                                && fiber.connected(Direction.values()[direction]);
                    }

                    public boolean accepts(BlockPos node, int direction) {
                        return level.getBlockEntity(node) instanceof EnergyBlock receiver
                                && receiver.isEnergyAcceptingFrom(type, Direction.values()[direction], false);
                    }

                    public long inject(BlockPos node, int direction, long size, long amount, boolean execute) {
                        return !(level.getBlockEntity(node) instanceof EnergyBlock receiver)
                                ? 0
                                : receiver.doEnergyInjection(
                                        type, Direction.values()[direction], size, amount, execute);
                    }

                    public void record(BlockPos node, long size, long accepted) {
                        if (level.getBlockEntity(node) instanceof LaserFiberBlockEntity fiber)
                            fiber.recordTransfer(size, accepted);
                    }
                });
    }
}
