package gregtech.api.platform.machine;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import org.jspecify.annotations.Nullable;

/** Adapts the host's NBT to scoped machine state. Neither factory copies the supplied compound. */
public final class MachineStates {
    private MachineStates() {}

    /** Opens a read-only view of the supplied compound. Use {@link StateReader#copy()} for a snapshot. */
    public static StateReader reader(CompoundTag tag) {
        return reader(tag, null);
    }

    /** Opens a scoped reader with the host's registry lookup. Required for item I/O on 1.21.1. */
    public static StateReader reader(CompoundTag tag, HolderLookup.@Nullable Provider lookup) {
        return new StateReader(tag, lookup);
    }

    /** Opens a writer that changes the supplied compound in place, leaving unrelated fields intact. */
    public static StateWriter writer(CompoundTag tag) {
        return writer(tag, null);
    }

    /** Opens a scoped writer with the host's registry lookup. Required for item I/O on 1.21.1. */
    public static StateWriter writer(CompoundTag tag, HolderLookup.@Nullable Provider lookup) {
        return new StateWriter(tag, lookup);
    }
}
