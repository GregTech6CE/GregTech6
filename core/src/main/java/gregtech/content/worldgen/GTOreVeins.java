package gregtech.content.worldgen;

import gregtech.api.addon.worldgen.HeightCoordinates;
import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.api.material.GTMaterial;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.function.IntUnaryOperator;

/**
 * Ore generation catalogs for Overworld, Nether and End.
 *
 * <p>Overworld large veins use independent per-vein 3D stratified spacing with modern absolute Y
 * bounds and optional wall-rock envelopes ({@link OreVeinLayout}). Small ores scatter individual
 * poor-ore blocks per chunk within their declared Y range.
 */
public final class GTOreVeins {
    public static final int SURFACE_MARGIN = 2;
    private static final int COASTAL_RESERVE_THRESHOLD_Y = 20;
    private static final int COASTAL_RESERVE_MIN_Y = -32;
    private static final int COASTAL_RESERVE_DEPTH = 32;
    private static final double WEIGHT_SPACING_CONSTANT = 2_600_000.0;
    public static final int MIN_AUTO_SPACING = 128;
    public static final int MAX_AUTO_SPACING = 384;
    public static final int MIN_EFFECTIVE_SPACING = 64;
    public static final int MAX_EFFECTIVE_SPACING = 768;
    public static final int MIN_SMALL_SPACING = 40;
    public static final int MAX_LARGE_SPACING = 1152;

    private GTOreVeins() {}

    /** Converts a legacy or addon vein weight to a deterministic Overworld spacing in blocks. */
    public static int spacingFromWeight(int weight) {
        int clamped = Math.max(1, weight);
        int raw = (int) Math.round(Math.sqrt(WEIGHT_SPACING_CONSTANT / clamped));
        return Math.max(MIN_AUTO_SPACING, Math.min(MAX_AUTO_SPACING, raw));
    }

    /** Distinguishes whole-rock ore strata (the rock body itself is ore) from wall-rock-hosted mineral veins. */
    public enum DepositKind {
        VEIN,
        LAYER
    }

    /** A large ore vein or whole-rock ore layer with Y bounds, spacing, host rocks and companion pool. */
    public record OreVein(
            String name,
            int minY,
            int maxY,
            int weight,
            int density,
            int size,
            GTMaterial top,
            GTMaterial bottom,
            GTMaterial between,
            GTMaterial spread,
            HeightCoordinates coordinates,
            int spacing,
            List<String> hostRocks,
            List<GTMaterial> spreadPool,
            DepositKind kind) {
        public OreVein {
            hostRocks = hostRocks == null || hostRocks.isEmpty() ? List.of() : List.copyOf(hostRocks);
            spreadPool = normalizeSpreadPool(spread, spreadPool);
            kind = kind == null ? DepositKind.VEIN : kind;
        }

        public OreVein(
                String name,
                int minY,
                int maxY,
                int weight,
                int density,
                int size,
                GTMaterial top,
                GTMaterial bottom,
                GTMaterial between,
                GTMaterial spread,
                HeightCoordinates coordinates,
                int spacing,
                List<String> hostRocks,
                List<GTMaterial> spreadPool) {
            this(
                    name,
                    minY,
                    maxY,
                    weight,
                    density,
                    size,
                    top,
                    bottom,
                    between,
                    spread,
                    coordinates,
                    spacing,
                    hostRocks,
                    spreadPool,
                    DepositKind.VEIN);
        }

        public boolean isLayer() {
            return kind == DepositKind.LAYER;
        }

        public OreVein(
                String name,
                int minY,
                int maxY,
                int weight,
                int density,
                int size,
                GTMaterial top,
                GTMaterial bottom,
                GTMaterial between,
                GTMaterial spread) {
            this(name, minY, maxY, weight, density, size, top, bottom, between, spread, HeightCoordinates.LEGACY);
        }

        public OreVein(
                String name,
                int minY,
                int maxY,
                int weight,
                int density,
                int size,
                GTMaterial top,
                GTMaterial bottom,
                GTMaterial between,
                GTMaterial spread,
                HeightCoordinates coordinates) {
            this(
                    name,
                    minY,
                    maxY,
                    weight,
                    density,
                    size,
                    top,
                    bottom,
                    between,
                    spread,
                    coordinates,
                    0,
                    List.of(),
                    List.of());
        }

        public OreVein(
                String name,
                int minY,
                int maxY,
                int weight,
                int density,
                int size,
                GTMaterial top,
                GTMaterial bottom,
                GTMaterial between,
                GTMaterial spread,
                HeightCoordinates coordinates,
                List<String> hostRocks) {
            this(
                    name,
                    minY,
                    maxY,
                    weight,
                    density,
                    size,
                    top,
                    bottom,
                    between,
                    spread,
                    coordinates,
                    0,
                    hostRocks,
                    List.of());
        }

        public OreVein withHostRocks(String... rocks) {
            return new OreVein(
                    name,
                    minY,
                    maxY,
                    weight,
                    density,
                    size,
                    top,
                    bottom,
                    between,
                    spread,
                    coordinates,
                    spacing,
                    List.of(rocks),
                    spreadPool,
                    kind);
        }

        public OreVein withSpreadPool(GTMaterial... extras) {
            var merged = new ArrayList<GTMaterial>(1 + extras.length);
            merged.add(spread);
            for (GTMaterial extra : extras) merged.add(extra);
            return new OreVein(
                    name,
                    minY,
                    maxY,
                    weight,
                    density,
                    size,
                    top,
                    bottom,
                    between,
                    spread,
                    coordinates,
                    spacing,
                    hostRocks,
                    merged,
                    kind);
        }

        public int baseSpacing() {
            return spacing > 0 ? spacing : spacingFromWeight(weight);
        }

        public int effectiveSpacing(OreVeinSettings settings) {
            int scaled = (int) Math.round(baseSpacing() * (settings.spacingScalePercent() / 100.0));
            return Math.max(MIN_EFFECTIVE_SPACING, Math.min(MAX_EFFECTIVE_SPACING, scaled));
        }

        /** Whether this Overworld vein's vertical band centers below {@code Y = 0}. */
        public boolean isDeepOverworld() {
            return coordinates == HeightCoordinates.ABSOLUTE && (minY + maxY) < 0;
        }

        /**
         * Effective Overworld spacing for a specific size tier ({@code SMALL}, {@code MEDIUM}, {@code LARGE}),
         * or {@code 0} when that tier or deposit is disabled by datapack weights.
         */
        public int effectiveSpacing(OreVeinSettings settings, OreVeinLayout.Scale scale) {
            return effectiveSpacing(OreVeinDeclaration.OVERWORLD, settings, scale);
        }

        /** Dimension-aware effective spacing for stratified dimensions, or {@code 0} when disabled. */
        public int effectiveSpacing(String dimension, OreVeinSettings settings, OreVeinLayout.Scale scale) {
            if (isLayer()) {
                if (scale != OreVeinLayout.Scale.MEDIUM) return 0;
                var layerSpec = settings.layerSpec(dimension, name);
                int layerBase = layerSpec != null ? layerSpec.spacing() : baseSpacing();
                int scaledBase = (int) Math.round(layerBase * (settings.spacingScalePercent() / 100.0));
                int layerWeight = layerSpec != null ? layerSpec.weight() : WorldgenDatapackConfig.BASE_WEIGHT;
                return WorldgenDatapackConfig.scaleSpacingByWeight(
                        scaledBase, layerWeight, MIN_SMALL_SPACING, MAX_LARGE_SPACING);
            }
            int tierWeight = settings.veinWeight(dimension, name).forScale(scale);
            if (tierWeight <= 0) return 0;
            int base = effectiveSpacing(settings);
            if (OreVeinDeclaration.NETHER.equals(dimension)) {
                double factor = switch (scale) {
                    case SMALL -> 0.34;
                    case MEDIUM -> 0.62;
                    case LARGE -> 0.90;
                };
                int scaled = (int) Math.round(base * factor);
                int min = scale == OreVeinLayout.Scale.SMALL ? MIN_SMALL_SPACING : MIN_EFFECTIVE_SPACING;
                int max = scale == OreVeinLayout.Scale.SMALL ? MAX_EFFECTIVE_SPACING : MAX_LARGE_SPACING;
                return WorldgenDatapackConfig.scaleSpacingByWeight(scaled, tierWeight, min, max);
            }
            if (OreVeinDeclaration.END.equals(dimension)) {
                double factor = switch (scale) {
                    case SMALL -> 0.75;
                    case MEDIUM -> 1.40;
                    case LARGE -> 2.05;
                };
                int scaled = (int) Math.round(base * factor);
                int min = scale == OreVeinLayout.Scale.SMALL ? MIN_SMALL_SPACING : MIN_EFFECTIVE_SPACING;
                int max = scale == OreVeinLayout.Scale.SMALL ? MAX_EFFECTIVE_SPACING : MAX_LARGE_SPACING;
                return WorldgenDatapackConfig.scaleSpacingByWeight(scaled, tierWeight, min, max);
            }
            int tierBase = switch (scale) {
                case SMALL -> {
                    double factor = isDeepOverworld() ? 0.34 : 0.38;
                    int scaled = (int) Math.round(base * factor);
                    yield Math.max(MIN_SMALL_SPACING, Math.min(MAX_EFFECTIVE_SPACING, scaled));
                }
                case MEDIUM -> {
                    double factor = isDeepOverworld() ? 1.55 : 1.80;
                    int scaled = (int) Math.round(base * factor);
                    yield Math.max(MIN_EFFECTIVE_SPACING, Math.min(MAX_LARGE_SPACING, scaled));
                }
                case LARGE -> {
                    double factor = isDeepOverworld() ? 2.20 : 2.55;
                    int scaled = (int) Math.round(base * factor);
                    yield Math.max(MIN_EFFECTIVE_SPACING, Math.min(MAX_LARGE_SPACING, scaled));
                }
            };
            int min = scale == OreVeinLayout.Scale.SMALL ? MIN_SMALL_SPACING : MIN_EFFECTIVE_SPACING;
            int max = scale == OreVeinLayout.Scale.SMALL ? MAX_EFFECTIVE_SPACING : MAX_LARGE_SPACING;
            return WorldgenDatapackConfig.scaleSpacingByWeight(tierBase, tierWeight, min, max);
        }

        /** Effective Y bounds honoring datapack overrides for whole-rock ore layers. */
        public HeightRange heights(String dimension, OreVeinSettings settings) {
            if (isLayer() && settings != null) {
                var spec = settings.layerSpec(dimension, name);
                if (spec != null) return new HeightRange(spec.minY(), spec.maxY());
            }
            return heights(dimension);
        }

        /** All distinct materials this vein can generate, in declaration order. */
        public List<GTMaterial> allMaterials() {
            var unique = new LinkedHashSet<GTMaterial>();
            unique.add(top);
            unique.add(bottom);
            unique.add(between);
            unique.addAll(spreadPool);
            return List.copyOf(unique);
        }

        public HeightRange heights(String dimension) {
            if (coordinates == HeightCoordinates.ABSOLUTE) return new HeightRange(minY, maxY);
            return new HeightRange(
                    WorldgenHeights.legacyHeight(dimension, minY), WorldgenHeights.legacyHeight(dimension, maxY));
        }

        private static List<GTMaterial> normalizeSpreadPool(GTMaterial spread, List<GTMaterial> pool) {
            if (pool == null || pool.isEmpty()) return List.of(spread);
            var unique = new LinkedHashSet<GTMaterial>();
            unique.add(spread);
            unique.addAll(pool);
            return List.copyOf(unique);
        }
    }

    public record SmallOre(
            String name,
            int minY,
            int maxY,
            int amount,
            GTMaterial material,
            Distribution distribution,
            int chunkChanceDivisor) {
        public SmallOre {
            chunkChanceDivisor = Math.max(1, chunkChanceDivisor);
        }

        public SmallOre(String name, int minY, int maxY, int amount, GTMaterial material) {
            this(name, minY, maxY, amount, material, Distribution.UNIFORM, 1);
        }

        public SmallOre(String name, int minY, int maxY, int amount, GTMaterial material, Distribution distribution) {
            this(name, minY, maxY, amount, material, distribution, 1);
        }

        public static int attempts(int amount, IntUnaryOperator random) {
            return Math.max(1, amount / 2 + random.applyAsInt(1 + amount) / 2);
        }

        public HeightRange heights(String dimension, int terrainMinY, int terrainMaxY) {
            int min = distribution == Distribution.LEGACY ? WorldgenHeights.legacyHeight(dimension, minY) : minY;
            // The original small-ore declaration sampled [min,max) after converting both bounds.
            int max = distribution == Distribution.LEGACY
                    ? Math.max(min, WorldgenHeights.legacyHeight(dimension, maxY) - 1)
                    : maxY;
            return new HeightRange(Math.max(min, terrainMinY), Math.min(max, terrainMaxY));
        }

        /** One chunk of this declaration, consumed by the feature and the offline terrain sampler. */
        public boolean scatter(
                long worldSeed, String dimension, int minX, int minZ, HeightRange terrain, OrePlacementSink sink) {
            var range = heights(dimension, Integer.MIN_VALUE, Integer.MAX_VALUE);
            if (range.intersect(terrain).isEmpty()) return false;
            var rng = WorldgenRandom.of(
                    WorldgenRandom.named(WorldgenRandom.named(worldSeed, dimension), name), minX, minZ);
            if (chunkChanceDivisor > 1 && rng.nextInt(chunkChanceDivisor) != 0) return false;
            IntUnaryOperator roll = rng::nextInt;
            int count = attempts(amount, roll);
            boolean placed = false;
            for (int i = 0; i < count; i++) {
                int x = minX + rng.nextInt(16);
                int y = distribution.sample(range.min(), range.max(), roll);
                int z = minZ + rng.nextInt(16);
                if (y >= terrain.min() && y <= terrain.max()) placed |= sink.place(x, y, z, material, true);
            }
            return placed;
        }
    }

    public record HeightRange(int min, int max) {
        public boolean isEmpty() {
            return min > max;
        }

        public HeightRange intersect(HeightRange other) {
            return new HeightRange(Math.max(min, other.min), Math.min(max, other.max));
        }
    }

    public enum Distribution {
        UNIFORM,
        TRIANGLE,
        LEGACY;

        public int sample(int minY, int maxY, IntUnaryOperator random) {
            int span = maxY - minY;
            if (span <= 0) return minY;
            if (this == TRIANGLE) {
                int half = span / 2;
                return minY + random.applyAsInt(half + 1) + random.applyAsInt(span - half + 1);
            }
            return minY + random.applyAsInt(span + 1);
        }
    }

    /**
     * Built-in Overworld whole-rock ore layers and wall-rock-hosted ore veins, loaded from the bundled
     * {@code data/gt6ce/gt6ce_worldgen/{ore_layers,ore_veins}.json} single source of truth.
     */
    public static final List<OreVein> OVERWORLD_VEINS =
            WorldgenDatapackConfig.defaults().veins(OreVeinDeclaration.OVERWORLD);

    /** A lower shelf for shallow Overworld bands when a column's terrain lies below the primary band. */
    public static Optional<HeightRange> reserveHeights(String dimension, HeightRange veinHeights, HeightRange terrain) {
        if (!OreVeinDeclaration.OVERWORLD.equals(dimension)) return Optional.empty();
        if (veinHeights.min() < COASTAL_RESERVE_THRESHOLD_Y) return Optional.empty();
        var beneathSurface = new HeightRange(terrain.min(), terrain.max() - SURFACE_MARGIN);
        var reserve = new HeightRange(COASTAL_RESERVE_MIN_Y, veinHeights.min() - 1).intersect(beneathSurface);
        return reserve.isEmpty() ? Optional.empty() : Optional.of(reserve);
    }

    /** A lower shelf for shallow Overworld bands when a column's terrain lies below the primary band. */
    public static Optional<HeightRange> reserveHeights(String dimension, OreVein vein, HeightRange terrain) {
        return reserveHeights(dimension, vein.heights(dimension), terrain);
    }

    /** A lower shelf for shallow Overworld bands when a column's terrain lies below the primary band. */
    public static Optional<HeightRange> reserveHeights(String dimension, String name, HeightRange terrain) {
        if (!OreVeinDeclaration.OVERWORLD.equals(dimension)) return Optional.empty();
        OreSourceCatalog catalog = OreSourceCatalog.linkedOrNull();
        List<OreVein> veins = catalog != null ? catalog.veins(dimension) : OVERWORLD_VEINS;
        return veins.stream()
                .filter(vein -> vein.name().equals(name))
                .map(vein -> reserveHeights(dimension, vein, terrain))
                .flatMap(Optional::stream)
                .findFirst();
    }

    public static HeightRange reservePlacement(HeightRange reserve, int surfaceY) {
        int top = Math.min(reserve.max(), surfaceY - SURFACE_MARGIN);
        return new HeightRange(Math.max(reserve.min(), top - COASTAL_RESERVE_DEPTH), top);
    }

    public static int selectionWeight(String dimension, List<OreVein> veins) {
        // Non-stratified addon weighted dimensions keep empty rolls so low-weight declarations stay rare.
        int weight = OreVeinLayout.usesStratifiedLayout(dimension) ? 0 : EMPTY_VEIN_WEIGHT;
        for (var vein : veins) weight = Math.addExact(weight, vein.weight());
        return weight;
    }

    /** Built-in Overworld small ores loaded from {@code data/gt6ce/gt6ce_worldgen/small_ores.json}. */
    public static final List<SmallOre> OVERWORLD_SMALL_ORES =
            WorldgenDatapackConfig.defaults().smallOres(OreVeinDeclaration.OVERWORLD);

    /** Built-in Nether veins loaded from {@code data/gt6ce/gt6ce_worldgen/ore_veins.json}. */
    public static final List<OreVein> NETHER_VEINS =
            WorldgenDatapackConfig.defaults().veins(OreVeinDeclaration.NETHER);

    /** Built-in End veins loaded from {@code data/gt6ce/gt6ce_worldgen/ore_veins.json}. */
    public static final List<OreVein> END_VEINS =
            WorldgenDatapackConfig.defaults().veins(OreVeinDeclaration.END);
    /** Empty roll reserve retained for non-stratified custom addon weighted dimensions. */
    private static final int EMPTY_VEIN_WEIGHT = (170 - 17) + (100 - 10);

    /** Built-in Nether small ores loaded from {@code data/gt6ce/gt6ce_worldgen/small_ores.json}. */
    public static final List<SmallOre> NETHER_SMALL_ORES =
            WorldgenDatapackConfig.defaults().smallOres(OreVeinDeclaration.NETHER);

    /** Built-in End small ores loaded from {@code data/gt6ce/gt6ce_worldgen/small_ores.json}. */
    public static final List<SmallOre> END_SMALL_ORES =
            WorldgenDatapackConfig.defaults().smallOres(OreVeinDeclaration.END);
}
