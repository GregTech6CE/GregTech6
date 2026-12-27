package gregtech.engine.machine.runtime;

import static gregtech.api.platform.machine.MachineStates.reader;
import static gregtech.api.platform.machine.MachineStates.writer;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import gregtech.api.platform.machine.Change;
import gregtech.api.platform.machine.DetachReason;
import gregtech.api.platform.machine.MachineEffects;
import gregtech.api.platform.machine.MachineParts;
import gregtech.api.platform.machine.MachineRuntime;
import gregtech.api.platform.machine.PartContext;
import gregtech.api.platform.machine.PartKey;
import gregtech.api.platform.machine.PortKey;
import gregtech.api.platform.machine.StateReader;
import gregtech.api.platform.machine.StateWriter;
import gregtech.api.platform.machine.StoredPart;
import gregtech.api.platform.machine.TrackedPart;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.common.util.flag.FeatureFlagLoader;
*///?} else {
import net.minecraftforge.network.NetworkHooks;
//?}

class MachineRuntimeTest {
    private record Probe(PartContext context) implements TrackedPart {
        @Override
        public void writeTracking(StateWriter out) {
            out.putInt("value", 1);
        }

        @Override
        public void readTracking(StateReader in) {
            assertEquals(1, in.getInt("value", 0));
        }
    }

    private static final PartKey<Probe> FEED = new PartKey<>("demo:feed", Probe.class);
    private static final PartKey<Probe> WATER = new PartKey<>("demo:water", Probe.class);
    private static final PortKey<BooleanSupplier> PORT = new PortKey<>("demo:feed", BooleanSupplier.class);

    private final BlockEntity owner = mock(BlockEntity.class);
    private final List<Set<Change>> changes = new ArrayList<>();
    private final List<BooleanSupplier> invalidations = new ArrayList<>();
    private Runnable onFlush = () -> {};
    private Runnable onInvalidate = () -> {};
    private int reloads;
    private final MachineRuntime runtime = new DefaultMachineRuntime(owner, new MachineEffects() {
        @Override
        public void flushChanges(Set<Change> batch) {
            changes.add(batch);
            onFlush.run();
        }

        @Override
        public void invalidatePorts() {
            invalidations.add(runtime.port(PORT, Direction.UP));
            onInvalidate.run();
        }

        @Override
        public void afterReload() {
            reloads++;
        }
    });
    private final MachineParts parts = runtime.parts();

    @BeforeAll
    static void bootstrapRegistries() {
        // ServerLevel's static weather providers initialize the vanilla registries.
        SharedConstants.tryDetectVersion();
//? if >=1.21.1 {
        /*try (var ignored = mockStatic(FeatureFlagLoader.class)) {
            Bootstrap.bootStrap();
        }
*///?} else {
        try (var ignored = mockStatic(NetworkHooks.class)) {
            Bootstrap.bootStrap();
        }
//?}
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
    void namedSectionsAreLocalAndFrozenWithoutAWorld() {
        Probe feed = parts.add(FEED, Probe::new);
        Probe water = parts.add(WATER, Probe::new);
        assertSame(owner, water.context().owner());
        assertNotSame(feed, water);
        assertFalse(feed.context().canMutate());
        runtime.seal();
        var tag = new CompoundTag();
        runtime.writeTracking(writer(tag));
        assertEquals(Set.of(FEED.id(), WATER.id()), tag.getCompound("gt.tracking").getAllKeys());
        runtime.readTracking(reader(tag));
        assertThrows(IllegalStateException.class, () -> parts.add(new PartKey<>("demo:new", Probe.class), Probe::new));
        assertThrows(IllegalStateException.class, () -> parts.expose(PORT, face -> null));
        MachineParts other = new DefaultMachineRuntime(mock(BlockEntity.class), mock(MachineEffects.class)).parts();
        assertNotSame(feed, other.add(FEED, Probe::new));
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void rejectsRecursiveAssemblyAndInvalidResultsWithoutInstallingAnything() {
        assertThrows(IllegalStateException.class, () -> parts.add(FEED, null));
        assertThrows(IllegalStateException.class, () -> parts.add(FEED, c -> {
            runtime.seal();
            return new Probe(c);
        }));
        var plain = new PartKey<>("demo:plain", Object.class);
        assertThrows(IllegalStateException.class, () -> parts.add(plain, c -> new Object()));
        assertThrows(IllegalStateException.class, () -> parts.add(FEED, c -> parts.add(WATER, Probe::new)));
        assertThrows(IllegalStateException.class, () -> parts.add(FEED, c -> {
            parts.expose(PORT, face -> null);
            return new Probe(c);
        }));
        assertThrows(IllegalStateException.class, () -> parts.add(FEED, c -> null));
        assertThrows(IllegalStateException.class, () -> parts.add((PartKey) FEED, c -> "not a probe"));
        var failure = new IllegalArgumentException("factory");
        var error = assertThrows(IllegalStateException.class, () -> parts.add(FEED, c -> {
            throw failure;
        }));
        assertSame(failure, error.getCause());
        assertTrue(error.getMessage().contains(FEED.id()));
        assertNotSame(parts.add(FEED, Probe::new), parts.add(WATER, Probe::new));
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void reusedPartsAndInvalidPortsAreDiagnosedBeforeUse() {
        serverLevel(owner);
        Probe first = parts.add(FEED, Probe::new);
        assertThrows(IllegalStateException.class, () -> parts.add(WATER, context -> first));
        var error = assertThrows(IllegalStateException.class, () -> parts.expose(PORT, null));
        assertTrue(error.getMessage().contains(PORT.id()));
        assertTrue(error.getMessage().contains("[assembly]"));
        var bad = new PortKey<>("demo:bad", BooleanSupplier.class);
        parts.expose((PortKey) bad, side -> "not a view");
        runtime.seal();
        runtime.attach();
        var wrong = assertThrows(IllegalStateException.class, () -> runtime.port(bad, null));
        assertTrue(wrong.getMessage().contains(bad.id()));
        assertTrue(wrong.getMessage().contains(BooleanSupplier.class.getName()));
        assertTrue(wrong.getMessage().contains(String.class.getName()));
    }

    @Test
    void duplicateIdsAndConflictingTypesNeverReplaceOrSilentlyHideTheOriginal() {
        Probe first = parts.add(FEED, Probe::new);
        assertThrows(IllegalStateException.class, () -> parts.add(FEED, c -> fail()));
        var conflict = new PartKey<>(FEED.id(), Object.class);
        assertThrows(IllegalStateException.class, () -> parts.add(conflict, Probe::new));
        var level = serverLevel(owner);
        parts.expose(PORT, side -> side == null ? null : first.context()::canMutate);
        assertThrows(IllegalStateException.class, () -> parts.expose(PORT, side -> null));
        runtime.seal();
        runtime.attach();
        assertTrue(runtime.port(PORT, Direction.UP).getAsBoolean());
        assertNull(runtime.port(PORT, null));
        clearInvocations(level);
        assertNull(runtime.port(new PortKey<>("demo:missing", Object.class), Direction.UP));
        verifyNoInteractions(level);
        var wrongPort = new PortKey<>(PORT.id(), Object.class);
        assertThrows(IllegalStateException.class, () -> runtime.port(wrongPort, Direction.UP));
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
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(owner).thenThrow(failure).thenReturn(owner);
        assertSame(failure, assertThrows(IllegalStateException.class, runtime::attach));
        assertFalse(runtime.context().canRead());
        runtime.attach();
        assertTrue(runtime.context().canRead());
    }

    @Test
    void removalDuringInitialPublicationCannotResurrectTheHost() {
        serverLevel(owner);
        onInvalidate = () -> runtime.detach(DetachReason.REMOVE);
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
            runtime.detach(DetachReason.REMOVE);
            throw failure;
        };
        assertSame(failure, assertThrows(IllegalArgumentException.class, () -> runtime.detach(DetachReason.UNLOAD)));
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
            assertThrows(IllegalStateException.class, () -> runtime.load(reader(new CompoundTag())));
            runtime.detach(DetachReason.UNLOAD);
            runtime.attach();
            assertFalse(runtime.context().canMutate());
        };
        runtime.load(reader(new CompoundTag()));
        assertEquals(0, reloads);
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
        parts.expose(PORT, side -> route.get());
        runtime.seal();
        assertNull(runtime.port(PORT, Direction.UP));
        runtime.attach();
        runtime.attach();
        assertSame(view, runtime.port(PORT, Direction.UP));
        assertTrue(view.getAsBoolean());
        assertEquals(List.of(view), invalidations);
        runtime.serverTick(level, l -> {
            route.set(context::canMutate);
            context.invalidatePorts();
            assertEquals(List.of(view, route.get()), invalidations);
        });
        runtime.detach(DetachReason.UNLOAD);
        runtime.detach(DetachReason.UNLOAD);
        assertFalse(view.getAsBoolean());
        assertEquals(3, invalidations.size());
        assertNull(invalidations.get(2));
        runtime.attach();
        assertTrue(view.getAsBoolean());
        runtime.detach(DetachReason.REMOVE);
        runtime.attach();
        assertFalse(view.getAsBoolean());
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
        assertThrows(IllegalStateException.class, () -> runtime.detach(DetachReason.UNLOAD));
        assertThrows(IllegalStateException.class, () -> runtime.load(reader(new CompoundTag())));
        assertThrows(IllegalStateException.class, () -> runtime.save(writer(new CompoundTag())));
        assertThrows(IllegalStateException.class, () -> runtime.writeTracking(writer(new CompoundTag())));
        assertFalse(context.canMutate());
        when(level.getServer().isSameThread()).thenReturn(true);
        when(level.hasChunkAt(BlockPos.ZERO)).thenReturn(false);
        clearInvocations(level);
        runtime.serverTick(level, l -> fail());
        assertFalse(context.canMutate());
        verify(level, never()).getBlockEntity(BlockPos.ZERO);
        when(level.hasChunkAt(BlockPos.ZERO)).thenReturn(true);
        BlockEntity replacement = mock(BlockEntity.class);
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(replacement);
        runtime.serverTick(level, l -> fail());
        assertThrows(IllegalStateException.class, () -> runtime.load(reader(new CompoundTag())));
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
            runtime.detach(DetachReason.UNLOAD);
            runtime.attach();
            context.batch(() -> fail());
        });
        assertEquals(1, changes.size());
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
        verify(level).getBlockEntity(BlockPos.ZERO);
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
            runtime.writeTracking(writer(new CompoundTag()));
            if (changes.size() == 1) context.batch(() -> context.changed(Change.TRACKING));
            else throw notification;
        };
        var failure = assertThrows(IllegalArgumentException.class, () -> context.batch(() -> {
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
    void explicitEmptyRootStillRejectsUnknownStateAndKeepsLiveDefaults() {
        runtime.seal();
        var tag = new CompoundTag();
        runtime.save(writer(tag));
        var root = tag.getCompound("gt.machine");
        assertEquals(1, root.getInt("version"));
        assertTrue(root.contains("parts") && root.getCompound("parts").isEmpty());
        root.putInt("version", 2);
        runtime.load(reader(tag));
        assertTrue(runtime.isQuarantined());
        var saved = new CompoundTag();
        runtime.save(writer(saved));
        assertEquals(tag, saved);

        var active = new DefaultMachineRuntime(owner, mock(MachineEffects.class));
        serverLevel(owner);
        active.seal();
        active.attach();
        active.load(reader(tag));
        assertFalse(active.isQuarantined());
        assertTrue(active.context().canMutate());
    }

    @Test
    void stateCallbacksCannotMutateOrRecursivelyObservePartialSnapshots() {
        class StateProbe implements StoredPart, TrackedPart {
            @Override
            public void save(StateWriter out) {
                assertFalse(runtime.context().canMutate());
                assertThrows(IllegalStateException.class, () -> runtime.writeTracking(out));
            }

            @Override
            public void load(StateReader in) {
                assertThrows(IllegalStateException.class, () -> runtime.readTracking(in));
            }

            @Override
            public void writeTracking(StateWriter out) {
                runtime.context().changed(Change.TRACKING);
                assertThrows(IllegalStateException.class, () -> runtime.save(out));
            }

            @Override
            public void readTracking(StateReader in) {
                assertThrows(IllegalStateException.class, () -> runtime.load(in));
            }
        }
        parts.add(new PartKey<>("demo:state", StateProbe.class), context -> new StateProbe());
        runtime.seal();
        CompoundTag tag = new CompoundTag();
        runtime.load(reader(tag));
        serverLevel(owner);
        runtime.attach();
        runtime.save(writer(tag));
        runtime.writeTracking(writer(tag));
        assertTrue(changes.isEmpty());
        assertTrue(runtime.context().canMutate());
        runtime.detach(DetachReason.UNLOAD);
        when(owner.getLevel()).thenReturn(null);
        runtime.readTracking(reader(tag));
        runtime.save(writer(tag));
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
        var error = assertThrows(IllegalArgumentException.class, () -> runtime.serverTick(level, l -> {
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
        parts.expose(PORT, side -> context::canMutate);
        runtime.seal();
        runtime.attach();
        BooleanSupplier view = runtime.port(PORT, Direction.UP);
        runtime.serverTick(level, current -> {
            context.changed(Change.INVENTORY);
            when(owner.isRemoved()).thenReturn(true);
            assertFalse(view.getAsBoolean());
            assertNull(runtime.port(PORT, Direction.UP));
        });
        assertTrue(changes.isEmpty());
    }
}
