package gregtech.content.transport.pipe;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

class ConnectorClientPredictionTest {
    @SuppressWarnings("unchecked")
    private static PipeAutoConnections.PlacementWorld<Object> mockWorld(boolean clientSide) {
        PipeAutoConnections.PlacementWorld<Object> world = mock(PipeAutoConnections.PlacementWorld.class);
        when(world.isClientSide()).thenReturn(clientSide);
        return world;
    }

    @Test
    void onPlacePredictsMutualPipeConnectionOnClientWorld() {
        var world = mockWorld(true);
        Object placedPipe = new Object();
        Object neighborPipe = new Object();
        BlockPos placedPos = new BlockPos(0, 64, 0);
        BlockPos neighborPos = placedPos.relative(Direction.NORTH);

        when(world.hasChunkAt(any(BlockPos.class))).thenReturn(true);
        when(world.canConnect(any(BlockPos.class), any(Direction.class))).thenReturn(true);
        when(world.pipeAt(neighborPos)).thenReturn(neighborPipe);
        when(world.isConnected(neighborPos, Direction.SOUTH)).thenReturn(false);
        when(world.open(any(BlockPos.class), any(Direction.class))).thenReturn(true);

        // Clicked SOUTH face of the north neighbor -> opens NORTH locally and SOUTH on neighbor.
        PipeAutoConnections.onPlace(world, (pipe, side) -> false, placedPipe, placedPos, Direction.SOUTH);

        verify(world).open(placedPos, Direction.NORTH);
        verify(world).open(neighborPos, Direction.SOUTH);
    }

    @Test
    void onPlaceOpensNothingWhenClickedSideHasNoDeclaredOrCapabilityEndpoint() {
        var world = mockWorld(true);
        Object placedPipe = new Object();
        BlockPos placedPos = new BlockPos(4, 64, 4);

        when(world.hasChunkAt(any(BlockPos.class))).thenReturn(true);
        when(world.canConnect(any(BlockPos.class), any(Direction.class))).thenReturn(true);
        when(world.isDeclaredEndpoint(placedPipe, Direction.WEST)).thenReturn(false);
        when(world.isCapabilityEndpoint(placedPipe, Direction.WEST)).thenReturn(false);

        // When a third-party block exposes no client capability, client prediction leaves the arm closed
        // for server reconciliation.
        PipeAutoConnections.onPlace(world, (pipe, side) -> false, placedPipe, placedPos, Direction.EAST);

        verify(world).isCapabilityEndpoint(placedPipe, Direction.WEST);
        verify(world, never()).open(any(), any());
    }

    @Test
    void onPlaceProbesCapabilityOnlyOnClickedSideAndRespectsLockedPipesOnClient() {
        var world = mockWorld(true);
        Object placedPipe = new Object();
        Object lockedNeighbor = new Object();
        BlockPos placedPos = new BlockPos(4, 64, 4);
        BlockPos northPos = placedPos.relative(Direction.NORTH);

        when(world.hasChunkAt(any(BlockPos.class))).thenReturn(true);
        when(world.canConnect(any(BlockPos.class), any(Direction.class))).thenReturn(true);
        when(world.pipeAt(northPos)).thenReturn(lockedNeighbor);
        when(world.isCapabilityEndpoint(placedPipe, Direction.WEST)).thenReturn(true);
        when(world.isCapabilityEndpoint(placedPipe, Direction.SOUTH)).thenReturn(true);
        when(world.open(placedPos, Direction.WEST)).thenReturn(true);

        // Clicked EAST face (so WEST is the clicked target); SOUTH capability must not be probed;
        // NORTH neighbor is manually disconnected toward us and must not open.
        PipeAutoConnections.onPlace(
                world,
                (pipe, side) -> pipe == lockedNeighbor && side == Direction.SOUTH,
                placedPipe,
                placedPos,
                Direction.EAST);

        verify(world).isCapabilityEndpoint(placedPipe, Direction.WEST);
        verify(world, never()).isCapabilityEndpoint(placedPipe, Direction.SOUTH);
        verify(world).open(placedPos, Direction.WEST);
        verify(world, never()).open(placedPos, Direction.SOUTH);
        verify(world, never()).open(placedPos, Direction.NORTH);
        verify(world, never()).open(northPos, Direction.SOUTH);
    }

    @Test
    void tryConnectRemainsStrictlyServerOnly() {
        var clientWorld = mockWorld(true);
        var serverWorld = mockWorld(false);
        Object pipe = new Object();
        BlockPos pos = new BlockPos(2, 64, 2);

        assertFalse(PipeAutoConnections.tryConnect(clientWorld, (p, s) -> false, pipe, pos, Direction.UP));
        verify(clientWorld, never()).open(any(), any());

        when(serverWorld.hasChunkAt(pos.relative(Direction.UP))).thenReturn(true);
        when(serverWorld.canConnect(pos, Direction.UP)).thenReturn(true);
        when(serverWorld.isDeclaredEndpoint(pipe, Direction.UP)).thenReturn(true);
        when(serverWorld.open(pos, Direction.UP)).thenReturn(true);

        assertTrue(PipeAutoConnections.tryConnect(serverWorld, (p, s) -> false, pipe, pos, Direction.UP));
        verify(serverWorld).open(pos, Direction.UP);
    }
}
