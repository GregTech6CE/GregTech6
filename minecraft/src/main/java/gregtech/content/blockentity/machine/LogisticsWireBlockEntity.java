package gregtech.content.blockentity.machine;

import gregtech.content.blockentity.CoveredBlockEntity;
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
public final class LogisticsWireBlockEntity extends CoveredBlockEntity implements LogisticsCoverHost {
    private final LogisticsCovers covers = new LogisticsCovers(this, this);

    public LogisticsWireBlockEntity(BlockPos pos, BlockState state) {
        super(GTBlockEntities.LOGISTICS_WIRE.get(), pos, state);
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
    protected void saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        covers.save(tag, lookup);
    }

    @Override
    protected void loadData(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        covers.load(tag, lookup);
    }

    @Override
    public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void writeUpdateTag(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        writeWithoutMetadata(tag, lookup);
    }
}
