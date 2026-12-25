package gregtech.engine.machine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import gregtech.bridge.platform.ModelValues;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
        return (ModelData) ModelValues.builder()
                .with(PipeModelData.NEIGHBOR_HALVES, new float[] {-1, -1, -1, -1, -1, -1})
                .build()
                .raw();
    }

    @Test
    void refreshNeighborsRefreshesOnlyChangedConnectorNeighborsOnClient() {
        BlockPos center = new BlockPos(4, 64, 4);
        BlockPos westPos = center.west();
        BlockPos eastPos = center.east();
        BlockPos northPos = center.north();
        BlockPos southPos = center.south();
        BlockPos upPos = center.above();

        BlockEntity westConnector = mock(BlockEntity.class);
        when(westConnector.getModelData()).thenReturn(connectorModelData());

        BlockEntity eastConnector = mock(BlockEntity.class);
        when(eastConnector.getModelData()).thenReturn(connectorModelData());

        BlockEntity northPlain = mock(BlockEntity.class);
        when(northPlain.getModelData()).thenReturn(ModelData.EMPTY);

        BlockEntity removedConnector = mock(BlockEntity.class);
        when(removedConnector.isRemoved()).thenReturn(true);

        Map<BlockPos, BlockEntity> existing = new HashMap<>();
        existing.put(westPos, westConnector);
        existing.put(eastPos, eastConnector);
        existing.put(northPos, northPlain);
        existing.put(upPos, removedConnector);

        List<BlockPos> markedDirty = new ArrayList<>();
        int changedMask = (1 << Direction.WEST.ordinal())
                | (1 << Direction.NORTH.ordinal())
                | (1 << Direction.SOUTH.ordinal())
                | (1 << Direction.UP.ordinal());
        PipeModelData.refreshNeighbors(true, center, changedMask, existing::get, markedDirty::add);

        verify(westConnector).requestModelDataUpdate();
        assertEquals(List.of(westPos), markedDirty);
        verify(eastConnector, never()).requestModelDataUpdate();
        verify(northPlain, never()).requestModelDataUpdate();
        verify(removedConnector, never()).getModelData();
        verify(removedConnector, never()).requestModelDataUpdate();
    }

    @Test
    void refreshNeighborsNoOpsOnServer() {
        BlockPos pos = new BlockPos(0, 64, 0);
        List<BlockPos> queried = new ArrayList<>();
        List<BlockPos> markedDirty = new ArrayList<>();

        PipeModelData.refreshNeighbors(
                false,
                pos,
                1 << Direction.WEST.ordinal(),
                npos -> {
                    queried.add(npos);
                    return null;
                },
                markedDirty::add);

        assertEquals(List.of(), queried);
        assertEquals(List.of(), markedDirty);
    }

    @Test
    void refreshNeighborsNoOpsOnEmptyMaskOrNullLevel() {
        BlockPos pos = new BlockPos(0, 64, 0);
        List<BlockPos> queried = new ArrayList<>();
        List<BlockPos> markedDirty = new ArrayList<>();

        PipeModelData.refreshNeighbors(
                true,
                pos,
                0,
                npos -> {
                    queried.add(npos);
                    return null;
                },
                markedDirty::add);
        PipeModelData.refreshNeighbors(null, pos, 1 << Direction.WEST.ordinal());
        PipeModelData.refreshOnLoad(null, pos, 1 << Direction.WEST.ordinal());

        assertEquals(List.of(), queried);
        assertEquals(List.of(), markedDirty);
    }

    @Test
    void refreshCrossChunkNeighborsSkipsSameChunkAndRefreshesNeighborChunk() {
        // x=15 sits on the eastern boundary of chunk (0, 0): east is in chunk (1, 0), west is in chunk (0, 0).
        BlockPos edge = new BlockPos(15, 64, 8);
        BlockPos crossChunk = edge.east();
        BlockPos sameChunk = edge.west();

        BlockEntity crossConnector = mock(BlockEntity.class);
        when(crossConnector.getModelData()).thenReturn(connectorModelData());

        BlockEntity sameConnector = mock(BlockEntity.class);

        Map<BlockPos, BlockEntity> existing = Map.of(crossChunk, crossConnector, sameChunk, sameConnector);
        List<BlockPos> markedDirty = new ArrayList<>();
        PipeModelData.refreshCrossChunkNeighbors(true, edge, existing::get, markedDirty::add);

        verify(crossConnector).requestModelDataUpdate();
        assertEquals(List.of(crossChunk), markedDirty);
        verifyNoInteractions(sameConnector);
    }

    @Test
    void refreshOnLoadRefreshesCrossChunkAndActiveSameChunkNeighborsOnly() {
        // x=15 sits on the eastern boundary of chunk (0, 0): east is cross-chunk, west and north are same-chunk.
        BlockPos edge = new BlockPos(15, 64, 8);
        BlockPos crossChunk = edge.east();
        BlockPos activeSameChunk = edge.west();
        BlockPos inactiveSameChunk = edge.north();

        BlockEntity crossConnector = mock(BlockEntity.class);
        when(crossConnector.getModelData()).thenReturn(connectorModelData());

        BlockEntity activeConnector = mock(BlockEntity.class);
        when(activeConnector.getModelData()).thenReturn(connectorModelData());

        BlockEntity inactiveConnector = mock(BlockEntity.class);

        Map<BlockPos, BlockEntity> existing = Map.of(
                crossChunk, crossConnector,
                activeSameChunk, activeConnector,
                inactiveSameChunk, inactiveConnector);
        List<BlockPos> markedDirty = new ArrayList<>();
        PipeModelData.refreshOnLoad(true, edge, 1 << Direction.WEST.ordinal(), existing::get, markedDirty::add);

        verify(crossConnector).requestModelDataUpdate();
        verify(activeConnector).requestModelDataUpdate();
        assertEquals(List.of(activeSameChunk, crossChunk), markedDirty);
        verifyNoInteractions(inactiveConnector);
    }
}
