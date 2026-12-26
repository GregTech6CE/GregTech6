package gregtech.engine.machine.runtime;

import static gregtech.api.platform.machine.MachineStates.reader;
import static gregtech.api.platform.machine.MachineStates.writer;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.withSettings;

import gregtech.api.platform.machine.Change;
import gregtech.api.platform.machine.MachineEffects;
import gregtech.api.platform.machine.PartContext;
import gregtech.api.platform.machine.PartKey;
import gregtech.api.platform.machine.StateReader;
import gregtech.api.platform.machine.StateWriter;
import gregtech.api.platform.machine.StoredPart;
import gregtech.api.platform.machine.TrackedPart;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class MachineRuntimeStateTest {
    private static final PartKey<Probe> FIRST = new PartKey<>("demo:first", Probe.class);
    private static final PartKey<Probe> SECOND = new PartKey<>("demo:second", Probe.class);

    private final BlockEntity owner = mock(BlockEntity.class, withSettings().extraInterfaces(StoredPart.class));
    private final MachineEffects effects = mock(MachineEffects.class);
    private final DefaultMachineRuntime runtime = new DefaultMachineRuntime(owner, effects);
    private final Probe first = runtime.parts().add(FIRST, Probe::new);
    private final Probe second = runtime.parts().add(SECOND, Probe::new);

    @BeforeAll
    static void bootstrapRegistries() {
        MachineRuntimeTest.bootstrapRegistries();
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
        StoredPart body = (StoredPart) owner;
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
        assertSame(first, runtime.parts().require(FIRST));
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
        runtime.load(reader(invalid));
        assertFalse(runtime.isQuarantined());
        assertTrue(runtime.context().canMutate());
        assertEquals(7, first.value);
        assertEquals(8, second.value);
        parts.getCompound(SECOND.id()).getCompound("data").putInt("value", 4);
        runtime.load(reader(invalid));
        assertEquals(3, first.value);
        assertEquals(4, second.value);
        verify(effects).invalidatePorts();
        verifyNoMoreInteractions(effects);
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
