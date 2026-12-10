package gregtech.content.worldgen;

import gregtech.api.addon.worldgen.HeightCoordinates;
import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.api.material.GTMaterial;
import gregtech.content.material.Materials;
import gregtech.content.material.generated.CompoundMaterials;
import gregtech.content.material.generated.OreMaterials;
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

    /** A large vein with modern or legacy Y coordinates, spacing, wall-rock candidates and companion pool. */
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
            List<GTMaterial> spreadPool) {
        public OreVein {
            hostRocks = hostRocks == null || hostRocks.isEmpty() ? List.of() : List.copyOf(hostRocks);
            spreadPool = normalizeSpreadPool(spread, spreadPool);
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

        private static OreVein overworld(
                String name,
                int spacing,
                int minY,
                int maxY,
                int weight,
                int density,
                int size,
                GTMaterial top,
                GTMaterial bottom,
                GTMaterial between,
                GTMaterial spread) {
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
                    HeightCoordinates.ABSOLUTE,
                    spacing,
                    List.of(),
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
                    spreadPool);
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
                    merged);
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

        /** Effective Overworld spacing for a specific size tier ({@code SMALL}, {@code MEDIUM}, {@code LARGE}). */
        public int effectiveSpacing(OreVeinSettings settings, OreVeinLayout.Scale scale) {
            int base = effectiveSpacing(settings);
            return switch (scale) {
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
     * Built-in Overworld large veins covering all standalone GT6 Overworld mineral chains under
     * independent per-vein 3D stratified spacing with modern absolute Y bounds.
     */
    public static final List<OreVein> OVERWORLD_VEINS = List.of(
            // ── Tier 1: Core early progression (S = 144..176) ──
            OreVein.overworld(
                    "iron",
                    144,
                    -40,
                    48,
                    120,
                    4,
                    24,
                    OreMaterials.BrownLimonite,
                    OreMaterials.YellowLimonite,
                    Materials.Hematite,
                    OreMaterials.Malachite),
            OreVein.overworld(
                            "coal",
                            144,
                            10,
                            96,
                            120,
                            5,
                            24,
                            Materials.Coal,
                            Materials.Lignite,
                            Materials.Coal,
                            Materials.Amber)
                    .withHostRocks("Shale"),
            OreVein.overworld(
                    "copper",
                    152,
                    -36,
                    24,
                    100,
                    4,
                    24,
                    OreMaterials.Chalcopyrite,
                    Materials.Hematite,
                    Materials.Pyrite,
                    Materials.Copper),
            OreVein.overworld(
                            "cassiterite",
                            152,
                            24,
                            92,
                            170,
                            5,
                            24,
                            OreMaterials.Stannite,
                            OreMaterials.Kesterite,
                            OreMaterials.Huebnerite,
                            OreMaterials.Cassiterite)
                    .withHostRocks("Marble", "Granite")
                    .withSpreadPool(Materials.Dioptase),
            OreVein.overworld(
                            "tetrahedrite",
                            160,
                            36,
                            112,
                            150,
                            4,
                            24,
                            OreMaterials.Tetrahedrite,
                            OreMaterials.Tetrahedrite,
                            Materials.Copper,
                            OreMaterials.Stibnite)
                    .withHostRocks("Blueschist", "Andesite"),
            OreVein.overworld(
                            "sphalerite",
                            176,
                            12,
                            72,
                            90,
                            4,
                            20,
                            OreMaterials.Sphalerite,
                            OreMaterials.Sphalerite,
                            Materials.Zinc,
                            OreMaterials.Smithsonite)
                    .withHostRocks("Marble", "Limestone")
                    .withSpreadPool(OreMaterials.Galena),

            // ── Tier 2: Mid-game industrial and chemical backbone (S = 192..240) ──
            OreVein.overworld(
                            "bauxite",
                            192,
                            36,
                            92,
                            80,
                            4,
                            24,
                            OreMaterials.Bauxite,
                            OreMaterials.Bauxite,
                            OreMaterials.Bauxite,
                            OreMaterials.Ilmenite)
                    .withHostRocks("Limestone", "Shale"),
            OreVein.overworld(
                            "redstone",
                            160,
                            -54,
                            8,
                            60,
                            3,
                            24,
                            Materials.Redstone,
                            Materials.Redstone,
                            Materials.Ruby,
                            OreMaterials.Cinnabar)
                    .withHostRocks("Komatiite", "Basalt"),
            OreVein.overworld(
                            "galena",
                            208,
                            -8,
                            56,
                            40,
                            5,
                            16,
                            OreMaterials.Galena,
                            OreMaterials.Galena,
                            Materials.Silver,
                            Materials.Lead)
                    .withHostRocks("Limestone", "Marble"),
            OreVein.overworld(
                            "sulfur_volcanic",
                            176,
                            -54,
                            8,
                            60,
                            4,
                            20,
                            Materials.Sulfur,
                            OreMaterials.Alunite,
                            OreMaterials.Perlite,
                            OreMaterials.Diatomite)
                    .withHostRocks("Basalt", "Tuff"),
            OreVein.overworld(
                            "fluorite",
                            224,
                            -8,
                            56,
                            50,
                            3,
                            20,
                            Materials.WhiteFluorite,
                            OreMaterials.Trona,
                            OreMaterials.Mirabilite,
                            Materials.Gypsum)
                    .withHostRocks("Gypsum", "Limestone"),
            OreVein.overworld(
                            "mica_pegmatite",
                            224,
                            -16,
                            52,
                            50,
                            3,
                            20,
                            OreMaterials.Mica,
                            Materials.Biotite,
                            OreMaterials.Vermiculite,
                            Materials.Niter)
                    .withHostRocks("Granite", "Quartzite", "Slate"),
            OreVein.overworld(
                            "oilshale",
                            224,
                            12,
                            68,
                            50,
                            4,
                            24,
                            Materials.OilShale,
                            Materials.OilShale,
                            Materials.Lignite,
                            Materials.Amber)
                    .withHostRocks("Shale", "Limestone"),
            OreVein.overworld(
                            "apatite",
                            224,
                            24,
                            72,
                            60,
                            3,
                            16,
                            Materials.Apatite,
                            Materials.Phosphorite,
                            Materials.BluePhosphorus,
                            Materials.Phosphate)
                    .withHostRocks("Granite", "Limestone")
                    .withSpreadPool(Materials.RedPhosphorus),
            OreVein.overworld(
                            "quartz",
                            224,
                            24,
                            84,
                            60,
                            3,
                            16,
                            Materials.MilkyQuartz,
                            OreMaterials.Barite,
                            Materials.CertusQuartz,
                            Materials.CertusQuartz)
                    .withHostRocks("Quartzite", "Granite"),
            OreVein.overworld(
                            "nickel",
                            184,
                            -52,
                            10,
                            40,
                            3,
                            20,
                            OreMaterials.Garnierite,
                            Materials.Nickel,
                            OreMaterials.Cobaltite,
                            OreMaterials.Pentlandite)
                    .withHostRocks("Diorite", "Komatiite", "Basalt"),
            OreVein.overworld(
                            "iodinesalt",
                            240,
                            28,
                            72,
                            30,
                            3,
                            24,
                            Materials.IodineSalt,
                            Materials.Salt,
                            OreMaterials.Borax,
                            OreMaterials.Zeolite)
                    .withHostRocks("Salt", "Limestone", "Shale")
                    .withSpreadPool(OreMaterials.Bromargyrite),
            OreVein.overworld(
                            "rocksalt",
                            240,
                            28,
                            72,
                            30,
                            3,
                            24,
                            Materials.Sylvite,
                            OreMaterials.Coltan,
                            OreMaterials.Lepidolite,
                            OreMaterials.Spodumene)
                    .withHostRocks("Salt", "Limestone", "Shale")
                    .withSpreadPool(OreMaterials.Pollucite),
            OreVein.overworld(
                            "lapis",
                            240,
                            -20,
                            44,
                            40,
                            5,
                            16,
                            Materials.Lazurite,
                            Materials.Sodalite,
                            Materials.Lapis,
                            Materials.Azurite)
                    .withHostRocks("Marble", "Limestone"),
            OreVein.overworld(
                            "asbestos",
                            208,
                            -44,
                            18,
                            30,
                            3,
                            18,
                            OreMaterials.Chromite,
                            Materials.Talc,
                            Materials.Gypsum,
                            Materials.Asbestos)
                    .withHostRocks("Greenschist", "Basalt", "Komatiite"),

            // ── Tier 3: Progression gates and rare metals (deep -Y enriched, S = 192..272) ──
            OreVein.overworld(
                            "titanium",
                            192,
                            -52,
                            8,
                            40,
                            3,
                            20,
                            Materials.Rutile,
                            Materials.Rutile,
                            Materials.Zircon,
                            OreMaterials.Ilmenite)
                    .withHostRocks("Basalt", "Marble"),
            OreVein.overworld(
                            "gt6ce:chromite",
                            192,
                            -54,
                            6,
                            40,
                            3,
                            20,
                            OreMaterials.Chromite,
                            OreMaterials.Chromite,
                            OreMaterials.Chromite,
                            Materials.Uvarovite)
                    .withHostRocks("Basalt", "Greenschist", "Komatiite"),
            OreVein.overworld(
                            "manganese",
                            208,
                            -48,
                            8,
                            20,
                            3,
                            18,
                            Materials.Grossular,
                            Materials.Spessartine,
                            Materials.Pyrolusite,
                            OreMaterials.Coltan)
                    .withHostRocks("Basalt", "Limestone"),
            OreVein.overworld(
                            "diamond",
                            208,
                            -58,
                            -12,
                            40,
                            2,
                            18,
                            Materials.Graphite,
                            Materials.Graphite,
                            Materials.Diamond,
                            Materials.PinkDiamond)
                    .withHostRocks("Kimberlite", "GraniteBlack"),
            OreVein.overworld(
                            "pitchblende",
                            216,
                            -54,
                            4,
                            40,
                            3,
                            20,
                            OreMaterials.Pitchblende,
                            OreMaterials.Pitchblende,
                            OreMaterials.Uraninite,
                            OreMaterials.Uraninite)
                    .withHostRocks("GraniteRed", "GraniteBlack"),
            OreVein.overworld(
                            "monazite",
                            216,
                            -44,
                            12,
                            30,
                            3,
                            18,
                            OreMaterials.Bastnasite,
                            OreMaterials.Bastnasite,
                            Materials.Monazite,
                            Materials.Neodymium)
                    .withHostRocks("Basalt", "GraniteRed"),
            OreVein.overworld(
                            "tungstate",
                            224,
                            -54,
                            4,
                            10,
                            3,
                            18,
                            OreMaterials.Scheelite,
                            OreMaterials.Russellite,
                            OreMaterials.Tungstate,
                            OreMaterials.Pinalite)
                    .withHostRocks("GraniteRed", "Limestone")
                    .withSpreadPool(OreMaterials.Ferberite, OreMaterials.Wolframite),
            OreVein.overworld(
                            "gold",
                            224,
                            -48,
                            8,
                            15,
                            3,
                            18,
                            Materials.Pyrite,
                            OreMaterials.Chalcopyrite,
                            OreMaterials.Arsenopyrite,
                            Materials.Gold)
                    .withHostRocks("Andesite", "Slate", "Quartzite"),
            OreVein.overworld(
                            "beryllium",
                            240,
                            -54,
                            4,
                            15,
                            3,
                            18,
                            Materials.Aquamarine,
                            Materials.Maxixe,
                            Materials.Emerald,
                            Materials.Thorium)
                    .withHostRocks("GraniteBlack", "GraniteRed"),
            OreVein.overworld(
                            "beryllium2",
                            256,
                            -54,
                            4,
                            15,
                            3,
                            18,
                            Materials.Bixbite,
                            Materials.Goshenite,
                            Materials.Heliodor,
                            Materials.Morganite)
                    .withHostRocks("GraniteBlack", "GraniteRed"),
            OreVein.overworld(
                            "tantalum",
                            240,
                            -56,
                            -4,
                            8,
                            3,
                            18,
                            OreMaterials.Tantalite,
                            OreMaterials.Columbite,
                            OreMaterials.Coltan,
                            OreMaterials.Tantalite)
                    .withHostRocks("GraniteRed", "GraniteBlack"),
            OreVein.overworld(
                            "molybdenum",
                            256,
                            -44,
                            16,
                            5,
                            3,
                            18,
                            OreMaterials.Wulfenite,
                            OreMaterials.Molybdenite,
                            Materials.Molybdenum,
                            OreMaterials.Powellite)
                    .withHostRocks("Limestone", "Granite"),
            OreVein.overworld(
                            "platinum",
                            272,
                            -54,
                            6,
                            5,
                            3,
                            18,
                            OreMaterials.Cooperite,
                            Materials.Palladium,
                            OreMaterials.Sperrylite,
                            Materials.Iridium)
                    .withHostRocks("GraniteBlack", "Komatiite"),

            // ── Tier 4: Chemical gemstone and silica families (S = 224..336) ──
            OreVein.overworld(
                            "garnet",
                            224,
                            -48,
                            14,
                            40,
                            3,
                            18,
                            Materials.Almandine,
                            Materials.Pyrope,
                            Materials.Andradite,
                            Materials.Uvarovite)
                    .withHostRocks("Slate", "Greenschist", "Basalt"),
            OreVein.overworld(
                            "peridot",
                            224,
                            -48,
                            14,
                            40,
                            3,
                            18,
                            OreMaterials.Kyanite,
                            Materials.MagnesiumCarbonate,
                            Materials.Peridot,
                            OreMaterials.Glauconite)
                    .withHostRocks("Basalt", "Komatiite", "Slate"),
            OreVein.overworld(
                            "sapphire",
                            240,
                            -48,
                            14,
                            30,
                            3,
                            18,
                            Materials.BlueSapphire,
                            Materials.OrangeSapphire,
                            Materials.YellowSapphire,
                            Materials.Ruby)
                    .withHostRocks("Diorite", "Marble")
                    .withSpreadPool(Materials.Sapphire),
            OreVein.overworld(
                            "sapphire2",
                            256,
                            -48,
                            14,
                            25,
                            3,
                            18,
                            Materials.GreenSapphire,
                            Materials.Spinel,
                            Materials.BalasRuby,
                            Materials.PurpleSapphire)
                    .withHostRocks("Diorite", "Marble"),
            OreVein.overworld(
                            "topaz_gem",
                            272,
                            -36,
                            28,
                            20,
                            3,
                            18,
                            Materials.Topaz,
                            Materials.BlueTopaz,
                            Materials.Amethyst,
                            Materials.Opal)
                    .withHostRocks("Granite", "Diorite", "Marble")
                    .withSpreadPool(Materials.Tanzanite),
            OreVein.overworld(
                            "jasper",
                            336,
                            16,
                            72,
                            20,
                            3,
                            16,
                            Materials.RedJasper,
                            Materials.YellowJasper,
                            Materials.BlueJasper,
                            Materials.GreenJasper)
                    .withHostRocks("Quartzite", "Limestone")
                    .withSpreadPool(Materials.OceanJasper, Materials.RainforestJasper),
            OreVein.overworld(
                            "tigereye",
                            336,
                            16,
                            72,
                            20,
                            3,
                            16,
                            Materials.TigerEye,
                            Materials.CatsEye,
                            Materials.DragonEye,
                            Materials.HawksEye)
                    .withHostRocks("Quartzite", "Slate")
                    .withSpreadPool(Materials.BlackEye, Materials.TigerIron));

    /** A lower shelf for shallow Overworld bands when a column's terrain lies below the primary band. */
    public static Optional<HeightRange> reserveHeights(String dimension, String name, HeightRange terrain) {
        if (!OreVeinDeclaration.OVERWORLD.equals(dimension)) return Optional.empty();
        var beneathSurface = new HeightRange(terrain.min(), terrain.max() - SURFACE_MARGIN);
        return OVERWORLD_VEINS.stream()
                .filter(vein -> vein.name().equals(name))
                .map(vein -> vein.heights(dimension))
                .filter(heights -> heights.min() >= COASTAL_RESERVE_THRESHOLD_Y)
                .map(heights -> new HeightRange(COASTAL_RESERVE_MIN_Y, heights.min() - 1).intersect(beneathSurface))
                .filter(heights -> !heights.isEmpty())
                .findFirst();
    }

    public static HeightRange reservePlacement(HeightRange reserve, int surfaceY) {
        int top = Math.min(reserve.max(), surfaceY - SURFACE_MARGIN);
        return new HeightRange(Math.max(reserve.min(), top - COASTAL_RESERVE_DEPTH), top);
    }

    public static int selectionWeight(String dimension, List<OreVein> veins) {
        // End and addon weighted dimensions keep empty rolls so low-weight declarations stay rare.
        int weight = OreVeinDeclaration.OVERWORLD.equals(dimension) ? 0 : EMPTY_VEIN_WEIGHT;
        for (var vein : veins) weight = Math.addExact(weight, vein.weight());
        return weight;
    }

    /**
     * All GT6 small ores flagged {@code GEN_OVERWORLD} ({@code Loader_Worldgen}), including
     * {@code ore.small.eudialyte}. Mod-compat entries gated on absent third-party mods
     * (Thaumcraft/AE2/IHL/HEX/...) are omitted.
     */
    public static final List<SmallOre> OVERWORLD_SMALL_ORES = List.of(
            //           name            minY maxY amt  material                  dist                    1/N chunks
            new SmallOre("copper", 60, 120, 2, Materials.Copper, Distribution.UNIFORM, 2),
            new SmallOre("chalcopyrite", 60, 120, 2, OreMaterials.Chalcopyrite, Distribution.UNIFORM, 2),
            new SmallOre("malachite", 40, 70, 1, OreMaterials.Malachite, Distribution.UNIFORM, 4),
            new SmallOre("tin", 60, 120, 2, Materials.Tin, Distribution.UNIFORM, 2),
            new SmallOre("cassiterite", 60, 120, 2, OreMaterials.Cassiterite, Distribution.UNIFORM, 2),
            new SmallOre("zinc", 40, 70, 1, Materials.Zinc, Distribution.UNIFORM, 4),
            new SmallOre("sphalerite", 30, 60, 1, OreMaterials.Sphalerite, Distribution.UNIFORM, 2),
            new SmallOre("smithsonite", 30, 60, 1, OreMaterials.Smithsonite, Distribution.UNIFORM, 4),
            new SmallOre("stibnite", 20, 40, 1, OreMaterials.Stibnite, Distribution.UNIFORM, 4),
            new SmallOre("bismuth", 80, 120, 1, Materials.Bismuth, Distribution.UNIFORM, 4),
            new SmallOre("lead", 40, 80, 2, Materials.Lead, Distribution.UNIFORM, 2),
            new SmallOre("galena", 40, 80, 2, OreMaterials.Galena, Distribution.UNIFORM, 2),
            new SmallOre("silver", -40, 42, 1, Materials.Silver, Distribution.TRIANGLE, 4),
            new SmallOre("gold", -60, 30, 1, Materials.Gold, Distribution.TRIANGLE, 4),
            new SmallOre("pyrite", -56, 48, 1, Materials.Pyrite, Distribution.TRIANGLE, 4),
            new SmallOre("hematite", 40, 80, 3, Materials.Hematite, Distribution.UNIFORM, 2),
            new SmallOre("pyrolusite", -36, 46, 1, Materials.Pyrolusite, Distribution.TRIANGLE, 4),
            new SmallOre("garnierite", -38, 44, 1, OreMaterials.Garnierite, Distribution.TRIANGLE, 4),
            new SmallOre("pentlandite", -56, 36, 1, OreMaterials.Pentlandite, Distribution.TRIANGLE, 4),
            new SmallOre("scheelite", -64, 16, 1, OreMaterials.Scheelite, Distribution.TRIANGLE, 4),
            new SmallOre("tungstate", -56, 8, 1, OreMaterials.Tungstate, Distribution.TRIANGLE, 4),
            new SmallOre("uraninite", -64, -20, 1, OreMaterials.Uraninite, Distribution.TRIANGLE, 4),
            new SmallOre("tantalite", -48, -10, 1, OreMaterials.Tantalite, Distribution.TRIANGLE, 4),
            new SmallOre("chromite", -64, 4, 1, OreMaterials.Chromite, Distribution.TRIANGLE, 4),
            new SmallOre("salt", 40, 80, 1, Materials.Salt, Distribution.UNIFORM, 4),
            new SmallOre("rocksalt", 40, 80, 1, Materials.Sylvite, Distribution.UNIFORM, 4),
            new SmallOre("borax", -32, 44, 1, OreMaterials.Borax, Distribution.UNIFORM, 4),
            new SmallOre("asbestos", -30, 46, 1, Materials.Asbestos, Distribution.UNIFORM, 4),
            new SmallOre("diamond", -64, -24, 1, Materials.Diamond, Distribution.TRIANGLE, 4),
            new SmallOre("amber", -20, 70, 1, Materials.Amber, Distribution.UNIFORM, 4),
            new SmallOre("craponite", -44, 250, 1, Materials.Craponite, Distribution.UNIFORM, 4),
            new SmallOre("redstone", -64, 10, 2, Materials.Redstone, Distribution.TRIANGLE, 2),
            new SmallOre("lapis", -38, 42, 1, Materials.Lapis, Distribution.TRIANGLE, 4),
            new SmallOre("eudialyte", -44, 40, 1, CompoundMaterials.Eudialyte, Distribution.UNIFORM, 4),
            new SmallOre("azurite", -18, 42, 1, Materials.Azurite, Distribution.UNIFORM, 4),
            new SmallOre("coal", 40, 100, 3, Materials.Coal, Distribution.UNIFORM, 2),
            new SmallOre("graphite", -64, -20, 1, Materials.Graphite, Distribution.TRIANGLE, 4),
            new SmallOre("pollucite", -55, 250, 1, OreMaterials.Pollucite, Distribution.UNIFORM, 4),
            new SmallOre("zeolite", -52, 250, 1, OreMaterials.Zeolite, Distribution.UNIFORM, 4),
            new SmallOre("sulfur", -60, -8, 1, Materials.Sulfur, Distribution.UNIFORM, 4));

    // ── The End (GT6 ORE_END large veins; platinum/molybdenum/cassiterite are shared with the
    //    overworld, naquadah/trinium are End-exclusive) ──

    /**
     * GT6's {@code ORE_END} veins in registration order, plus the three shared ones
     * (platinum, molybdenum, cassiterite). End cassiterite and trinium weights are reduced
     * to 17/290 and 10/290; the removed weight is reserved for empty grid cells.
     */
    public static final List<OreVein> END_VEINS = List.of(
            new OreVein(
                    "platinum",
                    40,
                    50,
                    5,
                    3,
                    16,
                    OreMaterials.Cooperite,
                    Materials.Palladium,
                    OreMaterials.Sperrylite,
                    Materials.Iridium),
            new OreVein(
                    "molybdenum",
                    20,
                    50,
                    5,
                    3,
                    16,
                    OreMaterials.Wulfenite,
                    OreMaterials.Molybdenite,
                    Materials.Molybdenum,
                    OreMaterials.Powellite),
            new OreVein(
                    "cassiterite",
                    40,
                    90,
                    17,
                    5,
                    24,
                    OreMaterials.Stannite,
                    OreMaterials.Kesterite,
                    OreMaterials.Huebnerite,
                    OreMaterials.Cassiterite),
            new OreVein(
                    "naquadah",
                    10,
                    60,
                    10,
                    4,
                    32,
                    Materials.Naquadah,
                    Materials.Naquadah,
                    Materials.Naquadah,
                    Materials.Naquadah),
            new OreVein(
                    "trinium",
                    10,
                    90,
                    10,
                    1,
                    12,
                    Materials.Trinium,
                    Materials.Trinium,
                    Materials.Trinium,
                    Materials.Trinium));
    /** Reduced End vein weights remain empty rolls instead of increasing the other veins. */
    private static final int EMPTY_VEIN_WEIGHT = (170 - 17) + (100 - 10);

    /** GT6 small ores flagged {@code GEN_NETHER}. */
    public static final List<SmallOre> NETHER_SMALL_ORES = List.of(
            new SmallOre("cassiterite", 60, 120, 16, OreMaterials.Cassiterite),
            new SmallOre("bismuth", 80, 120, 8, Materials.Bismuth),
            new SmallOre("gold", 20, 40, 4, Materials.Gold),
            new SmallOre("scheelite", 5, 50, 1, OreMaterials.Scheelite),
            new SmallOre("salt", 40, 80, 6, Materials.Salt),
            new SmallOre("rocksalt", 40, 80, 6, Materials.Sylvite),
            new SmallOre("borax", 10, 40, 4, OreMaterials.Borax),
            new SmallOre("asbestos", 20, 40, 8, Materials.Asbestos),
            new SmallOre("diamond", 5, 10, 2, Materials.Diamond),
            new SmallOre("craponite", 5, 250, 2, Materials.Craponite),
            new SmallOre("redstone", 5, 20, 16, Materials.Redstone),
            new SmallOre("graphite", 5, 10, 2, Materials.Graphite),
            new SmallOre("pollucite", 1, 250, 1, OreMaterials.Pollucite),
            new SmallOre("zeolite", 1, 250, 1, OreMaterials.Zeolite),
            new SmallOre("coltan", 1, 250, 4, OreMaterials.Coltan),
            new SmallOre("niter", 10, 120, 32, Materials.Niter),
            new SmallOre("efrine", 90, 120, 8, Materials.Efrine),
            new SmallOre("cinnabar", 5, 250, 16, OreMaterials.Cinnabar));

    /** GT6 End small ores, with the shallow copper and tin group adapted to island terrain. */
    public static final List<SmallOre> END_SMALL_ORES = List.of(
            new SmallOre("copper", 48, 72, 8, Materials.Copper),
            new SmallOre("chalcopyrite", 48, 72, 8, OreMaterials.Chalcopyrite),
            new SmallOre("malachite", 40, 70, 8, OreMaterials.Malachite),
            new SmallOre("tin", 48, 72, 8, Materials.Tin),
            new SmallOre("cassiterite", 48, 72, 8, OreMaterials.Cassiterite),
            new SmallOre("zinc", 40, 70, 4, Materials.Zinc),
            new SmallOre("sphalerite", 30, 60, 12, OreMaterials.Sphalerite),
            new SmallOre("smithsonite", 30, 60, 2, OreMaterials.Smithsonite),
            new SmallOre("stibnite", 20, 40, 2, OreMaterials.Stibnite),
            new SmallOre("lead", 40, 80, 16, Materials.Lead),
            new SmallOre("galena", 40, 80, 16, OreMaterials.Galena),
            new SmallOre("silver", 20, 40, 4, Materials.Silver),
            new SmallOre("gold", 20, 40, 4, Materials.Gold),
            new SmallOre("pyrite", 20, 40, 4, Materials.Pyrite),
            new SmallOre("hematite", 40, 80, 24, Materials.Hematite),
            new SmallOre("pyrolusite", 20, 40, 4, Materials.Pyrolusite),
            new SmallOre("garnierite", 20, 40, 4, OreMaterials.Garnierite),
            new SmallOre("pentlandite", 20, 40, 4, OreMaterials.Pentlandite),
            new SmallOre("scheelite", 5, 50, 1, OreMaterials.Scheelite),
            new SmallOre("salt", 40, 80, 6, Materials.Salt),
            new SmallOre("rocksalt", 40, 80, 6, Materials.Sylvite),
            new SmallOre("borax", 10, 40, 4, OreMaterials.Borax),
            new SmallOre("craponite", 5, 250, 2, Materials.Craponite),
            new SmallOre("coltan", 1, 250, 4, OreMaterials.Coltan),
            new SmallOre("platinum", 20, 40, 6, Materials.Platinum),
            new SmallOre("iridium", 20, 40, 6, Materials.Iridium),
            new SmallOre("sperrylite", 20, 40, 4, OreMaterials.Sperrylite),
            new SmallOre("cooperite", 20, 40, 4, OreMaterials.Cooperite),
            new SmallOre("naquadah", 10, 80, 6, Materials.Naquadah),
            new SmallOre("trinium", 10, 80, 12, Materials.Trinium));
}
