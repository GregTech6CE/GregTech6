package gregtech.api.platform.machine;

import gregtech.api.addon.platform.internal.AddonPlatform;
import java.util.Objects;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.Nullable;

/** Writes direct fields in one state section. Keys are literal, and each write replaces that field. */
public final class StateWriter {
    private final CompoundTag tag;
    private final HolderLookup.@Nullable Provider lookup;

    StateWriter(CompoundTag tag, HolderLookup.@Nullable Provider lookup) {
        this.tag = Objects.requireNonNull(tag, "tag");
        this.lookup = lookup;
    }

    /** The host lookup inherited by child sections. May be absent on 1.20.1. */
    public HolderLookup.@Nullable Provider lookup() {
        return lookup;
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

    /**
     * Writes an independent, platform-specific snapshot, including native item data and the full
     * positive int count. An empty stack writes an explicit empty section. Requires the host's
     * registry lookup on 1.21.1.
     */
    public void putItem(String key, ItemStack stack) {
        Objects.requireNonNull(key, "key");
        tag.put(key, AddonPlatform.get().saveMachineItem(Objects.requireNonNull(stack, "stack"), lookup));
    }

    /**
     * Writes the exact registered name of a non-empty fluid. Never use this alone for a fluid
     * with attached data; the amount is a separate field. Rejects unregistered or empty fluids.
     */
    public void putFluidType(String key, Fluid fluid) {
        Objects.requireNonNull(fluid, "fluid");
        var id = BuiltInRegistries.FLUID.getKey(fluid);
        if (fluid == Fluids.EMPTY || id == null || BuiltInRegistries.FLUID.get(id) != fluid)
            throw new IllegalArgumentException("Unregistered or empty fluid for " + key);
        putString(key, id.toString());
    }

    /** Starts a fresh child section, replacing any previous contents under this key. */
    public StateWriter child(String key) {
        var child = new CompoundTag();
        tag.put(Objects.requireNonNull(key, "key"), child);
        return new StateWriter(child, lookup);
    }

    /**
     * Deep-copies one field under the same key without decoding it, regardless of NBT type.
     * Removes the target field if absent in the source.
     */
    public void copyFrom(String key, StateReader source) {
        source.copyFieldTo(key, tag);
    }
}
