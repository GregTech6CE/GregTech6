package gregtech.api.platform.machine;

import gregtech.api.addon.platform.internal.AddonPlatform;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.Nullable;

/**
 * Reads direct fields in one state section. Keys are literal, not paths. Only missing fields use
 * defaults; a present value of the wrong NBT type throws {@link IllegalArgumentException} instead
 * of silently converting numbers or discarding data.
 */
public final class StateReader {
    private final CompoundTag tag;
    private final HolderLookup.@Nullable Provider lookup;

    StateReader(CompoundTag tag, HolderLookup.@Nullable Provider lookup) {
        this.tag = Objects.requireNonNull(tag, "tag");
        this.lookup = lookup;
    }

    /** The host's registry lookup, also used for child sections and copies. May be absent on 1.20.1. */
    public HolderLookup.@Nullable Provider lookup() {
        return lookup;
    }

    /** Returns an independent deep snapshot of this section, including unrecognized fields. */
    public StateReader copy() {
        return new StateReader(tag.copy(), lookup);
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

    /** As {@link #boundedInt}, without narrowing a long value or either inclusive bound. */
    public long boundedLong(String key, long min, long max, long fallback) {
        if (fallback < min || fallback > max)
            throw new IllegalArgumentException("Invalid default or range for " + key);
        long value = getLong(key, fallback);
        if (value < min || value > max)
            throw new IllegalArgumentException(key + " outside [" + min + ", " + max + "]: " + value);
        return value;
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

    /**
     * Reads a fresh item stack, or {@link ItemStack#EMPTY} for a missing or explicitly empty field.
     * Unresolvable or lossy native data is rejected, not treated as empty. Supply the host lookup
     * on 1.21.1, including when reloading a live machine with item storage.
     */
    public ItemStack getItem(String key) {
        if (!present(key, Tag.TAG_COMPOUND)) return ItemStack.EMPTY;
        return AddonPlatform.get().readMachineItem(tag.getCompound(key), lookup);
    }

    /**
     * Reads a plain fluid's exact registry identity, or {@link Fluids#EMPTY} only for a missing field.
     * Unknown, non-canonical or empty IDs throw {@link IllegalArgumentException}. No amount or metadata
     * is implied by this field.
     */
    public Fluid getFluidType(String key) {
        if (!present(key, Tag.TAG_STRING)) return Fluids.EMPTY;
        String name = tag.getString(key);
        ResourceLocation id = ResourceLocation.tryParse(name);
        if (id != null && id.toString().equals(name)) {
            Fluid fluid = BuiltInRegistries.FLUID.get(id);
            if (fluid != null && fluid != Fluids.EMPTY && id.equals(BuiltInRegistries.FLUID.getKey(fluid)))
                return fluid;
        }
        throw new IllegalArgumentException("Invalid fluid for " + key + ": " + name);
    }

    /** Opens a nested section. An absent field yields an empty section without modifying the source. */
    public StateReader child(String key) {
        return new StateReader(present(key, Tag.TAG_COMPOUND) ? tag.getCompound(key) : new CompoundTag(), lookup);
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
