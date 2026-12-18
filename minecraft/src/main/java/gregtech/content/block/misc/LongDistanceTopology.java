package gregtech.content.block.misc;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;

/** Routing changes only; active-state animation must not invalidate a cached connection. */
public final class LongDistanceTopology {
    private static final java.util.Map<Level, Long> VERSIONS = new java.util.WeakHashMap<>();

    private LongDistanceTopology() {}

    static long version(Level level) {
        return VERSIONS.getOrDefault(level, 0L);
    }

    static void changed(Level level) {
        if (!level.isClientSide) VERSIONS.put(level, version(level) + 1);
    }

    /** Notification only: no route scan, chunk access or endpoint iteration in the event. */
    public static void chunkLoaded(LevelAccessor levelAccessor) {
        if (levelAccessor instanceof ServerLevel level) changed(level);
    }
}
