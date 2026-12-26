package gregtech.api.platform.machine;

import net.minecraft.nbt.CompoundTag;

/** Adapts the host's NBT to scoped machine state. Neither factory copies the supplied compound. */
public final class MachineStates {
    private MachineStates() {}

    /** Opens a read-only view of the supplied compound. Use {@link StateReader#copy()} for a snapshot. */
    public static StateReader reader(CompoundTag tag) {
        return new StateReader(tag);
    }

    /** Opens a writer that changes the supplied compound in place, leaving unrelated fields intact. */
    public static StateWriter writer(CompoundTag tag) {
        return new StateWriter(tag);
    }
}
