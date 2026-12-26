package gregtech.api.platform.machine;

import java.util.Objects;
import net.minecraft.nbt.CompoundTag;

/** Writes direct fields in one state section. Keys are literal, and each write replaces that field. */
public final class StateWriter {
    private final CompoundTag tag;

    StateWriter(CompoundTag tag) {
        this.tag = Objects.requireNonNull(tag, "tag");
    }

    /** Writes an int. */
    public void putInt(String key, int value) {
        tag.putInt(Objects.requireNonNull(key, "key"), value);
    }

    /** Writes a long without narrowing. */
    public void putLong(String key, long value) {
        tag.putLong(Objects.requireNonNull(key, "key"), value);
    }

    /** Writes a byte encoded as 0 or 1. */
    public void putBoolean(String key, boolean value) {
        tag.putBoolean(Objects.requireNonNull(key, "key"), value);
    }

    /** Writes a string, including the empty string. */
    public void putString(String key, String value) {
        tag.putString(Objects.requireNonNull(key, "key"), Objects.requireNonNull(value, "value"));
    }

    /** Starts a fresh child section, replacing any previous contents under this key. */
    public StateWriter child(String key) {
        var child = new CompoundTag();
        tag.put(Objects.requireNonNull(key, "key"), child);
        return new StateWriter(child);
    }

    /**
     * Deep-copies one field under the same key without decoding it, regardless of NBT type.
     * Removes the target field if absent in the source.
     */
    public void copyFrom(String key, StateReader source) {
        source.copyFieldTo(key, tag);
    }
}
