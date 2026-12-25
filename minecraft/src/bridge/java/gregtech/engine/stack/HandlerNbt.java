package gregtech.engine.stack;

import gregtech.engine.inventory.GTItemStackHandler;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** {@link GTItemStackHandler} NBT helpers across the two nodes; 1.20.1 ignores the lookup. */
public final class HandlerNbt {
    private HandlerNbt() {}

    public static CompoundTag save(GTItemStackHandler handler, @Nullable HolderLookup.Provider lookup) {
        return handler.saveNbt(lookup);
    }

    public static void load(GTItemStackHandler handler, CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
        handler.loadNbt(tag, lookup);
    }

    /** Saves the handler under {@code key}, patching {@code Size} to the live slot count. */
    public static void save(
            CompoundTag parent, String key, GTItemStackHandler handler, @Nullable HolderLookup.Provider lookup) {
        CompoundTag tag = save(handler, lookup);
        tag.putInt("Size", handler.getSlots());
        parent.put(key, tag);
    }

    /** Loads the handler from {@code key} when present, patching {@code Size} to the live slot count. */
    public static void load(
            CompoundTag parent, String key, GTItemStackHandler handler, @Nullable HolderLookup.Provider lookup) {
        if (!parent.contains(key, Tag.TAG_COMPOUND)) return;
        CompoundTag tag = parent.getCompound(key).copy();
        tag.putInt("Size", handler.getSlots());
        load(handler, tag, lookup);
    }
}
