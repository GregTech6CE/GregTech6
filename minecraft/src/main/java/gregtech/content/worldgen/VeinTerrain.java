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
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;

/** Fits planned veins and rock pockets against base terrain rock intervals. */
public final class VeinTerrain {
    private record Region(RegionalPlan plan, HeightRange heights, OreVeinSettings settings, int x, int z) {}

    private record ColumnKey(HeightRange heights, long packedXZ) {}

    private static final class PreliminaryKey {
        private final int scanMin;
        private final int scanMax;
        private final int step;
        private final DensityFunction initialDensity;
        private final long packedXZ;
        private final int hash;

        PreliminaryKey(int scanMin, int scanMax, int step, DensityFunction initialDensity, long packedXZ) {
            this.scanMin = scanMin;
            this.scanMax = scanMax;
            this.step = step;
            this.initialDensity = initialDensity;
            this.packedXZ = packedXZ;
            int h = scanMin;
            h = 31 * h + scanMax;
            h = 31 * h + step;
            h = 31 * h + System.identityHashCode(initialDensity);
            h = 31 * h + Long.hashCode(packedXZ);
            this.hash = h;
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof PreliminaryKey other)) return false;
            return scanMin == other.scanMin
                    && scanMax == other.scanMax
                    && step == other.step
                    && packedXZ == other.packedXZ
                    && initialDensity == other.initialDensity;
        }
    }

    private record ColumnBands(List<HeightRange> allHostable, List<HeightRange> naturalIntrusionOnly) {}

    private record StratifiedBodyKey(
            Center center,
            HeightRange terrain,
            boolean hostMatchingEnabled,
            int intrusionHaloThickness,
            WorldgenDatapackConfig.LayerSpec layerSpec,
            WorldgenDatapackConfig datapack) {}

    private record RockPocketBodyKey(RockPocketLayout.Center center, HeightRange terrain) {}

    // Matches vanilla NoiseChunk#computePreliminarySurfaceLevel threshold.
    public static final double PRELIMINARY_SURFACE_THRESHOLD = 0.390625;

    // Cached values hold only plans, rock intervals and coordinates. Worlds own their noise and generator.
    private static final Cache<ServerLevel, Cache<Region, VeinTerrain>> REGIONS =
            CacheBuilder.newBuilder().weakKeys().build();
    private static final Cache<ServerLevel, Cache<ColumnKey, ColumnBands>> COLUMNS =
            CacheBuilder.newBuilder().weakKeys().build();
    private static final Cache<ServerLevel, Cache<PreliminaryKey, List<HeightRange>>> PRELIMINARY_SURFACES =
            CacheBuilder.newBuilder().weakKeys().build();
    private static final Cache<ServerLevel, Cache<StratifiedBodyKey, Optional<Body>>> STRATIFIED_BODIES =
            CacheBuilder.newBuilder().weakKeys().build();
    private static final Cache<ServerLevel, Cache<RockPocketBodyKey, Optional<RockPocketLayout.Body>>>
            ROCK_POCKET_BODIES = CacheBuilder.newBuilder().weakKeys().build();
    private static final Cache<ServerLevel, ThreadLocal<SurfaceProbe>> SURFACE_PROBES =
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
        var layerSpec = layer ? settings.layerSpec(dimension, center.vein().name()) : null;
        var cache = STRATIFIED_BODIES
                .asMap()
                .computeIfAbsent(
                        level.getLevel(),
                        ignored -> CacheBuilder.newBuilder().maximumSize(4096).build());
        var key = new StratifiedBodyKey(
                center,
                terrain,
                settings.hostMatchingEnabled(),
                settings.intrusionHaloThickness(),
                layerSpec,
                WorldgenDatapackConfig.current());
        return cache.asMap()
                .computeIfAbsent(
                        key,
                        ignored -> Optional.ofNullable(computeStratifiedBody(
                                level, generator, dimension, center, terrain, settings, layerSpec)))
                .orElse(null);
    }

    private static Body computeStratifiedBody(
            WorldGenLevel level,
            ChunkGenerator generator,
            String dimension,
            Center center,
            HeightRange terrain,
            OreVeinSettings settings,
            WorldgenDatapackConfig.LayerSpec layerSpec) {
        boolean layer = center.vein().isLayer();
        String host = !layer && settings.hostMatchingEnabled() ? OreVeinLayout.chooseHostRock(center) : null;
        int halo = host != null ? settings.intrusionHaloThickness() : 0;
        HostMatch match = halo > 0 ? HostMatch.INTRUSION : HostMatch.UNRESTRICTED;
        boolean naturalOnly = layer || halo > 0;
        var bands = columnRockBands(level, generator, terrain, center.x(), center.z(), naturalOnly);
        if (bands.isEmpty()) return null;
        int surfaceY = bands.get(bands.size() - 1).max();

        var range = center.vein().heights(dimension, settings).intersect(terrain);
        Body body = center.fit(center.x(), center.z(), range, bands, surfaceY, false, match, host, halo, layerSpec);
        if (body != null) return body;

        var reserve = GTOreVeins.reserveHeights(dimension, center.vein(), terrain);
        if (reserve.isEmpty()) return null;
        return center.fit(center.x(), center.z(), reserve.get(), bands, surfaceY, true, match, host, halo, layerSpec);
    }

    /** Fits and caches a pure GT rock pocket body against the center column's surface rock elevation. */
    static RockPocketLayout.Body fitRockPocket(
            WorldGenLevel level, ChunkGenerator generator, RockPocketLayout.Center center, HeightRange terrain) {
        var cache = ROCK_POCKET_BODIES
                .asMap()
                .computeIfAbsent(
                        level.getLevel(),
                        ignored -> CacheBuilder.newBuilder().maximumSize(4096).build());
        return cache.asMap()
                .computeIfAbsent(new RockPocketBodyKey(center, terrain), ignored -> {
                    int surfaceY = surfaceRockY(level, generator, center.x(), center.z(), terrain);
                    if (surfaceY == Integer.MIN_VALUE) return Optional.empty();
                    return Optional.ofNullable(RockPocketLayout.fit(center, terrain, surfaceY));
                })
                .orElse(null);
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
        if (canUsePreliminarySurface(level, generator)) {
            var serverLevel = level.getLevel();
            var noiseSettings = ((NoiseBasedChunkGenerator) generator)
                    .generatorSettings()
                    .value()
                    .noiseSettings();
            var initialDensity =
                    serverLevel.getChunkSource().randomState().router().initialDensityWithoutJaggedness();
            return resolveColumnRockBands(
                    level,
                    generator,
                    heights,
                    x,
                    z,
                    naturalIntrusionOnly,
                    initialDensity,
                    noiseSettings.minY(),
                    noiseSettings.minY() + noiseSettings.height() - 1,
                    noiseSettings.getCellHeight());
        }
        return exactColumnRockBands(level, generator, heights, x, z, naturalIntrusionOnly);
    }

    /**
     * Resolves hostable rock bands at exact column {@code (x, z)}, trying the 4x4 quart preliminary-surface fast path
     * first when {@code initialDensity} is supplied and falling back to {@link ChunkGenerator#getBaseColumn} at the
     * unaligned {@code (x, z)} coordinate whenever the fast estimate does not cross {@link #PRELIMINARY_SURFACE_THRESHOLD}.
     */
    public static List<HeightRange> resolveColumnRockBands(
            WorldGenLevel level,
            ChunkGenerator generator,
            HeightRange heights,
            int x,
            int z,
            boolean naturalIntrusionOnly,
            DensityFunction initialDensity,
            int noiseMinY,
            int noiseMaxY,
            int cellHeight) {
        if (initialDensity != null && initialDensity.maxValue() > PRELIMINARY_SURFACE_THRESHOLD) {
            var fastBands = preliminarySurfaceBands(
                    level.getLevel(), heights, initialDensity, noiseMinY, noiseMaxY, cellHeight, x, z);
            if (!fastBands.isEmpty()) return fastBands;
        }
        return exactColumnRockBands(level, generator, heights, x, z, naturalIntrusionOnly);
    }

    private static boolean canUsePreliminarySurface(WorldGenLevel level, ChunkGenerator generator) {
        var serverLevel = level.getLevel();
        if (serverLevel.dimension() != Level.OVERWORLD) return false;
        if (!(generator instanceof NoiseBasedChunkGenerator noiseGen)) return false;
        var settings = noiseGen.generatorSettings().value();
        if (!GTOreBlockResolver.isNaturalIntrusionTarget(settings.defaultBlock())) return false;
        var initialDensity = serverLevel.getChunkSource().randomState().router().initialDensityWithoutJaggedness();
        return initialDensity.maxValue() > PRELIMINARY_SURFACE_THRESHOLD;
    }

    private static List<HeightRange> preliminarySurfaceBands(
            ServerLevel serverLevel,
            HeightRange heights,
            DensityFunction initialDensity,
            int noiseMinY,
            int noiseMaxY,
            int cellHeight,
            int x,
            int z) {
        int scanMin = Math.max(heights.min(), noiseMinY);
        int scanMax = Math.min(heights.max(), noiseMaxY);
        if (scanMin > scanMax) return List.of();
        int step = Math.max(1, cellHeight);
        int qx = QuartPos.toBlock(QuartPos.fromBlock(x));
        int qz = QuartPos.toBlock(QuartPos.fromBlock(z));
        var cache = PRELIMINARY_SURFACES
                .asMap()
                .computeIfAbsent(
                        serverLevel,
                        ignored -> CacheBuilder.newBuilder().maximumSize(16384).build());
        return cache.asMap()
                .computeIfAbsent(
                        new PreliminaryKey(scanMin, scanMax, step, initialDensity, ChunkPos.asLong(qx, qz)),
                        ignored -> {
                            var probe = SURFACE_PROBES
                                    .asMap()
                                    .computeIfAbsent(serverLevel, k -> ThreadLocal.withInitial(SurfaceProbe::new))
                                    .get();
                            int surfaceY =
                                    estimatePreliminarySurfaceY(probe, initialDensity, scanMin, scanMax, step, qx, qz);
                            return surfaceY != Integer.MIN_VALUE
                                    ? List.of(new HeightRange(scanMin, surfaceY))
                                    : List.of();
                        });
    }

    private static List<HeightRange> exactColumnRockBands(
            WorldGenLevel level,
            ChunkGenerator generator,
            HeightRange heights,
            int x,
            int z,
            boolean naturalIntrusionOnly) {
        var cache = COLUMNS.asMap()
                .computeIfAbsent(
                        level.getLevel(),
                        ignored -> CacheBuilder.newBuilder().maximumSize(16384).build());
        var bands = cache.asMap()
                .computeIfAbsent(
                        new ColumnKey(heights, ChunkPos.asLong(x, z)),
                        ignored -> sampleBaseColumn(level, generator, heights, x, z));
        return naturalIntrusionOnly ? bands.naturalIntrusionOnly() : bands.allHostable();
    }

    private static ColumnBands sampleBaseColumn(
            WorldGenLevel level, ChunkGenerator generator, HeightRange heights, int x, int z) {
        var column = generator.getBaseColumn(
                x, z, level, level.getLevel().getChunkSource().randomState());
        var allBands = new ArrayList<HeightRange>();
        var naturalBands = new ArrayList<HeightRange>();
        int min = heights.min();
        int top = heights.max();
        int allStart = min;
        int naturalStart = min;
        for (int y = min; y <= top; y++) {
            var block = column.getBlock(y);
            if (GTOreBlockResolver.oreHost(block) == null) {
                if (allStart < y) allBands.add(new HeightRange(allStart, y - 1));
                allStart = y + 1;
            }
            if (!GTOreBlockResolver.isNaturalIntrusionTarget(block)) {
                if (naturalStart < y) naturalBands.add(new HeightRange(naturalStart, y - 1));
                naturalStart = y + 1;
            }
        }
        if (allStart <= top) allBands.add(new HeightRange(allStart, top));
        if (naturalStart <= top) naturalBands.add(new HeightRange(naturalStart, top));
        return new ColumnBands(List.copyOf(allBands), List.copyOf(naturalBands));
    }

    /**
     * Estimates the highest solid preliminary surface Y at {@code (x, z)} within {@code [minY, maxY]} using
     * {@code initialDensity} without allocating a {@code NoiseChunk}, returning {@link Integer#MIN_VALUE} when no
     * point crosses {@link #PRELIMINARY_SURFACE_THRESHOLD}.
     */
    public static int estimatePreliminarySurfaceY(
            DensityFunction initialDensity, int minY, int maxY, int cellHeight, int x, int z) {
        return estimatePreliminarySurfaceY(new SurfaceProbe(), initialDensity, minY, maxY, cellHeight, x, z);
    }

    public static int estimatePreliminarySurfaceY(
            SurfaceProbe probe, DensityFunction initialDensity, int minY, int maxY, int cellHeight, int x, int z) {
        if (minY > maxY || !(initialDensity.maxValue() > PRELIMINARY_SURFACE_THRESHOLD)) return Integer.MIN_VALUE;
        int step = Math.max(1, cellHeight);
        int qx = QuartPos.toBlock(QuartPos.fromBlock(x));
        int qz = QuartPos.toBlock(QuartPos.fromBlock(z));
        return probe.findSurfaceY(initialDensity, minY, maxY, step, qx, qz);
    }

    /** Per-thread compiled preliminary-surface probe that memoizes FlatCache/Cache2D subtrees per (x, z) column. */
    public static final class SurfaceProbe {
        private static final class MarkerCodecs {
            static final KeyDispatchDataCodec<? extends DensityFunction> FLAT_CACHE =
                    DensityFunctions.flatCache(DensityFunctions.zero()).codec();
            static final KeyDispatchDataCodec<? extends DensityFunction> CACHE_2D =
                    DensityFunctions.cache2d(DensityFunctions.zero()).codec();
        }

        private DensityFunction sourceRoot;
        private DensityFunction compiled;
        private final MutablePointContext context = new MutablePointContext();

        int findSurfaceY(DensityFunction root, int minY, int maxY, int step, int qx, int qz) {
            var fn = compiled(root);
            context.x = qx;
            context.z = qz;
            int hitY = Integer.MIN_VALUE;
            boolean hasPrev = false;
            int prevChecked = maxY;
            for (long y = maxY; y >= minY; y -= step) {
                int yi = (int) y;
                context.y = yi;
                if (fn.compute(context) > PRELIMINARY_SURFACE_THRESHOLD) {
                    hitY = yi;
                    break;
                }
                prevChecked = yi;
                hasPrev = true;
            }
            if (hitY == Integer.MIN_VALUE) {
                if (!hasPrev || prevChecked > minY) {
                    context.y = minY;
                    if (fn.compute(context) > PRELIMINARY_SURFACE_THRESHOLD) hitY = minY;
                }
                if (hitY == Integer.MIN_VALUE) return Integer.MIN_VALUE;
            }
            int lo = hitY;
            int hi = hasPrev ? Math.min(maxY, prevChecked - 1) : maxY;
            while (lo < hi) {
                int mid = lo + ((hi - lo + 1) >>> 1);
                context.y = mid;
                if (fn.compute(context) > PRELIMINARY_SURFACE_THRESHOLD) {
                    lo = mid;
                } else {
                    hi = mid - 1;
                }
            }
            return lo;
        }

        private DensityFunction compiled(DensityFunction root) {
            if (root != sourceRoot) {
                var memo = new HashMap<DensityFunction, DensityFunction>();
                DensityFunction.Visitor visitor = fn -> memo.computeIfAbsent(fn, SurfaceProbe::wrapNode);
                compiled = root.mapAll(visitor);
                sourceRoot = root;
            }
            return compiled;
        }

        private static DensityFunction wrapNode(DensityFunction fn) {
            if (fn instanceof DensityFunctions.HolderHolder holder)
                return holder.function().value();
            if (fn instanceof DensityFunctions.MarkerOrMarked marked) {
                var wrapped = marked.wrapped();
                var codec = marked.codec();
                if (codec == MarkerCodecs.FLAT_CACHE || codec == MarkerCodecs.CACHE_2D) {
                    return wrapped instanceof ColumnCache2D ? wrapped : new ColumnCache2D(wrapped);
                }
                return wrapped;
            }
            return fn;
        }
    }

    private static final class MutablePointContext implements DensityFunction.FunctionContext {
        int x;
        int y;
        int z;

        @Override
        public int blockX() {
            return x;
        }

        @Override
        public int blockY() {
            return y;
        }

        @Override
        public int blockZ() {
            return z;
        }
    }

    private static final class ColumnCache2D implements DensityFunction.SimpleFunction {
        private final DensityFunction wrapped;
        private boolean cached;
        private long lastPos;
        private double lastValue;

        ColumnCache2D(DensityFunction wrapped) {
            this.wrapped = wrapped;
        }

        @Override
        public double compute(FunctionContext context) {
            long pos = ChunkPos.asLong(context.blockX(), context.blockZ());
            if (cached && pos == lastPos) return lastValue;
            double value = wrapped.compute(context);
            lastPos = pos;
            lastValue = value;
            cached = true;
            return value;
        }

        @Override
        public double minValue() {
            return wrapped.minValue();
        }

        @Override
        public double maxValue() {
            return wrapped.maxValue();
        }

        @Override
        public KeyDispatchDataCodec<? extends DensityFunction> codec() {
            return wrapped.codec();
        }
    }
}
