package gregtech.content.blockentity.inventory;

import gregtech.content.registry.GTStorageContainers;
import gregtech.content.world.GarbageData;
import net.minecraft.core.BlockPos;

/** Exercise the dump's ticker and drain methods without touching overworld SavedData. */
public final class IsolatedGarbageDump extends EnderGarbageDumpBlockEntity {
    private final GarbageData pool = new GarbageData();

    public IsolatedGarbageDump(BlockPos pos) {
        super(pos, GTStorageContainers.ENDER_GARBAGE_DUMP.get().defaultBlockState());
    }

    @Override
    public GarbageData garbage() {
        return pool;
    }
}
