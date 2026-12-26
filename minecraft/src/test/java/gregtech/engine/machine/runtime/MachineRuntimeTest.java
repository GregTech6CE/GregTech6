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
import static org.mockito.Mockito.when;

import gregtech.api.platform.machine.Change;
import gregtech.api.platform.machine.DetachReason;
import gregtech.api.platform.machine.LinkedPart;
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
    private record Probe(PartContext context) {}

    private static final PartKey<Probe> FEED = new PartKey<>("demo:feed", Probe.class);
    private static final PartKey<Probe> WATER = new PartKey<>("demo:water", Probe.class);
    private static final PortKey<BooleanSupplier> PORT = new PortKey<>("demo:feed", BooleanSupplier.class);

    private final BlockEntity owner = mock(BlockEntity.class);
    private final List<Set<Change>> changes = new ArrayList<>();
    private final List<BooleanSupplier> invalidations = new ArrayList<>();
    private final List<String> links = new ArrayList<>();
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
    void namedInstancesAndDependenciesAreLocalAndFrozenWithoutAWorld() {
        Probe feed = parts.add(FEED, Probe::new);
        Probe water = parts.add(WATER, context -> {
            assertSame(feed, parts.require(FEED));
            return new Probe(context);
        });
        assertSame(owner, water.context().owner());
        assertNotSame(feed, water);
        assertFalse(feed.context().canMutate());
        runtime.seal();
        assertSame(water, parts.find(new PartKey<>(WATER.id(), Probe.class)).orElseThrow());
        assertThrows(IllegalStateException.class, () -> parts.add(new PartKey<>("demo:new", Probe.class), Probe::new));
        assertThrows(IllegalStateException.class, () -> parts.expose(PORT, face -> null));
        MachineParts other = new DefaultMachineRuntime(mock(BlockEntity.class), mock(MachineEffects.class)).parts();
        assertTrue(other.find(FEED).isEmpty());
        assertNotSame(feed, other.add(FEED, Probe::new));
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void rejectsForwardReferencesRecursiveAssemblyAndInvalidResultsWithoutInstallingAnything() {
        assertThrows(IllegalStateException.class, () -> parts.add(FEED, null));
        assertThrows(IllegalStateException.class, () -> parts.add(FEED, c -> {
            runtime.seal();
            return new Probe(c);
        }));
        assertThrows(IllegalStateException.class, () -> parts.add(FEED, c -> parts.require(WATER)));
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
        assertTrue(parts.find(FEED).isEmpty());
        assertTrue(parts.find(WATER).isEmpty());
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void reusedOwnersAndPartsAndInvalidPortsAreDiagnosedBeforeUse() {
        serverLevel(owner);
        Probe first = parts.add(FEED, Probe::new);
        assertThrows(IllegalStateException.class, () -> parts.add(WATER, context -> first));
        var body = new PartKey<>("demo:body", BlockEntity.class);
        assertThrows(IllegalStateException.class, () -> parts.add(body, PartContext::owner));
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
        assertThrows(IllegalStateException.class, () -> parts.add(conflict, c -> new Object()));
        assertThrows(IllegalStateException.class, () -> parts.find(conflict));
        assertSame(first, parts.require(FEED));
        serverLevel(owner);
        parts.expose(PORT, side -> side == null ? null : first.context()::canMutate);
        assertThrows(IllegalStateException.class, () -> parts.expose(PORT, side -> null));
        runtime.seal();
        runtime.attach();
        assertTrue(runtime.port(PORT, Direction.UP).getAsBoolean());
        assertNull(runtime.port(PORT, null));
        assertNull(runtime.port(new PortKey<>("demo:missing", Object.class), Direction.UP));
        var wrongPort = new PortKey<>(PORT.id(), Object.class);
        assertThrows(IllegalStateException.class, () -> runtime.port(wrongPort, Direction.UP));
    }

    private void link(String name, Runnable onAttach) {
        parts.add(new PartKey<>("demo:" + name, LinkedPart.class), context -> new LinkedPart() {
            @Override
            public void attach() {
                assertFalse(context.canMutate());
                links.add("+" + name);
                onAttach.run();
            }

            @Override
            public void detach(DetachReason reason) {
                assertFalse(context.canMutate());
                assertNull(runtime.port(PORT, Direction.UP));
                links.add(name + ":" + reason);
            }
        });
    }

    @Test
    void attachFailureUnwindsOnlySuccessfulLinksInReverseOrder() {
        serverLevel(owner);
        var failure = new IllegalArgumentException("subscribe");
        link("z", () -> {});
        link("a", () -> {});
        link("broken", () -> {
            throw failure;
        });
        link("later", () -> fail());
        runtime.seal();
        var error = assertThrows(IllegalStateException.class, runtime::attach);
        assertTrue(error.getMessage().contains("demo:broken"));
        assertSame(failure, error.getCause());
        assertEquals(List.of("+z", "+a", "+broken", "a:UNLOAD", "z:UNLOAD"), links);
    }

    @Test
    void removalInsideAttachUnwindsTheCurrentLinkAndCannotResurrectTheHost() {
        serverLevel(owner);
        link("first", () -> {});
        link("removing", () -> runtime.detach(DetachReason.REMOVE));
        link("later", () -> fail());
        runtime.seal();
        runtime.attach();
        runtime.attach();
        assertEquals(List.of("+first", "+removing", "removing:REMOVE", "first:REMOVE"), links);
        assertFalse(runtime.context().canMutate());
        assertTrue(invalidations.isEmpty());
    }

    @Test
    void invalidationFailureStillCleansUpAllLinksAndPreservesRemovalAndSuppressedErrors() {
        serverLevel(owner);
        link("first", () -> {});
        var error = new IllegalStateException("unsubscribe");
        parts.add(new PartKey<>("demo:broken", LinkedPart.class), context -> new LinkedPart() {
            @Override
            public void attach() {}

            @Override
            public void detach(DetachReason reason) {
                runtime.detach(DetachReason.REMOVE);
                throw error;
            }
        });
        runtime.seal();
        runtime.attach();
        var failure = new IllegalArgumentException("invalidate");
        onInvalidate = () -> {
            throw failure;
        };
        assertSame(failure, assertThrows(IllegalArgumentException.class, () -> runtime.detach(DetachReason.UNLOAD)));
        assertSame(error, failure.getSuppressed()[0].getCause());
        runtime.attach();
        assertFalse(runtime.context().canMutate());
        assertEquals(List.of("+first", "first:REMOVE"), links);
    }

    @Test
    void unloadingInReloadInvalidationCannotReopenOrNotifyWithinTheSameCallback() {
        serverLevel(owner);
        link("a", () -> {});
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
        assertEquals(List.of("+a", "a:UNLOAD"), links);
        onInvalidate = () -> {};
        runtime.attach();
        assertTrue(runtime.context().canMutate());
    }

    @Test
    void cachedViewAndReentrantInvalidationObserveTheCurrentLifecycle() {
        ServerLevel level = serverLevel(owner);
        PartContext context = parts.add(FEED, Probe::new).context();
        BooleanSupplier view = context::canMutate;
        var route = new AtomicReference<>(view);
        parts.expose(PORT, side -> route.get());
        link("a", () -> assertNull(runtime.port(PORT, Direction.UP)));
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
        assertEquals(List.of("+a", "a:UNLOAD", "+a", "a:REMOVE"), links);
    }

    @Test
    void staleWrongWorldAndOffThreadCallsNeverRunOrLoadChunks() {
        ServerLevel level = serverLevel(owner);
        PartContext context = parts.add(FEED, Probe::new).context();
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
    void changesDuringFlushGoInTheNextBatchAndDoNotMaskTheOperationFailure() {
        serverLevel(owner);
        runtime.seal();
        runtime.attach();
        var context = runtime.context();
        var operation = new IllegalArgumentException("operation");
        var notification = new IllegalStateException("notify");
        onFlush = () -> {
            runtime.writeTracking(writer(new CompoundTag()));
            if (changes.size() == 1) context.batch(() -> context.changed(Change.SIGNAL));
            else throw notification;
        };
        var failure = assertThrows(IllegalArgumentException.class, () -> context.batch(() -> {
            context.changed(Change.SAVE);
            throw operation;
        }));
        assertSame(operation, failure);
        assertSame(notification, failure.getSuppressed()[0]);
        assertEquals(List.of(Set.of(Change.SAVE), Set.of(Change.SIGNAL)), changes);
        onFlush = () -> {};
        context.changed(Change.MENU);
        assertEquals(Set.of(Change.MENU), changes.get(2));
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
        PartContext context = parts.add(FEED, Probe::new).context();
        runtime.seal();
        runtime.attach();
        runtime.serverTick(level, current -> {
            assertSame(level, current);
            context.changed(Change.INVENTORY);
            context.changed(Change.INVENTORY);
            runtime.context().batch(() -> context.changed(Change.MENU));
            assertTrue(changes.isEmpty());
            assertThrows(IllegalStateException.class, () -> runtime.serverTick(level, l -> fail()));
        });
        assertEquals(List.of(Set.of(Change.SAVE, Change.INVENTORY, Change.MENU)), changes);
        assertThrows(UnsupportedOperationException.class, () -> changes.get(0).clear());
        context.changed(Change.SIGNAL);
        assertEquals(Set.of(Change.SIGNAL), changes.get(1));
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
        PartContext context = parts.add(FEED, Probe::new).context();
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
