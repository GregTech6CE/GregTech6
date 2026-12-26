package gregtech.api.platform.machine;

import java.util.Objects;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/**
 * Reads direct fields in one state section. Keys are literal, not paths. Only missing fields use
 * defaults; a present value of the wrong NBT type throws {@link IllegalArgumentException} instead
 * of silently converting numbers or discarding data.
 */
public final class StateReader {
    private final CompoundTag tag;

    StateReader(CompoundTag tag) {
        this.tag = Objects.requireNonNull(tag, "tag");
    }

    /** Returns an independent deep snapshot of this section, including unrecognized fields. */
    public StateReader copy() {
        return new StateReader(tag.copy());
    }

    /** Returns an immutable snapshot of the direct field names in this section. */
    public Set<String> keys() {
        return Set.copyOf(tag.getAllKeys());
    }

    /** Tests presence regardless of field type. */
    public boolean contains(String key) {
        return tag.contains(Objects.requireNonNull(key, "key"));
    }

    /** Reads an int, or the supplied default if absent. */
    public int getInt(String key, int fallback) {
        return present(key, Tag.TAG_INT) ? tag.getInt(key) : fallback;
    }

    /**
     * Reads an int in the inclusive range. An invalid range, out-of-range default or
     * out-of-range stored value throws {@link IllegalArgumentException}.
     */
    public int boundedInt(String key, int min, int max, int fallback) {
        if (fallback < min || fallback > max)
            throw new IllegalArgumentException("Invalid default or range for " + key);
        int value = getInt(key, fallback);
        if (value < min || value > max)
            throw new IllegalArgumentException(key + " outside [" + min + ", " + max + "]: " + value);
        return value;
    }

    /** Reads a long, or the supplied default if absent. */
    public long getLong(String key, long fallback) {
        return present(key, Tag.TAG_LONG) ? tag.getLong(key) : fallback;
    }

    /** Reads a byte encoded as 0 or 1, rejects other values and uses the default only if absent. */
    public boolean getBoolean(String key, boolean fallback) {
        if (!present(key, Tag.TAG_BYTE)) return fallback;
        return switch (tag.getByte(key)) {
            case 0 -> false;
            case 1 -> true;
            default -> throw new IllegalArgumentException("Invalid boolean for " + key);
        };
    }

    /** Reads a string, or the supplied default if absent. */
    public String getString(String key, String fallback) {
        Objects.requireNonNull(fallback, "fallback");
        return present(key, Tag.TAG_STRING) ? tag.getString(key) : fallback;
    }

    /** Opens a nested section. An absent field yields an empty section without modifying the source. */
    public StateReader child(String key) {
        return new StateReader(present(key, Tag.TAG_COMPOUND) ? tag.getCompound(key) : new CompoundTag());
    }

    private boolean present(String key, int type) {
        Tag value = tag.get(Objects.requireNonNull(key, "key"));
        if (value == null) return false;
        if (value.getId() != type)
            throw new IllegalArgumentException(
                    "Wrong NBT type for " + key + ": expected " + type + ", got " + value.getId());
        return true;
    }

    void copyFieldTo(String key, CompoundTag target) {
        Tag value = tag.get(Objects.requireNonNull(key, "key"));
        if (value == null) target.remove(key);
        else target.put(key, value.copy());
    }
}
