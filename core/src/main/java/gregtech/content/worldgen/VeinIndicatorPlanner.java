package gregtech.content.worldgen;

import java.util.ArrayList;
import java.util.List;

/**
 * Vein-global deterministic surface indicator planner.
 * Plans a small fixed budget of markers over the vein's horizontal footprint using the GT6
 * {@code {TOP, TOP, BOTTOM, BETWEEN, SPREAD}} role pool and clips placement strictly per chunk.
 */
public final class VeinIndicatorPlanner implements SurfaceIndicatorPlanner<VeinIndicatorPlanner.VeinMarker> {
    private static final WorldgenRandom.Domain MARKERS_DOMAIN = WorldgenRandom.domain("vein.markers");
    private static final OreVeinLayout.Role[] ROLE_POOL = {
        OreVeinLayout.Role.TOP,
        OreVeinLayout.Role.TOP,
        OreVeinLayout.Role.BOTTOM,
        OreVeinLayout.Role.BETWEEN,
        OreVeinLayout.Role.SPREAD
    };

    public record VeinMarker(int x, int z, OreVeinLayout.Role role) implements Marker {}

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
        int min = settings.veinMinMarkers();
        int max = settings.veinMaxMarkers();
        if (max <= 0) return List.of();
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
}
