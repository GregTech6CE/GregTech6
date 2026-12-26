package gregtech.content.blockentity.machine;

import gregtech.api.platform.machine.PartKey;
import gregtech.content.logistics.LogisticsCoverHost;
import gregtech.content.logistics.LogisticsCovers;
import gregtech.content.registry.GTBlockEntities;
import gregtech.engine.transport.PipeConnections;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

/** Connections live in block state; installed covers are persisted and synchronized separately. */
public final class LogisticsWireBlockEntity extends MachineBlockEntity implements LogisticsCoverHost {
    private final LogisticsCovers covers = parts.add(
            new PartKey<>("gt6ce:logistics", LogisticsCovers.class), context -> new LogisticsCovers(this, this));

    public LogisticsWireBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.LOGISTICS_WIRE.get(), pos, state, StateFormat.FLAT);
    }

    @Override
    public boolean canLogistics(Direction side) {
        return !isRemoved() && (side == null || getBlockState().getValue(PipeConnections.propFor(side)));
    }

    @Override
    public LogisticsCovers logisticsCovers() {
        return covers;
    }

    @Override
    protected void writeMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        covers.save(tag, lookup);
    }

    @Override
    protected void readMachine(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        covers.load(tag, lookup);
    }

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        writeWithoutMetadata(tag, lookup);
    }
}
