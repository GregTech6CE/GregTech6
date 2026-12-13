package gregtech.content.worldgen;

import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.api.material.GTMaterial;
import gregtech.content.block.SpecialOreDefinitions;
import gregtech.content.worldgen.GTOreVeins.Distribution;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import gregtech.content.worldgen.GTOreVeins.OreVein;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntPredicate;

/**
 * Plans large-vein centers, 3D geometries, eccentric wall-rock envelopes and ore voxels by world coordinates.
 *
 * <p>Overworld, Nether and End veins use independent per-vein 3D stratified spacing with deterministic
 * random phase offsets, triangular Y sampling and natural 3D intersections. Custom addon dimensions
 * retain weighted cells and regional reservations.
 */
public final class OreVeinLayout {
    public static final int CELL_SIZE = 48;
    public static final int MAX_RADIUS = 38;
    /** Maximum horizontal block reach from a vein center including an elongated host-rock stratum band. */
    public static final int MAX_REACH = 120;

    private static final int CENTER_MARGIN = 7;
    private static final double TIGHT_WRAP_PADDING = 2.0;
    private static final double MAX_RIBBON_HALF_LENGTH = 68.0;
    private static final double MAX_RIBBON_HALF_WIDTH = 24.0;
    private static final double MAX_RIBBON_HALF_HEIGHT = 18.0;
    private static final int MAX_STRATIFIED_GRID_CACHE = 4096;
    private static final WorldgenRandom.Domain PHASE_DOMAIN = WorldgenRandom.domain("vein.phase");
    private static final WorldgenRandom.Domain STRATIFIED_CELL_DOMAIN = WorldgenRandom.domain("vein.stratified_cell");
    private static final WorldgenRandom.Domain HOST_DOMAIN = WorldgenRandom.domain("vein.host");
    private static final WorldgenRandom.Domain HALO_HORIZONTAL_DOMAIN = WorldgenRandom.domain("vein.halo_horizontal");
    private static final WorldgenRandom.Domain HALO_VERTICAL_DOMAIN = WorldgenRandom.domain("vein.halo_vertical");
    private static final WorldgenRandom.Domain LAYER_HORIZONTAL_DOMAIN = WorldgenRandom.domain("vein.layer_horizontal");
    private static final WorldgenRandom.Domain LAYER_VERTICAL_DOMAIN = WorldgenRandom.domain("vein.layer_vertical");
    private static final WorldgenRandom.Domain YAW_DOMAIN = WorldgenRandom.domain("vein.yaw");
    private static final WorldgenRandom.Domain SPREAD_DOMAIN = WorldgenRandom.domain("vein.spread_pool");
    private static final WorldgenRandom.Domain REGION_DOMAIN = WorldgenRandom.domain("vein.region");
    private static final WorldgenRandom.Domain CELL_DOMAIN = WorldgenRandom.domain("vein.cell");
    private static final WorldgenRandom.Domain CENTER_DOMAIN = WorldgenRandom.domain("vein.center");
    private static final WorldgenRandom.Domain BODY_DOMAIN = WorldgenRandom.domain("vein.body");
    private static final WorldgenRandom.Domain INTRUSION_WARP_DOMAIN = WorldgenRandom.domain("vein.intrusion_warp");
    private static final WorldgenRandom.Domain INTRUSION_DOMAIN = WorldgenRandom.domain("vein.intrusion");

    private record StratifiedGridKey(long worldSeed, String dimension, Scale scale, String veinName, int spacing) {}

    private record StratifiedGrid(Phase phase, long veinSeed) {}

    private record LayerHorizontalPlan(
            int halfLength, int halfWidth, double cos, double sin, StratumShape.HorizontalBounds bounds) {}

    private record HaloHorizontalPlan(
            StratumShape.Form form,
            double halfLength,
            double halfWidth,
            double cos,
            double sin,
            double eccX,
            double eccZ,
            StratumShape.HorizontalBounds bounds) {}

    private static final ConcurrentHashMap<StratifiedGridKey, StratifiedGrid> STRATIFIED_GRID_CACHE =
            new ConcurrentHashMap<>();

    private OreVeinLayout() {}

    /** How a fitted vein binds to surrounding stone. */
    public enum HostMatch {
        UNRESTRICTED,
        INTRUSION
    }

    /** Size tier of a vein deposit: compact pockets, standard medium veins, or rare large motherlodes. */
    public enum Scale {
        LARGE(".large"),
        MEDIUM(""),
        SMALL(".small");

        /** Fixed Overworld tier evaluation order (largest first so motherlodes are never occluded by small pockets). */
        public static final List<Scale> OVERWORLD_ORDER = List.of(LARGE, MEDIUM, SMALL);

        private final String seedSuffix;

        Scale(String seedSuffix) {
            this.seedSuffix = seedSuffix;
        }

        public String seedKey(String veinName) {
            return seedSuffix.isEmpty() ? veinName : veinName + seedSuffix;
        }

        public int radiusFor(int mediumRadius) {
            return switch (this) {
                case MEDIUM -> mediumRadius;
                case SMALL -> Math.max(6, Math.min(8, Math.round(mediumRadius * 0.42f)));
                case LARGE -> Math.min(MAX_RADIUS, Math.round(mediumRadius * 1.45f));
            };
        }

        public int maxHalfHeight(Shape shape) {
            return switch (this) {
                case MEDIUM ->
                    switch (shape) {
                        case VEINED -> 11;
                        case LAYERED -> 10;
                        case DIKE -> 18;
                        case CLUSTER -> 11;
                    };
                case SMALL ->
                    switch (shape) {
                        case VEINED -> 5;
                        case LAYERED -> 4;
                        case DIKE -> 7;
                        case CLUSTER -> 5;
                    };
                case LARGE ->
                    switch (shape) {
                        case VEINED -> 15;
                        case LAYERED -> 14;
                        case DIKE -> 24;
                        case CLUSTER -> 15;
                    };
            };
        }

        public int intrusionThickness(int baseThickness) {
            if (baseThickness <= 0) return 0;
            return Math.min(OreVeinSettings.MAX_INTRUSION_HALO, baseThickness);
        }

        public int fillBonus() {
            return switch (this) {
                case MEDIUM -> 0;
                case SMALL -> 6;
                case LARGE -> 8;
            };
        }
    }

    public enum Shape {
        VEINED,
        LAYERED,
        DIKE,
        CLUSTER;

        private static final Shape[] ALL = values();

        public static Shape forVein(String name) {
            return forVein(OreVeinDeclaration.OVERWORLD, name);
        }

        public static Shape forVein(String dimension, String name) {
            String configured = WorldgenDatapackConfig.current().shapeName(dimension, name);
            if (configured != null) return Shape.valueOf(configured);
            return ALL[WorldgenRandom.domain(name).rng(0L).nextInt(ALL.length)];
        }
    }

    /** Zero-based weighted draw. A roll beyond all real weights represents an empty cell. */
    public static OreVein selectVein(List<OreVein> veins, int roll) {
        if (roll < 0) throw new IllegalArgumentException("Negative ore vein roll");
        for (var vein : veins) {
            if (roll < vein.weight()) return vein;
            roll -= vein.weight();
        }
        return null;
    }

    private static OreVein selectVein(List<OreVein> veins, int[] weights, int roll) {
        if (roll < 0) throw new IllegalArgumentException("Negative ore vein roll");
        for (int i = 0; i < veins.size(); i++) {
            int weight = weights[i];
            if (roll < weight) return veins.get(i);
            roll -= weight;
        }
        return null;
    }

    /** Splits {@code rockBands} into contiguous sub-intervals where {@code predicate.test(y - bottomY)} holds. */
    public static List<HeightRange> subBands(List<HeightRange> rockBands, int bottomY, IntPredicate predicate) {
        if (rockBands.isEmpty()) return List.of();
        var filtered = new ArrayList<HeightRange>();
        for (var band : rockBands) {
            int start = Integer.MIN_VALUE;
            for (int y = band.min(); y <= band.max(); y++) {
                if (predicate.test(y - bottomY)) {
                    if (start == Integer.MIN_VALUE) start = y;
                } else if (start != Integer.MIN_VALUE) {
                    filtered.add(new HeightRange(start, y - 1));
                    start = Integer.MIN_VALUE;
                }
            }
            if (start != Integer.MIN_VALUE) filtered.add(new HeightRange(start, band.max()));
        }
        return filtered;
    }

    // ── Overworld independent per-vein 3D stratified placement ──

    /** Deterministic per-vein phase offset in {@code [0, spacing)} breaking grid alignment across vein types. */
    public record Phase(int x, int z) {}

    public static Phase phase(long worldSeed, String veinName, int spacing) {
        var rng = WorldgenRandom.of(WorldgenRandom.named(PHASE_DOMAIN.seed(worldSeed), veinName));
        return new Phase(rng.nextInt(spacing), rng.nextInt(spacing));
    }

    /** Single deterministic center for {@code vein} inside its own stratified cell {@code (cellX, cellZ)}. */
    public static Center stratifiedCenter(
            long worldSeed, OreVein vein, int spacing, Phase phase, int cellX, int cellZ) {
        return stratifiedCenter(worldSeed, vein, Scale.MEDIUM, spacing, phase, cellX, cellZ);
    }

    /** Whether {@code dimension} uses independent 3D stratified three-tier placement instead of legacy regional cells. */
    public static boolean usesStratifiedLayout(String dimension) {
        return OreVeinDeclaration.OVERWORLD.equals(dimension)
                || OreVeinDeclaration.NETHER.equals(dimension)
                || OreVeinDeclaration.END.equals(dimension);
    }

    /** Single deterministic center for {@code (vein, scale)} inside its own stratified cell {@code (cellX, cellZ)}. */
    public static Center stratifiedCenter(
            long worldSeed, OreVein vein, Scale scale, int spacing, Phase phase, int cellX, int cellZ) {
        return stratifiedCenter(worldSeed, OreVeinDeclaration.OVERWORLD, vein, scale, spacing, phase, cellX, cellZ);
    }

    /** Dimension-salted deterministic center for {@code (vein, scale)} inside its stratified cell {@code (cellX, cellZ)}. */
    public static Center stratifiedCenter(
            long worldSeed,
            String dimension,
            OreVein vein,
            Scale scale,
            int spacing,
            Phase phase,
            int cellX,
            int cellZ) {
        String key = dimensionSeedKey(dimension, scale.seedKey(vein.name()));
        long veinSeed = WorldgenRandom.named(STRATIFIED_CELL_DOMAIN.seed(worldSeed), key);
        return stratifiedCenterWithSeed(veinSeed, dimension, vein, scale, spacing, phase, cellX, cellZ);
    }

    private static Center stratifiedCenterWithSeed(
            long veinSeed,
            String dimension,
            OreVein vein,
            Scale scale,
            int spacing,
            Phase phase,
            int cellX,
            int cellZ) {
        int margin = Math.max(8, spacing / 8);
        int span = Math.max(1, spacing - 2 * margin);
        long seed = WorldgenRandom.at(veinSeed, cellX, cellZ);
        var rng = CENTER_DOMAIN.rng(seed);
        int x = cellX * spacing + phase.x() + margin + rng.nextInt(span);
        int z = cellZ * spacing + phase.z() + margin + rng.nextInt(span);
        return new Center(vein, x, z, seed, true, scale, dimension);
    }

    private static StratifiedGrid stratifiedGrid(
            long worldSeed, String dimension, Scale scale, String veinName, int spacing) {
        var cacheKey = new StratifiedGridKey(worldSeed, dimension, scale, veinName, spacing);
        var cached = STRATIFIED_GRID_CACHE.get(cacheKey);
        if (cached != null) return cached;
        if (STRATIFIED_GRID_CACHE.size() >= MAX_STRATIFIED_GRID_CACHE) STRATIFIED_GRID_CACHE.clear();
        String key = dimensionSeedKey(dimension, scale.seedKey(veinName));
        Phase phase = phase(worldSeed, key, spacing);
        long veinSeed = WorldgenRandom.named(STRATIFIED_CELL_DOMAIN.seed(worldSeed), key);
        var grid = new StratifiedGrid(phase, veinSeed);
        STRATIFIED_GRID_CACHE.put(cacheKey, grid);
        return grid;
    }

    private static LayerHorizontalPlan layerHorizontalPlan(Center center, WorldgenDatapackConfig.LayerSpec spec) {
        int minL = spec != null ? spec.minHalfLength() : 28;
        int maxL = spec != null ? spec.maxHalfLength() : 42;
        int minW = spec != null ? spec.minHalfWidth() : 10;
        int maxW = spec != null ? spec.maxHalfWidth() : 16;
        var rng = LAYER_HORIZONTAL_DOMAIN.rng(center.seed());
        int halfLength = minL + rng.nextInt(maxL - minL + 1);
        int halfWidth = minW + rng.nextInt(maxW - minW + 1);
        double yaw = Math.toRadians(rng.nextInt(360));
        double cos = Math.cos(yaw);
        double sin = Math.sin(yaw);
        var bounds = StratumShape.HorizontalBounds.of(
                StratumShape.Form.SLAB, center.x(), center.z(), cos, sin, halfLength, halfWidth);
        return new LayerHorizontalPlan(halfLength, halfWidth, cos, sin, bounds);
    }

    private static HaloHorizontalPlan haloHorizontalPlan(
            Center center, Shape shape, int radius, String effectiveHost, int clamped, double baseCos, double baseSin) {
        var rng = HALO_HORIZONTAL_DOMAIN.rng(center.seed());
        double tScale = haloScaleFactor(clamped);
        StratumShape.Form form = StratumShape.formForHostRock(effectiveHost, shape);
        double l = switch (center.scale()) {
            case SMALL -> clamp(radius * (2.20 + 0.35 * rng.nextDouble()) * tScale, 14.0, 28.0);
            case MEDIUM -> clamp(radius * (2.30 + 0.35 * rng.nextDouble()) * tScale, 36.0, 64.0);
            case LARGE -> clamp(radius * (2.15 + 0.30 * rng.nextDouble()) * tScale, 48.0, MAX_RIBBON_HALF_LENGTH);
        };
        double w = switch (center.scale()) {
            case SMALL -> clamp(radius * (0.78 + 0.14 * rng.nextDouble()) * tScale, 6.0, 11.0);
            case MEDIUM -> clamp(radius * (0.78 + 0.14 * rng.nextDouble()) * tScale, 12.0, 23.0);
            case LARGE -> clamp(radius * (0.76 + 0.14 * rng.nextDouble()) * tScale, 15.0, MAX_RIBBON_HALF_WIDTH);
        };
        if (form == StratumShape.Form.DIKE) {
            w = Math.max(5.0, w * 0.65);
        }
        // Slight strike deviation (+/-22 deg) so the ore body sits organically along or oblique to the host band.
        double baseYaw = Math.atan2(baseSin, baseCos);
        double yawDelta = Math.toRadians((rng.nextDouble() * 2.0 - 1.0) * 22.0);
        double rCos = Math.cos(baseYaw + yawDelta);
        double rSin = Math.sin(baseYaw + yawDelta);
        // Off-center vein placement along the elongated host band (12%..32% of halfLength).
        double signU = rng.nextBoolean() ? 1.0 : -1.0;
        double eccU = signU * (0.12 + 0.20 * rng.nextDouble()) * l;
        double eccW = (rng.nextDouble() * 2.0 - 1.0) * 0.18 * w;
        double eccX = eccU * rCos - eccW * rSin;
        double eccZ = eccU * rSin + eccW * rCos;
        var bounds = StratumShape.HorizontalBounds.of(form, center.x() + eccX, center.z() + eccZ, rCos, rSin, l, w);
        return new HaloHorizontalPlan(form, l, w, rCos, rSin, eccX, eccZ, bounds);
    }

    private static long nearestAxisDelta(int value, int min, int max) {
        if (value < min) return (long) min - value;
        if (value > max) return (long) value - max;
        return 0L;
    }

    /**
     * Exact 2D horizontal intersection check for {@code center} against {@code [minX..maxX] × [minZ..maxZ]},
     * evaluating ore circle and rotated host/layer OBB statelessly without any terrain column query.
     */
    public static boolean intersectsHorizontal(
            Center center, OreVeinSettings settings, int minX, int minZ, int maxX, int maxZ) {
        if (center.vein().isLayer()) {
            var spec = settings != null
                    ? settings.layerSpec(center.dimension(), center.vein().name())
                    : null;
            return layerHorizontalPlan(center, spec).bounds().intersectsArea(minX, minZ, maxX, maxZ);
        }
        int radius = center.radius();
        String host = settings != null && settings.hostMatchingEnabled() ? chooseHostRock(center) : null;
        int halo = host != null ? center.scale().intrusionThickness(settings.intrusionHaloThickness()) : 0;
        int wrapR = halo > 0 ? radius + (int) Math.ceil(TIGHT_WRAP_PADDING) + 1 : radius;
        long dx = nearestAxisDelta(center.x(), minX, maxX);
        long dz = nearestAxisDelta(center.z(), minZ, maxZ);
        if (dx * dx + dz * dz <= (long) wrapR * wrapR) return true;
        if (halo <= 0) return false;
        double yaw = Math.toRadians(YAW_DOMAIN.rng(center.seed()).nextInt(360));
        Shape shape = Shape.forVein(center.dimension(), center.vein().name());
        return haloHorizontalPlan(center, shape, radius, host, halo, Math.cos(yaw), Math.sin(yaw))
                .bounds()
                .intersectsArea(minX, minZ, maxX, maxZ);
    }

    private static String dimensionSeedKey(String dimension, String scaleKey) {
        return OreVeinDeclaration.OVERWORLD.equals(dimension) ? scaleKey : dimension + ":" + scaleKey;
    }

    /** Whether this deposit is a whole-rock ore layer or generates whole-rock ore blocks as its core. */
    public static boolean isWholeRockSeam(OreVein vein) {
        if (vein == null) return false;
        return vein.isLayer() || isRockOre(vein.top()) || isRockOre(vein.between());
    }

    private static boolean isRockOre(GTMaterial material) {
        if (material == null) return false;
        GTMaterial resolved = material.resolve();
        String name = resolved == null ? null : resolved.getName();
        return SpecialOreDefinitions.overworldRockOreBlockId(name) != null;
    }

    /** Conservative horizontal search pad for a whole-rock ore layer ribbon. */
    private static int maxLayerSearchPad(String dimension, OreVein vein, OreVeinSettings settings) {
        var spec = settings != null ? settings.layerSpec(dimension, vein.name()) : null;
        double maxL = spec != null ? spec.maxHalfLength() : 48.0;
        double maxW = spec != null ? spec.maxHalfWidth() : 20.0;
        double boundU = 1.17 * maxL;
        double boundW = 1.30 * maxW;
        return Math.min(MAX_REACH, (int) Math.ceil(Math.hypot(boundU, boundW)) + 2);
    }

    /** Conservative horizontal search pad for a vein's ore body and elongated host-rock stratum. */
    private static int maxSearchPad(Scale scale, int radius, int thickness) {
        if (thickness <= 0) return radius;
        double tScale = haloScaleFactor(thickness);
        double maxL = switch (scale) {
            case SMALL -> clamp(radius * 2.55 * tScale, 14.0, 28.0);
            case MEDIUM -> clamp(radius * 2.65 * tScale, 36.0, 64.0);
            case LARGE -> clamp(radius * 2.45 * tScale, 48.0, MAX_RIBBON_HALF_LENGTH);
        };
        double maxW = switch (scale) {
            case SMALL -> clamp(radius * 0.92 * tScale, 6.0, 11.0);
            case MEDIUM -> clamp(radius * 0.92 * tScale, 12.0, 23.0);
            case LARGE -> clamp(radius * 0.90 * tScale, 15.0, MAX_RIBBON_HALF_WIDTH);
        };
        double boundU = 1.15 * maxL + 0.30 * maxW;
        double boundW = 0.29 * maxL + 1.30 * maxW;
        double maxEcc = Math.hypot(0.32 * maxL, 0.18 * maxW);
        int ribbonPad = (int) Math.ceil(Math.hypot(boundU, boundW) + maxEcc);
        int wrapPad = (int) Math.ceil(radius + TIGHT_WRAP_PADDING + 1.0);
        return Math.min(MAX_REACH, Math.max(ribbonPad, wrapPad));
    }

    private static double haloScaleFactor(int thickness) {
        return 0.50 + thickness / 6.0;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    /**
     * All Overworld vein centers across {@code LARGE}, {@code MEDIUM} and {@code SMALL} tiers whose
     * maximum reach can intersect the inclusive block rectangle {@code [minX..maxX] × [minZ..maxZ]}.
     */
    public static List<Center> overworldCentersInArea(
            long worldSeed, List<OreVein> veins, OreVeinSettings settings, int minX, int minZ, int maxX, int maxZ) {
        return stratifiedCentersInArea(
                worldSeed, OreVeinDeclaration.OVERWORLD, veins, settings, minX, minZ, maxX, maxZ);
    }

    /**
     * All vein centers in a stratified dimension across {@code LARGE}, {@code MEDIUM} and {@code SMALL} tiers whose
     * maximum reach can intersect the inclusive block rectangle {@code [minX..maxX] × [minZ..maxZ]},
     * returned in fixed tier and vein declaration order so 3D overlaps remain chunk-order-independent.
     */
    public static List<Center> stratifiedCentersInArea(
            long worldSeed,
            String dimension,
            List<OreVein> veins,
            OreVeinSettings settings,
            int minX,
            int minZ,
            int maxX,
            int maxZ) {
        var centers = new ArrayList<Center>();
        for (Scale scale : Scale.OVERWORLD_ORDER) {
            for (OreVein vein : veins) {
                int spacing = vein.effectiveSpacing(dimension, settings, scale);
                if (spacing <= 0) continue;
                int pad;
                if (vein.isLayer()) {
                    pad = maxLayerSearchPad(dimension, vein, settings);
                } else {
                    int mediumRadius = 5 + Math.min(MAX_RADIUS - 5, (int) (2L * vein.size() / 3));
                    int haloT =
                            settings.hostMatchingEnabled() && !vein.hostRocks().isEmpty()
                                    ? scale.intrusionThickness(settings.intrusionHaloThickness())
                                    : 0;
                    pad = maxSearchPad(scale, scale.radiusFor(mediumRadius), haloT);
                }
                var grid = stratifiedGrid(worldSeed, dimension, scale, vein.name(), spacing);
                Phase phase = grid.phase();
                int minCellX = Math.floorDiv(minX - pad - phase.x(), spacing);
                int maxCellX = Math.floorDiv(maxX + pad - phase.x(), spacing);
                int minCellZ = Math.floorDiv(minZ - pad - phase.z(), spacing);
                int maxCellZ = Math.floorDiv(maxZ + pad - phase.z(), spacing);
                for (int gx = minCellX; gx <= maxCellX; gx++) {
                    for (int gz = minCellZ; gz <= maxCellZ; gz++) {
                        Center center = stratifiedCenterWithSeed(
                                grid.veinSeed(), dimension, vein, scale, spacing, phase, gx, gz);
                        if (center.x() + pad >= minX
                                && center.x() - pad <= maxX
                                && center.z() + pad >= minZ
                                && center.z() - pad <= maxZ
                                && intersectsHorizontal(center, settings, minX, minZ, maxX, maxZ)) {
                            centers.add(center);
                        }
                    }
                }
            }
        }
        return centers;
    }

    /** Deterministically picks one envelope wall rock from the vein's {@code hostRocks}, or null if unrestricted. */
    public static String chooseHostRock(Center center) {
        var hosts = center.vein().hostRocks();
        if (hosts.isEmpty()) return null;
        if (hosts.size() == 1) return hosts.get(0);
        return hosts.get(HOST_DOMAIN.rng(center.seed()).nextInt(hosts.size()));
    }

    // ── Custom-dimension regional reservation plans ──

    public static int regionCells(List<OreVein> veins) {
        int region = (int) Math.ceil(Math.sqrt(Math.max(2.0 * veins.size(), veins.size())));
        return Math.max(8, region);
    }

    public static final class RegionalPlan {
        private final String dimension;
        private final List<OreVein> primary;
        private final List<OreVein> weighted;
        private final int[] weights;
        private final int totalWeight;
        private final int cells;

        private RegionalPlan(
                String dimension, List<OreVein> primary, List<OreVein> weighted, int[] weights, int totalWeight) {
            this.dimension = dimension == null || dimension.isBlank() ? OreVeinDeclaration.OVERWORLD : dimension;
            this.primary = List.copyOf(primary);
            this.weighted = List.copyOf(weighted);
            this.weights = weights.clone();
            this.totalWeight = totalWeight;
            cells = regionCells(primary);
        }

        public int cells() {
            return cells;
        }

        public boolean includes(String name) {
            return primary.stream().anyMatch(vein -> vein.name().equals(name));
        }

        int totalWeight() {
            return totalWeight;
        }

        int weightOf(String name) {
            for (int i = 0; i < weighted.size(); i++) {
                if (weighted.get(i).name().equals(name)) return weights[i];
            }
            return 0;
        }

        public List<Center> centers(long worldSeed, int regionX, int regionZ) {
            return regionalCenters(
                    worldSeed, dimension, regionX, regionZ, cells, primary, weighted, weights, totalWeight);
        }
    }

    static int regionalWeight(String dimension, OreVein vein, WorldgenDatapackConfig datapack) {
        var weights = datapack == null
                ? WorldgenDatapackConfig.VeinWeights.BASE
                : datapack.veinWeights(dimension, vein.name());
        int percent = weights.medium() > 0 ? weights.medium() : Math.max(weights.small(), weights.large());
        if (percent <= 0) return 0;
        if (percent == WorldgenDatapackConfig.BASE_WEIGHT) return vein.weight();
        long scaled = Math.round(vein.weight() * (percent / (double) WorldgenDatapackConfig.BASE_WEIGHT));
        return (int) Math.max(1L, Math.min(Integer.MAX_VALUE / 4L, scaled));
    }

    /** Regional plans are retained for custom addon dimensions; Overworld, Nether and End use stratified spacing. */
    static List<RegionalPlan> regionalPlans(String dimension, List<OreVein> veins, WorldgenDatapackConfig datapack) {
        if (usesStratifiedLayout(dimension) || veins.isEmpty()) return List.of();
        int[] weights = new int[veins.size()];
        long totalWeight = GTOreVeins.selectionWeight(dimension, List.of());
        for (int i = 0; i < veins.size(); i++) {
            int w = regionalWeight(dimension, veins.get(i), datapack);
            weights[i] = w;
            totalWeight += w;
        }
        return List.of(
                new RegionalPlan(dimension, veins, veins, weights, (int) Math.min(Integer.MAX_VALUE, totalWeight)));
    }

    private static int[] cellOrder(long seed, int side) {
        int slots = side * side;
        int[] order = new int[slots];
        for (int i = 0; i < slots; i++) order[i] = i;
        var rng = WorldgenRandom.of(seed);
        for (int i = slots - 1; i > 0; i--) {
            int j = rng.nextInt(i + 1);
            int swap = order[i];
            order[i] = order[j];
            order[j] = swap;
        }
        return order;
    }

    private static List<Center> regionalCenters(
            long worldSeed,
            String dimension,
            int regionX,
            int regionZ,
            int side,
            List<OreVein> veins,
            List<OreVein> weighted,
            int[] weights,
            int totalWeight) {
        long regionSeed = WorldgenRandom.at(REGION_DOMAIN.seed(worldSeed), regionX, regionZ);
        var guaranteed = new OreVein[side * side];
        int[] order = cellOrder(regionSeed, side);
        int slot = 0;
        for (OreVein vein : veins) {
            if (slot >= guaranteed.length) break;
            guaranteed[order[slot++]] = vein;
        }
        var centers = new ArrayList<Center>();
        for (int cell = 0; cell < guaranteed.length; cell++) {
            int x = regionX * side + cell / side;
            int z = regionZ * side + cell % side;
            long seed = WorldgenRandom.at(CELL_DOMAIN.seed(worldSeed), x, z);
            OreVein vein = guaranteed[cell];
            if (vein != null) {
                centers.add(center(vein, x, z, seed, true, dimension));
            } else if (totalWeight > 0) {
                var rng = WorldgenRandom.of(seed);
                if (rng.nextInt(8) == 0) {
                    vein = selectVein(weighted, weights, rng.nextInt(totalWeight));
                    if (vein != null) centers.add(center(vein, x, z, seed, false, dimension));
                }
            }
        }
        return centers;
    }

    /** Weighted draw for a single cell in custom dimensions without regional or stratified placement. */
    public static Center weightedCenter(long worldSeed, int x, int z, List<OreVein> veins, int totalWeight) {
        if (totalWeight <= 0) return null;
        long seed = WorldgenRandom.at(CELL_DOMAIN.seed(worldSeed), x, z);
        OreVein vein = selectVein(veins, WorldgenRandom.of(seed).nextInt(totalWeight));
        return vein == null ? null : center(vein, x, z, seed, false, OreVeinDeclaration.OVERWORLD);
    }

    private static Center center(OreVein vein, int cellX, int cellZ, long seed, boolean guaranteed, String dimension) {
        int width = CELL_SIZE - CENTER_MARGIN * 2;
        var rng = CENTER_DOMAIN.rng(seed);
        int x = cellX * CELL_SIZE + CENTER_MARGIN + rng.nextInt(width);
        int z = cellZ * CELL_SIZE + CENTER_MARGIN + rng.nextInt(width);
        return new Center(vein, x, z, seed, guaranteed, Scale.MEDIUM, dimension);
    }

    public record Center(OreVein vein, int x, int z, long seed, boolean guaranteed, Scale scale, String dimension) {
        public Center(OreVein vein, int x, int z, long seed, boolean guaranteed) {
            this(vein, x, z, seed, guaranteed, Scale.MEDIUM, OreVeinDeclaration.OVERWORLD);
        }

        public Center(OreVein vein, int x, int z, long seed, boolean guaranteed, Scale scale) {
            this(vein, x, z, seed, guaranteed, scale, OreVeinDeclaration.OVERWORLD);
        }

        public Center {
            scale = scale == null ? Scale.MEDIUM : scale;
            dimension = dimension == null || dimension.isBlank() ? OreVeinDeclaration.OVERWORLD : dimension;
        }

        public int radius() {
            int medium = 5 + Math.min(MAX_RADIUS - 5, (int) (2L * vein.size() / 3));
            return scale.radiusFor(medium);
        }

        /** Largest continuous usable band in a column, clipped to the vein's allowed depths. */
        public Body fit(int x, int z, HeightRange range, List<HeightRange> bands, boolean reserve) {
            if (bands.isEmpty()) return null;
            int surface = bands.get(bands.size() - 1).max();
            return fit(x, z, range, bands, surface, reserve, HostMatch.UNRESTRICTED, null, 0);
        }

        /**
         * Largest continuous usable band in {@code bands} using the column's actual terrain {@code surfaceY},
         * applying either unrestricted placement or an eccentric wall-rock envelope.
         */
        public Body fit(
                int x,
                int z,
                HeightRange range,
                List<HeightRange> bands,
                int surfaceY,
                boolean reserve,
                HostMatch hostMatch,
                String intrusionHost,
                int intrusionThickness) {
            return fit(
                    x,
                    z,
                    range,
                    bands,
                    surfaceY,
                    reserve,
                    hostMatch,
                    intrusionHost,
                    intrusionThickness,
                    vein.isLayer() ? WorldgenDatapackConfig.current().layer(dimension, vein.name()) : null);
        }

        public Body fit(
                int x,
                int z,
                HeightRange range,
                List<HeightRange> bands,
                int surfaceY,
                boolean reserve,
                HostMatch hostMatch,
                String intrusionHost,
                int intrusionThickness,
                WorldgenDatapackConfig.LayerSpec layerSpec) {
            if (bands.isEmpty()) return null;
            var usable = reserve
                    ? GTOreVeins.reservePlacement(range, surfaceY)
                    : new HeightRange(range.min(), Math.min(range.max(), surfaceY - GTOreVeins.SURFACE_MARGIN));
            if (usable.isEmpty()) return null;
            HeightRange best = null;
            for (var band : bands) {
                var intersection = band.intersect(usable);
                if (!intersection.isEmpty()
                        && (best == null || intersection.max() - intersection.min() > best.max() - best.min()))
                    best = intersection;
            }
            if (best == null) return null;
            var body = new Center(vein, x, z, seed, guaranteed, scale, dimension).body(best, layerSpec);
            if (body == null) return null;
            if (body.isLayer()) return body;
            int scaledHalo = scale.intrusionThickness(intrusionThickness);
            return body.withHostMatch(hostMatch, intrusionHost, scaledHalo);
        }

        public Body body(HeightRange band) {
            return body(band, vein.isLayer() ? WorldgenDatapackConfig.current().layer(dimension, vein.name()) : null);
        }

        public Body body(HeightRange band, WorldgenDatapackConfig.LayerSpec spec) {
            if (band.isEmpty()) return null;
            int low = band.min();
            int high = band.max();
            if (vein.isLayer()) {
                int minH = spec != null ? spec.minHalfHeight() : 4;
                int maxH = spec != null ? spec.maxHalfHeight() : 7;
                int fillPercent = spec != null ? spec.fillPercent() : 100;
                int spreadPercent = spec != null ? spec.spreadPercent() : 3;
                var horizontal = layerHorizontalPlan(this, spec);
                var rng = LAYER_VERTICAL_DOMAIN.rng(seed);
                int rawHalf = minH + rng.nextInt(maxH - minH + 1);
                int halfHeight = Math.min(rawHalf, Math.max(2, (high - low) / 2));
                int y = Distribution.TRIANGLE.sample(
                        low + halfHeight, Math.max(low + halfHeight, high - halfHeight), rng::nextInt);
                double dip = (rng.nextDouble() * 2.0 - 1.0) * 0.30;
                double crossDip = (rng.nextDouble() * 2.0 - 1.0) * 0.12;
                var layerRibbon = StratumShape.Ribbon.of(
                        StratumShape.Form.SLAB,
                        x,
                        y,
                        z,
                        horizontal.cos(),
                        horizontal.sin(),
                        horizontal.halfLength(),
                        horizontal.halfWidth(),
                        halfHeight,
                        dip,
                        crossDip,
                        INTRUSION_WARP_DOMAIN.seed(seed),
                        INTRUSION_DOMAIN.seed(seed));
                return new Body(
                        this,
                        Shape.LAYERED,
                        horizontal.halfLength(),
                        y,
                        halfHeight,
                        horizontal.cos(),
                        horizontal.sin(),
                        HostMatch.UNRESTRICTED,
                        null,
                        0,
                        0.0,
                        0.0,
                        0.0,
                        null,
                        layerRibbon,
                        fillPercent,
                        spreadPercent);
            }
            var rng = BODY_DOMAIN.rng(seed);
            Shape shape = Shape.forVein(dimension, vein.name());
            int maxHalfHeight = scale.maxHalfHeight(shape);
            int halfHeight = Math.min(maxHalfHeight, (high - low) / 2);
            int y;
            if (vein.isDeepOverworld()) {
                int sampleMin = low + Math.min(halfHeight, 2);
                int sampleMax = Math.max(sampleMin, high - halfHeight);
                y = Distribution.UNIFORM.sample(sampleMin, sampleMax, rng::nextInt);
            } else {
                y = Distribution.TRIANGLE.sample(low + halfHeight, high - halfHeight, rng::nextInt);
            }
            double yaw = Math.toRadians(YAW_DOMAIN.rng(seed).nextInt(360));
            return new Body(this, shape, radius(), y, halfHeight, Math.cos(yaw), Math.sin(yaw));
        }
    }

    public record Body(
            Center center,
            Shape shape,
            int radius,
            int centerY,
            int halfHeight,
            double cos,
            double sin,
            HostMatch hostMatch,
            String intrusionHost,
            int intrusionThickness,
            double haloEccX,
            double haloEccY,
            double haloEccZ,
            StratumShape.Ribbon hostRibbon,
            StratumShape.Ribbon layerRibbon,
            int layerFillPercent,
            int layerSpreadPercent) {
        public Body(Center center, Shape shape, int radius, int centerY, int halfHeight, double cos, double sin) {
            this(
                    center,
                    shape,
                    radius,
                    centerY,
                    halfHeight,
                    cos,
                    sin,
                    HostMatch.UNRESTRICTED,
                    null,
                    0,
                    0.0,
                    0.0,
                    0.0,
                    null,
                    null,
                    0,
                    0);
        }

        /** Whether this deposit is a whole-rock ore layer whose geological stratum itself is solid ore. */
        public boolean isLayer() {
            return layerRibbon != null;
        }

        public Body withHostMatch(HostMatch match, String host, int thickness) {
            if (isLayer()) return this;
            int clamped = match == HostMatch.INTRUSION && host != null
                    ? Math.max(0, Math.min(OreVeinSettings.MAX_INTRUSION_HALO, thickness))
                    : 0;
            String effectiveHost = clamped > 0 ? host : null;
            double eccX = 0.0;
            double eccY = 0.0;
            double eccZ = 0.0;
            StratumShape.Ribbon ribbon = null;
            if (effectiveHost != null) {
                var horizontal = haloHorizontalPlan(center, shape, radius, effectiveHost, clamped, cos, sin);
                var rng = HALO_VERTICAL_DOMAIN.rng(center.seed());
                double tScale = haloScaleFactor(clamped);
                double hh = Math.max(3, halfHeight);
                double h = switch (center.scale()) {
                    case SMALL -> clamp(hh * (1.05 + 0.20 * rng.nextDouble()) * tScale, 5.0, 9.0);
                    case MEDIUM -> clamp(hh * (0.85 + 0.15 * rng.nextDouble()) * tScale, 7.0, 13.0);
                    case LARGE -> clamp(hh * (0.82 + 0.16 * rng.nextDouble()) * tScale, 9.0, 16.0);
                };
                if (horizontal.form() == StratumShape.Form.DIKE) {
                    h = Math.min(MAX_RIBBON_HALF_HEIGHT, h * 1.40);
                }
                eccX = horizontal.eccX();
                eccZ = horizontal.eccZ();
                eccY = (rng.nextDouble() * 2.0 - 1.0) * 0.22 * h;
                double dip = (rng.nextDouble() * 2.0 - 1.0) * 0.34;
                double crossDip = (rng.nextDouble() * 2.0 - 1.0) * 0.14;
                ribbon = StratumShape.Ribbon.of(
                        horizontal.form(),
                        center.x() + eccX,
                        centerY + eccY,
                        center.z() + eccZ,
                        horizontal.cos(),
                        horizontal.sin(),
                        horizontal.halfLength(),
                        horizontal.halfWidth(),
                        h,
                        dip,
                        crossDip,
                        INTRUSION_WARP_DOMAIN.seed(center.seed()),
                        INTRUSION_DOMAIN.seed(center.seed()));
            }
            return new Body(
                    center,
                    shape,
                    radius,
                    centerY,
                    halfHeight,
                    cos,
                    sin,
                    match,
                    effectiveHost,
                    clamped,
                    eccX,
                    eccY,
                    eccZ,
                    ribbon,
                    null,
                    0,
                    0);
        }

        public boolean isIntrusive() {
            return !isLayer()
                    && hostMatch == HostMatch.INTRUSION
                    && intrusionHost != null
                    && intrusionThickness > 0
                    && hostRibbon != null;
        }

        /** Maximum horizontal padding beyond the ore radius needed to cover the elongated host stratum. */
        public int haloMargin() {
            if (!isIntrusive()) return 0;
            int wrapMargin = (int) Math.ceil(TIGHT_WRAP_PADDING) + 1;
            int ribbonReach = (int) Math.ceil(Math.hypot(haloEccX, haloEccZ) + hostRibbon.reach());
            return Math.max(wrapMargin, ribbonReach - radius);
        }

        /** Maximum horizontal reach from {@code center} (ore body/layer plus any host-rock stratum). */
        public int reach() {
            if (isLayer()) return Math.min(MAX_REACH, layerRibbon.reach());
            if (!isIntrusive()) return radius;
            return Math.min(MAX_REACH, radius + haloMargin());
        }

        public int minBlockX() {
            if (isLayer()) return layerRibbon.minBlockX();
            int oreMin = center.x() - (isIntrusive() ? radius + (int) Math.ceil(TIGHT_WRAP_PADDING) + 1 : radius);
            return isIntrusive() ? Math.min(oreMin, hostRibbon.minBlockX()) : oreMin;
        }

        public int maxBlockX() {
            if (isLayer()) return layerRibbon.maxBlockX();
            int oreMax = center.x() + (isIntrusive() ? radius + (int) Math.ceil(TIGHT_WRAP_PADDING) + 1 : radius);
            return isIntrusive() ? Math.max(oreMax, hostRibbon.maxBlockX()) : oreMax;
        }

        public int minBlockZ() {
            if (isLayer()) return layerRibbon.minBlockZ();
            int oreMin = center.z() - (isIntrusive() ? radius + (int) Math.ceil(TIGHT_WRAP_PADDING) + 1 : radius);
            return isIntrusive() ? Math.min(oreMin, hostRibbon.minBlockZ()) : oreMin;
        }

        public int maxBlockZ() {
            if (isLayer()) return layerRibbon.maxBlockZ();
            int oreMax = center.z() + (isIntrusive() ? radius + (int) Math.ceil(TIGHT_WRAP_PADDING) + 1 : radius);
            return isIntrusive() ? Math.max(oreMax, hostRibbon.maxBlockZ()) : oreMax;
        }

        /** Tight horizontal intersection check covering both the ore body/layer and any oriented host stratum. */
        public boolean intersectsArea(int minX, int minZ, int maxX, int maxZ) {
            if (isLayer()) return layerRibbon.intersectsArea(minX, minZ, maxX, maxZ);
            int wrapR = isIntrusive() ? radius + (int) Math.ceil(TIGHT_WRAP_PADDING) + 1 : radius;
            long dx = nearestAxisDelta(center.x(), minX, maxX);
            long dz = nearestAxisDelta(center.z(), minZ, maxZ);
            if (dx * dx + dz * dz <= (long) wrapR * wrapR) return true;
            return isIntrusive() && hostRibbon.intersectsArea(minX, minZ, maxX, maxZ);
        }

        public int minY() {
            return isLayer() ? layerRibbon.minY() : centerY - halfHeight;
        }

        public int maxY() {
            return isLayer() ? layerRibbon.maxY() : centerY + halfHeight;
        }

        public int haloMinY() {
            if (!isIntrusive()) return minY();
            int wrapMin = minY() - (int) Math.ceil(TIGHT_WRAP_PADDING) - 1;
            return Math.min(wrapMin, hostRibbon.minY());
        }

        public int haloMaxY() {
            if (!isIntrusive()) return maxY();
            int wrapMax = maxY() + (int) Math.ceil(TIGHT_WRAP_PADDING) + 1;
            return Math.max(wrapMax, hostRibbon.maxY());
        }

        /** Horizontal wrap radius squared around {@code center} for fast column-level intrusion culling. */
        public int intrusionWrapRadius() {
            return radius + (int) Math.ceil(TIGHT_WRAP_PADDING) + 1;
        }

        /**
         * Whether {@code (x, y, z)} lies inside this vein's elongated multi-lamina host-rock stratum
         * or the thin transition wrap directly adjoining the ore body.
         */
        public boolean containsIntrusion(int x, int y, int z) {
            if (!isIntrusive()) return false;
            if (y < haloMinY() || y > haloMaxY()) return false;
            if (hostRibbon.contains(x, y, z)) return true;
            int dxBlocks = x - center.x();
            int dzBlocks = z - center.z();
            int wrapR = intrusionWrapRadius();
            if (dxBlocks * dxBlocks + dzBlocks * dzBlocks > wrapR * wrapR) return false;
            int dy = y - centerY;
            if (Math.abs(dy) > halfHeight + (int) Math.ceil(TIGHT_WRAP_PADDING) + 1) return false;
            if (center.guaranteed() && Math.abs(dxBlocks) <= 2 && Math.abs(dzBlocks) <= 2 && Math.abs(dy) <= 2) {
                return true;
            }
            return inExpandedShape(dxBlocks, dy, dzBlocks, TIGHT_WRAP_PADDING);
        }

        /**
         * Fast path of {@link #containsIntrusion(int, int, int)} reusing a column-scoped {@link StratumShape.ColumnScanner}.
         */
        public boolean containsIntrusion(
                int x, int y, int z, boolean inRibbon, StratumShape.ColumnScanner hostScanner, boolean inWrap) {
            if (!isIntrusive()) return false;
            if (inRibbon && hostScanner.contains(y)) return true;
            if (!inWrap) return false;
            int dy = y - centerY;
            if (Math.abs(dy) > halfHeight + (int) Math.ceil(TIGHT_WRAP_PADDING) + 1) return false;
            int dxBlocks = x - center.x();
            int dzBlocks = z - center.z();
            if (center.guaranteed() && Math.abs(dxBlocks) <= 2 && Math.abs(dzBlocks) <= 2 && Math.abs(dy) <= 2) {
                return true;
            }
            return inExpandedShape(dxBlocks, dy, dzBlocks, TIGHT_WRAP_PADDING);
        }

        /** Guaranteed mixed-core role for column {@code (x, z)}, or {@code null} outside the 3×3 core. */
        public Role guaranteedCoreRole(int x, int z) {
            return center.guaranteed() && Math.abs(x - center.x()) <= 1 && Math.abs(z - center.z()) <= 1
                    ? ROLES[((x - center.x()) & 1) + 2 * ((z - center.z()) & 1)]
                    : null;
        }

        /**
         * Single-pass whole-rock layer sampler reusing a caller-owned {@link StratumShape.ColumnScanner}
         * reset to {@code layerRibbon} at {@code (x, z)}, avoiding a redundant pre-scan via {@link #column}.
         */
        public Sample sampleLayer(
                int y, long columnSeed, Role core, boolean inRibbon, StratumShape.ColumnScanner layerScanner) {
            if (y < minY() || y > maxY()) return null;
            if (core != null && Math.abs(y - centerY) <= 1) return CORE[core.ordinal()];
            if (!inRibbon || !layerScanner.contains(y)) return null;
            double v = (y - centerY) / (double) Math.max(1, halfHeight);
            var rng = WorldgenRandom.of(WorldgenRandom.atY(columnSeed, y));
            int fill = layerFillPercent > 0 ? layerFillPercent : 100;
            if (fill < 100 && rng.nextInt(100) >= fill) return null;
            Role role;
            if (halfHeight == 0) role = ROLES[rng.nextInt(ROLES.length)];
            else if (rng.nextInt(100) < layerSpreadPercent) role = Role.SPREAD;
            else if (v < -0.18) role = Role.BOTTOM;
            else if (v > 0.18) role = Role.TOP;
            else role = Role.BETWEEN;
            return CORE[role.ordinal()];
        }

        /** Resolves the ore material for {@code sample} at block height {@code y} using a precomputed {@code columnSeed}. */
        public GTMaterial materialAt(long columnSeed, int y, Sample sample) {
            return sample.role()
                    .material(center.vein(), WorldgenRandom.atY(columnSeed, y))
                    .resolve();
        }

        private boolean inExpandedShape(double dxBlocks, double dy, double dzBlocks, double expand) {
            double uBlocks = dxBlocks * cos + dzBlocks * sin;
            double wBlocks = dzBlocks * cos - dxBlocks * sin;
            double uc = Math.max(-1.0, Math.min(1.0, uBlocks / radius));
            double wc = Math.max(-1.0, Math.min(1.0, wBlocks / radius));
            double hh = Math.max(1, halfHeight);
            return switch (shape) {
                case VEINED -> {
                    double wiggle = 0.17 * Math.sin(4.0 * uc) * radius;
                    double shift = 0.32 * Math.sin(3.7 * uc) * hh;
                    double p = sq(uBlocks / (radius + expand))
                            + sq((wBlocks - wiggle) / (0.24 * radius + expand))
                            + sq((dy - shift) / (0.62 * hh + expand));
                    double s = sq(uBlocks / (0.85 * radius + expand))
                            + sq((wBlocks + wiggle + 0.18 * uBlocks) / (0.19 * radius + expand))
                            + sq((dy - shift + 0.16 * hh) / (0.53 * hh + expand));
                    yield Math.min(p, s) <= 1.0;
                }
                case LAYERED -> {
                    double shift = 0.42 * uc * hh;
                    yield sq(uBlocks / (radius + expand))
                                    + sq(wBlocks / (0.71 * radius + expand))
                                    + sq((dy - shift) / (0.57 * hh + expand))
                            <= 1.0;
                }
                case DIKE -> {
                    double shift = 0.21 * wc * hh;
                    yield sq(uBlocks / (0.23 * radius + expand))
                                    + sq(wBlocks / (0.88 * radius + expand))
                                    + sq((dy - shift) / (0.90 * hh + expand))
                            <= 1.0;
                }
                case CLUSTER -> {
                    double shift = 0.18 * uc * hh;
                    double p = sq((uBlocks + 0.34 * radius) / (0.57 * radius + expand))
                            + sq((wBlocks + 0.13 * radius) / (0.53 * radius + expand))
                            + sq((dy - shift + 0.19 * hh) / (0.76 * hh + expand));
                    double s1 = sq((uBlocks - 0.28 * radius) / (0.59 * radius + expand))
                            + sq((wBlocks - 0.16 * radius) / (0.56 * radius + expand))
                            + sq((dy - shift - 0.24 * hh) / (0.68 * hh + expand));
                    double s2 = sq(uBlocks / (0.47 * radius + expand))
                            + sq((wBlocks + 0.27 * radius) / (0.46 * radius + expand))
                            + sq((dy - shift - 0.24 * hh) / (0.68 * hh + expand));
                    yield Math.min(p, Math.min(s1, s2)) <= 1.0;
                }
            };
        }

        public Column column(int x, int z) {
            if (isLayer()) {
                Role core = center.guaranteed() && Math.abs(x - center.x()) <= 1 && Math.abs(z - center.z()) <= 1
                        ? ROLES[((x - center.x()) & 1) + 2 * ((z - center.z()) & 1)]
                        : null;
                if (core == null && !layerRibbon.containsColumn(x, z)) {
                    return null;
                }
                return new Column(
                        this,
                        x,
                        z,
                        0.0,
                        3.0,
                        0.0,
                        WorldgenRandom.at(center.seed(), x, z),
                        core,
                        layerFillPercent > 0 ? layerFillPercent : 100);
            }
            double dx = (x - center.x()) / (double) radius;
            double dz = (z - center.z()) / (double) radius;
            if (dx * dx + dz * dz > 1) return null;
            double u = dx * cos + dz * sin;
            double w = dz * cos - dx * sin;
            double primary;
            double secondary = 3;
            double heightShift;
            switch (shape) {
                case VEINED -> {
                    double wiggle = 0.17 * Math.sin(4 * u);
                    primary = sq(u) + sq((w - wiggle) / 0.24);
                    secondary = sq(u / 0.85) + sq((w + wiggle + 0.18 * u) / 0.19);
                    heightShift = 0.32 * Math.sin(3.7 * u);
                }
                case LAYERED -> {
                    primary = sq(u) + sq(w / 0.71);
                    heightShift = 0.42 * u;
                }
                case DIKE -> {
                    primary = sq(u / 0.23) + sq(w / 0.88);
                    heightShift = 0.21 * w;
                }
                case CLUSTER -> {
                    primary = sq((u + 0.34) / 0.57) + sq((w + 0.13) / 0.53);
                    secondary = Math.min(
                            sq((u - 0.28) / 0.59) + sq((w - 0.16) / 0.56), sq(u / 0.47) + sq((w + 0.27) / 0.46));
                    heightShift = 0.18 * u;
                }
                default -> throw new AssertionError(shape);
            }
            // A guaranteed deposit has a compact mixed core in its geometry, even in a one-block band.
            Role core = center.guaranteed() && Math.abs(x - center.x()) <= 1 && Math.abs(z - center.z()) <= 1
                    ? ROLES[((x - center.x()) & 1) + 2 * ((z - center.z()) & 1)]
                    : null;
            if (core == null && Math.min(primary, secondary) > 1) return null;
            int density = center.vein().density();
            boolean wholeRockSeam = isWholeRockSeam(center.vein());
            // GT6 rolls each horizontal axis independently for sparse deposits such as End trinium.
            int fill;
            if (density == 1) {
                int spanX = radius + Math.abs(x - center.x());
                int spanZ = radius + Math.abs(z - center.z());
                fill = 100 * (spanX + spanZ - 1) / (spanX * spanZ);
            } else if (wholeRockSeam) {
                fill = Math.min(
                        96, 84 + 2 * Math.min(6, density) + center.scale().fillBonus());
            } else {
                fill = Math.min(
                        92, 43 + 6 * Math.min(6, density) + center.scale().fillBonus());
            }
            return new Column(
                    this, x, z, primary, secondary, heightShift, WorldgenRandom.at(center.seed(), x, z), core, fill);
        }
    }

    public enum Role {
        BOTTOM,
        BETWEEN,
        TOP,
        SPREAD;

        public GTMaterial material(OreVein vein) {
            return switch (this) {
                case BOTTOM -> vein.bottom();
                case BETWEEN -> vein.between();
                case TOP -> vein.top();
                case SPREAD -> vein.spread();
            };
        }

        /** Position-deterministic material selection supporting multi-mineral {@code spreadPool} veins. */
        public GTMaterial material(OreVein vein, long positionSeed) {
            if (this != SPREAD) return material(vein);
            var pool = vein.spreadPool();
            if (pool.size() <= 1) return vein.spread();
            return pool.get(SPREAD_DOMAIN.rng(positionSeed).nextInt(pool.size()));
        }
    }

    private static final Role[] ROLES = Role.values();

    public record Sample(Role role, boolean small) {}

    private static final Sample[] CORE = samples(false);
    private static final Sample[] FRINGE = samples(true);

    private static Sample[] samples(boolean small) {
        return java.util.Arrays.stream(ROLES)
                .map(role -> new Sample(role, small))
                .toArray(Sample[]::new);
    }

    public record Column(
            Body body,
            int x,
            int z,
            double primary,
            double secondary,
            double heightShift,
            long seed,
            Role core,
            int fill) {
        public Sample sample(int y) {
            if (y < body.minY() || y > body.maxY()) return null;
            if (core != null && Math.abs(y - body.centerY()) <= 1) return CORE[core.ordinal()];
            double v;
            double distance;
            if (body.isLayer()) {
                distance = body.layerRibbon().normalizedDistance(x, y, z);
                if (distance > 1.0) return null;
                v = (y - body.centerY()) / (double) Math.max(1, body.halfHeight());
            } else {
                v = (y - body.centerY()) / (double) Math.max(1, body.halfHeight()) - heightShift;
                distance = switch (body.shape()) {
                    case VEINED -> Math.min(primary + sq(v / 0.62), secondary + sq((v + 0.16) / 0.53));
                    case LAYERED -> primary + sq(v / 0.57);
                    case DIKE -> primary + sq(v / 0.90);
                    case CLUSTER -> Math.min(primary + sq((v + 0.19) / 0.76), secondary + sq((v - 0.24) / 0.68));
                };
                if (distance > 1.0) return null;
            }
            var rng = WorldgenRandom.of(WorldgenRandom.atY(seed, y));
            boolean wholeRockLayer = body.isLayer();
            int chance =
                    wholeRockLayer ? fill : (body.center().vein().density() == 1 ? fill : fill - (int) (25 * distance));
            if (chance < 100 && rng.nextInt(100) >= chance) return null;
            Role role;
            if (body.halfHeight() == 0) role = ROLES[rng.nextInt(ROLES.length)];
            else if (wholeRockLayer ? rng.nextInt(100) < body.layerSpreadPercent() : rng.nextInt(7) == 0)
                role = Role.SPREAD;
            else if (v < -0.18) role = Role.BOTTOM;
            else if (v > 0.18) role = Role.TOP;
            else role = Role.BETWEEN;
            if (wholeRockLayer) return CORE[role.ordinal()];
            double fringeThreshold = body.center().scale() == Scale.SMALL ? 0.85 : 0.80;
            return (distance >= fringeThreshold ? FRINGE : CORE)[role.ordinal()];
        }

        /** Resolves the ore material for {@code sample} at block height {@code y}. */
        public GTMaterial material(int y, Sample sample) {
            return sample.role()
                    .material(body.center().vein(), WorldgenRandom.atY(seed, y))
                    .resolve();
        }
    }

    private static double sq(double value) {
        return value * value;
    }
}
