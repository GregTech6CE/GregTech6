package gregtech.content.worldgen;

import java.util.ArrayList;
import java.util.List;

/** Three-ring chunk-clipped surface indicator planner for bedrock ore deposits. */
public final class BedrockIndicatorPlanner implements SurfaceIndicatorPlanner<BedrockIndicatorPlanner.BedrockMarker> {

    public record BedrockMarker(int x, int z, boolean preferFlower) implements Marker {}

    private final int centerX;
    private final int centerZ;
    private final long seed;
    private final SurfaceIndicatorSettings settings;

    public BedrockIndicatorPlanner(int originChunkX, int originChunkZ, long seed) {
        this(originChunkX, originChunkZ, seed, SurfaceIndicatorSettings.DEFAULTS);
    }

    public BedrockIndicatorPlanner(int originChunkX, int originChunkZ, long seed, SurfaceIndicatorSettings settings) {
        this.centerX = (originChunkX << 4) + 8;
        this.centerZ = (originChunkZ << 4) + 8;
        this.seed = seed;
        this.settings = settings;
    }

    @Override
    public List<BedrockMarker> plan() {
        int density = settings.effectiveBedrockDensity();
        if (density <= 0) return List.of();
        var rng = WorldgenRandom.of(seed);
        var markers = new ArrayList<BedrockMarker>();
        for (int radius = 4; radius <= 16; radius *= 2) {
            int attempts = SurfaceIndicatorSettings.scaleCount(radius, density, rng);
            for (int i = 0; i < attempts; i++) {
                int x = centerX + rng.nextInt(2 * radius) - radius;
                int z = centerZ + rng.nextInt(2 * radius) - radius;
                boolean preferFlower = rng.nextInt(100) < settings.bedrockFlowerChancePercent();
                markers.add(new BedrockMarker(x, z, preferFlower));
            }
        }
        return List.copyOf(markers);
    }
}
