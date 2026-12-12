package gregtech.engine.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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

class PlacementClickContextTest {
    @Test
    void openScopeCleansUpOnNormalReturnAndException() {
        Object owner = new Object();
        Object token = new Object();
        LevelAccessor level = mock(LevelAccessor.class);
        BlockPos pos = new BlockPos(10, 64, -5);

        try (var ignored = PlacementClickContext.open(owner, token, level, pos, Direction.UP)) {
            assertTrue(PlacementClickContext.isExecuting(owner, token));
            assertTrue(PlacementClickContext.isPlacing(level, pos));
            assertEquals(Direction.UP, PlacementClickContext.clickedFace(level, pos));
        }

        assertFalse(PlacementClickContext.hasActiveEntry());
        assertFalse(PlacementClickContext.isExecuting(owner, token));
        assertNull(PlacementClickContext.clickedFace(level, pos));

        assertThrows(IllegalStateException.class, () -> {
            try (var ignored = PlacementClickContext.open(owner, token, level, pos, Direction.EAST)) {
                assertEquals(Direction.EAST, PlacementClickContext.clickedFace(level, pos));
                throw new IllegalStateException("simulated placement failure");
            }
        });

        assertFalse(PlacementClickContext.hasActiveEntry());
        assertFalse(PlacementClickContext.isPlacing(level, pos));
        assertNull(PlacementClickContext.clickedFace(level, pos));
    }

    @Test
    void abortedPlacementScopeLeavesNoResidualFaceForSubsequentOnPlace() {
        Object owner = new Object();
        Object token = new Object();
        LevelAccessor level = mock(LevelAccessor.class);
        BlockPos blockedPos = new BlockPos(1, 2, 3);
        BlockPos nextPos = new BlockPos(4, 5, 6);

        try (var ignored = PlacementClickContext.open(owner, token, level, blockedPos, Direction.NORTH)) {
            assertEquals(Direction.NORTH, PlacementClickContext.clickedFace(level, blockedPos));
            assertNull(PlacementClickContext.clickedFace(level, nextPos));
            // Simulates early return from canPlace / placeBlock without consuming the face.
        }

        assertFalse(PlacementClickContext.hasActiveEntry());
        assertFalse(PlacementClickContext.isPlacing(level, blockedPos));
        assertNull(PlacementClickContext.clickedFace(level, blockedPos));
        assertNull(PlacementClickContext.clickedFace(level, nextPos));
    }

    @Test
    void updateTopAndCurrentForValidateInvocationOwnerAndRestoreNestedFrames() {
        Object outerOwner = new Object();
        Object outerToken = new Object();
        Object innerOwner = new Object();
        Object innerToken = new Object();
        Object unwrappedSubclassOwner = new Object();
        LevelAccessor level = mock(LevelAccessor.class);
        BlockPos initialPos = new BlockPos(0, 10, 0);
        BlockPos resolvedPos = new BlockPos(0, 11, 0);
        BlockPos unrelatedPos = new BlockPos(9, 9, 9);
        BlockPos innerPos = new BlockPos(1, 11, 0);

        try (var ignoredOuter =
                PlacementClickContext.open(outerOwner, outerToken, level, initialPos, Direction.SOUTH)) {
            // An unwrapped BlockItem subclass calling updateTop must not overwrite the outer owner's frame.
            PlacementClickContext.updateTop(unwrappedSubclassOwner, level, unrelatedPos, Direction.UP, null);
            assertEquals(Direction.SOUTH, PlacementClickContext.clickedFace(level, initialPos));
            assertNull(PlacementClickContext.currentFor(unwrappedSubclassOwner, outerToken));

            PlacementClickContext.updateTop(outerOwner, level, resolvedPos, Direction.WEST, null);

            assertNotNull(PlacementClickContext.currentFor(outerOwner, outerToken));
            assertTrue(PlacementClickContext.isExecuting(outerOwner, outerToken));
            assertFalse(PlacementClickContext.isPlacing(level, initialPos));
            assertTrue(PlacementClickContext.isPlacing(level, resolvedPos));
            assertEquals(Direction.WEST, PlacementClickContext.clickedFace(level, resolvedPos));

            try (var ignoredInner =
                    PlacementClickContext.open(innerOwner, innerToken, level, innerPos, Direction.DOWN)) {
                assertTrue(PlacementClickContext.isExecuting(innerOwner, innerToken));
                assertFalse(PlacementClickContext.isExecuting(outerOwner, outerToken));
                assertNull(PlacementClickContext.currentFor(outerOwner, outerToken));
                assertEquals(Direction.DOWN, PlacementClickContext.clickedFace(level, innerPos));
                assertNull(PlacementClickContext.clickedFace(level, resolvedPos));
            }

            assertTrue(PlacementClickContext.isExecuting(outerOwner, outerToken));
            assertEquals(Direction.WEST, PlacementClickContext.clickedFace(level, resolvedPos));
        }

        assertFalse(PlacementClickContext.hasActiveEntry());
    }

    @Test
    void clientAndServerThreadsRemainStrictlyIsolated() throws Exception {
        Object clientOwner = new Object();
        Object serverOwner = new Object();
        Object clientToken = new Object();
        Object serverToken = new Object();
        LevelAccessor clientLevel = mock(LevelAccessor.class);
        LevelAccessor serverLevel = mock(LevelAccessor.class);
        BlockPos sharedPos = new BlockPos(8, 70, 8);

        CountDownLatch bothEntered = new CountDownLatch(2);
        CountDownLatch release = new CountDownLatch(1);
        AtomicReference<Direction> clientObserved = new AtomicReference<>();
        AtomicReference<Direction> serverObserved = new AtomicReference<>();
        AtomicReference<Direction> crossLevelObserved = new AtomicReference<>();

        Thread clientThread = new Thread(() -> {
            try (var ignored =
                    PlacementClickContext.open(clientOwner, clientToken, clientLevel, sharedPos, Direction.UP)) {
                bothEntered.countDown();
                release.await(5, TimeUnit.SECONDS);
                clientObserved.set(PlacementClickContext.clickedFace(clientLevel, sharedPos));
                crossLevelObserved.set(PlacementClickContext.clickedFace(serverLevel, sharedPos));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        Thread serverThread = new Thread(() -> {
            try (var ignored =
                    PlacementClickContext.open(serverOwner, serverToken, serverLevel, sharedPos, Direction.NORTH)) {
                bothEntered.countDown();
                release.await(5, TimeUnit.SECONDS);
                serverObserved.set(PlacementClickContext.clickedFace(serverLevel, sharedPos));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });

        clientThread.start();
        serverThread.start();
        assertTrue(bothEntered.await(5, TimeUnit.SECONDS));
        release.countDown();
        clientThread.join(5000);
        serverThread.join(5000);

        assertEquals(Direction.UP, clientObserved.get());
        assertEquals(Direction.NORTH, serverObserved.get());
        assertNull(crossLevelObserved.get());
        assertFalse(PlacementClickContext.hasActiveEntry());
    }
}
