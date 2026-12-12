package gregtech.engine.machine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.junit.jupiter.api.Test;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.client.model.data.ModelData;
*///?} else {
import net.minecraftforge.client.model.data.ModelData;
//?}

/** Unit tests for client neighbor {@link PipeModelData} filtering and chunk-boundary refresh. */
class PipeModelDataTest {
    private static ModelData connectorModelData() {
        return ModelData.builder()
                .with(PipeModelData.NEIGHBOR_HALVES, new float[] {-1, -1, -1, -1, -1, -1})
                .build();
    }

    @Test
    void refreshNeighborsRefreshesOnlyChangedConnectorNeighborsOnClient() {
        LevelReader level = mock(LevelReader.class);
        when(level.isClientSide()).thenReturn(true);

        BlockPos center = new BlockPos(4, 64, 4);
        BlockPos westPos = center.west();
        BlockPos eastPos = center.east();
        BlockPos northPos = center.north();
        BlockPos southPos = center.south();

        BlockEntity westConnector = mock(BlockEntity.class);
        when(level.hasChunkAt(westPos)).thenReturn(true);
        when(level.getBlockEntity(westPos)).thenReturn(westConnector);
        when(westConnector.getModelData()).thenReturn(connectorModelData());

        BlockEntity eastConnector = mock(BlockEntity.class);
        when(level.hasChunkAt(eastPos)).thenReturn(true);
        when(level.getBlockEntity(eastPos)).thenReturn(eastConnector);
        when(eastConnector.getModelData()).thenReturn(connectorModelData());

        BlockEntity northPlain = mock(BlockEntity.class);
        when(level.hasChunkAt(northPos)).thenReturn(true);
        when(level.getBlockEntity(northPos)).thenReturn(northPlain);
        when(northPlain.getModelData()).thenReturn(ModelData.EMPTY);

        when(level.hasChunkAt(southPos)).thenReturn(false);

        List<BlockPos> markedDirty = new ArrayList<>();
        int changedMask = (1 << Direction.WEST.ordinal())
                | (1 << Direction.NORTH.ordinal())
                | (1 << Direction.SOUTH.ordinal());
        PipeModelData.refreshNeighbors(level, center, changedMask, markedDirty::add);

        verify(westConnector).requestModelDataUpdate();
        assertEquals(List.of(westPos), markedDirty);
        verify(eastConnector, never()).requestModelDataUpdate();
        verify(northPlain, never()).requestModelDataUpdate();
        verify(level, never()).getBlockEntity(southPos);
    }

    @Test
    void refreshNeighborsNoOpsOnServer() {
        LevelReader serverLevel = mock(LevelReader.class);
        when(serverLevel.isClientSide()).thenReturn(false);
        BlockPos pos = new BlockPos(0, 64, 0);
        List<BlockPos> markedDirty = new ArrayList<>();

        PipeModelData.refreshNeighbors(serverLevel, pos, 1 << Direction.WEST.ordinal(), markedDirty::add);

        verify(serverLevel, never()).hasChunkAt(pos.west());
        assertEquals(List.of(), markedDirty);
    }

    @Test
    void refreshNeighborsNoOpsOnEmptyMaskOrNullLevel() {
        LevelReader clientLevel = mock(LevelReader.class);
        when(clientLevel.isClientSide()).thenReturn(true);
        BlockPos pos = new BlockPos(0, 64, 0);
        List<BlockPos> markedDirty = new ArrayList<>();

        PipeModelData.refreshNeighbors(clientLevel, pos, 0, markedDirty::add);
        PipeModelData.refreshNeighbors(null, pos, 1 << Direction.WEST.ordinal(), markedDirty::add);

        verify(clientLevel, never()).hasChunkAt(pos.west());
        assertEquals(List.of(), markedDirty);
    }

    @Test
    void refreshCrossChunkNeighborsSkipsSameChunkAndRefreshesNeighborChunk() {
        LevelReader level = mock(LevelReader.class);
        when(level.isClientSide()).thenReturn(true);

        // x=15 sits on the eastern boundary of chunk (0, 0): east is in chunk (1, 0), west is in chunk (0, 0).
        BlockPos edge = new BlockPos(15, 64, 8);
        BlockPos crossChunk = edge.east();
        BlockPos sameChunk = edge.west();

        BlockEntity crossConnector = mock(BlockEntity.class);
        when(level.hasChunkAt(crossChunk)).thenReturn(true);
        when(level.getBlockEntity(crossChunk)).thenReturn(crossConnector);
        when(crossConnector.getModelData()).thenReturn(connectorModelData());

        BlockEntity sameConnector = mock(BlockEntity.class);
        when(level.hasChunkAt(sameChunk)).thenReturn(true);
        when(level.getBlockEntity(sameChunk)).thenReturn(sameConnector);

        List<BlockPos> markedDirty = new ArrayList<>();
        PipeModelData.refreshCrossChunkNeighbors(level, edge, markedDirty::add);

        verify(crossConnector).requestModelDataUpdate();
        assertEquals(List.of(crossChunk), markedDirty);
        verifyNoInteractions(sameConnector);
    }

    @Test
    void refreshOnLoadRefreshesCrossChunkAndActiveSameChunkNeighborsOnly() {
        LevelReader level = mock(LevelReader.class);
        when(level.isClientSide()).thenReturn(true);

        // x=15 sits on the eastern boundary of chunk (0, 0): east is cross-chunk, west and north are same-chunk.
        BlockPos edge = new BlockPos(15, 64, 8);
        BlockPos crossChunk = edge.east();
        BlockPos activeSameChunk = edge.west();
        BlockPos inactiveSameChunk = edge.north();

        BlockEntity crossConnector = mock(BlockEntity.class);
        when(level.hasChunkAt(crossChunk)).thenReturn(true);
        when(level.getBlockEntity(crossChunk)).thenReturn(crossConnector);
        when(crossConnector.getModelData()).thenReturn(connectorModelData());

        BlockEntity activeConnector = mock(BlockEntity.class);
        when(level.hasChunkAt(activeSameChunk)).thenReturn(true);
        when(level.getBlockEntity(activeSameChunk)).thenReturn(activeConnector);
        when(activeConnector.getModelData()).thenReturn(connectorModelData());

        BlockEntity inactiveConnector = mock(BlockEntity.class);
        when(level.hasChunkAt(inactiveSameChunk)).thenReturn(true);
        when(level.getBlockEntity(inactiveSameChunk)).thenReturn(inactiveConnector);

        List<BlockPos> markedDirty = new ArrayList<>();
        PipeModelData.refreshOnLoad(level, edge, 1 << Direction.WEST.ordinal(), markedDirty::add);

        verify(crossConnector).requestModelDataUpdate();
        verify(activeConnector).requestModelDataUpdate();
        assertEquals(List.of(activeSameChunk, crossChunk), markedDirty);
        verifyNoInteractions(inactiveConnector);
    }
}
