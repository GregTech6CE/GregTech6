package gregtech.api.platform.machine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

class MachineStatesTest {
    @Test
    void keysAreLiteralAndSectionsAreIndependent() {
        var tag = new CompoundTag();
        var in = MachineStates.reader(tag);
        var out = MachineStates.writer(tag);
        assertTrue(in.child("missing").keys().isEmpty());
        assertFalse(in.contains("missing"));
        out.putInt("count", 7);
        var part = out.child("demo:a.b");
        part.putInt("count", 0);
        part.putLong("amount", 3_000_000_000L);
        part.putBoolean("visible", true);
        part.putString("name", "");

        var section = in.child("demo:a.b");
        assertEquals(7, in.getInt("count", -1));
        assertEquals(0, section.boundedInt("count", 0, 10, 1));
        assertEquals(3_000_000_000L, section.getLong("amount", 0));
        assertEquals(3_000_000_000L, section.boundedLong("amount", 0, Long.MAX_VALUE, 0));
        assertEquals(Long.MIN_VALUE, section.boundedLong("absent", Long.MIN_VALUE, 0, Long.MIN_VALUE));
        assertTrue(section.getBoolean("visible", false));
        assertEquals("", section.getString("name", "fallback"));
        assertEquals(10, section.boundedInt("missing", 0, 10, 10));

        out.child("demo:a.b").putInt("count", 2);
        assertEquals(Set.of("count"), in.child("demo:a.b").keys());
        assertEquals(Set.of("count", "demo:a.b"), in.keys());
    }

    @Test
    void malformedValuesAreNotMistakenForMissingFieldsOrNarrowed() {
        var tag = new CompoundTag();
        tag.putLong("amount", 3_000_000_000L);
        tag.putInt("count", 11);
        tag.putByte("flag", (byte) 2);
        var in = MachineStates.reader(tag);
        assertThrows(IllegalArgumentException.class, () -> in.getInt("amount", 0));
        assertThrows(IllegalArgumentException.class, () -> in.getLong("count", 0L));
        assertThrows(IllegalArgumentException.class, () -> in.boundedLong("amount", 0, Integer.MAX_VALUE, 0));
        assertThrows(IllegalArgumentException.class, () -> in.boundedLong("absent", 0, Long.MAX_VALUE, -1));
        assertThrows(IllegalArgumentException.class, () -> in.getItem("amount"));
        assertThrows(IllegalArgumentException.class, () -> in.getFluidType("count"));
        assertThrows(IllegalArgumentException.class, () -> in.getBoolean("flag", false));
        assertThrows(IllegalArgumentException.class, () -> in.getString("count", ""));
        assertThrows(IllegalArgumentException.class, () -> in.child("count"));
        assertThrows(IllegalArgumentException.class, () -> in.boundedInt("count", 0, 10, 0));
        assertThrows(IllegalArgumentException.class, () -> in.boundedInt("absent", 0, 10, -1));
        assertThrows(IllegalArgumentException.class, () -> in.boundedInt("absent", 2, 1, 1));
    }

    @Test
    void snapshotsAndOpaqueFieldCopiesDoNotShareMutableData() {
        var source = new CompoundTag();
        source.putIntArray("unknown", new int[] {1, 2});
        var in = MachineStates.reader(source);
        var snapshot = in.copy();
        var target = new CompoundTag();
        var out = MachineStates.writer(target);
        out.copyFrom("unknown", in);
        source.getIntArray("unknown")[0] = 3;
        assertArrayEquals(new int[] {1, 2}, target.getIntArray("unknown"));
        target.getIntArray("unknown")[1] = 4;
        out.copyFrom("unknown", snapshot);
        assertArrayEquals(new int[] {1, 2}, target.getIntArray("unknown"));
        source.remove("unknown");
        out.copyFrom("unknown", in);
        assertFalse(target.contains("unknown"));
    }
}
