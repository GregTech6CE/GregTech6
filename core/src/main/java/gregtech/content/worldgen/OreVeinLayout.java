package gregtech.content.worldgen;

import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.api.material.GTMaterial;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import gregtech.content.worldgen.GTOreVeins.OreVein;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

/** Plans centers, host-rock bands, intrusion envelopes and ore voxels by world coordinates. */
public final class OreVeinLayout {
    public static final int CELL_SIZE = 48;
    public static final int MAX_RADIUS = 34;
    /** Maximum horizontal block reach from a vein center including the irregular intrusion halo. */
    public static final int MAX_REACH = MAX_RADIUS + OreVeinSettings.MAX_INTRUSION_HALO + 1;

    public static final int BONUS_CELL_CHANCE = OreVeinSettings.DEFAULTS.bonusCellChance();
    private static final int CENTER_MARGIN = 7;
    private static final int INTRUSION_NOISE_SCALE = 4;
    private static final WorldgenRandom.Domain ADDON_RESERVE_DOMAIN = WorldgenRandom.domain("vein.addon_reserve");
    private static final WorldgenRandom.Domain REGION_DOMAIN = WorldgenRandom.domain("vein.region");
    private static final WorldgenRandom.Domain CELL_DOMAIN = WorldgenRandom.domain("vein.cell");
    private static final WorldgenRandom.Domain CENTER_DOMAIN = WorldgenRandom.domain("vein.center");
    private static final WorldgenRandom.Domain BODY_DOMAIN = WorldgenRandom.domain("vein.body");
    private static final WorldgenRandom.Domain INTRUSION_DOMAIN = WorldgenRandom.domain("vein.intrusion");

    private OreVeinLayout() {}

    /** How a fitted vein matched its declared preferred host rocks. */
    public enum HostMatch {
        UNRESTRICTED,
        EXACT,
        PROVINCE,
        INTRUSION
    }

    public enum Shape {
        VEINED,
        LAYERED,
        DIKE,
        CLUSTER;

        private static final Shape[] ALL = values();

        public static Shape forVein(String name) {
            return switch (name) {
                case "iron", "copper", "redstone", "tetrahedrite", "gold" -> VEINED;
                case "titanium", "tungstate", "nickel", "pitchblende", "monazite", "tantalum", "gt6ce:chromite" -> DIKE;
                case "platinum", "molybdenum", "diamond", "garnet", "peridot", "sapphire", "sapphire2", "trinium" ->
                    CLUSTER;
                case "apatite",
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
                        "naquadah" -> LAYERED;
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

    /**
     * Splits {@code rockBands} into contiguous sub-intervals where {@code predicate.test(y - bottomY)} holds.
     * Used by terrain fitting and offline surveys to extract exact-rock or province-matching bands.
     */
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

    public static int regionCells(List<OreVein> veins) {
        int subregional = 0;
        int shared = 0;
        for (OreVein vein : veins) {
            if (vein.subregional()) subregional++;
            if (!vein.subregional() || vein.weight() > 0) shared++;
        }
        int region = (int) Math.ceil(Math.sqrt(Math.max(2.0 * shared, veins.size() + 3.0 * subregional)));
        int quadrants = 2 * (int) Math.ceil(Math.sqrt(subregional));
        return Math.max(8, Math.max(region, quadrants));
    }

    public static final class RegionalPlan {
        private final List<OreVein> primary;
        private final List<OreVein> additions;
        private final List<OreVein> weighted;
        private final int totalWeight;
        private final WorldgenRandom.Domain domain;
        private final int cells;

        private RegionalPlan(
                List<OreVein> primary,
                List<OreVein> additions,
                List<OreVein> weighted,
                int totalWeight,
                WorldgenRandom.Domain domain) {
            this.primary = List.copyOf(primary);
            this.additions = List.copyOf(additions);
            this.weighted = List.copyOf(weighted);
            this.totalWeight = totalWeight;
            this.domain = domain;
            cells = regionCells(primary);
        }

        public int cells() {
            return cells;
        }

        public boolean includes(String name) {
            return primary.stream().anyMatch(vein -> vein.name().equals(name))
                    || additions.stream().anyMatch(vein -> vein.name().equals(name));
        }

        public List<Center> centers(long worldSeed, int regionX, int regionZ) {
            return centers(worldSeed, regionX, regionZ, OreVeinSettings.DEFAULTS);
        }

        public List<Center> centers(long worldSeed, int regionX, int regionZ, OreVeinSettings settings) {
            return regionalCenters(
                    domain == null ? worldSeed : domain.seed(worldSeed),
                    regionX,
                    regionZ,
                    cells,
                    primary,
                    additions,
                    weighted,
                    totalWeight,
                    settings.bonusCellChance());
        }
    }

    static List<RegionalPlan> regionalPlans(String dimension, List<OreVein> veins, List<OreVein> addons) {
        if (OreVeinDeclaration.END.equals(dimension)) {
            return addons.isEmpty() ? List.of() : List.of(new RegionalPlan(addons, List.of(), List.of(), 0, null));
        }
        int totalWeight = GTOreVeins.selectionWeight(dimension, veins);
        if (!OreVeinDeclaration.OVERWORLD.equals(dimension) || addons.isEmpty()) {
            return List.of(new RegionalPlan(veins, List.of(), veins, totalWeight, null));
        }

        var builtins = veins.subList(0, veins.size() - addons.size());
        int side = regionCells(builtins);
        int reserved =
                builtins.stream().mapToInt(vein -> vein.subregional() ? 4 : 1).sum();
        // Leave an empty slot for the ordinary weighted draw even when addons fill most of the grid.
        int fit = Math.min(addons.size(), Math.max(0, side * side - reserved - 1));
        var primary = new RegionalPlan(builtins, addons.subList(0, fit), veins, totalWeight, null);
        if (fit == addons.size()) return List.of(primary);
        var overflow =
                new RegionalPlan(addons.subList(fit, addons.size()), List.of(), List.of(), 0, ADDON_RESERVE_DOMAIN);
        return List.of(primary, overflow);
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

    /** Each regional vein gets a slot. Subregional veins get one slot in each quadrant. */
    private static List<Center> regionalCenters(
            long worldSeed,
            int regionX,
            int regionZ,
            int side,
            List<OreVein> veins,
            List<OreVein> additions,
            List<OreVein> weighted,
            int totalWeight,
            int bonusCellChance) {
        long regionSeed = WorldgenRandom.at(REGION_DOMAIN.seed(worldSeed), regionX, regionZ);
        var guaranteed = new OreVein[side * side];
        int[] order = cellOrder(regionSeed, side);
        int[] edges = {0, side / 2, side};
        for (OreVein vein : veins) {
            if (!vein.subregional()) continue;
            long seed = WorldgenRandom.named(regionSeed, vein.name());
            for (int x = 0; x < 2; x++) {
                for (int z = 0; z < 2; z++) {
                    int cell = subregionCell(guaranteed, seed, side, edges[x], edges[x + 1], edges[z], edges[z + 1]);
                    guaranteed[cell] = vein;
                }
            }
        }

        int slot = 0;
        for (var group : List.of(veins, additions)) {
            for (OreVein vein : group) {
                if (vein.subregional()) continue;
                while (guaranteed[order[slot]] != null) slot++;
                guaranteed[order[slot++]] = vein;
            }
        }

        var centers = new ArrayList<Center>();
        for (int cell = 0; cell < guaranteed.length; cell++) {
            int x = regionX * side + cell / side;
            int z = regionZ * side + cell % side;
            long seed = WorldgenRandom.at(CELL_DOMAIN.seed(worldSeed), x, z);
            OreVein vein = guaranteed[cell];
            if (vein != null) {
                centers.add(center(vein, x, z, seed, true));
            } else if (totalWeight > 0 && bonusCellChance > 0) {
                var rng = WorldgenRandom.of(seed);
                if (rng.nextInt(bonusCellChance) == 0) {
                    vein = selectVein(weighted, rng.nextInt(totalWeight));
                    if (vein != null) centers.add(center(vein, x, z, seed, false));
                }
            }
        }
        return centers;
    }

    private static int subregionCell(OreVein[] planned, long seed, int side, int minX, int maxX, int minZ, int maxZ) {
        int best = -1;
        long bestScore = Long.MAX_VALUE;
        for (int x = minX; x < maxX; x++) {
            for (int z = minZ; z < maxZ; z++) {
                int cell = x * side + z;
                if (planned[cell] != null) continue;
                long dx = 2L * x - minX - maxX + 1;
                long dz = 2L * z - minZ - maxZ + 1;
                long score =
                        (dx * dx + dz * dz) * 8 + WorldgenRandom.of(seed, x, z).nextInt(32);
                if (score >= bestScore) continue;
                best = cell;
                bestScore = score;
            }
        }
        return best;
    }

    /** Weighted draw for a single cell in dimensions without regional placement. */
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

    public record Center(OreVein vein, int x, int z, long seed, boolean guaranteed) {
        public int radius() {
            return 5 + Math.min(MAX_RADIUS - 5, (int) (2L * vein.size() / 3));
        }

        /** Largest continuous usable band in a column, clipped to the vein's allowed depths. */
        public Body fit(int x, int z, HeightRange range, List<HeightRange> bands, boolean reserve) {
            if (bands.isEmpty()) return null;
            int surface = bands.get(bands.size() - 1).max();
            return fit(x, z, range, bands, surface, reserve, HostMatch.UNRESTRICTED, null, 0);
        }

        /**
         * Largest continuous usable band in {@code bands} using the column's actual terrain {@code surfaceY},
         * recording how the vein matched its preferred host rocks.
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
            var body = new Center(vein, x, z, seed, guaranteed).body(best);
            return body == null ? null : body.withHostMatch(hostMatch, intrusionHost, intrusionThickness);
        }

        public Body body(HeightRange band) {
            if (band.isEmpty()) return null;
            int low = band.min();
            int high = band.max();
            Shape shape = Shape.forVein(vein.name());
            int maxHalfHeight = switch (shape) {
                case VEINED -> 9;
                case LAYERED -> 7;
                case DIKE -> 18;
                case CLUSTER -> 11;
            };
            int halfHeight = Math.min(maxHalfHeight, (high - low) / 2);
            var rng = BODY_DOMAIN.rng(seed);
            int y = low + halfHeight + rng.nextInt(high - low - 2 * halfHeight + 1);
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
            int intrusionThickness) {
        public Body(Center center, Shape shape, int radius, int centerY, int halfHeight, double cos, double sin) {
            this(center, shape, radius, centerY, halfHeight, cos, sin, HostMatch.UNRESTRICTED, null, 0);
        }

        public Body withHostMatch(HostMatch match, String host, int thickness) {
            int clamped = match == HostMatch.INTRUSION && host != null
                    ? Math.max(0, Math.min(OreVeinSettings.MAX_INTRUSION_HALO, thickness))
                    : 0;
            String effectiveHost = clamped > 0 ? host : null;
            return new Body(center, shape, radius, centerY, halfHeight, cos, sin, match, effectiveHost, clamped);
        }

        public boolean isIntrusive() {
            return hostMatch == HostMatch.INTRUSION && intrusionHost != null && intrusionThickness > 0;
        }

        /** Maximum block padding beyond the vein shape needed to contain the irregular intrusion halo. */
        public int haloMargin() {
            return isIntrusive() ? intrusionThickness + 1 : 0;
        }

        /** Maximum horizontal reach from {@code center} (ore body plus any intrusion wall-rock envelope). */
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
         * Whether {@code (x, y, z)} lies inside this vein's irregular intrusive wall-rock envelope.
         * Thickness varies smoothly in {@code [t - 1, t + 1]} (2..4 blocks for default {@code t = 3})
         * around every axis of the ore body and is strictly contained within {@link #reach()} and
         * {@code [haloMinY(), haloMaxY()]}.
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
                double coreLimit = 1.0 + localT;
                if (Math.abs(dxBlocks) <= coreLimit
                        && Math.abs(dzBlocks) <= coreLimit
                        && Math.abs(y - centerY) <= coreLimit) {
                    return true;
                }
            }
            double uBlocks = dxBlocks * cos + dzBlocks * sin;
            double wBlocks = dzBlocks * cos - dxBlocks * sin;
            double uc = Math.max(-1.0, Math.min(1.0, uBlocks / radius));
            double wc = Math.max(-1.0, Math.min(1.0, wBlocks / radius));
            double hh = Math.max(1, halfHeight);
            double dy = y - centerY;
            return switch (shape) {
                case VEINED -> {
                    double wiggle = 0.17 * Math.sin(4.0 * uc) * radius;
                    double shift = 0.32 * Math.sin(3.7 * uc) * hh;
                    double p = sq(uBlocks / (radius + localT))
                            + sq((wBlocks - wiggle) / (0.24 * radius + localT))
                            + sq((dy - shift) / (0.62 * hh + localT));
                    double s = sq(uBlocks / (0.85 * radius + localT))
                            + sq((wBlocks + wiggle + 0.18 * uBlocks) / (0.19 * radius + localT))
                            + sq((dy - shift + 0.16 * hh) / (0.53 * hh + localT));
                    yield Math.min(p, s) <= 1.0;
                }
                case LAYERED -> {
                    double shift = 0.42 * uc * hh;
                    yield sq(uBlocks / (radius + localT))
                                    + sq(wBlocks / (0.71 * radius + localT))
                                    + sq((dy - shift) / (0.57 * hh + localT))
                            <= 1.0;
                }
                case DIKE -> {
                    double shift = 0.21 * wc * hh;
                    yield sq(uBlocks / (0.23 * radius + localT))
                                    + sq(wBlocks / (0.88 * radius + localT))
                                    + sq((dy - shift) / (0.90 * hh + localT))
                            <= 1.0;
                }
                case CLUSTER -> {
                    double shift = 0.18 * uc * hh;
                    double p = sq((uBlocks + 0.34 * radius) / (0.57 * radius + localT))
                            + sq((wBlocks + 0.13 * radius) / (0.53 * radius + localT))
                            + sq((dy - shift + 0.19 * hh) / (0.76 * hh + localT));
                    double s1 = sq((uBlocks - 0.28 * radius) / (0.59 * radius + localT))
                            + sq((wBlocks - 0.16 * radius) / (0.56 * radius + localT))
                            + sq((dy - shift - 0.24 * hh) / (0.68 * hh + localT));
                    double s2 = sq(uBlocks / (0.47 * radius + localT))
                            + sq((wBlocks + 0.27 * radius) / (0.46 * radius + localT))
                            + sq((dy - shift - 0.24 * hh) / (0.68 * hh + localT));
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
            double spread = Math.min(1.0, intrusionThickness * 0.5);
            return intrusionThickness + jitter * spread;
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
                fill = 43 + 6 * Math.min(6, density);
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
            return (distance >= 0.68 ? FRINGE : CORE)[role.ordinal()];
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
