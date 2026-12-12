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

    private static int baseMarkerBudget(OreVeinLayout.Scale scale, java.util.SplittableRandom rng) {
        return switch (scale) {
            case SMALL -> 1;
            case MEDIUM -> 2 + rng.nextInt(2);
            case LARGE -> 3 + rng.nextInt(3);
        };
    }

    @Override
    public List<VeinMarker> plan() {
        int density = settings.effectiveVeinDensity();
        if (density <= 0) return List.of();
        var rng = MARKERS_DOMAIN.rng(body.center().seed());
        int base = baseMarkerBudget(body.center().scale(), rng);
        int count = SurfaceIndicatorSettings.scaleCount(base, density, rng);
        return sampleMarkers(count, rng);
    }

    private List<VeinMarker> sampleMarkers(int count, java.util.SplittableRandom rng) {
        if (count <= 0) return List.of();
        int radius = body.radius();
        int cx = body.center().x();
        int cz = body.center().z();
        var markers = new ArrayList<VeinMarker>(count);
        for (int i = 0; i < count; i++) {
            int x = cx;
            int z = cz;
            if (body.isLayer()) {
                int[] pos = body.layerRibbon().sampleColumn(rng, 1.0, 1.0);
                x = pos[0];
                z = pos[1];
            } else {
                for (int tries = 0; tries < 16; tries++) {
                    int tx = cx + rng.nextInt(2 * radius + 1) - radius;
                    int tz = cz + rng.nextInt(2 * radius + 1) - radius;
                    if (body.column(tx, tz) != null) {
                        x = tx;
                        z = tz;
                        break;
                    }
                }
            }
            markers.add(new VeinMarker(x, z, ROLE_POOL[rng.nextInt(ROLE_POOL.length)]));
        }
        return List.copyOf(markers);
    }

    /** Plans at most 1 deterministic plain wall-rock pebble over an intrusive vein's rotated host stratum at 100% layer density. */
    public List<HostPebble> planHostPebbles() {
        if (!body.isIntrusive()) return List.of();
        int density = settings.effectiveLayerDensity();
        if (density <= 0) return List.of();
        var rng = HOST_PEBBLES_DOMAIN.rng(body.center().seed());
        int count = SurfaceIndicatorSettings.scaleCount(1, density, rng);
        if (count <= 0) return List.of();
        String host = body.intrusionHost();
        var ribbon = body.hostRibbon();
        var pebbles = new ArrayList<HostPebble>(count);
        for (int i = 0; i < count; i++) {
            int[] pos = ribbon.sampleColumn(rng, 0.85, 0.85);
            pebbles.add(new HostPebble(pos[0], pos[1], host));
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
