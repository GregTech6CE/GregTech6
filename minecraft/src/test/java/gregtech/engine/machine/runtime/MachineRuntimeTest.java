package gregtech.engine.machine.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import gregtech.testjunit.VanillaTestBootstrap;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class MachineRuntimeTest {
    private final BlockEntity owner = mock(BlockEntity.class);
    private final List<Set<Change>> changes = new ArrayList<>();
    private final List<BooleanSupplier> invalidations = new ArrayList<>();
    private Runnable onFlush = () -> {};
    private Runnable onInvalidate = () -> {};
    private SidedPort<BooleanSupplier> port;
    private final DefaultMachineRuntime runtime = new DefaultMachineRuntime(owner) {
        @Override
        protected void flushChanges(Set<Change> batch) {
            changes.add(batch);
            onFlush.run();
        }

        @Override
        protected void invalidatePorts() {
            invalidations.add(runtime.port(port, Direction.UP));
            onInvalidate.run();
        }
    };

    @BeforeAll
    static void bootstrapRegistries() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    static ServerLevel serverLevel(BlockEntity owner) {
        ServerLevel level = mock(ServerLevel.class);
        MinecraftServer server = mock(MinecraftServer.class);
        when(owner.getLevel()).thenReturn(level);
        when(owner.getBlockPos()).thenReturn(BlockPos.ZERO);
        when(level.getServer()).thenReturn(server);
        when(server.isSameThread()).thenReturn(true);
        when(level.hasChunkAt(BlockPos.ZERO)).thenReturn(true);
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(owner);
        return level;
    }

    @Test
    void portsAreBoundOnlyOnceAndClosedWhenTheirProviderRemovesTheHost() {
        serverLevel(owner);
        assertSame(owner, runtime.context().owner());
        port = runtime.bindPort(null, face -> {
            if (face == null) return null;
            if (face == Direction.DOWN) runtime.retire();
            return runtime.context()::canMutate;
        });
        assertThrows(IllegalStateException.class, () -> runtime.bindPort(port, side -> null));
        runtime.seal();
        assertThrows(IllegalStateException.class, () -> runtime.bindPort(null, side -> null));
        runtime.attach();
        assertTrue(runtime.port(port, Direction.UP).getAsBoolean());
        assertNull(runtime.port(port, null));
        assertNull(runtime.port(port, Direction.DOWN));
        assertFalse(runtime.context().canRead());
    }

    @Test
    void attachFailureClosesPublishedViewsAndPreservesBothFailures() {
        serverLevel(owner);
        var failure = new IllegalArgumentException("publish");
        var cleanup = new IllegalStateException("withdraw");
        onInvalidate = () -> {
            if (runtime.context().canRead()) throw failure;
            throw cleanup;
        };
        runtime.seal();
        assertSame(failure, assertThrows(IllegalArgumentException.class, runtime::attach));
        assertSame(cleanup, failure.getSuppressed()[0]);
        assertFalse(runtime.context().canMutate());
        onInvalidate = () -> {};
        runtime.attach();
        assertTrue(runtime.context().canMutate());
    }

    @Test
    void failedIdentityRecheckAfterPublicationClosesAccess() {
        var level = serverLevel(owner);
        var failure = new IllegalStateException("world");
        runtime.seal();
        when(level.getBlockEntity(BlockPos.ZERO))
                .thenReturn(owner)
                .thenThrow(failure)
                .thenReturn(owner);
        assertSame(failure, assertThrows(IllegalStateException.class, runtime::attach));
        assertFalse(runtime.context().canRead());
        runtime.attach();
        assertTrue(runtime.context().canRead());
    }

    @Test
    void removalDuringInitialPublicationCannotResurrectTheHost() {
        serverLevel(owner);
        onInvalidate = () -> runtime.retire();
        runtime.seal();
        runtime.attach();
        onInvalidate = () -> {};
        runtime.attach();
        assertFalse(runtime.context().canMutate());
        assertEquals(2, invalidations.size());
    }

    @Test
    void invalidationFailureCannotReopenAnUnloadingOrRemovedHost() {
        serverLevel(owner);
        runtime.seal();
        runtime.attach();
        var failure = new IllegalArgumentException("invalidate");
        onInvalidate = () -> {
            runtime.attach();
            assertFalse(runtime.context().canRead());
            runtime.retire();
            throw failure;
        };
        assertSame(failure, assertThrows(IllegalArgumentException.class, () -> runtime.suspend()));
        onInvalidate = () -> {};
        runtime.attach();
        assertFalse(runtime.context().canMutate());
    }

    @Test
    void unloadingInReloadInvalidationCannotReopenOrNotifyWithinTheSameCallback() {
        serverLevel(owner);
        runtime.seal();
        runtime.attach();
        onInvalidate = () -> {
            if (!runtime.context().canMutate()) return;
            assertThrows(IllegalStateException.class, () -> runtime.loadFlat(() -> {}));
            runtime.suspend();
            runtime.attach();
            assertFalse(runtime.context().canMutate());
        };
        runtime.loadFlat(() -> {});
        assertFalse(runtime.context().canRead());
        onInvalidate = () -> {};
        runtime.attach();
        assertTrue(runtime.context().canMutate());
    }

    @Test
    void cachedViewAndReentrantInvalidationObserveTheCurrentLifecycle() {
        ServerLevel level = serverLevel(owner);
        PartContext context = runtime.context();
        BooleanSupplier view = context::canMutate;
        var route = new AtomicReference<>(view);
        port = runtime.bindPort(null, side -> route.get());
        runtime.seal();
        assertNull(runtime.port(port, Direction.UP));
        runtime.attach();
        runtime.attach();
        assertSame(view, runtime.port(port, Direction.UP));
        assertTrue(view.getAsBoolean());
        assertEquals(List.of(view), invalidations);
        runtime.serverTick(level, l -> {
            route.set(context::canMutate);
            context.invalidatePorts();
            assertEquals(List.of(view, route.get()), invalidations);
        });
        runtime.suspend();
        runtime.suspend();
        assertFalse(view.getAsBoolean());
        assertFalse(context.removed());
        assertEquals(3, invalidations.size());
        assertNull(invalidations.get(2));
        runtime.attach();
        assertTrue(view.getAsBoolean());
        runtime.retire();
        runtime.attach();
        assertFalse(view.getAsBoolean());
        assertTrue(context.removed());
        assertEquals(5, invalidations.size());
    }

    @Test
    void staleWrongWorldAndOffThreadCallsNeverRunOrLoadChunks() {
        ServerLevel level = serverLevel(owner);
        PartContext context = runtime.context();
        assertThrows(IllegalStateException.class, runtime::attach);
        runtime.seal();
        runtime.serverTick(level, l -> fail());
        when(level.hasChunkAt(BlockPos.ZERO)).thenReturn(false);
        runtime.attach();
        verify(level, never()).getBlockEntity(BlockPos.ZERO);
        when(level.hasChunkAt(BlockPos.ZERO)).thenReturn(true);
        assertFalse(context.canMutate());
        runtime.attach();
        assertTrue(context.canMutate());
        runtime.serverTick(mock(ServerLevel.class), l -> fail());
        when(level.getServer().isSameThread()).thenReturn(false);
        runtime.serverTick(level, l -> fail());
        context.batch(() -> fail());
        assertThrows(IllegalStateException.class, () -> runtime.suspend());
        assertThrows(IllegalStateException.class, () -> runtime.loadFlat(() -> {}));
        assertFalse(context.canMutate());
        when(level.getServer().isSameThread()).thenReturn(true);
        when(level.hasChunkAt(BlockPos.ZERO)).thenReturn(false);
        clearInvocations(level);
        runtime.serverTick(level, l -> fail());
        assertFalse(context.canMutate());
        verify(level, never()).getBlockEntity(BlockPos.ZERO);
        when(level.hasChunkAt(BlockPos.ZERO)).thenReturn(true);
        // Losing the chunk withdrew the previous attachment. Reattach before the independent
        // same-position replacement case so the load is an online read, not initial decoding.
        runtime.attach();
        assertTrue(context.canMutate());
        BlockEntity replacement = mock(BlockEntity.class);
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(replacement);
        runtime.serverTick(level, l -> fail());
        assertThrows(IllegalStateException.class, () -> runtime.loadFlat(() -> {}));
        assertFalse(context.canMutate());
    }

    @Test
    void nestedExternalBatchesFlushOnceAndDoNotWaitForATick() {
        var level = serverLevel(owner);
        var context = runtime.context();
        runtime.seal();
        context.batch(() -> fail());
        runtime.attach();
        context.batch(() -> {
            context.changed(Change.TRACKING);
            context.batch(() -> {
                context.changed(Change.INVENTORY);
                context.invalidatePorts();
                assertThrows(IllegalStateException.class, () -> runtime.serverTick(level, l -> fail()));
            });
            assertEquals(2, invalidations.size());
            assertTrue(changes.isEmpty());
        });
        assertEquals(List.of(Set.of(Change.TRACKING, Change.INVENTORY, Change.SAVE)), changes);
        context.batch(() -> {
            context.changed(Change.SAVE);
            runtime.suspend();
            runtime.attach();
            context.batch(() -> fail());
        });
        assertEquals(1, changes.size());
    }

    @Test
    void batchDoesNotPublishChangesAfterTheWorldReplacesTheOwner() {
        var level = serverLevel(owner);
        runtime.seal();
        runtime.attach();
        var replacement = mock(BlockEntity.class);
        runtime.context().batch(() -> {
            runtime.context().changed(Change.INVENTORY);
            when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(replacement);
        });
        assertTrue(changes.isEmpty());
        assertFalse(runtime.context().canMutate());
    }

    @ParameterizedTest
    @EnumSource(Change.class)
    void immediateNotificationsAlsoCheckForReplacementBeforePublishing(Change change) {
        var level = serverLevel(owner);
        runtime.seal();
        runtime.attach();
        var replacement = mock(BlockEntity.class);
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(replacement);
        runtime.context().changed(change);
        assertTrue(changes.isEmpty());
        assertTrue(runtime.context().removed());
        assertFalse(runtime.busy());
    }

    @Test
    void onlyLocalDirtyMarkingCanSkipThePostNotificationLookup() {
        var level = serverLevel(owner);
        runtime.seal();
        runtime.attach();
        clearInvocations(level);
        runtime.context().changed(Change.SAVE);
        verify(level).getBlockEntity(BlockPos.ZERO);
        onFlush = () -> when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(null);
        runtime.context().changed(Change.INVENTORY);
        assertTrue(runtime.context().removed());
    }

    @Test
    void redundantSaveSkipsTheWorldButEachSubsequentNotificationRechecksTheHost() {
        var level = serverLevel(owner);
        var context = runtime.context();
        runtime.seal();
        runtime.attach();
        context.batch(() -> {
            context.changed(Change.INVENTORY);
            clearInvocations(level);
            context.changed(Change.SAVE);
            verifyNoInteractions(level);
        });
        verify(level, times(2)).getBlockEntity(BlockPos.ZERO);
        onFlush = () -> {
            context.changed(Change.TRACKING);
            when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(null);
        };
        context.changed(Change.SAVE);
        assertEquals(List.of(Set.of(Change.INVENTORY, Change.SAVE), Set.of(Change.SAVE)), changes);
    }

    @Test
    void changesDuringFlushGoInTheNextBatchAndDoNotMaskTheOperationFailure() {
        serverLevel(owner);
        runtime.seal();
        runtime.attach();
        var context = runtime.context();
        var operation = new IllegalArgumentException("operation");
        var notification = new IllegalStateException("notify");
        onFlush = () -> {
            if (changes.size() == 1) context.batch(() -> context.changed(Change.TRACKING));
            else throw notification;
        };
        var failure = assertThrows(
                IllegalArgumentException.class,
                () -> context.batch(() -> {
                    context.changed(Change.SAVE);
                    throw operation;
                }));
        assertSame(operation, failure);
        assertSame(notification, failure.getSuppressed()[0]);
        assertEquals(List.of(Set.of(Change.SAVE), Set.of(Change.TRACKING)), changes);
        onFlush = () -> {};
        context.changed(Change.TRACKING);
        assertEquals(Set.of(Change.TRACKING), changes.get(2));
    }

    @Test
    void flatReloadRejectsReentryAndRemovalButAllowsDetachedReads() {
        var level = serverLevel(owner);
        var read = mock(Runnable.class);
        runtime.seal();
        runtime.loadFlat(read);
        verify(read).run();
        clearInvocations(read);
        Runnable reject = () -> assertThrows(IllegalStateException.class, () -> runtime.loadFlat(read));
        onInvalidate = reject;
        onFlush = reject;
        runtime.attach();
        runtime.serverTick(level, l -> reject.run());
        runtime.context().batch(reject);
        runtime.context().changed(Change.SAVE);
        assertEquals(List.of(Set.of(Change.SAVE)), changes);
        runtime.retire();
        reject.run();
        verify(read, never()).run();
    }

    @Test
    void failedReadWithdrawsCachedViewsUntilACompleteReadEvenIfInvalidationFails() {
        var level = serverLevel(owner);
        port = runtime.bindPort(null, side -> runtime.context()::canMutate);
        runtime.seal();
        runtime.attach();
        var view = runtime.port(port, Direction.UP);
        assertTrue(view.getAsBoolean());
        var failure = new IllegalArgumentException("read");
        var cleanup = new IllegalStateException("withdraw");
        onInvalidate = () -> {
            runtime.attach();
            assertFalse(view.getAsBoolean());
            throw cleanup;
        };
        assertSame(
                failure,
                assertThrows(
                        IllegalArgumentException.class,
                        () -> runtime.loadFlat(() -> {
                            assertFalse(view.getAsBoolean());
                            throw failure;
                        })));
        assertSame(cleanup, failure.getSuppressed()[0]);
        onInvalidate = () -> {};
        assertFalse(runtime.busy());
        runtime.attach();
        runtime.nativeTick(level, l -> fail());
        runtime.context().batch(() -> fail());
        assertNull(runtime.port(port, Direction.UP));
        assertFalse(view.getAsBoolean());
        runtime.loadFlat(() -> assertFalse(view.getAsBoolean()));
        assertTrue(view.getAsBoolean());
        assertTrue(invalidations.get(2).getAsBoolean());
    }

    @Test
    void failedInitialReadBlocksWorldlessAccessAndSurvivesSuspension() {
        runtime.seal();
        assertThrows(
                IllegalArgumentException.class,
                () -> runtime.loadFlat(() -> {
                    throw new IllegalArgumentException("read");
                }));
        assertTrue(runtime.inStateIo());
        serverLevel(owner);
        runtime.suspend();
        runtime.attach();
        assertFalse(runtime.context().canRead());
        runtime.loadFlat(() -> {});
        assertFalse(runtime.inStateIo());
        runtime.attach();
        assertTrue(runtime.context().canMutate());
    }

    @Test
    void replacingTheHostAfterAFailedReadPreventsRecoveryOnTheStaleHost() {
        var level = serverLevel(owner);
        runtime.seal();
        runtime.attach();
        assertThrows(
                IllegalArgumentException.class,
                () -> runtime.loadFlat(() -> {
                    throw new IllegalArgumentException("read");
                }));
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(null);
        assertThrows(IllegalStateException.class, () -> runtime.loadFlat(() -> fail()));
        assertTrue(runtime.context().removed());
    }

    @Test
    void aFailedReloadNotificationClosesPortsAndPreservesTheOriginalFailure() {
        serverLevel(owner);
        runtime.seal();
        runtime.attach();
        var failure = new IllegalStateException("listener");
        onInvalidate = () -> {
            if (runtime.context().canMutate()) throw failure;
        };
        assertSame(failure, assertThrows(IllegalStateException.class, () -> runtime.loadFlat(() -> {})));
        assertFalse(runtime.context().canRead());
        onInvalidate = () -> {};
        runtime.attach();
        assertTrue(runtime.context().canMutate());
    }

    @Test
    void changesCoalesceWithinOneStepOnlyAndErrorsDoNotLeaveTheRuntimeBusy() {
        ServerLevel level = serverLevel(owner);
        PartContext context = runtime.context();
        runtime.seal();
        runtime.attach();
        runtime.serverTick(level, current -> {
            assertSame(level, current);
            context.changed(Change.INVENTORY);
            context.changed(Change.INVENTORY);
            runtime.context().batch(() -> context.changed(Change.TRACKING));
            assertTrue(changes.isEmpty());
            assertThrows(IllegalStateException.class, () -> runtime.serverTick(level, l -> fail()));
        });
        assertEquals(List.of(Set.of(Change.SAVE, Change.INVENTORY, Change.TRACKING)), changes);
        assertThrows(UnsupportedOperationException.class, () -> changes.get(0).clear());
        context.changed(Change.TRACKING);
        assertEquals(Set.of(Change.TRACKING), changes.get(1));
        var failure = new IllegalArgumentException("step");
        var error = assertThrows(
                IllegalArgumentException.class,
                () -> runtime.serverTick(level, l -> {
                    context.changed(Change.SAVE);
                    throw failure;
                }));
        assertSame(failure, error);
        assertEquals(Set.of(Change.SAVE), changes.get(2));
        runtime.serverTick(level, l -> context.changed(Change.TRACKING));
        assertEquals(Set.of(Change.TRACKING), changes.get(3));
    }

    @Test
    void removalDuringStepClosesPreviouslyIssuedViewsAndSuppressesPendingNotifications() {
        ServerLevel level = serverLevel(owner);
        PartContext context = runtime.context();
        port = runtime.bindPort(null, side -> context::canMutate);
        runtime.seal();
        runtime.attach();
        BooleanSupplier view = runtime.port(port, Direction.UP);
        runtime.serverTick(level, current -> {
            context.changed(Change.INVENTORY);
            when(owner.isRemoved()).thenReturn(true);
            assertFalse(view.getAsBoolean());
            assertNull(runtime.port(port, Direction.UP));
        });
        assertTrue(changes.isEmpty());
    }
}
