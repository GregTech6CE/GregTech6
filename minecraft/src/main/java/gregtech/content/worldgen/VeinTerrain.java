package gregtech.content.worldgen;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import gregtech.content.worldgen.OreVeinLayout.Body;
import gregtech.content.worldgen.OreVeinLayout.Center;
import gregtech.content.worldgen.OreVeinLayout.HostMatch;
import gregtech.content.worldgen.OreVeinLayout.RegionalPlan;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;

/** Fits planned veins and rock pockets against base terrain rock intervals. */
final class VeinTerrain {
    private record Region(RegionalPlan plan, HeightRange heights, OreVeinSettings settings, int x, int z) {}

    private record ColumnKey(HeightRange heights, long packedXZ, boolean naturalIntrusionOnly) {}

    // Cached values hold only plans, rock intervals and coordinates. Worlds own their noise and generator.
    private static final Cache<ServerLevel, Cache<Region, VeinTerrain>> REGIONS =
            CacheBuilder.newBuilder().weakKeys().build();
    private static final Cache<ServerLevel, Cache<ColumnKey, List<HeightRange>>> COLUMNS =
            CacheBuilder.newBuilder().weakKeys().build();

    private final Region region;
    private final List<Center> centers;
    private final Map<Center, Body> bodies = new HashMap<>();

    private VeinTerrain(Region region, ServerLevel level) {
        this.region = region;
        centers = region.plan().centers(level.getSeed(), region.x(), region.z());
    }

    /** Fits an independent stratified vein center in-place against solid rock bands (Overworld, Nether, End). */
    static Body fitStratified(
            WorldGenLevel level,
            ChunkGenerator generator,
            Center center,
            HeightRange terrain,
            OreVeinSettings settings) {
        String dimension = level.getLevel().dimension().location().toString();
        boolean layer = center.vein().isLayer();
        String host = !layer && settings.hostMatchingEnabled() ? OreVeinLayout.chooseHostRock(center) : null;
        int halo = host != null ? settings.intrusionHaloThickness() : 0;
        HostMatch match = halo > 0 ? HostMatch.INTRUSION : HostMatch.UNRESTRICTED;
        boolean naturalOnly = layer || halo > 0;
        var bands = columnRockBands(level, generator, terrain, center.x(), center.z(), naturalOnly);
        if (bands.isEmpty()) return null;
        int surfaceY = bands.get(bands.size() - 1).max();

        var layerSpec = layer ? settings.layerSpec(dimension, center.vein().name()) : null;
        var range = center.vein().heights(dimension, settings).intersect(terrain);
        Body body = center.fit(center.x(), center.z(), range, bands, surfaceY, false, match, host, halo, layerSpec);
        if (body != null) return body;

        var reserve = GTOreVeins.reserveHeights(dimension, center.vein(), terrain);
        if (reserve.isEmpty()) return null;
        return center.fit(center.x(), center.z(), reserve.get(), bands, surfaceY, true, match, host, halo, layerSpec);
    }

    /** Highest natural rock Y in {@code (x, z)} within {@code terrain}, or {@link Integer#MIN_VALUE} when void. */
    static int surfaceRockY(WorldGenLevel level, ChunkGenerator generator, int x, int z, HeightRange terrain) {
        var bands = columnRockBands(level, generator, terrain, x, z, true);
        return bands.isEmpty() ? Integer.MIN_VALUE : bands.get(bands.size() - 1).max();
    }

    static VeinTerrain region(
            WorldGenLevel level, RegionalPlan plan, HeightRange bounds, OreVeinSettings settings, int x, int z) {
        var cache = REGIONS.asMap()
                .computeIfAbsent(
                        level.getLevel(),
                        ignored -> CacheBuilder.newBuilder().maximumSize(64).build());
        return cache.asMap()
                .computeIfAbsent(
                        new Region(plan, bounds, settings, x, z), key -> new VeinTerrain(key, level.getLevel()));
    }

    List<Center> centers() {
        return centers;
    }

    synchronized Body body(WorldGenLevel level, ChunkGenerator generator, Center center) {
        if (bodies.containsKey(center)) return bodies.get(center);
        String dimension = level.getLevel().dimension().location().toString();
        var range = center.vein().heights(dimension).intersect(region.heights());
        Body body;
        if (center.guaranteed()) {
            body = fitRegional(level, generator, center, range, false);
            if (body == null) {
                var reserve = GTOreVeins.reserveHeights(dimension, center.vein(), region.heights());
                if (reserve.isPresent()) body = fitRegional(level, generator, center, reserve.get(), true);
            }
        } else {
            var bands = columnRockBands(level, generator, region.heights(), center.x(), center.z(), false);
            body = bands.isEmpty() ? null : center.fit(center.x(), center.z(), range, bands, false);
        }
        bodies.put(center, body);
        return body;
    }

    private Body fitRegional(
            WorldGenLevel level, ChunkGenerator generator, Center center, HeightRange range, boolean reserve) {
        if (range.isEmpty()) return null;
        int side = region.plan().cells() * OreVeinLayout.CELL_SIZE;
        int minX = region.x() * side;
        int minZ = region.z() * side;
        int endX = minX + side;
        int endZ = minZ + side;

        boolean thinBand = range.max() - range.min() < 2;
        Body fallbackThin = null;
        Body candidate = fitColumn(level, generator, center, center.x(), center.z(), range, reserve);
        if (candidate != null) {
            if (thinBand || candidate.halfHeight() > 0) return candidate;
            fallbackThin = candidate;
        }

        int spacing = OreVeinDeclaration.END.equals(
                        level.getLevel().dimension().location().toString())
                ? 16
                : OreVeinLayout.CELL_SIZE / 2;
        int firstX = Math.floorDiv(center.x() - minX, spacing) * spacing + minX + spacing / 2;
        int firstZ = Math.floorDiv(center.z() - minZ, spacing) * spacing + minZ + spacing / 2;
        int rings = Math.max(endX - minX, endZ - minZ) / spacing;
        for (var offset : BlockPos.spiralAround(BlockPos.ZERO, rings, Direction.EAST, Direction.SOUTH)) {
            int x = firstX + offset.getX() * spacing;
            int z = firstZ + offset.getZ() * spacing;
            if (x < minX || x >= endX || z < minZ || z >= endZ || (x == center.x() && z == center.z())) continue;
            candidate = fitColumn(level, generator, center, x, z, range, reserve);
            if (candidate == null) continue;
            if (thinBand || candidate.halfHeight() > 0) return candidate;
            if (fallbackThin == null) fallbackThin = candidate;
        }
        return fallbackThin;
    }

    private Body fitColumn(
            WorldGenLevel level,
            ChunkGenerator generator,
            Center center,
            int x,
            int z,
            HeightRange range,
            boolean reserve) {
        var bands = columnRockBands(level, generator, region.heights(), x, z, false);
        if (bands.isEmpty()) return null;
        int surface = bands.get(bands.size() - 1).max();
        return center.fit(x, z, range, bands, surface, reserve, HostMatch.UNRESTRICTED, null, 0);
    }

    private static List<HeightRange> columnRockBands(
            WorldGenLevel level,
            ChunkGenerator generator,
            HeightRange heights,
            int x,
            int z,
            boolean naturalIntrusionOnly) {
        var cache = COLUMNS.asMap()
                .computeIfAbsent(
                        level.getLevel(),
                        ignored -> CacheBuilder.newBuilder().maximumSize(2048).build());
        return cache.asMap()
                .computeIfAbsent(
                        new ColumnKey(heights, ChunkPos.asLong(x, z), naturalIntrusionOnly),
                        ignored -> sampleColumn(level, generator, heights, x, z, naturalIntrusionOnly));
    }

    private static List<HeightRange> sampleColumn(
            WorldGenLevel level,
            ChunkGenerator generator,
            HeightRange heights,
            int x,
            int z,
            boolean naturalIntrusionOnly) {
        var column = generator.getBaseColumn(
                x, z, level, level.getLevel().getChunkSource().randomState());
        var bands = new ArrayList<HeightRange>();
        int start = heights.min();
        int top = heights.max();
        for (int y = start; y <= top; y++) {
            var block = column.getBlock(y);
            boolean hostable = naturalIntrusionOnly
                    ? GTOreBlockResolver.isNaturalIntrusionTarget(block)
                    : GTOreBlockResolver.oreHost(block) != null;
            if (hostable) continue;
            if (start < y) bands.add(new HeightRange(start, y - 1));
            start = y + 1;
        }
        if (start <= top) bands.add(new HeightRange(start, top));
        return List.copyOf(bands);
    }
}
