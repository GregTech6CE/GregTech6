package gregtech.gametest;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Single-block client {@link ClientTestLevel} for exercising {@code Block#setPlacedBy} placement
 * previews and recording client render-refresh / dirty-marking side effects inside GameTests.
 */
final class ClientPreviewTestLevel extends ClientTestLevel {
    private BlockPos trackedPos = BlockPos.ZERO;
    private BlockState trackedState = Blocks.AIR.defaultBlockState();
    @Nullable
    private BlockEntity trackedEntity;
    private int blockUpdates;
    private int blockEntityChanges;
    private int comparatorUpdates;

    ClientPreviewTestLevel(ServerLevel delegate) {
        super(delegate);
    }

    void attach(BlockPos pos, BlockState state, BlockEntity entity) {
        trackedPos = pos.immutable();
        trackedState = state;
        trackedEntity = entity;
        entity.setLevel(this);
        resetCounters();
    }

    void resetCounters() {
        blockUpdates = 0;
        blockEntityChanges = 0;
        comparatorUpdates = 0;
    }

    int blockUpdates() {
        return blockUpdates;
    }

    int blockEntityChanges() {
        return blockEntityChanges;
    }

    int comparatorUpdates() {
        return comparatorUpdates;
    }

    static void applyUpdateTag(BlockEntity be, CompoundTag tag, RegistryAccess lookup) {
//? if >=1.21.1 {
        /*be.handleUpdateTag(tag, lookup);
*///?} else {
        be.handleUpdateTag(tag);
//?}
    }

    static void applyDataPacket(BlockEntity be, ClientboundBlockEntityDataPacket packet, RegistryAccess lookup) {
//? if >=1.21.1 {
        /*be.onDataPacket(null, packet, lookup);
*///?} else {
        be.onDataPacket(null, packet);
//?}
    }

    @Override
    @Nullable
    public BlockEntity getBlockEntity(BlockPos pos) {
        return pos.equals(trackedPos) ? trackedEntity : null;
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        return pos.equals(trackedPos) ? trackedState : Blocks.AIR.defaultBlockState();
    }

    @Override
    public void sendBlockUpdated(BlockPos pos, BlockState oldState, BlockState newState, int flags) {
        if (pos.equals(trackedPos)) blockUpdates++;
    }

    @Override
    public void blockEntityChanged(BlockPos pos) {
        if (pos.equals(trackedPos)) blockEntityChanges++;
    }

    @Override
    public void updateNeighbourForOutputSignal(BlockPos pos, Block block) {
        if (pos.equals(trackedPos)) comparatorUpdates++;
    }
}
