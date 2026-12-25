package gregtech.bridge.stack;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

/** Thin {@link SavedData} adapter absorbing the 1.20.1 / 1.21.1 {@code save} signature split. */
public abstract class GTSavedData extends SavedData {
//? if >=1.21.1 {
    /*@Override
    public final CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        return saveData(tag, lookup);
    }
*///?} else {
    @Override
    public final CompoundTag save(CompoundTag tag) {
        return saveData(tag, null);
    }
//?}

    protected abstract CompoundTag saveData(CompoundTag tag, @Nullable HolderLookup.Provider lookup);
}
