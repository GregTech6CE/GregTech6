package gregtech.engine.machine.runtime;

import static gregtech.api.platform.machine.MachineStates.reader;
import static gregtech.api.platform.machine.MachineStates.writer;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import gregtech.api.platform.machine.Change;
import gregtech.api.platform.machine.DetachReason;
import gregtech.api.platform.machine.MachineEffects;
import gregtech.api.platform.machine.MachineMigration;
import gregtech.api.platform.machine.MachineRuntime.LoadResult;
import gregtech.api.platform.machine.MachineRuntime.ReloadNotificationException;
import gregtech.api.platform.machine.PartContext;
import gregtech.api.platform.machine.PartKey;
import gregtech.api.platform.machine.StateReader;
import gregtech.api.platform.machine.StateWriter;
import gregtech.api.platform.machine.StoredPart;
import gregtech.api.platform.machine.TrackedPart;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MachineRuntimeStateTest {
    private static final PartKey<Probe> FIRST = new PartKey<>("demo:first", Probe.class);
    private static final PartKey<Probe> SECOND = new PartKey<>("demo:second", Probe.class);

    private final BlockEntity owner = mock(BlockEntity.class, withSettings().extraInterfaces(StoredPart.class));
    private final StoredPart body = (StoredPart) owner;
    private final MachineEffects effects = mock(MachineEffects.class);
    private final DefaultMachineRuntime runtime = new DefaultMachineRuntime(owner, effects);
    private final Probe first = runtime.parts().add(FIRST, Probe::new);
    private final Probe second = runtime.parts().add(SECOND, Probe::new);

    @BeforeAll
    static void bootstrapRegistries() {
        MachineRuntimeTest.bootstrapRegistries();
    }

    @BeforeEach
    void configureBody() {
        when(body.storageVersion()).thenReturn(1);
    }

    @Test
    void bodyCannotAlsoBeAStoredPartUnderAnotherName() {
        var key = new PartKey<>("demo:body", BlockEntity.class);
        assertThrows(IllegalStateException.class, () -> runtime.parts().add(key, PartContext::owner));
    }

    private static final class Probe implements StoredPart, TrackedPart {
        private final PartContext context;
        int value, display;

        Probe(PartContext context) {
            this.context = context;
        }

        @Override
        public void save(StateWriter out) {
            out.putInt("value", value);
        }

        @Override
        public void load(StateReader in) {
            assertFalse(context.canMutate());
            context.changed(Change.INVENTORY);
            value = in.boundedInt("value", 0, 100, 0);
        }

        @Override
        public void writeTracking(StateWriter out) {
            out.putInt("display", display);
        }

        @Override
        public void readTracking(StateReader in) {
            display = in.getInt("display", display);
        }
    }

    private CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        runtime.save(writer(tag));
        return tag;
    }

    @Test
    void scopedSnapshotsRestoreTheSameInstancesAndLoadTheBodyLast() {
        assertThrows(IllegalStateException.class, this::save);
        runtime.seal();
        first.value = 1;
        second.value = 2;
        doAnswer(call -> {
                    call.<StateWriter>getArgument(0).putInt("value", first.value + second.value);
                    return null;
                })
                .when(body)
                .save(any(StateWriter.class));
        doAnswer(call -> {
                    assertEquals(
                            first.value + second.value,
                            call.<StateReader>getArgument(0).getInt("value", 0));
                    return null;
                })
                .when(body)
                .load(any(StateReader.class));
        CompoundTag tag = save();
        assertEquals(Set.of("gt.machine"), tag.getAllKeys());
        assertEquals(
                Set.of(FIRST.id(), SECOND.id()),
                reader(tag).child("gt.machine").child("parts").keys());
        first.value = second.value = 8;
        runtime.load(reader(tag));
        assertEquals(1, first.value);
        assertEquals(2, second.value);
        runtime.load(reader(new CompoundTag()));
        assertEquals(0, first.value);
        assertEquals(0, second.value);
    }

    @Test
    void failedLiveReloadRollsBackEarlierPartsWithoutPublishingIntermediateState() {
        MachineRuntimeTest.serverLevel(owner);
        runtime.seal();
        runtime.attach();
        clearInvocations(effects);
        first.value = 7;
        second.value = 8;
        CompoundTag invalid = save();
        var parts = invalid.getCompound("gt.machine").getCompound("parts");
        parts.getCompound(FIRST.id()).getCompound("data").putInt("value", 3);
        parts.getCompound(SECOND.id()).getCompound("data").putInt("value", -1);
        assertEquals(LoadResult.REJECTED, runtime.loadWithResult(reader(invalid)));
        assertFalse(runtime.isQuarantined());
        assertTrue(runtime.context().canMutate());
        assertEquals(7, first.value);
        assertEquals(8, second.value);
        parts.getCompound(SECOND.id()).getCompound("data").putInt("value", 4);
        assertEquals(LoadResult.APPLIED, runtime.loadWithResult(reader(invalid)));
        assertEquals(3, first.value);
        assertEquals(4, second.value);
        verify(effects).invalidatePorts();
        verify(effects).afterReload();
        verifyNoMoreInteractions(effects);
    }

    @Test
    void failedPublicationClosesAccessWithoutUndoingAlreadyVisibleState() {
        MachineRuntimeTest.serverLevel(owner);
        runtime.seal();
        runtime.attach();
        first.value = 17;
        var snapshot = save();
        first.value = 9;
        var failure = new IllegalArgumentException("listener");
        var cleanup = new IllegalStateException("withdraw");
        doThrow(failure, cleanup).doNothing().when(effects).invalidatePorts();

        var error = assertThrows(ReloadNotificationException.class, () -> runtime.load(reader(snapshot)));
        assertSame(failure, error.getCause());
        assertSame(cleanup, failure.getSuppressed()[0]);
        assertFalse(runtime.context().canRead());
        assertFalse(runtime.isQuarantined());
        assertEquals(17, first.value);
        assertEquals(snapshot, save());
        verify(effects, never()).afterReload();

        runtime.attach();
        assertTrue(runtime.context().canMutate());
        verify(effects, never()).afterReload();
        doThrow(failure).when(effects).afterReload();
        assertThrows(ReloadNotificationException.class, () -> runtime.loadWithResult(reader(snapshot)));
        assertFalse(runtime.context().canRead());
        doNothing().when(effects).afterReload();
        runtime.attach();
        assertEquals(LoadResult.APPLIED, runtime.loadWithResult(reader(snapshot)));
    }

    @Test
    void flatReloadRejectsReentryAndRemovalButAllowsDetachedReads() {
        var level = MachineRuntimeTest.serverLevel(owner);
        var read = mock(Runnable.class);
        runtime.seal();
        runtime.loadFlat(read);
        verify(read).run();
        clearInvocations(read);
        Runnable reject = () -> assertThrows(IllegalStateException.class, () -> runtime.loadFlat(read));
        doAnswer(call -> {
                    reject.run();
                    return null;
                })
                .when(effects)
                .invalidatePorts();
        doAnswer(call -> {
                    reject.run();
                    return null;
                })
                .when(effects)
                .flushChanges(any());
        runtime.attach();
        runtime.serverTick(level, l -> reject.run());
        runtime.context().batch(reject);
        runtime.context().changed(Change.SAVE);
        verify(effects).flushChanges(any());
        runtime.detach(DetachReason.REMOVE);
        reject.run();
        verify(read, never()).run();
    }

    @Test
    void storageSchemaIsValidatedOnceAtSeal() {
        when(body.storageVersion()).thenAnswer(call -> {
            assertThrows(IllegalStateException.class, runtime::seal);
            return 0;
        });
        var failure = assertThrows(IllegalStateException.class, runtime::seal);
        assertTrue(failure.getMessage().contains("body"));
        assertThrows(IllegalStateException.class, runtime::attach);
        assertThrows(IllegalStateException.class, this::save);
    }

    @Test
    void sealingRejectsGapsUnresolvedDestinationsAndRenamingAnotherStoredPart() {
        for (var invalid : List.of(
                new MachineMigration(2, Map.of("demo:old", FIRST.id())),
                new MachineMigration(1, Map.of("demo:old", "demo:unknown")),
                new MachineMigration(1, Map.of(SECOND.id(), FIRST.id())))) {
            var candidate = new DefaultMachineRuntime(owner, effects);
            candidate.parts().add(FIRST, Probe::new);
            candidate.parts().add(SECOND, Probe::new);
            assertThrows(IllegalStateException.class, () -> candidate.seal(List.of(invalid)));
            assertThrows(IllegalStateException.class, candidate::attach);
        }
    }

    @Test
    void conflictingKeysQuarantineTheUnmodifiedTreeAndLaterBadVersionsLeaveRecoveryIntact() {
        MachineRuntimeTest.serverLevel(owner);
        runtime.seal(List.of(new MachineMigration(1, Map.of("demo:old", FIRST.id()))));
        first.value = 13;
        var tag = save();
        var root = tag.getCompound("gt.machine");
        root.putInt("version", 1);
        var parts = root.getCompound("parts");
        parts.put("demo:old", parts.getCompound(FIRST.id()).copy());
        first.value = 7;
        var conflict = tag.copy();
        runtime.load(reader(tag));
        assertTrue(runtime.isQuarantined());
        assertEquals(7, first.value);
        assertEquals(conflict, save());
        verify(body, never()).load(any(StateReader.class));

        parts.remove(FIRST.id());
        runtime.load(reader(tag));
        runtime.attach();
        assertTrue(runtime.context().canMutate());
        assertEquals(13, first.value);
        var current = save();
        assertEquals(2, current.getCompound("gt.machine").getInt("version"));
        assertFalse(current.getCompound("gt.machine").getCompound("parts").contains("demo:old"));
        clearInvocations(effects, body);
        root.putInt("version", 2);
        runtime.load(reader(tag));
        var future = current.copy();
        future.getCompound("gt.machine").putInt("version", 3);
        runtime.load(reader(future));
        assertEquals(current, save());
        verify(body, never()).load(any(StateReader.class));
        verifyNoMoreInteractions(effects);
    }

    @Test
    void rootAndSectionMigrationsRunBeforeAnyLoadAndInheritTheRegistryLookup() {
        var steps = new ArrayList<Integer>();
        var lookup = mock(HolderLookup.Provider.class);
        class Counter implements StoredPart {
            int current;

            @Override
            public int storageVersion() {
                return 3;
            }

            @Override
            public void migrate(int fromVersion, StateReader oldData, StateWriter nextData) {
                assertSame(lookup, oldData.lookup());
                assertSame(lookup, nextData.lookup());
                assertEquals(42, first.value);
                steps.add(fromVersion);
                if (fromVersion == 1) nextData.putInt("count", oldData.getInt("legacy", 0));
                else nextData.putLong("count", oldData.getInt("count", 0));
            }

            @Override
            public void save(StateWriter out) {
                out.putLong("count", current);
            }

            @Override
            public void load(StateReader in) {
                current = (int) in.boundedLong("count", 0, 100, 0);
            }
        }
        var counter = runtime.parts().add(new PartKey<>("demo:counter", Counter.class), c -> new Counter());
        var history = new ArrayList<>(List.of(
                new MachineMigration(1, Map.of("demo:legacy", "demo:count")),
                new MachineMigration(2, Map.of("demo:count", "demo:counter"))));
        runtime.seal(history);
        history.clear();
        runtime.seal();
        var tag = save();
        var root = tag.getCompound("gt.machine");
        var parts = root.getCompound("parts");
        assertEquals(3, root.getInt("version"));
        root.putInt("version", 1);
        var old = parts.getCompound("demo:counter");
        parts.remove("demo:counter");
        parts.put("demo:legacy", old);
        old.putInt("version", 1);
        old.put("data", new CompoundTag());
        old.getCompound("data").putInt("legacy", 17);
        first.value = 42;
        var original = tag.copy();
        runtime.load(reader(tag, lookup));
        assertEquals(List.of(1, 2), steps);
        assertEquals(17, counter.current);
        assertEquals(0, first.value);
        assertEquals(original, tag);
        var latest = save().getCompound("gt.machine");
        assertEquals(3, latest.getInt("version"));
        var upgraded = reader(latest).child("parts").child("demo:counter");
        assertEquals(3, upgraded.getInt("version", -1));
        assertEquals(17L, upgraded.child("data").getLong("count", -1));
        root.putInt("version", 2);
        parts.remove("demo:legacy");
        parts.put("demo:count", latest.getCompound("parts").getCompound("demo:counter"));
        counter.current = 0;
        runtime.load(reader(tag, lookup));
        assertEquals(17, counter.current);
        parts.remove("demo:count");
        runtime.load(reader(tag, lookup));
        assertEquals(0, counter.current);
        runtime.load(reader(new CompoundTag(), lookup));
        assertEquals(0, counter.current);
        assertEquals(List.of(1, 2), steps);
    }

    @Test
    void rejectsBadSchemasAndFailedMigrationsBeforeMutatingLiveState() {
        MachineRuntimeTest.serverLevel(owner);
        when(body.storageVersion()).thenReturn(2);
        runtime.seal();
        runtime.attach();
        var tag = save();
        var root = tag.getCompound("gt.machine");
        assertEquals(2, root.getInt("bodyVersion"));
        first.value = 11;
        clearInvocations(effects);
        root.remove("bodyVersion");
        doThrow(new IllegalArgumentException("incompatible")).when(body).migrate(anyInt(), any(), any());
        runtime.load(reader(tag));
        verify(body).migrate(anyInt(), any(), any());
        root.putInt("bodyVersion", 2);
        root.putInt("unknown", 1);
        runtime.load(reader(tag));
        root.remove("unknown");
        root.getCompound("parts").getCompound(SECOND.id()).remove("version");
        runtime.load(reader(tag));
        assertFalse(runtime.isQuarantined());
        assertEquals(11, first.value);
        verify(body, never()).load(any(StateReader.class));
        verifyNoMoreInteractions(effects);
    }

    @Test
    void failedRollbackQuarantinesTheLastGoodSnapshotAndClosesAccess() {
        MachineRuntimeTest.serverLevel(owner);
        runtime.seal();
        runtime.attach();
        first.value = 15;
        var valid = save();
        var incoming = valid.copy();
        incoming.getCompound("gt.machine")
                .getCompound("parts")
                .getCompound(FIRST.id())
                .getCompound("data")
                .putInt("value", 42);
        doThrow(new IllegalArgumentException("invalid combination")).when(body).load(any(StateReader.class));
        assertEquals(LoadResult.QUARANTINED, runtime.loadWithResult(reader(incoming)));
        assertTrue(runtime.isQuarantined());
        assertFalse(runtime.context().canMutate());
        assertEquals(valid, save());
        verify(effects, never()).afterReload();
    }

    @Test
    void lateWriterFailureDoesNotReplaceAnExistingSnapshot() {
        runtime.seal();
        var target = save();
        var original = target.copy();
        first.value = 22;
        doThrow(new IllegalArgumentException("broken codec")).when(body).save(any(StateWriter.class));
        assertThrows(IllegalArgumentException.class, () -> runtime.save(writer(target)));
        assertEquals(original, target);
    }

    @Test
    void unreadableInitialStateIsPreservedUntilExplicitRecovery() {
        MachineRuntimeTest.serverLevel(owner);
        runtime.seal();
        CompoundTag valid = save();
        CompoundTag future = valid.copy();
        future.getCompound("gt.machine")
                .getCompound("parts")
                .getCompound(FIRST.id())
                .putInt("version", 2);
        CompoundTag original = future.copy();
        runtime.load(reader(future));
        future.putString("gt.machine", "broken");
        runtime.load(reader(future));
        runtime.load(reader(new CompoundTag()));
        runtime.attach();
        assertTrue(runtime.isQuarantined());
        assertFalse(runtime.context().canMutate());
        assertEquals(original, save());
        runtime.load(reader(valid));
        runtime.attach();
        assertFalse(runtime.isQuarantined());
        assertTrue(runtime.context().canMutate());
    }

    @Test
    void evenAHostWithoutAnySectionsMarksAnEmptyUpdate() {
        var empty = new DefaultMachineRuntime(mock(BlockEntity.class), effects);
        empty.seal();
        var update = new CompoundTag();
        empty.writeTracking(writer(update));
        assertEquals(Set.of("gt.tracking"), update.getAllKeys());
        assertThrows(IllegalArgumentException.class, () -> empty.loadWithResult(reader(update)));
        assertEquals(LoadResult.APPLIED, empty.loadWithResult(reader(new CompoundTag())));
    }

    @Test
    void trackingOnlyPayloadIsNeverTreatedAsAnEmptyFullSnapshot() {
        MachineRuntimeTest.serverLevel(owner);
        runtime.seal();
        runtime.attach();
        first.value = 9;
        clearInvocations(effects);
        var update = new CompoundTag();
        runtime.writeTracking(writer(update));
        assertThrows(IllegalArgumentException.class, () -> runtime.load(reader(update)));
        assertEquals(9, first.value);
        assertTrue(runtime.context().canMutate());
        verifyNoMoreInteractions(effects);
    }

    @Test
    void trackingDoesNotLeakStorageOrClearOmittedSections() {
        runtime.seal();
        first.display = 2;
        second.display = 3;
        CompoundTag tag = new CompoundTag();
        runtime.writeTracking(writer(tag));
        assertEquals(Set.of("gt.tracking"), tag.getAllKeys());
        assertEquals(
                Set.of("display"),
                reader(tag).child("gt.tracking").child(FIRST.id()).keys());
        tag.getCompound("gt.tracking").remove(SECOND.id());
        first.value = 9;
        first.display = second.display = 0;
        runtime.readTracking(reader(tag));
        assertEquals(2, first.display);
        assertEquals(0, second.display);
        assertEquals(9, first.value);
        MachineRuntimeTest.serverLevel(owner);
        assertThrows(IllegalStateException.class, () -> runtime.readTracking(reader(tag)));
    }
}
