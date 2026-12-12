package gregtech.content.worldgen;

import gregtech.content.block.stone.StoneType;
import gregtech.content.worldgen.GTOreVeins.Distribution;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure (ore-free) elongated GT rock strata scattered independently across the Overworld.
 *
 * <p>Covers all 11 GT {@link StoneType} stones across shallow sedimentary/metamorphic bands and deep
 * igneous/metamorphic strata loaded from {@code data/gt6ce/gt6ce_worldgen/rock_strata.json} via
 * {@link WorldgenDatapackConfig}. Placed after ore veins without replacing ores, vein host bands,
 * vanilla variant stones or modded stones, breaking strict stone-equals-ore path dependence.
 */
public final class RockPocketLayout {
    /** Upper horizontal reach bound across all specs after elongation, splay and domain warping. */
    public static final int MAX_REACH = 86;

    private static final int MIN_EFFECTIVE_SPACING = 32;
    private static final int MAX_EFFECTIVE_SPACING = 512;
    private static final WorldgenRandom.Domain PHASE_DOMAIN = WorldgenRandom.domain("rock_pocket.phase");
    private static final WorldgenRandom.Domain CELL_DOMAIN = WorldgenRandom.domain("rock_pocket.cell");
    private static final WorldgenRandom.Domain CENTER_DOMAIN = WorldgenRandom.domain("rock_pocket.center");
    private static final WorldgenRandom.Domain BODY_DOMAIN = WorldgenRandom.domain("rock_pocket.body");
    private static final WorldgenRandom.Domain WARP_DOMAIN = WorldgenRandom.domain("rock_pocket.warp");
    private static final WorldgenRandom.Domain NOISE_DOMAIN = WorldgenRandom.domain("rock_pocket.noise");
    private static final WorldgenRandom.Domain PEBBLE_DOMAIN = WorldgenRandom.domain("rock_pocket.pebbles");

    private RockPocketLayout() {}

    public enum Form {
        /** Tilted multi-lamina sedimentary sheet (Limestone, Shale). */
        SLAB(StratumShape.Form.SLAB),
        /** Elongated folded and bifurcating metamorphic ribbon (Marble, Slate, Quartzite, Greenschist, Blueschist). */
        BAND(StratumShape.Form.BAND),
        /** Steep narrow igneous dike with a lateral sill (GraniteBlack, GraniteRed, Komatiite, Kimberlite). */
        DIKE(StratumShape.Form.DIKE);

        private final StratumShape.Form stratumForm;

        Form(StratumShape.Form stratumForm) {
            this.stratumForm = stratumForm;
        }

        StratumShape.Form stratumForm() {
            return stratumForm;
        }
    }

    public record Spec(
            String id,
            StoneType stone,
            Form form,
            int spacing,
            int minY,
            int maxY,
            Distribution distribution,
            int minHalfLength,
            int maxHalfLength,
            int minHalfWidth,
            int maxHalfWidth,
            int minHalfHeight,
            int maxHalfHeight) {
        public Spec {
            id = id == null || id.isBlank() ? stone.name().toLowerCase(java.util.Locale.ROOT) : id;
            distribution = distribution == null ? Distribution.TRIANGLE : distribution;
        }

        public String materialName() {
            return stone.material().getName();
        }

        /** Whether this stratum band primarily populates the negative-Y deepslate zone. */
        public boolean isDeep() {
            return (minY + maxY) < 0;
        }
    }

    /** Bundled default strata list from {@code data/gt6ce/gt6ce_worldgen/rock_strata.json}. */
    public static final List<Spec> SPECS =
            WorldgenDatapackConfig.defaults().strata().specs();

    /** Currently active strata configuration (bundled defaults or loaded datapack overrides). */
    public static WorldgenDatapackConfig.StrataConfig activeConfig() {
        return WorldgenDatapackConfig.current().strata();
    }

    public record Center(Spec spec, int x, int z, long seed) {}

    public record Pebble(int x, int z, String material) implements SurfaceIndicatorPlanner.Marker {}

    public record Body(
            Center center,
            int radius,
            int centerY,
            int halfHeight,
            double cos,
            double sin,
            StratumShape.Ribbon ribbon) {
        public int minY() {
            return ribbon.minY();
        }

        public int maxY() {
            return ribbon.maxY();
        }

        public int reach() {
            return ribbon.reach();
        }

        public int minBlockX() {
            return ribbon.minBlockX();
        }

        public int maxBlockX() {
            return ribbon.maxBlockX();
        }

        public int minBlockZ() {
            return ribbon.minBlockZ();
        }

        public int maxBlockZ() {
            return ribbon.maxBlockZ();
        }

        /** Oriented bounding-box intersection test against horizontal rectangle {@code [minX..maxX] × [minZ..maxZ]}. */
        public boolean intersectsArea(int minX, int minZ, int maxX, int maxZ) {
            return ribbon.intersectsArea(minX, minZ, maxX, maxZ);
        }

        public boolean contains(int x, int y, int z) {
            return ribbon.contains(x, y, z);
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
            int span = Math.max(2, Math.min(20, radius / 2));
            String material = center.spec().materialName();
            for (int i = 0; i < count; i++) {
                int px = cx + rng.nextInt(2 * span + 1) - span;
                int pz = cz + rng.nextInt(2 * span + 1) - span;
                pebbles.add(new Pebble(px, pz, material));
            }
            return List.copyOf(pebbles);
        }
    }

    /** All active pure rock stratum centers whose maximum reach can intersect {@code [minX..maxX] × [minZ..maxZ]}. */
    public static List<Center> centersInArea(long worldSeed, int minX, int minZ, int maxX, int maxZ) {
        return centersInArea(worldSeed, activeConfig(), minX, minZ, maxX, maxZ);
    }

    /** All pure rock stratum centers for {@code config} whose maximum reach can intersect the area. */
    public static List<Center> centersInArea(
            long worldSeed, WorldgenDatapackConfig.StrataConfig config, int minX, int minZ, int maxX, int maxZ) {
        var centers = new ArrayList<Center>();
        int pad = MAX_REACH;
        for (Spec spec : config.specs()) {
            int weight = config.densityPercentFor(spec);
            int spacing = WorldgenDatapackConfig.scaleSpacingByWeight(
                    spec.spacing(), weight, MIN_EFFECTIVE_SPACING, MAX_EFFECTIVE_SPACING);
            if (spacing <= 0) continue;
            var phaseRng = WorldgenRandom.of(WorldgenRandom.named(PHASE_DOMAIN.seed(worldSeed), spec.id()));
            int phaseX = phaseRng.nextInt(spacing);
            int phaseZ = phaseRng.nextInt(spacing);
            int margin = Math.max(8, spacing / 8);
            int span = Math.max(1, spacing - 2 * margin);
            long specSeed = WorldgenRandom.named(CELL_DOMAIN.seed(worldSeed), spec.id());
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

    /** Fits a planned pure rock stratum center to the column's usable vertical rock range. */
    public static Body fit(Center center, HeightRange terrain, int surfaceY) {
        Spec spec = center.spec();
        var usable = new HeightRange(spec.minY(), Math.min(spec.maxY(), surfaceY - GTOreVeins.SURFACE_MARGIN))
                .intersect(terrain);
        if (usable.isEmpty()) return null;
        var rng = BODY_DOMAIN.rng(center.seed());
        int halfLength = spec.minHalfLength() + rng.nextInt(spec.maxHalfLength() - spec.minHalfLength() + 1);
        int halfWidth = spec.minHalfWidth() + rng.nextInt(spec.maxHalfWidth() - spec.minHalfWidth() + 1);
        int rawHalf = spec.minHalfHeight() + rng.nextInt(spec.maxHalfHeight() - spec.minHalfHeight() + 1);
        int halfHeight = Math.min(rawHalf, Math.max(2, (usable.max() - usable.min()) / 2));
        if (halfHeight < 2) return null;
        // Deep uniform bands sample slightly below usable.min() to offset bedrock clipping near Y = -64,
        // and inset half of halfHeight at the top so the -15..-1 transition has no gap.
        boolean deepUniform = spec.distribution() == Distribution.UNIFORM && spec.isDeep();
        int sampleMin = deepUniform ? usable.min() - 4 : usable.min() + halfHeight;
        int sampleMax = Math.max(sampleMin, usable.max() - (deepUniform ? halfHeight / 2 : halfHeight));
        int centerY = spec.distribution().sample(sampleMin, sampleMax, rng::nextInt);
        double yaw = Math.toRadians(rng.nextInt(360));
        double cos = Math.cos(yaw);
        double sin = Math.sin(yaw);
        double dip = (rng.nextDouble() * 2.0 - 1.0) * 0.34;
        double crossDip = (rng.nextDouble() * 2.0 - 1.0) * 0.14;
        var ribbon = StratumShape.Ribbon.of(
                spec.form().stratumForm(),
                center.x(),
                centerY,
                center.z(),
                cos,
                sin,
                halfLength,
                halfWidth,
                halfHeight,
                dip,
                crossDip,
                WARP_DOMAIN.seed(center.seed()),
                NOISE_DOMAIN.seed(center.seed()));
        return new Body(center, halfLength, centerY, halfHeight, cos, sin, ribbon);
    }
}
