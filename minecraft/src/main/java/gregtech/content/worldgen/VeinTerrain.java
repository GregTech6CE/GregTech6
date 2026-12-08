package gregtech.content.worldgen;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import gregtech.content.worldgen.OreVeinLayout.Body;
import gregtech.content.worldgen.OreVeinLayout.Center;
import gregtech.content.worldgen.OreVeinLayout.HostMatch;
import gregtech.content.worldgen.OreVeinLayout.RegionalPlan;
import gregtech.content.worldgen.StoneLayerField.Province;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;

/** Fits each planned vein to host rock in its assigned region, preferring exact rock then geological province. */
final class VeinTerrain {
    private record Region(RegionalPlan plan, HeightRange heights, OreVeinSettings settings, int x, int z) {}

    private record ColumnData(List<HeightRange> rockBands, int[] layers, Province[] provinces) {
        int surfaceY() {
            return rockBands.get(rockBands.size() - 1).max();
        }
    }

    // The cached values contain only plans, rock intervals and coordinates. Worlds own their noise and generator.
    private static final Cache<ServerLevel, Cache<Region, VeinTerrain>> LEVELS =
            CacheBuilder.newBuilder().weakKeys().build();

    private final Region region;
    private final StoneLayerField strata;
    private final List<Center> centers;
    private final Map<Center, Body> bodies = new HashMap<>();
    private final Map<Long, ColumnData> columns = new HashMap<>();

    private VeinTerrain(Region region, ServerLevel level) {
        this.region = region;
        centers = region.plan().centers(level.getSeed(), region.x(), region.z(), region.settings());
        var active = OreGenerationSummary.ordinarySources(
                level.dimension().location().toString(),
                level,
                level.getChunkSource().getGenerator());
        strata = active != null && active.strata() ? new StoneLayerField(level.getSeed()) : null;
    }

    static VeinTerrain region(
            WorldGenLevel level, RegionalPlan plan, HeightRange bounds, OreVeinSettings settings, int x, int z) {
        var cache = LEVELS.asMap()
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
            body = fit(level, generator, center, range, false);
            if (body == null) {
                var reserve = GTOreVeins.reserveHeights(dimension, center.vein().name(), region.heights());
                if (reserve.isPresent()) body = fit(level, generator, center, reserve.get(), true);
            }
        } else {
            body = fitBonus(level, generator, center, range);
        }
        bodies.put(center, body);
        return body;
    }

    /** Non-guaranteed bonus veins fit natural terrain bands and, when host matching applies, require exact or province hosts. */
    private Body fitBonus(WorldGenLevel level, ChunkGenerator generator, Center center, HeightRange range) {
        if (range.isEmpty()) return null;
        var data = columnData(level, generator, center.x(), center.z());
        if (data.rockBands().isEmpty()) return null;
        int surface = data.surfaceY();
        var hostRocks = center.vein().hostRocks();
        if (!region.settings().hostMatchingEnabled() || hostRocks.isEmpty() || strata == null) {
            return center.fit(
                    center.x(), center.z(), range, data.rockBands(), surface, false, HostMatch.UNRESTRICTED, null, 0);
        }
        int bottom = region.heights().min();
        var exactBands = OreVeinLayout.subBands(
                data.rockBands(), bottom, i -> StoneLayerField.layerMatchesHostRocks(data.layers()[i], hostRocks));
        Body exact = center.fit(center.x(), center.z(), range, exactBands, surface, false, HostMatch.EXACT, null, 0);
        if (exact != null) return exact;
        Set<Province> provinces = StoneLayerField.provincesForHostRocks(hostRocks);
        if (provinces.isEmpty()) return null;
        var provinceBands =
                OreVeinLayout.subBands(data.rockBands(), bottom, i -> provinces.contains(data.provinces()[i]));
        return center.fit(center.x(), center.z(), range, provinceBands, surface, false, HostMatch.PROVINCE, null, 0);
    }

    private Body fit(WorldGenLevel level, ChunkGenerator generator, Center center, HeightRange range, boolean reserve) {
        if (range.isEmpty()) return null;
        var hostRocks = center.vein().hostRocks();
        boolean matchHosts = region.settings().hostMatchingEnabled() && !hostRocks.isEmpty() && strata != null;
        Set<Province> provinces = matchHosts ? StoneLayerField.provincesForHostRocks(hostRocks) : Set.of();
        String intrusionHost = matchHosts ? hostRocks.get(0) : null;
        int intrusionThickness = matchHosts ? region.settings().intrusionHaloThickness() : 0;

        int side = region.plan().cells() * OreVeinLayout.CELL_SIZE;
        int minX = region.x() * side;
        int minZ = region.z() * side;
        int endX = minX + side;
        int endZ = minZ + side;
        if (center.vein().subregional()) {
            int half = region.plan().cells() / 2 * OreVeinLayout.CELL_SIZE;
            if (center.x() < minX + half) endX = minX + half;
            else minX += half;
            if (center.z() < minZ + half) endZ = minZ + half;
            else minZ += half;
        }

        boolean thinBand = range.max() - range.min() < 2;
        var tracker = new BestCandidate(thinBand, matchHosts, hostRocks, provinces, intrusionHost, intrusionThickness);
        Body immediate = tracker.evaluate(
                columnData(level, generator, center.x(), center.z()),
                region.heights().min(),
                center,
                center.x(),
                center.z(),
                range,
                reserve);
        if (immediate != null) return immediate;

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
            immediate = tracker.evaluate(
                    columnData(level, generator, x, z), region.heights().min(), center, x, z, range, reserve);
            if (immediate != null) return immediate;
        }
        return tracker.best();
    }

    private static final class BestCandidate {
        private final boolean thinBand;
        private final boolean matchHosts;
        private final List<String> hostRocks;
        private final Set<Province> provinces;
        private final String intrusionHost;
        private final int intrusionThickness;
        private Body exactThin;
        private Body provinceThick;
        private Body provinceThin;
        private Body fallbackThick;
        private Body fallbackThin;

        private BestCandidate(
                boolean thinBand,
                boolean matchHosts,
                List<String> hostRocks,
                Set<Province> provinces,
                String intrusionHost,
                int intrusionThickness) {
            this.thinBand = thinBand;
            this.matchHosts = matchHosts;
            this.hostRocks = hostRocks;
            this.provinces = provinces;
            this.intrusionHost = intrusionHost;
            this.intrusionThickness = intrusionThickness;
        }

        private Body evaluate(
                ColumnData data, int bottom, Center center, int x, int z, HeightRange range, boolean reserve) {
            if (data.rockBands().isEmpty()) return null;
            int surface = data.surfaceY();
            if (!matchHosts) {
                Body candidate =
                        center.fit(x, z, range, data.rockBands(), surface, reserve, HostMatch.UNRESTRICTED, null, 0);
                if (candidate == null) return null;
                if (thinBand || candidate.halfHeight() > 0) return candidate;
                if (fallbackThin == null) fallbackThin = candidate;
                return null;
            }
            var exactBands = OreVeinLayout.subBands(
                    data.rockBands(), bottom, i -> StoneLayerField.layerMatchesHostRocks(data.layers()[i], hostRocks));
            Body exact = center.fit(x, z, range, exactBands, surface, reserve, HostMatch.EXACT, null, 0);
            if (exact != null) {
                if (thinBand || exact.halfHeight() > 0) return exact;
                if (exactThin == null) exactThin = exact;
            }
            if (provinceThick == null && !provinces.isEmpty()) {
                var provinceBands =
                        OreVeinLayout.subBands(data.rockBands(), bottom, i -> provinces.contains(data.provinces()[i]));
                Body prov = center.fit(x, z, range, provinceBands, surface, reserve, HostMatch.PROVINCE, null, 0);
                if (prov != null) {
                    if (thinBand || prov.halfHeight() > 0) provinceThick = prov;
                    else if (provinceThin == null) provinceThin = prov;
                }
            }
            if (fallbackThick == null && provinceThick == null) {
                Body fallback = center.fit(
                        x,
                        z,
                        range,
                        data.rockBands(),
                        surface,
                        reserve,
                        HostMatch.INTRUSION,
                        intrusionHost,
                        intrusionThickness);
                if (fallback != null) {
                    if (thinBand || fallback.halfHeight() > 0) fallbackThick = fallback;
                    else if (fallbackThin == null) fallbackThin = fallback;
                }
            }
            return null;
        }

        private Body best() {
            if (exactThin != null) return exactThin;
            if (provinceThick != null) return provinceThick;
            if (provinceThin != null) return provinceThin;
            if (fallbackThick != null) return fallbackThick;
            return fallbackThin;
        }
    }

    private ColumnData columnData(WorldGenLevel level, ChunkGenerator generator, int x, int z) {
        return columns.computeIfAbsent(ChunkPos.asLong(x, z), key -> sampleColumn(level, generator, x, z));
    }

    private ColumnData sampleColumn(WorldGenLevel level, ChunkGenerator generator, int x, int z) {
        var column = generator.getBaseColumn(
                x, z, level, level.getLevel().getChunkSource().randomState());
        var bands = new ArrayList<HeightRange>();
        int start = region.heights().min();
        int top = region.heights().max();
        int bottom = start;
        int[] layers = null;
        Province[] provinces = null;
        if (strata != null) {
            int length = top - bottom + 1;
            layers = new int[length];
            provinces = new Province[length];
            strata.column(x, z).fill(bottom, layers, provinces, length);
        }
        for (int y = bottom; y <= top; y++) {
            var host = column.getBlock(y);
            if (layers != null) host = GTStoneLayerFeature.layerHost(host, layers[y - bottom]);
            if (GTOreBlockResolver.oreHost(host) != null) continue;
            if (start < y) bands.add(new HeightRange(start, y - 1));
            start = y + 1;
        }
        if (start <= top) bands.add(new HeightRange(start, top));
        return new ColumnData(bands, layers, provinces);
    }
}
