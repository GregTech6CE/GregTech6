package gregtech.content.worldgen;

import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.api.material.GTMaterial;
import gregtech.content.worldgen.GTOreVeins.Distribution;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import gregtech.content.worldgen.GTOreVeins.OreVein;
import java.util.ArrayList;
import java.util.List;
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
    public static final int MAX_RADIUS = 34;
    /** Maximum horizontal block reach from a vein center including the eccentric intrusion envelope. */
    public static final int MAX_REACH = MAX_RADIUS + 2 * OreVeinSettings.MAX_INTRUSION_HALO + 3;

    private static final int CENTER_MARGIN = 7;
    private static final int INTRUSION_NOISE_SCALE = 4;
    private static final double ECCENTRICITY_RATIO = 0.65;
    private static final WorldgenRandom.Domain PHASE_DOMAIN = WorldgenRandom.domain("vein.phase");
    private static final WorldgenRandom.Domain STRATIFIED_CELL_DOMAIN = WorldgenRandom.domain("vein.stratified_cell");
    private static final WorldgenRandom.Domain HOST_DOMAIN = WorldgenRandom.domain("vein.host");
    private static final WorldgenRandom.Domain HALO_OFFSET_DOMAIN = WorldgenRandom.domain("vein.halo_offset");
    private static final WorldgenRandom.Domain SPREAD_DOMAIN = WorldgenRandom.domain("vein.spread_pool");
    private static final WorldgenRandom.Domain REGION_DOMAIN = WorldgenRandom.domain("vein.region");
    private static final WorldgenRandom.Domain CELL_DOMAIN = WorldgenRandom.domain("vein.cell");
    private static final WorldgenRandom.Domain CENTER_DOMAIN = WorldgenRandom.domain("vein.center");
    private static final WorldgenRandom.Domain BODY_DOMAIN = WorldgenRandom.domain("vein.body");
    private static final WorldgenRandom.Domain INTRUSION_DOMAIN = WorldgenRandom.domain("vein.intrusion");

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
            return switch (this) {
                case MEDIUM -> baseThickness;
                case SMALL -> Math.max(1, Math.min(2, baseThickness / 2));
                case LARGE -> Math.min(OreVeinSettings.MAX_INTRUSION_HALO, baseThickness + 1);
            };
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
            return switch (name) {
                case "iron",
                        "copper",
                        "redstone",
                        "tetrahedrite",
                        "gold",
                        "sphalerite",
                        "nether_tetrahedrite",
                        "nether_redstone",
                        "nether_gold" -> VEINED;
                case "titanium",
                        "tungstate",
                        "nickel",
                        "pitchblende",
                        "monazite",
                        "tantalum",
                        "gt6ce:chromite",
                        "nether_nickel",
                        "nether_refractory" -> DIKE;
                case "platinum",
                        "molybdenum",
                        "diamond",
                        "garnet",
                        "peridot",
                        "sapphire",
                        "sapphire2",
                        "sulfur_volcanic",
                        "topaz_gem",
                        "jasper",
                        "tigereye",
                        "trinium" -> CLUSTER;
                case "coal",
                        "oilshale",
                        "fluorite",
                        "mica_pegmatite",
                        "apatite",
                        "lapis",
                        "bauxite",
                        "iodinesalt",
                        "rocksalt",
                        "asbestos",
                        "galena",
                        "quartz",
                        "cassiterite",
                        "manganese",
                        "beryllium",
                        "beryllium2",
                        "naquadah",
                        "nether_sulfur",
                        "nether_saltpeter" -> LAYERED;
                default -> ALL[WorldgenRandom.domain(name).rng(0L).nextInt(ALL.length)];
            };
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
        int margin = Math.max(8, spacing / 8);
        int span = Math.max(1, spacing - 2 * margin);
        String key = dimensionSeedKey(dimension, scale.seedKey(vein.name()));
        long veinSeed = WorldgenRandom.named(STRATIFIED_CELL_DOMAIN.seed(worldSeed), key);
        long seed = WorldgenRandom.at(veinSeed, cellX, cellZ);
        var rng = CENTER_DOMAIN.rng(seed);
        int x = cellX * spacing + phase.x() + margin + rng.nextInt(span);
        int z = cellZ * spacing + phase.z() + margin + rng.nextInt(span);
        return new Center(vein, x, z, seed, true, scale);
    }

    private static String dimensionSeedKey(String dimension, String scaleKey) {
        return OreVeinDeclaration.OVERWORLD.equals(dimension) ? scaleKey : dimension + ":" + scaleKey;
    }

    /** Maximum horizontal reach for a vein's eccentric envelope at thickness {@code t}. */
    private static int maxHaloMargin(int thickness) {
        if (thickness <= 0) return 0;
        double bound = thickness + 1.0 + Math.min(1.0, 0.4 * thickness) + ECCENTRICITY_RATIO * thickness;
        return (int) Math.ceil(bound);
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
                int mediumRadius = 5 + Math.min(MAX_RADIUS - 5, (int) (2L * vein.size() / 3));
                int haloT = settings.hostMatchingEnabled() && !vein.hostRocks().isEmpty()
                        ? scale.intrusionThickness(settings.intrusionHaloThickness())
                        : 0;
                int pad = Math.min(MAX_REACH, scale.radiusFor(mediumRadius) + maxHaloMargin(haloT));
                int spacing = vein.effectiveSpacing(dimension, settings, scale);
                Phase phase = phase(worldSeed, dimensionSeedKey(dimension, scale.seedKey(vein.name())), spacing);
                int minCellX = Math.floorDiv(minX - pad - phase.x(), spacing);
                int maxCellX = Math.floorDiv(maxX + pad - phase.x(), spacing);
                int minCellZ = Math.floorDiv(minZ - pad - phase.z(), spacing);
                int maxCellZ = Math.floorDiv(maxZ + pad - phase.z(), spacing);
                for (int gx = minCellX; gx <= maxCellX; gx++) {
                    for (int gz = minCellZ; gz <= maxCellZ; gz++) {
                        Center center = stratifiedCenter(worldSeed, dimension, vein, scale, spacing, phase, gx, gz);
                        if (center.x() + pad >= minX
                                && center.x() - pad <= maxX
                                && center.z() + pad >= minZ
                                && center.z() - pad <= maxZ) {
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
        private final List<OreVein> primary;
        private final List<OreVein> weighted;
        private final int totalWeight;
        private final int cells;

        private RegionalPlan(List<OreVein> primary, List<OreVein> weighted, int totalWeight) {
            this.primary = List.copyOf(primary);
            this.weighted = List.copyOf(weighted);
            this.totalWeight = totalWeight;
            cells = regionCells(primary);
        }

        public int cells() {
            return cells;
        }

        public boolean includes(String name) {
            return primary.stream().anyMatch(vein -> vein.name().equals(name));
        }

        public List<Center> centers(long worldSeed, int regionX, int regionZ) {
            return regionalCenters(worldSeed, regionX, regionZ, cells, primary, weighted, totalWeight);
        }
    }

    /** Regional plans are retained for custom addon dimensions; Overworld, Nether and End use stratified spacing. */
    static List<RegionalPlan> regionalPlans(String dimension, List<OreVein> veins, List<OreVein> addons) {
        if (usesStratifiedLayout(dimension)) return List.of();
        int totalWeight = GTOreVeins.selectionWeight(dimension, veins);
        return List.of(new RegionalPlan(veins, veins, totalWeight));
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
            int regionX,
            int regionZ,
            int side,
            List<OreVein> veins,
            List<OreVein> weighted,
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
                centers.add(center(vein, x, z, seed, true));
            } else if (totalWeight > 0) {
                var rng = WorldgenRandom.of(seed);
                if (rng.nextInt(8) == 0) {
                    vein = selectVein(weighted, rng.nextInt(totalWeight));
                    if (vein != null) centers.add(center(vein, x, z, seed, false));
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
        return vein == null ? null : center(vein, x, z, seed, false);
    }

    private static Center center(OreVein vein, int cellX, int cellZ, long seed, boolean guaranteed) {
        int width = CELL_SIZE - CENTER_MARGIN * 2;
        var rng = CENTER_DOMAIN.rng(seed);
        int x = cellX * CELL_SIZE + CENTER_MARGIN + rng.nextInt(width);
        int z = cellZ * CELL_SIZE + CENTER_MARGIN + rng.nextInt(width);
        return new Center(vein, x, z, seed, guaranteed);
    }

    public record Center(OreVein vein, int x, int z, long seed, boolean guaranteed, Scale scale) {
        public Center(OreVein vein, int x, int z, long seed, boolean guaranteed) {
            this(vein, x, z, seed, guaranteed, Scale.MEDIUM);
        }

        public Center {
            scale = scale == null ? Scale.MEDIUM : scale;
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
            var body = new Center(vein, x, z, seed, guaranteed, scale).body(best);
            int scaledHalo = scale.intrusionThickness(intrusionThickness);
            return body == null ? null : body.withHostMatch(hostMatch, intrusionHost, scaledHalo);
        }

        public Body body(HeightRange band) {
            if (band.isEmpty()) return null;
            int low = band.min();
            int high = band.max();
            Shape shape = Shape.forVein(vein.name());
            int maxHalfHeight = scale.maxHalfHeight(shape);
            int halfHeight = Math.min(maxHalfHeight, (high - low) / 2);
            var rng = BODY_DOMAIN.rng(seed);
            int y = Distribution.TRIANGLE.sample(low + halfHeight, high - halfHeight, rng::nextInt);
            double yaw = Math.toRadians(rng.nextInt(360));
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
            double haloEccZ) {
        public Body(Center center, Shape shape, int radius, int centerY, int halfHeight, double cos, double sin) {
            this(center, shape, radius, centerY, halfHeight, cos, sin, HostMatch.UNRESTRICTED, null, 0, 0.0, 0.0, 0.0);
        }

        public Body withHostMatch(HostMatch match, String host, int thickness) {
            int clamped = match == HostMatch.INTRUSION && host != null
                    ? Math.max(0, Math.min(OreVeinSettings.MAX_INTRUSION_HALO, thickness))
                    : 0;
            String effectiveHost = clamped > 0 ? host : null;
            double eccX = 0.0;
            double eccY = 0.0;
            double eccZ = 0.0;
            if (effectiveHost != null) {
                var rng = HALO_OFFSET_DOMAIN.rng(center.seed());
                double eccH = ECCENTRICITY_RATIO * clamped;
                double phi = rng.nextDouble() * (2.0 * Math.PI);
                eccX = eccH * Math.cos(phi);
                eccZ = eccH * Math.sin(phi);
                eccY = (rng.nextDouble() * 2.0 - 1.0) * Math.min(1.5, 0.45 * clamped);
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
                    eccZ);
        }

        public boolean isIntrusive() {
            return hostMatch == HostMatch.INTRUSION && intrusionHost != null && intrusionThickness > 0;
        }

        /** Maximum block padding beyond the ore shape needed to contain the eccentric intrusion halo. */
        public int haloMargin() {
            if (!isIntrusive()) return 0;
            double eccH = Math.hypot(haloEccX, haloEccZ);
            double maxHoriz = intrusionThickness + 1.0 + Math.min(1.0, 0.4 * intrusionThickness) + eccH;
            double maxVert = intrusionThickness + 1.0 + Math.min(1.0, 0.4 * intrusionThickness) + Math.abs(haloEccY);
            return (int) Math.ceil(Math.max(maxHoriz, maxVert));
        }

        /** Maximum horizontal reach from {@code center} (ore body plus any eccentric wall-rock envelope). */
        public int reach() {
            return radius + haloMargin();
        }

        public int minY() {
            return centerY - halfHeight;
        }

        public int maxY() {
            return centerY + halfHeight;
        }

        public int haloMinY() {
            return minY() - haloMargin();
        }

        public int haloMaxY() {
            return maxY() + haloMargin();
        }

        /**
         * Whether {@code (x, y, z)} lies inside this vein's approximate eccentric wall-rock envelope.
         * At default thickness {@code t = 3}, one side averages ~1.5..2.5 blocks while the opposite
         * side extends ~5..6.5 blocks; the expanded shape covers the ore coordinates and guaranteed
         * core rather than guaranteeing a strict per-voxel 1-block shell on every discrete face.
         */
        public boolean containsIntrusion(int x, int y, int z) {
            if (!isIntrusive()) return false;
            int margin = haloMargin();
            if (y < minY() - margin || y > maxY() + margin) return false;
            int dxBlocks = x - center.x();
            int dzBlocks = z - center.z();
            int reach = radius + margin;
            if (dxBlocks * dxBlocks + dzBlocks * dzBlocks > reach * reach) return false;
            double localT = localIntrusionThickness(x, y, z);
            if (center.guaranteed()) {
                double coreLimit = 1.0 + Math.max(1.0, localT - Math.hypot(haloEccX, haloEccZ));
                if (Math.abs(dxBlocks) <= coreLimit
                        && Math.abs(dzBlocks) <= coreLimit
                        && Math.abs(y - centerY) <= coreLimit) {
                    return true;
                }
            }
            // Eccentric shifted shell (thin on one side, thicker on the opposite side).
            if (inExpandedShape(dxBlocks - haloEccX, y - centerY - haloEccY, dzBlocks - haloEccZ, localT)) {
                return true;
            }
            // Baseline unshifted expansion around the ore shape to keep the thin side approximately wrapped.
            double minWrap = Math.max(1.0, localT - Math.hypot(haloEccX, haloEccZ));
            return inExpandedShape(dxBlocks, y - centerY, dzBlocks, minWrap);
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

        private double localIntrusionThickness(int x, int y, int z) {
            long noiseSeed = INTRUSION_DOMAIN.seed(center.seed());
            int gx = Math.floorDiv(x, INTRUSION_NOISE_SCALE);
            int gy = Math.floorDiv(y, INTRUSION_NOISE_SCALE);
            int gz = Math.floorDiv(z, INTRUSION_NOISE_SCALE);
            double fx = smooth(Math.floorMod(x, INTRUSION_NOISE_SCALE) / (double) INTRUSION_NOISE_SCALE);
            double fy = smooth(Math.floorMod(y, INTRUSION_NOISE_SCALE) / (double) INTRUSION_NOISE_SCALE);
            double fz = smooth(Math.floorMod(z, INTRUSION_NOISE_SCALE) / (double) INTRUSION_NOISE_SCALE);
            long s00 = WorldgenRandom.at(noiseSeed, gx, gz);
            long s10 = WorldgenRandom.at(noiseSeed, gx + 1, gz);
            long s01 = WorldgenRandom.at(noiseSeed, gx, gz + 1);
            long s11 = WorldgenRandom.at(noiseSeed, gx + 1, gz + 1);
            double c000 = WorldgenRandom.of(WorldgenRandom.atY(s00, gy)).nextDouble();
            double c100 = WorldgenRandom.of(WorldgenRandom.atY(s10, gy)).nextDouble();
            double c010 = WorldgenRandom.of(WorldgenRandom.atY(s00, gy + 1)).nextDouble();
            double c110 = WorldgenRandom.of(WorldgenRandom.atY(s10, gy + 1)).nextDouble();
            double c001 = WorldgenRandom.of(WorldgenRandom.atY(s01, gy)).nextDouble();
            double c101 = WorldgenRandom.of(WorldgenRandom.atY(s11, gy)).nextDouble();
            double c011 = WorldgenRandom.of(WorldgenRandom.atY(s01, gy + 1)).nextDouble();
            double c111 = WorldgenRandom.of(WorldgenRandom.atY(s11, gy + 1)).nextDouble();
            double near = lerp(lerp(c000, c100, fx), lerp(c010, c110, fx), fy);
            double far = lerp(lerp(c001, c101, fx), lerp(c011, c111, fx), fy);
            double jitter = 2.0 * lerp(near, far, fz) - 1.0;
            double spread = Math.min(1.0, intrusionThickness * 0.4);
            return intrusionThickness + 1.0 + jitter * spread;
        }

        public Column column(int x, int z) {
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
            // GT6 rolls each horizontal axis independently for sparse deposits such as End trinium.
            int fill;
            if (density == 1) {
                int spanX = radius + Math.abs(x - center.x());
                int spanZ = radius + Math.abs(z - center.z());
                fill = 100 * (spanX + spanZ - 1) / (spanX * spanZ);
            } else {
                fill = Math.min(
                        92, 43 + 6 * Math.min(6, density) + center.scale().fillBonus());
            }
            return new Column(
                    this, primary, secondary, heightShift, WorldgenRandom.at(center.seed(), x, z), core, fill);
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
            Body body, double primary, double secondary, double heightShift, long seed, Role core, int fill) {
        public Sample sample(int y) {
            if (y < body.minY() || y > body.maxY()) return null;
            if (core != null && Math.abs(y - body.centerY()) <= 1) return CORE[core.ordinal()];
            double v = (y - body.centerY()) / (double) Math.max(1, body.halfHeight()) - heightShift;
            double distance = switch (body.shape()) {
                case VEINED -> Math.min(primary + sq(v / 0.62), secondary + sq((v + 0.16) / 0.53));
                case LAYERED -> primary + sq(v / 0.57);
                case DIKE -> primary + sq(v / 0.90);
                case CLUSTER -> Math.min(primary + sq((v + 0.19) / 0.76), secondary + sq((v - 0.24) / 0.68));
            };
            if (distance > 1) return null;
            var rng = WorldgenRandom.of(WorldgenRandom.atY(seed, y));
            int chance = body.center().vein().density() == 1 ? fill : fill - (int) (25 * distance);
            if (rng.nextInt(100) >= chance) return null;
            Role role;
            if (body.halfHeight() == 0) role = ROLES[rng.nextInt(ROLES.length)];
            else if (rng.nextInt(7) == 0) role = Role.SPREAD;
            else if (v < -0.18) role = Role.BOTTOM;
            else if (v > 0.18) role = Role.TOP;
            else role = Role.BETWEEN;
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

    private static double smooth(double value) {
        return value * value * (3.0 - 2.0 * value);
    }

    private static double lerp(double start, double end, double weight) {
        return start + (end - start) * weight;
    }
}
