package gregtech.content.worldgen;

import java.util.ArrayList;
import java.util.List;

/**
 * Vein-global deterministic surface indicator planner.
 * Plans a small fixed budget of striped ore markers over the vein's horizontal footprint using the GT6
 * {@code {TOP, TOP, BOTTOM, BETWEEN, SPREAD}} role pool and, for intrusive wall-rock veins, a small
 * set of plain wall-rock pebbles clipped strictly per chunk.
 */
public final class VeinIndicatorPlanner implements SurfaceIndicatorPlanner<VeinIndicatorPlanner.VeinMarker> {
    private static final WorldgenRandom.Domain MARKERS_DOMAIN = WorldgenRandom.domain("vein.markers");
    private static final WorldgenRandom.Domain HOST_PEBBLES_DOMAIN = WorldgenRandom.domain("vein.host_pebbles");
    private static final OreVeinLayout.Role[] ROLE_POOL = {
        OreVeinLayout.Role.TOP,
        OreVeinLayout.Role.TOP,
        OreVeinLayout.Role.BOTTOM,
        OreVeinLayout.Role.BETWEEN,
        OreVeinLayout.Role.SPREAD
    };

    public record VeinMarker(int x, int z, OreVeinLayout.Role role) implements Marker {}

    public record HostPebble(int x, int z, String hostRock) implements Marker {}

    private final OreVeinLayout.Body body;
    private final SurfaceIndicatorSettings settings;

    public VeinIndicatorPlanner(OreVeinLayout.Body body) {
        this(body, SurfaceIndicatorSettings.DEFAULTS);
    }

    public VeinIndicatorPlanner(OreVeinLayout.Body body, SurfaceIndicatorSettings settings) {
        this.body = body;
        this.settings = settings;
    }

    @Override
    public List<VeinMarker> plan() {
        if (settings.veinMaxMarkers() <= 0) return List.of();
        var scale = body.center().scale();
        int min;
        int max;
        switch (scale) {
            case SMALL -> {
                max = Math.max(1, settings.veinMaxMarkers() / 3);
                min = settings.veinMinMarkers() == 0 ? 0 : Math.min(max, Math.max(1, settings.veinMinMarkers() / 3));
            }
            case MEDIUM -> {
                min = settings.veinMinMarkers();
                max = settings.veinMaxMarkers();
            }
            case LARGE -> {
                min = settings.veinMinMarkers() + 2;
                max = settings.veinMaxMarkers() + 3;
            }
            default -> throw new AssertionError(scale);
        }
        var rng = MARKERS_DOMAIN.rng(body.center().seed());
        int count = min + rng.nextInt(max - min + 1);
        if (count <= 0) return List.of();
        int radius = body.radius();
        int cx = body.center().x();
        int cz = body.center().z();
        var markers = new ArrayList<VeinMarker>(count);
        for (int i = 0; i < count; i++) {
            int x = cx;
            int z = cz;
            for (int tries = 0; tries < 16; tries++) {
                int tx = cx + rng.nextInt(2 * radius + 1) - radius;
                int tz = cz + rng.nextInt(2 * radius + 1) - radius;
                if (body.column(tx, tz) != null) {
                    x = tx;
                    z = tz;
                    break;
                }
            }
            markers.add(new VeinMarker(x, z, ROLE_POOL[rng.nextInt(ROLE_POOL.length)]));
        }
        return List.copyOf(markers);
    }

    /** Plans deterministic plain wall-rock pebbles over an intrusive vein's footprint (1 for {@code SMALL}, 2..4 for {@code MEDIUM}, 3..5 for {@code LARGE}). */
    public List<HostPebble> planHostPebbles() {
        if (!body.isIntrusive()) return List.of();
        var rng = HOST_PEBBLES_DOMAIN.rng(body.center().seed());
        int count = switch (body.center().scale()) {
            case SMALL -> 1;
            case MEDIUM -> 2 + rng.nextInt(3);
            case LARGE -> 3 + rng.nextInt(3);
        };
        int span = Math.max(2, body.reach() * 2 / 3);
        int cx = body.center().x();
        int cz = body.center().z();
        String host = body.intrusionHost();
        var pebbles = new ArrayList<HostPebble>(count);
        for (int i = 0; i < count; i++) {
            int px = cx + rng.nextInt(2 * span + 1) - span;
            int pz = cz + rng.nextInt(2 * span + 1) - span;
            pebbles.add(new HostPebble(px, pz, host));
        }
        return List.copyOf(pebbles);
    }

    /** Places only plain wall-rock pebbles falling inside {@code (chunkX, chunkZ)}. */
    public int placeHostPebblesInChunk(int chunkX, int chunkZ, java.util.function.Predicate<HostPebble> placer) {
        int placed = 0;
        for (HostPebble pebble : planHostPebbles()) {
            if ((pebble.x() >> 4) == chunkX && (pebble.z() >> 4) == chunkZ && placer.test(pebble)) {
                placed++;
            }
        }
        return placed;
    }
}
