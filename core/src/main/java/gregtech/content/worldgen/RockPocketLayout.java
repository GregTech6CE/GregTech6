package gregtech.content.worldgen;

import gregtech.content.block.stone.StoneType;
import gregtech.content.worldgen.GTOreVeins.Distribution;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure (ore-free) local GT rock bodies scattered independently across the Overworld.
 *
 * <p>Covers all 13 GT {@link StoneType} stones using three geological forms:
 * tilted sedimentary slabs ({@link Form#SLAB}), folded metamorphic bands ({@link Form#BAND}),
 * and steep igneous dikes/pipes ({@link Form#DIKE}). Placed after ore veins without replacing
 * ores or vein envelopes, breaking strict stone-equals-ore path dependence while keeping
 * the Overworld predominantly vanilla stone and deepslate.
 */
public final class RockPocketLayout {
    public static final int MAX_REACH = 28;
    private static final int NOISE_SCALE = 4;
    private static final WorldgenRandom.Domain PHASE_DOMAIN = WorldgenRandom.domain("rock_pocket.phase");
    private static final WorldgenRandom.Domain CELL_DOMAIN = WorldgenRandom.domain("rock_pocket.cell");
    private static final WorldgenRandom.Domain CENTER_DOMAIN = WorldgenRandom.domain("rock_pocket.center");
    private static final WorldgenRandom.Domain BODY_DOMAIN = WorldgenRandom.domain("rock_pocket.body");
    private static final WorldgenRandom.Domain NOISE_DOMAIN = WorldgenRandom.domain("rock_pocket.noise");
    private static final WorldgenRandom.Domain PEBBLE_DOMAIN = WorldgenRandom.domain("rock_pocket.pebbles");

    private RockPocketLayout() {}

    public enum Form {
        /** Tilted thin sedimentary lens/slab (Limestone, Shale, Gypsum, Salt). */
        SLAB,
        /** Folded undulating metamorphic rock band (Marble, Slate, Quartzite, Greenschist, Blueschist). */
        BAND,
        /** Steep narrow igneous dike or intrusive pipe (GraniteBlack, GraniteRed, Komatiite, Kimberlite). */
        DIKE
    }

    public record Spec(
            StoneType stone,
            Form form,
            int spacing,
            int minY,
            int maxY,
            int minRadius,
            int maxRadius,
            int minHalfHeight,
            int maxHalfHeight) {
        public String materialName() {
            return stone.material().getName();
        }
    }

    public static final List<Spec> SPECS = List.of(
            // Sedimentary slabs (4)
            new Spec(StoneType.LIMESTONE, Form.SLAB, 96, -12, 88, 15, 22, 5, 8),
            new Spec(StoneType.SHALE, Form.SLAB, 96, -12, 88, 15, 22, 5, 8),
            new Spec(StoneType.GYPSUM, Form.SLAB, 160, -8, 76, 13, 19, 4, 7),
            new Spec(StoneType.SALT, Form.SLAB, 160, -4, 76, 13, 19, 4, 7),
            // Metamorphic folded bands (5)
            new Spec(StoneType.MARBLE, Form.BAND, 96, -28, 72, 17, 25, 6, 10),
            new Spec(StoneType.SLATE, Form.BAND, 136, -28, 72, 16, 24, 6, 10),
            new Spec(StoneType.QUARTZITE, Form.BAND, 136, -24, 76, 16, 24, 6, 9),
            new Spec(StoneType.GREENSCHIST, Form.BAND, 152, -32, 64, 15, 22, 6, 9),
            new Spec(StoneType.BLUESCHIST, Form.BAND, 144, -24, 72, 15, 22, 6, 9),
            // Igneous hard-rock dikes / pipes (4) — narrow horizontally so tunnels easily bypass them
            new Spec(StoneType.GRANITE_BLACK, Form.DIKE, 104, -56, 20, 14, 20, 9, 13),
            new Spec(StoneType.GRANITE_RED, Form.DIKE, 104, -56, 20, 14, 20, 9, 13),
            new Spec(StoneType.KOMATIITE, Form.DIKE, 96, -56, 24, 14, 20, 8, 12),
            new Spec(StoneType.KIMBERLITE, Form.DIKE, 168, -56, 16, 11, 16, 9, 13));

    public record Center(Spec spec, int x, int z, long seed) {}

    public record Pebble(int x, int z, String material) implements SurfaceIndicatorPlanner.Marker {}

    public record Body(Center center, int radius, int centerY, int halfHeight, double cos, double sin) {
        public int minY() {
            return centerY - halfHeight - 2;
        }

        public int maxY() {
            return centerY + halfHeight + 2;
        }

        public int reach() {
            return radius + 2;
        }

        public boolean contains(int x, int y, int z) {
            if (y < minY() || y > maxY()) return false;
            int dx = x - center.x();
            int dz = z - center.z();
            int r = reach();
            if (dx * dx + dz * dz > r * r) return false;
            double u = dx * cos + dz * sin;
            double w = dz * cos - dx * sin;
            double uc = Math.max(-1.0, Math.min(1.0, u / radius));
            double wc = Math.max(-1.0, Math.min(1.0, w / radius));
            double hh = Math.max(1, halfHeight);
            double dy = y - centerY;
            double jitter = 1.0 + 0.16 * noise(x, y, z);
            double dist = switch (center.spec().form()) {
                case SLAB -> {
                    double shift = 0.36 * uc * hh;
                    yield sq(u / (radius * jitter))
                            + sq(w / (0.72 * radius * jitter))
                            + sq((dy - shift) / (0.85 * hh * jitter));
                }
                case BAND -> {
                    double wiggle = 0.22 * Math.sin(3.6 * uc) * radius;
                    double shift = 0.28 * Math.sin(3.2 * uc) * hh;
                    yield sq(u / (radius * jitter))
                            + sq((w - wiggle) / (0.34 * radius * jitter))
                            + sq((dy - shift) / (0.78 * hh * jitter));
                }
                case DIKE -> {
                    double shift = 0.18 * wc * hh;
                    // Narrow horizontally (total ~8..12 blocks wide) and steeper vertically.
                    yield sq(u / (0.28 * radius * jitter))
                            + sq(w / (0.55 * radius * jitter))
                            + sq((dy - shift) / (0.95 * hh * jitter));
                }
            };
            return dist <= 1.0;
        }

        /** Plans 1 deterministic plain rock pebble above a pocket's footprint at 100% layer indicator density. */
        public List<Pebble> surfacePebbles() {
            return surfacePebbles(SurfaceIndicatorSettings.DEFAULTS);
        }

        /** Plans deterministic plain rock pebbles scaled by {@link SurfaceIndicatorSettings#effectiveLayerDensity()}. */
        public List<Pebble> surfacePebbles(SurfaceIndicatorSettings settings) {
            int density = settings.effectiveLayerDensity();
            if (density <= 0) return List.of();
            var rng = PEBBLE_DOMAIN.rng(center.seed());
            int count = SurfaceIndicatorSettings.scaleCount(1, density, rng);
            if (count <= 0) return List.of();
            var pebbles = new ArrayList<Pebble>(count);
            int cx = center.x();
            int cz = center.z();
            int span = Math.max(2, radius * 2 / 3);
            String material = center.spec().materialName();
            for (int i = 0; i < count; i++) {
                int px = cx + rng.nextInt(2 * span + 1) - span;
                int pz = cz + rng.nextInt(2 * span + 1) - span;
                pebbles.add(new Pebble(px, pz, material));
            }
            return List.copyOf(pebbles);
        }

        private double noise(int x, int y, int z) {
            long noiseSeed = NOISE_DOMAIN.seed(center.seed());
            int gx = Math.floorDiv(x, NOISE_SCALE);
            int gy = Math.floorDiv(y, NOISE_SCALE);
            int gz = Math.floorDiv(z, NOISE_SCALE);
            double fx = smooth(Math.floorMod(x, NOISE_SCALE) / (double) NOISE_SCALE);
            double fy = smooth(Math.floorMod(y, NOISE_SCALE) / (double) NOISE_SCALE);
            double fz = smooth(Math.floorMod(z, NOISE_SCALE) / (double) NOISE_SCALE);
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
            return 2.0 * lerp(near, far, fz) - 1.0;
        }
    }

    /** All pure rock pocket centers whose maximum reach can intersect {@code [minX..maxX] × [minZ..maxZ]}. */
    public static List<Center> centersInArea(long worldSeed, int minX, int minZ, int maxX, int maxZ) {
        var centers = new ArrayList<Center>();
        int pad = MAX_REACH;
        for (Spec spec : SPECS) {
            int spacing = spec.spacing();
            var phaseRng = WorldgenRandom.of(WorldgenRandom.named(
                    PHASE_DOMAIN.seed(worldSeed), spec.stone().name()));
            int phaseX = phaseRng.nextInt(spacing);
            int phaseZ = phaseRng.nextInt(spacing);
            int margin = Math.max(8, spacing / 8);
            int span = Math.max(1, spacing - 2 * margin);
            long specSeed = WorldgenRandom.named(
                    CELL_DOMAIN.seed(worldSeed), spec.stone().name());
            int minCellX = Math.floorDiv(minX - pad - phaseX, spacing);
            int maxCellX = Math.floorDiv(maxX + pad - phaseX, spacing);
            int minCellZ = Math.floorDiv(minZ - pad - phaseZ, spacing);
            int maxCellZ = Math.floorDiv(maxZ + pad - phaseZ, spacing);
            for (int gx = minCellX; gx <= maxCellX; gx++) {
                for (int gz = minCellZ; gz <= maxCellZ; gz++) {
                    long seed = WorldgenRandom.at(specSeed, gx, gz);
                    var rng = CENTER_DOMAIN.rng(seed);
                    int x = gx * spacing + phaseX + margin + rng.nextInt(span);
                    int z = gz * spacing + phaseZ + margin + rng.nextInt(span);
                    if (x + pad >= minX && x - pad <= maxX && z + pad >= minZ && z - pad <= maxZ) {
                        centers.add(new Center(spec, x, z, seed));
                    }
                }
            }
        }
        return centers;
    }

    /** Fits a planned pocket center to the column's usable vertical rock range. */
    public static Body fit(Center center, HeightRange terrain, int surfaceY) {
        Spec spec = center.spec();
        var usable = new HeightRange(spec.minY(), Math.min(spec.maxY(), surfaceY - GTOreVeins.SURFACE_MARGIN))
                .intersect(terrain);
        if (usable.isEmpty()) return null;
        var rng = BODY_DOMAIN.rng(center.seed());
        int radius = spec.minRadius() + rng.nextInt(spec.maxRadius() - spec.minRadius() + 1);
        int rawHalf = spec.minHalfHeight() + rng.nextInt(spec.maxHalfHeight() - spec.minHalfHeight() + 1);
        int halfHeight = Math.min(rawHalf, (usable.max() - usable.min()) / 2);
        if (halfHeight < 2) return null;
        int centerY = Distribution.TRIANGLE.sample(usable.min() + halfHeight, usable.max() - halfHeight, rng::nextInt);
        double yaw = Math.toRadians(rng.nextInt(360));
        return new Body(center, radius, centerY, halfHeight, Math.cos(yaw), Math.sin(yaw));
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
