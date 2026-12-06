package gregtech.content.worldgen;

import java.util.List;
import java.util.function.Predicate;

/**
 * Chunk-order-independent surface indicator planner for multi-chunk deposits.
 * Implementations compute deterministic global candidates from deposit state;
 * {@link #placeInChunk} enforces chunk-local clipping without neighbor reads.
 */
public interface SurfaceIndicatorPlanner<M extends SurfaceIndicatorPlanner.Marker> {
    interface Marker {
        int x();

        int z();
    }

    /** Deterministic global markers for one deposit, independent of chunk generation order. */
    List<M> plan();

    /** Attempts placement only for markers whose block coordinates fall inside {@code (chunkX, chunkZ)}. */
    default int placeInChunk(int chunkX, int chunkZ, Predicate<M> placer) {
        int placed = 0;
        for (M marker : plan()) {
            if ((marker.x() >> 4) == chunkX && (marker.z() >> 4) == chunkZ && placer.test(marker)) {
                placed++;
            }
        }
        return placed;
    }
}
