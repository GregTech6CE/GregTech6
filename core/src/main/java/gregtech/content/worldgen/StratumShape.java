package gregtech.content.worldgen;

/**
 * Shared 3D geological stratum geometry used by both ore-vein wall-rock host bands and pure GT rock bands.
 *
 * <p>Produces elongated, tilted, domain-warped multi-lamina geological forms — sedimentary stratified
 * sheets ({@link Form#SLAB}), folded bifurcating metamorphic ribbons ({@link Form#BAND}), and steep
 * narrow igneous dikes with a thin lateral sill ({@link Form#DIKE}) — replacing compact rounded blobs.
 */
public final class StratumShape {
    private static final int WARP_NOISE_SCALE = 16;
    private static final int EDGE_NOISE_SCALE = 4;
    private static final double EDGE_JITTER = 0.14;
    private static final double EDGE_MIN = 1.0 - EDGE_JITTER;
    private static final double EDGE_MAX = 1.0 + EDGE_JITTER;
    private static final double EDGE_MIN_SQ_SAFE = EDGE_MIN * EDGE_MIN - 1.0e-7;
    private static final double EDGE_MAX_SQ_SAFE = EDGE_MAX * EDGE_MAX + 1.0e-7;
    private static final double[] SMOOTH_16 = smoothTable(WARP_NOISE_SCALE);
    private static final double[] SMOOTH_4 = smoothTable(EDGE_NOISE_SCALE);
    private static final WorldgenRandom.Domain WARP_Y_DOMAIN = WorldgenRandom.domain("stratum.warp.y");

    private StratumShape() {}

    /** Geological form family governing aspect ratio, layering, folding and dip. */
    public enum Form {
        /** Tilted multi-lamina sedimentary sheet (Limestone, Shale, Tuff). */
        SLAB,
        /** Elongated folded and bifurcating metamorphic ribbon (Marble, Slate, Quartzite, Schists). */
        BAND,
        /** Steep narrow igneous dike paired with a thin lateral sill (Granites, Komatiite, Kimberlite, Basalt). */
        DIKE
    }

    /** Selects a geologically matching stratum form for a vein wall-rock host and vein shape. */
    public static Form formForHostRock(String hostRock, OreVeinLayout.Shape veinShape) {
        if (hostRock == null) return Form.BAND;
        return switch (hostRock) {
            case "Limestone", "Shale", "Tuff" -> Form.SLAB;
            case "Marble", "Slate", "Quartzite", "Greenschist", "Blueschist" -> Form.BAND;
            case "GraniteBlack", "GraniteRed", "Komatiite", "Kimberlite", "Basalt" ->
                veinShape == OreVeinLayout.Shape.LAYERED ? Form.BAND : Form.DIKE;
            case "Granite", "Diorite", "Andesite" ->
                veinShape == OreVeinLayout.Shape.DIKE || veinShape == OreVeinLayout.Shape.CLUSTER
                        ? Form.DIKE
                        : Form.BAND;
            default -> Form.BAND;
        };
    }

    /**
     * Pure 2D horizontal oriented bounding box of a {@link Ribbon}, independent of vertical terrain fitting
     * ({@code centerY}, {@code halfHeight}, {@code dip}, {@code crossDip}).
     */
    public record HorizontalBounds(
            double centerX,
            double centerZ,
            double cos,
            double sin,
            double maxU,
            double maxW,
            int boundX,
            int boundZ,
            int reach) {
        public static HorizontalBounds of(
                Form form,
                double centerX,
                double centerZ,
                double cos,
                double sin,
                double halfLength,
                double halfWidth) {
            double l = Math.max(2.0, halfLength);
            double w = Math.max(2.0, halfWidth);
            double warpW = warpAmpW(form, w);
            double maxU = computeMaxU(form, l, w);
            double maxW = computeMaxW(form, l, w, warpW);
            int boundX = (int) Math.ceil(Math.abs(cos) * maxU + Math.abs(sin) * maxW);
            int boundZ = (int) Math.ceil(Math.abs(sin) * maxU + Math.abs(cos) * maxW);
            int reach = (int) Math.ceil(Math.hypot(maxU, maxW));
            return new HorizontalBounds(centerX, centerZ, cos, sin, maxU, maxW, boundX, boundZ, reach);
        }

        public int minBlockX() {
            return (int) Math.floor(centerX) - boundX;
        }

        public int maxBlockX() {
            return (int) Math.ceil(centerX) + boundX;
        }

        public int minBlockZ() {
            return (int) Math.floor(centerZ) - boundZ;
        }

        public int maxBlockZ() {
            return (int) Math.ceil(centerZ) + boundZ;
        }

        public boolean intersectsArea(int minX, int minZ, int maxX, int maxZ) {
            return StratumShape.intersectsObb(
                    centerX, centerZ, cos, sin, maxU, maxW, boundX, boundZ, minX, minZ, maxX, maxZ);
        }
    }

    static double warpAmpW(Form form, double w) {
        return switch (form) {
            case SLAB -> 0.16 * w;
            case BAND -> 0.24 * w;
            case DIKE -> 0.16 * w;
        };
    }

    static double warpAmpY(Form form, double h) {
        return switch (form) {
            case SLAB -> 0.34 * h;
            case BAND -> 0.38 * h;
            case DIKE -> 0.20 * h;
        };
    }

    static double computeMaxU(Form form, double l, double w) {
        return switch (form) {
            case SLAB -> Math.max(l * EDGE_MAX, 0.30 * l + 0.76 * l * EDGE_MAX);
            case BAND -> {
                double mainU = l * EDGE_MAX;
                double branchU = 0.96 * (0.14 * l + 0.78 * l * EDGE_MAX) + 0.28 * (1.05 * w);
                yield Math.max(mainU, branchU);
            }
            case DIKE -> Math.max(l * EDGE_MAX, 0.18 * l + 0.82 * l * EDGE_MAX);
        };
    }

    static double computeMaxW(Form form, double l, double w, double warpW) {
        return switch (form) {
            case SLAB -> Math.max(w * EDGE_MAX, 0.22 * w + 0.78 * w * EDGE_MAX) + warpW;
            case BAND -> {
                double mainW = 0.85 * w * EDGE_MAX + 0.26 * w + warpW;
                double branchW = 0.29 * l + 1.05 * w + warpW;
                yield Math.max(mainW, branchW);
            }
            case DIKE -> {
                double mainW = 0.72 * w * EDGE_MAX + 0.24 * w + warpW;
                double sillW = 0.55 * w + 1.35 * w * EDGE_MAX + warpW;
                yield Math.max(mainW, sillW);
            }
        };
    }

    static boolean intersectsObb(
            double centerX,
            double centerZ,
            double cos,
            double sin,
            double maxU,
            double maxW,
            int boundX,
            int boundZ,
            int minX,
            int minZ,
            int maxX,
            int maxZ) {
        if (maxX < (int) Math.floor(centerX) - boundX
                || minX > (int) Math.ceil(centerX) + boundX
                || maxZ < (int) Math.floor(centerZ) - boundZ
                || minZ > (int) Math.ceil(centerZ) + boundZ) {
            return false;
        }
        double x0 = minX - centerX;
        double x1 = maxX - centerX;
        double z0 = minZ - centerZ;
        double z1 = maxZ - centerZ;
        double uMin = Math.min(x0 * cos, x1 * cos) + Math.min(z0 * sin, z1 * sin);
        double uMax = Math.max(x0 * cos, x1 * cos) + Math.max(z0 * sin, z1 * sin);
        if (uMax < -maxU || uMin > maxU) return false;
        double wMin = Math.min(z0 * cos, z1 * cos) + Math.min(-x0 * sin, -x1 * sin);
        double wMax = Math.max(z0 * cos, z1 * cos) + Math.max(-x0 * sin, -x1 * sin);
        return wMax >= -maxW && wMin <= maxW;
    }

    /**
     * Precomputed immutable 3D stratum ribbon with tight rotated and axis-aligned bounds for fast
     * chunk culling and zero-allocation voxel queries.
     */
    public record Ribbon(
            Form form,
            double centerX,
            double centerY,
            double centerZ,
            double cos,
            double sin,
            double halfLength,
            double halfWidth,
            double halfHeight,
            double dip,
            double crossDip,
            double warpAmpW,
            double warpAmpY,
            long warpSeed,
            long edgeSeed,
            double maxU,
            double maxW,
            int boundX,
            int boundZ,
            int minY,
            int maxY,
            int reach) {

        public static Ribbon of(
                Form form,
                double centerX,
                double centerY,
                double centerZ,
                double cos,
                double sin,
                double halfLength,
                double halfWidth,
                double halfHeight,
                double dip,
                double crossDip,
                long warpSeed,
                long edgeSeed) {
            double l = Math.max(2.0, halfLength);
            double w = Math.max(2.0, halfWidth);
            double h = Math.max(2.0, halfHeight);
            double warpW = StratumShape.warpAmpW(form, w);
            double warpY = StratumShape.warpAmpY(form, h);
            double maxU = computeMaxU(form, l, w);
            double maxW = computeMaxW(form, l, w, warpW);
            double dipDrop = (Math.abs(dip) * (maxU / l) + Math.abs(crossDip) * (maxW / w)) * h;
            double maxVert = switch (form) {
                case SLAB -> (0.82 + 0.62 * EDGE_MAX) * h + dipDrop + warpY;
                case BAND -> Math.max(EDGE_MAX + 0.34, 0.55 + 0.72 * EDGE_MAX) * h + dipDrop + warpY;
                case DIKE -> Math.max(EDGE_MAX, 0.38 + 0.36 * EDGE_MAX) * h + dipDrop + warpY;
            };
            int boundX = (int) Math.ceil(Math.abs(cos) * maxU + Math.abs(sin) * maxW);
            int boundZ = (int) Math.ceil(Math.abs(sin) * maxU + Math.abs(cos) * maxW);
            int reach = (int) Math.ceil(Math.hypot(maxU, maxW));
            int minY = (int) Math.floor(centerY - maxVert);
            int maxY = (int) Math.ceil(centerY + maxVert);
            return new Ribbon(
                    form, centerX, centerY, centerZ, cos, sin, l, w, h, dip, crossDip, warpW, warpY, warpSeed, edgeSeed,
                    maxU, maxW, boundX, boundZ, minY, maxY, reach);
        }

        public int minBlockX() {
            return (int) Math.floor(centerX) - boundX;
        }

        public int maxBlockX() {
            return (int) Math.ceil(centerX) + boundX;
        }

        public int minBlockZ() {
            return (int) Math.floor(centerZ) - boundZ;
        }

        public int maxBlockZ() {
            return (int) Math.ceil(centerZ) + boundZ;
        }

        /**
         * Exact separating-axis test between the axis-aligned horizontal rectangle {@code [minX..maxX] × [minZ..maxZ]}
         * and this ribbon's oriented horizontal bounding box {@code [-maxU..maxU] × [-maxW..maxW]}.
         */
        public boolean intersectsArea(int minX, int minZ, int maxX, int maxZ) {
            return StratumShape.intersectsObb(
                    centerX, centerZ, cos, sin, maxU, maxW, boundX, boundZ, minX, minZ, maxX, maxZ);
        }

        /** Whether column {@code (x, z)} lies inside this ribbon's oriented horizontal bounding box. */
        public boolean containsHorizontalBounds(int x, int z) {
            double dx = x - centerX;
            double dz = z - centerZ;
            if (Math.abs(dx) > boundX || Math.abs(dz) > boundZ) return false;
            double u = dx * cos + dz * sin;
            if (Math.abs(u) > maxU) return false;
            double w = dz * cos - dx * sin;
            return Math.abs(w) <= maxW;
        }

        /** Whether at least one integer voxel {@code (x, y, z)} in this ribbon's vertical span lies inside the stratum. */
        public boolean containsColumn(int x, int z) {
            return containsColumn(x, z, minY, maxY);
        }

        /** Whether at least one integer voxel {@code (x, y, z)} within {@code [loY..hiY]} lies inside the stratum. */
        public boolean containsColumn(int x, int z, int loY, int hiY) {
            var scanner = new ColumnScanner();
            if (!scanner.reset(this, x, z, loY, hiY)) return false;
            int lo = scanner.minY();
            int hi = scanner.maxY();
            int midY = Math.max(lo, Math.min(hi, (int) Math.round(scanner.baseY())));
            if (scanner.contains(midY)) return true;
            for (int y = lo; y <= hi; y++) {
                if (y != midY && scanner.contains(y)) return true;
            }
            return false;
        }

        /**
         * Samples an integer column {@code {x, z}} along this ribbon's rotated {@code (u, w)} frame that is
         * guaranteed to contain at least one stratum voxel and lie inside {@link #intersectsArea} for its chunk.
         */
        public int[] sampleColumn(java.util.SplittableRandom rng, double uFraction, double wFraction) {
            double uSpan = Math.max(1.0, halfLength * uFraction);
            double wSpan = Math.max(1.0, halfWidth * wFraction);
            for (int tries = 0; tries < 24; tries++) {
                double u = (rng.nextDouble() * 2.0 - 1.0) * uSpan;
                double w = (rng.nextDouble() * 2.0 - 1.0) * wSpan;
                int tx = (int) Math.round(centerX + u * cos - w * sin);
                int tz = (int) Math.round(centerZ + u * sin + w * cos);
                if (containsColumn(tx, tz)) return new int[] {tx, tz};
            }
            int cx = (int) Math.round(centerX);
            int cz = (int) Math.round(centerZ);
            if (containsColumn(cx, cz)) return new int[] {cx, cz};
            for (int r = 1; r <= 3; r++) {
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        if (Math.abs(dx) != r && Math.abs(dz) != r) continue;
                        if (containsColumn(cx + dx, cz + dz)) return new int[] {cx + dx, cz + dz};
                    }
                }
            }
            return new int[] {cx, cz};
        }

        /** Whether integer voxel {@code (x, y, z)} lies inside this domain-warped geological stratum. */
        public boolean contains(int x, int y, int z) {
            return normalizedDistance(x, y, z) <= 1.0;
        }

        /**
         * Normalized interior distance squared in {@code [0, 1]} for voxels inside this stratum,
         * or a value {@code > 1.0} when outside.
         */
        public double normalizedDistance(int x, int y, int z) {
            if (y < minY || y > maxY) return 2.0;
            double dx = x - centerX;
            double dz = z - centerZ;
            if (Math.abs(dx) > boundX || Math.abs(dz) > boundZ) return 2.0;
            double u = dx * cos + dz * sin;
            if (Math.abs(u) > maxU) return 2.0;
            double w = dz * cos - dx * sin;
            if (Math.abs(w) > maxW) return 2.0;

            double warpW = warpAmpW * valueNoise3D(warpSeed, x, y, z, WARP_NOISE_SCALE);
            double warpY = warpAmpY * valueNoise3D(WARP_Y_DOMAIN.seed(warpSeed), x, y, z, WARP_NOISE_SCALE);
            double edge = 1.0 + EDGE_JITTER * valueNoise3D(edgeSeed, x, y, z, EDGE_NOISE_SCALE);

            double uc = Math.max(-1.2, Math.min(1.2, u / halfLength));
            double wc = Math.max(-1.2, Math.min(1.2, w / halfWidth));
            double wW = w - warpW;
            double dyW = (y - centerY) - (dip * uc + crossDip * wc) * halfHeight - warpY;

            return switch (form) {
                case SLAB -> slabDistance(u, wW, dyW, edge);
                case BAND -> bandDistance(u, uc, wW, dyW, edge);
                case DIKE -> dikeDistance(u, wW, dyW, edge);
            };
        }

        private double slabDistance(double u, double wW, double dyW, double edge) {
            double lE = halfLength * edge;
            double wE = halfWidth * edge;
            double hE = halfHeight * edge;
            double main = sq(u / lE) + sq(wW / wE) + sq(dyW / hE);
            double lSub = 0.76 * lE;
            double wSub = 0.78 * wE;
            double hSub = 0.62 * hE;
            double upper = sq((u - 0.28 * halfLength) / lSub)
                    + sq((wW - 0.22 * halfWidth) / wSub)
                    + sq((dyW - 0.82 * halfHeight) / hSub);
            double lower = sq((u + 0.30 * halfLength) / lSub)
                    + sq((wW + 0.20 * halfWidth) / wSub)
                    + sq((dyW + 0.82 * halfHeight) / hSub);
            return Math.min(main, Math.min(upper, lower));
        }

        private double bandDistance(double u, double uc, double wW, double dyW, double edge) {
            double foldW = 0.26 * halfWidth * Math.sin(3.4 * uc);
            double foldY = 0.34 * halfHeight * Math.sin(3.0 * uc);
            return bandDistanceWithFold(u, foldW, foldY, wW, dyW, edge);
        }

        private double bandDistanceWithFold(double u, double foldW, double foldY, double wW, double dyW, double edge) {
            double lE = halfLength * edge;
            double wE = halfWidth * edge;
            double hE = halfHeight * edge;
            double main = sq(u / lE) + sq((wW - foldW) / (0.85 * wE)) + sq((dyW - foldY) / hE);
            // Secondary bifurcating ribbon splayed by ~16 degrees and vertically stepped.
            double uB = u * 0.96 + wW * 0.28;
            double wB = wW * 0.96 - u * 0.28;
            double branch = sq((uB - 0.14 * halfLength) / (0.78 * lE))
                    + sq((wB + 0.18 * halfWidth + 0.6 * foldW) / (0.62 * wE))
                    + sq((dyW + 0.55 * halfHeight) / (0.72 * hE));
            return Math.min(main, branch);
        }

        private double dikeDistance(double u, double wW, double dyW, double edge) {
            double lE = halfLength * edge;
            double wE = halfWidth * edge;
            double hE = halfHeight * edge;
            double tiltW = 0.22 * halfWidth * Math.max(-1.1, Math.min(1.1, dyW / halfHeight));
            double dike = sq(u / lE) + sq((wW - tiltW) / (0.72 * wE)) + sq(dyW / hE);
            // Thin horizontal sill projecting from one flank of the steep dike.
            double sill = sq((u - 0.18 * halfLength) / (0.82 * lE))
                    + sq((wW - 0.55 * halfWidth) / (1.35 * wE))
                    + sq((dyW - 0.38 * halfHeight) / (0.36 * hE));
            return Math.min(dike, sill);
        }
    }

    /**
     * Reusable zero-allocation column evaluator for {@link Ribbon}.
     *
     * <p>Precomputes column invariants ({@code u, w, dipOffset, foldW, foldY}), tightens the feasible vertical
     * range {@code [minY..maxY]}, reuses 4-scalar {@code (near0, near1, far0, far1)} lattice planes across
     * {@code y} in exact {@link #valueNoise3D} floating-point order, and skips {@code edge} (scale 4) noise
     * whenever the unit-edge distance already classifies the voxel as strictly inside or outside.
     */
    public static final class ColumnScanner {
        private Ribbon ribbon;
        private int x;
        private int z;
        private double u;
        private double w;
        private double dipOffset;
        private double foldW;
        private double foldY;
        private int colMinY = 1;
        private int colMaxY = 0;

        // Warp (scale = 16) column state: warpW & warpY share (gx, gz, fx, fz, gy).
        private boolean warpColReady;
        private double warpFx;
        private double warpFz;
        private long ww00, ww10, ww01, ww11;
        private long wy00, wy10, wy01, wy11;
        private int warpGy = Integer.MIN_VALUE;
        private double wwNear0, wwNear1, wwFar0, wwFar1;
        private double wyNear0, wyNear1, wyFar0, wyFar1;

        // Edge (scale = 4) column state, initialized lazily only inside the thin boundary crust.
        private boolean edgeColReady;
        private double edgeFx;
        private double edgeFz;
        private long e00, e10, e01, e11;
        private int edgeGy = Integer.MIN_VALUE;
        private double eNear0, eNear1, eFar0, eFar1;

        /**
         * Resets this scanner for column {@code (x, z)} clamped to {@code [loY..hiY]}.
         *
         * @return {@code true} if at least one integer {@code y} in {@code [minY()..maxY()]} can lie inside the ribbon.
         */
        public boolean reset(Ribbon ribbon, int x, int z, int loY, int hiY) {
            this.ribbon = ribbon;
            this.x = x;
            this.z = z;
            this.warpColReady = false;
            this.edgeColReady = false;
            this.warpGy = Integer.MIN_VALUE;
            this.edgeGy = Integer.MIN_VALUE;

            int clampLo = Math.max(ribbon.minY, loY);
            int clampHi = Math.min(ribbon.maxY, hiY);
            if (clampLo > clampHi) {
                colMinY = 1;
                colMaxY = 0;
                return false;
            }
            double dx = x - ribbon.centerX;
            double dz = z - ribbon.centerZ;
            if (Math.abs(dx) > ribbon.boundX || Math.abs(dz) > ribbon.boundZ) {
                colMinY = 1;
                colMaxY = 0;
                return false;
            }
            double u = dx * ribbon.cos + dz * ribbon.sin;
            if (Math.abs(u) > ribbon.maxU) {
                colMinY = 1;
                colMaxY = 0;
                return false;
            }
            double w = dz * ribbon.cos - dx * ribbon.sin;
            if (Math.abs(w) > ribbon.maxW) {
                colMinY = 1;
                colMaxY = 0;
                return false;
            }
            this.u = u;
            this.w = w;

            double l = ribbon.halfLength;
            double wH = ribbon.halfWidth;
            double h = ribbon.halfHeight;
            double uc = Math.max(-1.2, Math.min(1.2, u / l));
            double wc = Math.max(-1.2, Math.min(1.2, w / wH));
            this.dipOffset = (ribbon.dip * uc + ribbon.crossDip * wc) * h;

            double lM = l * EDGE_MAX;
            double wM = wH * EDGE_MAX;
            double hM = h * EDGE_MAX;
            double warpW = ribbon.warpAmpW;
            double dyMin = Double.POSITIVE_INFINITY;
            double dyMax = Double.NEGATIVE_INFINITY;

            switch (ribbon.form) {
                case SLAB -> {
                    double rMain = 1.0 + 1.0e-7 - sq(u / lM) - sq(minAbs(w, warpW) / wM);
                    if (rMain >= 0.0) {
                        double s = hM * Math.sqrt(rMain);
                        dyMin = -s;
                        dyMax = s;
                    }
                    double lSub = 0.76 * lM;
                    double wSub = 0.78 * wM;
                    double hSub = 0.62 * hM;
                    double rUp = 1.0 + 1.0e-7 - sq((u - 0.28 * l) / lSub) - sq(minAbs(w - 0.22 * wH, warpW) / wSub);
                    if (rUp >= 0.0) {
                        double s = hSub * Math.sqrt(rUp);
                        double c = 0.82 * h;
                        if (c - s < dyMin) dyMin = c - s;
                        if (c + s > dyMax) dyMax = c + s;
                    }
                    double rLo = 1.0 + 1.0e-7 - sq((u + 0.30 * l) / lSub) - sq(minAbs(w + 0.20 * wH, warpW) / wSub);
                    if (rLo >= 0.0) {
                        double s = hSub * Math.sqrt(rLo);
                        double c = -0.82 * h;
                        if (c - s < dyMin) dyMin = c - s;
                        if (c + s > dyMax) dyMax = c + s;
                    }
                }
                case BAND -> {
                    double fw = 0.26 * wH * Math.sin(3.4 * uc);
                    double fy = 0.34 * h * Math.sin(3.0 * uc);
                    this.foldW = fw;
                    this.foldY = fy;
                    double rMain = 1.0 + 1.0e-7 - sq(u / lM) - sq(minAbs(w - fw, warpW) / (0.85 * wM));
                    if (rMain >= 0.0) {
                        double s = hM * Math.sqrt(rMain);
                        dyMin = fy - s;
                        dyMax = fy + s;
                    }
                    double uBCenter = u * 0.96 + w * 0.28 - 0.14 * l;
                    double wBCenter = w * 0.96 - u * 0.28 + 0.18 * wH + 0.6 * fw;
                    double rBranch = 1.0
                            + 1.0e-7
                            - sq(minAbs(uBCenter, 0.28 * warpW) / (0.78 * lM))
                            - sq(minAbs(wBCenter, 0.96 * warpW) / (0.62 * wM));
                    if (rBranch >= 0.0) {
                        double s = 0.72 * hM * Math.sqrt(rBranch);
                        double c = -0.55 * h;
                        if (c - s < dyMin) dyMin = c - s;
                        if (c + s > dyMax) dyMax = c + s;
                    }
                }
                case DIKE -> {
                    double rDike = 1.0 + 1.0e-7 - sq(u / lM) - sq(minAbs(w, warpW + 0.242 * wH) / (0.72 * wM));
                    if (rDike >= 0.0) {
                        double s = hM * Math.sqrt(rDike);
                        dyMin = -s;
                        dyMax = s;
                    }
                    double rSill = 1.0
                            + 1.0e-7
                            - sq((u - 0.18 * l) / (0.82 * lM))
                            - sq(minAbs(w - 0.55 * wH, warpW) / (1.35 * wM));
                    if (rSill >= 0.0) {
                        double s = 0.36 * hM * Math.sqrt(rSill);
                        double c = 0.38 * h;
                        if (c - s < dyMin) dyMin = c - s;
                        if (c + s > dyMax) dyMax = c + s;
                    }
                }
            }

            if (dyMin > dyMax) {
                colMinY = 1;
                colMaxY = 0;
                return false;
            }
            double baseY = ribbon.centerY + dipOffset;
            int min = Math.max(clampLo, (int) Math.floor(baseY + dyMin - ribbon.warpAmpY));
            int max = Math.min(clampHi, (int) Math.ceil(baseY + dyMax + ribbon.warpAmpY));
            colMinY = min;
            colMaxY = max;
            return min <= max;
        }

        public int minY() {
            return colMinY;
        }

        public int maxY() {
            return colMaxY;
        }

        double baseY() {
            return ribbon.centerY + dipOffset;
        }

        /** Whether voxel {@code (x, y, z)} lies inside the stratum; bit-exact equivalent to {@link Ribbon#contains}. */
        public boolean contains(int y) {
            if (y < colMinY || y > colMaxY) return false;
            advanceWarp(y);
            double fy = SMOOTH_16[y & 15];
            double nW = 2.0 * lerp(lerp(wwNear0, wwNear1, fy), lerp(wwFar0, wwFar1, fy), warpFz) - 1.0;
            double nY = 2.0 * lerp(lerp(wyNear0, wyNear1, fy), lerp(wyFar0, wyFar1, fy), warpFz) - 1.0;
            double wW = w - ribbon.warpAmpW * nW;
            double dyW = (y - ribbon.centerY) - dipOffset - ribbon.warpAmpY * nY;
            double d1 = distanceAtEdge(wW, dyW, 1.0);
            if (d1 > EDGE_MAX_SQ_SAFE) return false;
            if (d1 < EDGE_MIN_SQ_SAFE) return true;
            double edge = 1.0 + EDGE_JITTER * evalEdgeNoise(y);
            return distanceAtEdge(wW, dyW, edge) <= 1.0;
        }

        /** Normalized interior distance squared; matches {@link Ribbon#normalizedDistance} on every interior voxel. */
        public double normalizedDistance(int y) {
            if (y < colMinY || y > colMaxY) return 2.0;
            advanceWarp(y);
            double fy = SMOOTH_16[y & 15];
            double nW = 2.0 * lerp(lerp(wwNear0, wwNear1, fy), lerp(wwFar0, wwFar1, fy), warpFz) - 1.0;
            double nY = 2.0 * lerp(lerp(wyNear0, wyNear1, fy), lerp(wyFar0, wyFar1, fy), warpFz) - 1.0;
            double wW = w - ribbon.warpAmpW * nW;
            double dyW = (y - ribbon.centerY) - dipOffset - ribbon.warpAmpY * nY;
            double d1 = distanceAtEdge(wW, dyW, 1.0);
            if (d1 > EDGE_MAX_SQ_SAFE) return d1 / (EDGE_MAX * EDGE_MAX);
            double edge = 1.0 + EDGE_JITTER * evalEdgeNoise(y);
            return distanceAtEdge(wW, dyW, edge);
        }

        private double distanceAtEdge(double wW, double dyW, double edge) {
            return switch (ribbon.form) {
                case SLAB -> ribbon.slabDistance(u, wW, dyW, edge);
                case BAND -> ribbon.bandDistanceWithFold(u, foldW, foldY, wW, dyW, edge);
                case DIKE -> ribbon.dikeDistance(u, wW, dyW, edge);
            };
        }

        private void advanceWarp(int y) {
            if (!warpColReady) {
                int gx = x >> 4;
                int gz = z >> 4;
                warpFx = SMOOTH_16[x & 15];
                warpFz = SMOOTH_16[z & 15];
                long ws = ribbon.warpSeed;
                ww00 = WorldgenRandom.at(ws, gx, gz);
                ww10 = WorldgenRandom.at(ws, gx + 1, gz);
                ww01 = WorldgenRandom.at(ws, gx, gz + 1);
                ww11 = WorldgenRandom.at(ws, gx + 1, gz + 1);
                long wys = WARP_Y_DOMAIN.seed(ws);
                wy00 = WorldgenRandom.at(wys, gx, gz);
                wy10 = WorldgenRandom.at(wys, gx + 1, gz);
                wy01 = WorldgenRandom.at(wys, gx, gz + 1);
                wy11 = WorldgenRandom.at(wys, gx + 1, gz + 1);
                warpColReady = true;
            }
            int gy = y >> 4;
            if (gy == warpGy) return;
            double fx = warpFx;
            if (gy == warpGy + 1) {
                wwNear0 = wwNear1;
                wwFar0 = wwFar1;
                wyNear0 = wyNear1;
                wyFar0 = wyFar1;
                int gy1 = gy + 1;
                wwNear1 = lerp(
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(ww00, gy1)),
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(ww10, gy1)),
                        fx);
                wwFar1 = lerp(
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(ww01, gy1)),
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(ww11, gy1)),
                        fx);
                wyNear1 = lerp(
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(wy00, gy1)),
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(wy10, gy1)),
                        fx);
                wyFar1 = lerp(
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(wy01, gy1)),
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(wy11, gy1)),
                        fx);
            } else if (gy == warpGy - 1) {
                wwNear1 = wwNear0;
                wwFar1 = wwFar0;
                wyNear1 = wyNear0;
                wyFar1 = wyFar0;
                wwNear0 = lerp(
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(ww00, gy)),
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(ww10, gy)),
                        fx);
                wwFar0 = lerp(
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(ww01, gy)),
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(ww11, gy)),
                        fx);
                wyNear0 = lerp(
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(wy00, gy)),
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(wy10, gy)),
                        fx);
                wyFar0 = lerp(
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(wy01, gy)),
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(wy11, gy)),
                        fx);
            } else {
                int gy1 = gy + 1;
                wwNear0 = lerp(
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(ww00, gy)),
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(ww10, gy)),
                        fx);
                wwNear1 = lerp(
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(ww00, gy1)),
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(ww10, gy1)),
                        fx);
                wwFar0 = lerp(
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(ww01, gy)),
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(ww11, gy)),
                        fx);
                wwFar1 = lerp(
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(ww01, gy1)),
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(ww11, gy1)),
                        fx);
                wyNear0 = lerp(
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(wy00, gy)),
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(wy10, gy)),
                        fx);
                wyNear1 = lerp(
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(wy00, gy1)),
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(wy10, gy1)),
                        fx);
                wyFar0 = lerp(
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(wy01, gy)),
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(wy11, gy)),
                        fx);
                wyFar1 = lerp(
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(wy01, gy1)),
                        WorldgenRandom.unitDouble(WorldgenRandom.atY(wy11, gy1)),
                        fx);
            }
            warpGy = gy;
        }

        private double evalEdgeNoise(int y) {
            if (!edgeColReady) {
                int gx = x >> 2;
                int gz = z >> 2;
                edgeFx = SMOOTH_4[x & 3];
                edgeFz = SMOOTH_4[z & 3];
                long es = ribbon.edgeSeed;
                e00 = WorldgenRandom.at(es, gx, gz);
                e10 = WorldgenRandom.at(es, gx + 1, gz);
                e01 = WorldgenRandom.at(es, gx, gz + 1);
                e11 = WorldgenRandom.at(es, gx + 1, gz + 1);
                edgeColReady = true;
            }
            int gy = y >> 2;
            if (gy != edgeGy) {
                double fx = edgeFx;
                if (gy == edgeGy + 1) {
                    eNear0 = eNear1;
                    eFar0 = eFar1;
                    int gy1 = gy + 1;
                    eNear1 = lerp(
                            WorldgenRandom.unitDouble(WorldgenRandom.atY(e00, gy1)),
                            WorldgenRandom.unitDouble(WorldgenRandom.atY(e10, gy1)),
                            fx);
                    eFar1 = lerp(
                            WorldgenRandom.unitDouble(WorldgenRandom.atY(e01, gy1)),
                            WorldgenRandom.unitDouble(WorldgenRandom.atY(e11, gy1)),
                            fx);
                } else if (gy == edgeGy - 1) {
                    eNear1 = eNear0;
                    eFar1 = eFar0;
                    eNear0 = lerp(
                            WorldgenRandom.unitDouble(WorldgenRandom.atY(e00, gy)),
                            WorldgenRandom.unitDouble(WorldgenRandom.atY(e10, gy)),
                            fx);
                    eFar0 = lerp(
                            WorldgenRandom.unitDouble(WorldgenRandom.atY(e01, gy)),
                            WorldgenRandom.unitDouble(WorldgenRandom.atY(e11, gy)),
                            fx);
                } else {
                    int gy1 = gy + 1;
                    eNear0 = lerp(
                            WorldgenRandom.unitDouble(WorldgenRandom.atY(e00, gy)),
                            WorldgenRandom.unitDouble(WorldgenRandom.atY(e10, gy)),
                            fx);
                    eNear1 = lerp(
                            WorldgenRandom.unitDouble(WorldgenRandom.atY(e00, gy1)),
                            WorldgenRandom.unitDouble(WorldgenRandom.atY(e10, gy1)),
                            fx);
                    eFar0 = lerp(
                            WorldgenRandom.unitDouble(WorldgenRandom.atY(e01, gy)),
                            WorldgenRandom.unitDouble(WorldgenRandom.atY(e11, gy)),
                            fx);
                    eFar1 = lerp(
                            WorldgenRandom.unitDouble(WorldgenRandom.atY(e01, gy1)),
                            WorldgenRandom.unitDouble(WorldgenRandom.atY(e11, gy1)),
                            fx);
                }
                edgeGy = gy;
            }
            double fy = SMOOTH_4[y & 3];
            return 2.0 * lerp(lerp(eNear0, eNear1, fy), lerp(eFar0, eFar1, fy), edgeFz) - 1.0;
        }

        private static double minAbs(double value, double halfSpan) {
            double abs = Math.abs(value);
            return abs <= halfSpan ? 0.0 : abs - halfSpan;
        }
    }

    private static double[] smoothTable(int scale) {
        double[] table = new double[scale];
        for (int i = 0; i < scale; i++) {
            table[i] = smooth(i / (double) scale);
        }
        return table;
    }

    /** Smooth trilinear 3D value noise in {@code [-1, 1]} at lattice period {@code scale}. */
    static double valueNoise3D(long seed, int x, int y, int z, int scale) {
        int gx = Math.floorDiv(x, scale);
        int gy = Math.floorDiv(y, scale);
        int gz = Math.floorDiv(z, scale);
        double fx = smooth(Math.floorMod(x, scale) / (double) scale);
        double fy = smooth(Math.floorMod(y, scale) / (double) scale);
        double fz = smooth(Math.floorMod(z, scale) / (double) scale);
        long s00 = WorldgenRandom.at(seed, gx, gz);
        long s10 = WorldgenRandom.at(seed, gx + 1, gz);
        long s01 = WorldgenRandom.at(seed, gx, gz + 1);
        long s11 = WorldgenRandom.at(seed, gx + 1, gz + 1);
        double c000 = WorldgenRandom.unitDouble(WorldgenRandom.atY(s00, gy));
        double c100 = WorldgenRandom.unitDouble(WorldgenRandom.atY(s10, gy));
        double c010 = WorldgenRandom.unitDouble(WorldgenRandom.atY(s00, gy + 1));
        double c110 = WorldgenRandom.unitDouble(WorldgenRandom.atY(s10, gy + 1));
        double c001 = WorldgenRandom.unitDouble(WorldgenRandom.atY(s01, gy));
        double c101 = WorldgenRandom.unitDouble(WorldgenRandom.atY(s11, gy));
        double c011 = WorldgenRandom.unitDouble(WorldgenRandom.atY(s01, gy + 1));
        double c111 = WorldgenRandom.unitDouble(WorldgenRandom.atY(s11, gy + 1));
        double near = lerp(lerp(c000, c100, fx), lerp(c010, c110, fx), fy);
        double far = lerp(lerp(c001, c101, fx), lerp(c011, c111, fx), fy);
        return 2.0 * lerp(near, far, fz) - 1.0;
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
