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
    private static final double EDGE_MAX = 1.0 + EDGE_JITTER;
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
            double warpW = switch (form) {
                case SLAB -> 0.16 * w;
                case BAND -> 0.24 * w;
                case DIKE -> 0.16 * w;
            };
            double warpY = switch (form) {
                case SLAB -> 0.34 * h;
                case BAND -> 0.38 * h;
                case DIKE -> 0.20 * h;
            };
            double maxU = switch (form) {
                case SLAB -> Math.max(l * EDGE_MAX, 0.30 * l + 0.76 * l * EDGE_MAX);
                case BAND -> {
                    double mainU = l * EDGE_MAX;
                    double branchU = 0.96 * (0.14 * l + 0.78 * l * EDGE_MAX) + 0.28 * (1.05 * w);
                    yield Math.max(mainU, branchU);
                }
                case DIKE -> Math.max(l * EDGE_MAX, 0.18 * l + 0.82 * l * EDGE_MAX);
            };
            double maxW = switch (form) {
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
            if (maxX < minBlockX() || minX > maxBlockX() || maxZ < minBlockZ() || minZ > maxBlockZ()) {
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
            if (!containsHorizontalBounds(x, z)) return false;
            int lo = Math.max(minY, loY);
            int hi = Math.min(maxY, hiY);
            if (lo > hi) return false;
            double dx = x - centerX;
            double dz = z - centerZ;
            double uc = Math.max(-1.2, Math.min(1.2, (dx * cos + dz * sin) / halfLength));
            double wc = Math.max(-1.2, Math.min(1.2, (dz * cos - dx * sin) / halfWidth));
            int midY = Math.max(lo, Math.min(hi, (int) Math.round(centerY + (dip * uc + crossDip * wc) * halfHeight)));
            if (contains(x, midY, z)) return true;
            for (int y = lo; y <= hi; y++) {
                if (y != midY && contains(x, y, z)) return true;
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
