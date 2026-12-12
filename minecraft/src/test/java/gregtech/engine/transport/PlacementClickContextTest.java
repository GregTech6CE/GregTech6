package gregtech.engine.transport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import org.junit.jupiter.api.Test;

/** Unit tests for thread-scoped {@link PlacementClickContext} lifecycle and isolation. */
class PlacementClickContextTest {
    @Test
    void openExposesClickedFaceAndClearsOnClose() {
        LevelAccessor level = mock(LevelAccessor.class);
        LevelAccessor otherLevel = mock(LevelAccessor.class);
        BlockPos pos = new BlockPos(4, 64, -2);
        BlockPos otherPos = pos.above();

        assertFalse(PlacementClickContext.isPlacing(level, pos));
        assertNull(PlacementClickContext.clickedFace(level, pos));

        try (var ignored = PlacementClickContext.open(level, pos, Direction.EAST)) {
            assertTrue(PlacementClickContext.isPlacing(level, pos));
            assertEquals(Direction.EAST, PlacementClickContext.clickedFace(level, pos));
            assertFalse(PlacementClickContext.isPlacing(level, otherPos));
            assertNull(PlacementClickContext.clickedFace(level, otherPos));
            assertFalse(PlacementClickContext.isPlacing(otherLevel, pos));
            assertNull(PlacementClickContext.clickedFace(otherLevel, pos));
        }

        assertFalse(PlacementClickContext.isPlacing(level, pos));
        assertNull(PlacementClickContext.clickedFace(level, pos));
    }

    @Test
    void nestedScopesRestoreOuterAndCleanUpOnException() {
        LevelAccessor level = mock(LevelAccessor.class);
        BlockPos outerPos = new BlockPos(1, 2, 3);
        BlockPos innerPos = new BlockPos(4, 5, 6);

        try (var ignoredOuter = PlacementClickContext.open(level, outerPos, Direction.NORTH)) {
            assertEquals(Direction.NORTH, PlacementClickContext.clickedFace(level, outerPos));

            assertThrows(IllegalStateException.class, () -> {
                try (var ignoredInner = PlacementClickContext.open(level, innerPos, Direction.UP)) {
                    assertEquals(Direction.UP, PlacementClickContext.clickedFace(level, innerPos));
                    assertFalse(PlacementClickContext.isPlacing(level, outerPos));
                    throw new IllegalStateException("simulated placement failure");
                }
            });

            assertFalse(PlacementClickContext.isPlacing(level, innerPos));
            assertTrue(PlacementClickContext.isPlacing(level, outerPos));
            assertEquals(Direction.NORTH, PlacementClickContext.clickedFace(level, outerPos));
        }

        assertFalse(PlacementClickContext.isPlacing(level, outerPos));
        assertNull(PlacementClickContext.clickedFace(level, outerPos));
    }

    @Test
    void threadsDoNotInterfere() throws Exception {
        LevelAccessor level = mock(LevelAccessor.class);
        BlockPos pos = new BlockPos(10, 70, 10);
        CountDownLatch workerEntered = new CountDownLatch(1);
        CountDownLatch releaseWorker = new CountDownLatch(1);
        AtomicReference<Direction> workerObserved = new AtomicReference<>();

        Thread worker = new Thread(() -> {
            try (var ignored = PlacementClickContext.open(level, pos, Direction.WEST)) {
                workerObserved.set(PlacementClickContext.clickedFace(level, pos));
                workerEntered.countDown();
                releaseWorker.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        worker.start();
        assertTrue(workerEntered.await(5, TimeUnit.SECONDS));

        try (var ignored = PlacementClickContext.open(level, pos, Direction.SOUTH)) {
            assertEquals(Direction.SOUTH, PlacementClickContext.clickedFace(level, pos));
            releaseWorker.countDown();
            worker.join(5000);
            assertEquals(Direction.WEST, workerObserved.get());
            assertEquals(Direction.SOUTH, PlacementClickContext.clickedFace(level, pos));
        }

        assertFalse(PlacementClickContext.isPlacing(level, pos));
        assertNull(PlacementClickContext.clickedFace(level, pos));
    }
}
