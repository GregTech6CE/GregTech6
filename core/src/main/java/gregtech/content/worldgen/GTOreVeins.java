package gregtech.content.worldgen;

import gregtech.api.addon.worldgen.HeightCoordinates;
import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.api.material.GTMaterial;
import gregtech.content.material.Materials;
import gregtech.content.material.generated.CompoundMaterials;
import gregtech.content.material.generated.OreMaterials;
import java.util.List;
import java.util.Optional;
import java.util.function.IntUnaryOperator;

/**
 * Ore generation catalogs based on GT6 {@code gregtech/loaders/b/Loader_Worldgen.java}
 * (the {@code ORE_OVERWORLD} large veins and {@code GEN_OVERWORLD} small ores).
 *
 * <p>Large veins retain the top, bottom, in-between and dispersed ores from the original
 * definitions. {@link OreVeinLayout} plans their shape and placement.
 *
 * <p>Small ores ({@code WorldgenOresSmall}): individual blocks scattered in every chunk,
 * roughly {@link SmallOre#amount} per chunk within the Y range.
 */
public final class GTOreVeins {
    public static final int SURFACE_MARGIN = 2;
    private static final int COASTAL_RESERVE_MIN_Y = 16;
    private static final int COASTAL_RESERVE_DEPTH = 28;

    private GTOreVeins() {}

    /** A large vein with either legacy GT6 or modern Y coordinates and optional preferred host rocks. */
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
            boolean subregional,
            List<String> hostRocks) {
        public OreVein {
            hostRocks = hostRocks == null || hostRocks.isEmpty() ? List.of() : List.copyOf(hostRocks);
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
            this(name, minY, maxY, weight, density, size, top, bottom, between, spread, coordinates, false, List.of());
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
                boolean subregional) {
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
                    subregional,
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
                    subregional,
                    List.of(rocks));
        }

        public HeightRange heights(String dimension) {
            if (coordinates == HeightCoordinates.ABSOLUTE) return new HeightRange(minY, maxY);
            return new HeightRange(
                    WorldgenHeights.legacyHeight(dimension, minY), WorldgenHeights.legacyHeight(dimension, maxY));
        }
    }

    public record SmallOre(
            String name, int minY, int maxY, int amount, GTMaterial material, Distribution distribution) {
        public SmallOre(String name, int minY, int maxY, int amount, GTMaterial material) {
            this(name, minY, maxY, amount, material, Distribution.UNIFORM);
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
            if (this == TRIANGLE) {
                int half = span / 2;
                return minY + random.applyAsInt(half + 1) + random.applyAsInt(span - half + 1);
            }
            return minY + random.applyAsInt(span + 1);
        }
    }

    /**
     * GT6 large veins flagged {@code ORE_OVERWORLD}, followed by additional Overworld sources.
     *
     */
    public static final List<OreVein> OVERWORLD_VEINS = List.of(
            //          name             minY maxY weight den size  top                          bottom
            //      between                      spread
            new OreVein(
                            "apatite",
                            40,
                            60,
                            60,
                            3,
                            16,
                            Materials.Apatite,
                            Materials.Apatite,
                            Materials.BluePhosphorus,
                            Materials.Phosphate)
                    .withHostRocks("Granite", "Limestone"),
            new OreVein(
                            "lapis",
                            20,
                            50,
                            40,
                            5,
                            16,
                            Materials.Lazurite,
                            Materials.Sodalite,
                            Materials.Lapis,
                            Materials.Azurite)
                    .withHostRocks("Marble", "Limestone"),
            new OreVein(
                            "bauxite",
                            50,
                            90,
                            80,
                            4,
                            24,
                            OreMaterials.Bauxite,
                            OreMaterials.Bauxite,
                            OreMaterials.Bauxite,
                            OreMaterials.Ilmenite)
                    .withHostRocks("Limestone", "Shale"),
            new OreVein(
                            "iodinesalt",
                            50,
                            60,
                            30,
                            3,
                            24,
                            Materials.IodineSalt,
                            Materials.Salt,
                            OreMaterials.Borax,
                            OreMaterials.Zeolite)
                    .withHostRocks("Limestone", "Shale"),
            new OreVein(
                            "rocksalt",
                            50,
                            60,
                            30,
                            3,
                            24,
                            Materials.Sylvite,
                            OreMaterials.Coltan,
                            OreMaterials.Lepidolite,
                            OreMaterials.Spodumene)
                    .withHostRocks("Limestone", "Shale"),
            new OreVein(
                            "asbestos",
                            10,
                            40,
                            30,
                            3,
                            16,
                            OreMaterials.Chromite,
                            Materials.Talc,
                            Materials.Gypsum,
                            Materials.Asbestos)
                    .withHostRocks("Greenschist", "Basalt", "Komatiite"),
            new OreVein(
                            "sapphire",
                            10,
                            40,
                            30,
                            3,
                            16,
                            Materials.BlueSapphire,
                            Materials.OrangeSapphire,
                            Materials.YellowSapphire,
                            Materials.Ruby)
                    .withHostRocks("Diorite", "Marble"),
            new OreVein(
                            "sapphire2",
                            10,
                            40,
                            30,
                            3,
                            16,
                            Materials.GreenSapphire,
                            Materials.Ruby,
                            Materials.BlueSapphire,
                            Materials.PurpleSapphire)
                    .withHostRocks("Diorite", "Marble"),
            new OreVein(
                            "garnet",
                            10,
                            40,
                            60,
                            3,
                            16,
                            Materials.Almandine,
                            Materials.Pyrope,
                            Materials.Andradite,
                            Materials.Uvarovite)
                    .withHostRocks("Slate", "Greenschist", "Basalt"),
            new OreVein(
                            "pitchblende",
                            10,
                            40,
                            40,
                            3,
                            16,
                            OreMaterials.Pitchblende,
                            OreMaterials.Pitchblende,
                            OreMaterials.Uraninite,
                            OreMaterials.Uraninite)
                    .withHostRocks("GraniteRed", "GraniteBlack"),
            new OreVein(
                            "monazite",
                            20,
                            40,
                            30,
                            3,
                            16,
                            OreMaterials.Bastnasite,
                            OreMaterials.Bastnasite,
                            Materials.Monazite,
                            Materials.Neodymium)
                    .withHostRocks("Basalt", "GraniteRed"),
            new OreVein(
                            "diamond",
                            5,
                            20,
                            40,
                            2,
                            16,
                            Materials.Graphite,
                            Materials.Graphite,
                            Materials.Diamond,
                            Materials.Graphite)
                    .withHostRocks("Kimberlite", "GraniteBlack"),
            new OreVein(
                            "galena",
                            30,
                            60,
                            40,
                            5,
                            16,
                            OreMaterials.Galena,
                            OreMaterials.Galena,
                            Materials.Silver,
                            Materials.Lead)
                    .withHostRocks("Limestone", "Marble"),
            new OreVein(
                            "quartz",
                            40,
                            80,
                            60,
                            3,
                            16,
                            Materials.MilkyQuartz,
                            OreMaterials.Barite,
                            Materials.CertusQuartz,
                            Materials.CertusQuartz)
                    .withHostRocks("Quartzite", "Granite"),
            new OreVein(
                            "peridot",
                            10,
                            40,
                            60,
                            3,
                            16,
                            OreMaterials.Kyanite,
                            Materials.MagnesiumCarbonate,
                            Materials.Peridot,
                            OreMaterials.Glauconite)
                    .withHostRocks("Basalt", "Komatiite", "Slate"),
            new OreVein(
                            "gold",
                            20,
                            30,
                            5,
                            3,
                            16,
                            Materials.Pyrite,
                            OreMaterials.Chalcopyrite,
                            OreMaterials.Arsenopyrite,
                            Materials.Gold)
                    .withHostRocks("Andesite", "Slate", "Quartzite"),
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
                            Materials.Iridium)
                    .withHostRocks("GraniteBlack", "Komatiite"),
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
                            OreMaterials.Powellite)
                    .withHostRocks("Limestone", "Granite"),
            new OreVein(
                            "cassiterite",
                            40,
                            90,
                            170,
                            5,
                            24,
                            OreMaterials.Stannite,
                            OreMaterials.Kesterite,
                            OreMaterials.Huebnerite,
                            OreMaterials.Cassiterite)
                    .withHostRocks("Marble", "Granite"),
            new OreVein(
                            "tungstate",
                            20,
                            50,
                            10,
                            3,
                            16,
                            OreMaterials.Scheelite,
                            OreMaterials.Russellite,
                            OreMaterials.Tungstate,
                            OreMaterials.Pinalite)
                    .withHostRocks("GraniteRed", "Limestone"),
            new OreVein(
                            "manganese",
                            20,
                            30,
                            20,
                            3,
                            16,
                            Materials.Grossular,
                            Materials.Spessartine,
                            Materials.Pyrolusite,
                            OreMaterials.Coltan)
                    .withHostRocks("Basalt", "Limestone"),
            new OreVein(
                            "beryllium",
                            5,
                            30,
                            15,
                            3,
                            16,
                            Materials.Aquamarine,
                            Materials.Maxixe,
                            Materials.Emerald,
                            Materials.Thorium)
                    .withHostRocks("GraniteBlack", "GraniteRed"),
            new OreVein(
                            "beryllium2",
                            5,
                            30,
                            15,
                            3,
                            16,
                            Materials.Bixbite,
                            Materials.Goshenite,
                            Materials.Heliodor,
                            Materials.Morganite)
                    .withHostRocks("GraniteBlack", "GraniteRed"),
            new OreVein(
                            "titanium",
                            10,
                            40,
                            40,
                            3,
                            16,
                            Materials.Rutile,
                            Materials.Rutile,
                            Materials.Zircon,
                            OreMaterials.Ilmenite,
                            HeightCoordinates.LEGACY,
                            true)
                    .withHostRocks("Basalt", "Marble"),
            new OreVein(
                            "nickel",
                            10,
                            40,
                            40,
                            3,
                            16,
                            OreMaterials.Garnierite,
                            Materials.Nickel,
                            OreMaterials.Cobaltite,
                            OreMaterials.Pentlandite)
                    .withHostRocks("Diorite", "Komatiite", "Basalt"),
            new OreVein(
                            "redstone",
                            10,
                            40,
                            60,
                            3,
                            24,
                            Materials.Redstone,
                            Materials.Redstone,
                            Materials.Ruby,
                            OreMaterials.Cinnabar)
                    .withHostRocks("Komatiite", "Basalt"),
            new OreVein(
                            "tetrahedrite",
                            70,
                            120,
                            150,
                            4,
                            24,
                            OreMaterials.Tetrahedrite,
                            OreMaterials.Tetrahedrite,
                            Materials.Copper,
                            OreMaterials.Stibnite)
                    .withHostRocks("Blueschist", "Andesite"),
            new OreVein(
                    "iron",
                    10,
                    40,
                    120,
                    4,
                    24,
                    OreMaterials.BrownLimonite,
                    OreMaterials.YellowLimonite,
                    Materials.Hematite,
                    OreMaterials.Malachite),
            new OreVein(
                    "copper",
                    10,
                    30,
                    80,
                    4,
                    24,
                    OreMaterials.Chalcopyrite,
                    Materials.Hematite,
                    Materials.Pyrite,
                    Materials.Copper),
            new OreVein(
                            "tantalum",
                            8,
                            28,
                            8,
                            3,
                            16,
                            OreMaterials.Tantalite,
                            OreMaterials.Columbite,
                            OreMaterials.Coltan,
                            OreMaterials.Tantalite)
                    .withHostRocks("GraniteRed", "GraniteBlack"),
            new OreVein(
                            "gt6ce:chromite",
                            -38,
                            18,
                            0,
                            3,
                            16,
                            OreMaterials.Chromite,
                            OreMaterials.Chromite,
                            OreMaterials.Chromite,
                            Materials.Uvarovite,
                            HeightCoordinates.ABSOLUTE,
                            true)
                    .withHostRocks("Basalt", "Greenschist", "Komatiite"));

    /** A lower shelf for the built-in shallow bands when a region has no ground in the original band. */
    public static Optional<HeightRange> reserveHeights(String dimension, String name, HeightRange terrain) {
        if (!OreVeinDeclaration.OVERWORLD.equals(dimension)) return Optional.empty();
        var beneathSurface = new HeightRange(terrain.min(), terrain.max() - SURFACE_MARGIN);
        return OVERWORLD_VEINS.stream()
                .filter(vein -> vein.name().equals(name))
                .map(vein -> vein.heights(dimension))
                .filter(heights -> heights.min() >= WorldgenHeights.HEIGHT_ANCHOR_Y)
                .map(heights -> new HeightRange(COASTAL_RESERVE_MIN_Y, heights.min() - 1).intersect(beneathSurface))
                .filter(heights -> !heights.isEmpty())
                .findFirst();
    }

    public static HeightRange reservePlacement(HeightRange reserve, int surfaceY) {
        int top = Math.min(reserve.max(), surfaceY - SURFACE_MARGIN);
        return new HeightRange(Math.max(reserve.min(), top - COASTAL_RESERVE_DEPTH), top);
    }

    public static int selectionWeight(String dimension, List<OreVein> veins) {
        // Addon dimensions start with empty cells too, so a lone low-weight declaration stays rare.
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
            //           name            minY maxY amt  material
            new SmallOre("copper", 60, 120, 16, Materials.Copper),
            new SmallOre("chalcopyrite", 60, 120, 16, OreMaterials.Chalcopyrite),
            new SmallOre("malachite", 40, 70, 8, OreMaterials.Malachite),
            new SmallOre("tin", 60, 120, 16, Materials.Tin),
            new SmallOre("cassiterite", 60, 120, 16, OreMaterials.Cassiterite),
            new SmallOre("zinc", 40, 70, 4, Materials.Zinc),
            new SmallOre("sphalerite", 30, 60, 12, OreMaterials.Sphalerite),
            new SmallOre("smithsonite", 30, 60, 2, OreMaterials.Smithsonite),
            new SmallOre("stibnite", 20, 40, 2, OreMaterials.Stibnite),
            new SmallOre("bismuth", 80, 120, 8, Materials.Bismuth),
            new SmallOre("lead", 40, 80, 16, Materials.Lead),
            new SmallOre("galena", 40, 80, 16, OreMaterials.Galena),
            new SmallOre("silver", -40, 42, 4, Materials.Silver, Distribution.TRIANGLE),
            new SmallOre("gold", -60, 30, 4, Materials.Gold, Distribution.TRIANGLE),
            new SmallOre("pyrite", -56, 48, 4, Materials.Pyrite, Distribution.TRIANGLE),
            new SmallOre("hematite", 40, 80, 24, Materials.Hematite),
            new SmallOre("pyrolusite", -36, 46, 4, Materials.Pyrolusite, Distribution.TRIANGLE),
            new SmallOre("garnierite", -38, 44, 4, OreMaterials.Garnierite, Distribution.TRIANGLE),
            new SmallOre("pentlandite", -56, 36, 4, OreMaterials.Pentlandite, Distribution.TRIANGLE),
            new SmallOre("scheelite", -64, 16, 1, OreMaterials.Scheelite, Distribution.TRIANGLE),
            new SmallOre("tungstate", -56, 8, 1, OreMaterials.Tungstate, Distribution.TRIANGLE),
            new SmallOre("uraninite", -64, -20, 1, OreMaterials.Uraninite, Distribution.TRIANGLE),
            new SmallOre("tantalite", -48, -10, 1, OreMaterials.Tantalite, Distribution.TRIANGLE),
            new SmallOre("chromite", -64, 4, 2, OreMaterials.Chromite, Distribution.TRIANGLE),
            new SmallOre("salt", 40, 80, 6, Materials.Salt),
            new SmallOre("rocksalt", 40, 80, 6, Materials.Sylvite),
            new SmallOre("borax", -32, 44, 4, OreMaterials.Borax),
            new SmallOre("asbestos", -30, 46, 8, Materials.Asbestos),
            new SmallOre("diamond", -64, -24, 2, Materials.Diamond, Distribution.TRIANGLE),
            new SmallOre("amber", -20, 70, 1, Materials.Amber),
            new SmallOre("craponite", -44, 250, 2, Materials.Craponite),
            new SmallOre("redstone", -64, 10, 16, Materials.Redstone, Distribution.TRIANGLE),
            new SmallOre("lapis", -38, 42, 8, Materials.Lapis, Distribution.TRIANGLE),
            new SmallOre("eudialyte", -44, 40, 4, CompoundMaterials.Eudialyte),
            new SmallOre("azurite", -18, 42, 4, Materials.Azurite),
            new SmallOre("coal", 40, 100, 36, Materials.Coal),
            new SmallOre("graphite", -64, -20, 2, Materials.Graphite, Distribution.TRIANGLE),
            new SmallOre("pollucite", -55, 250, 1, OreMaterials.Pollucite),
            new SmallOre("zeolite", -52, 250, 1, OreMaterials.Zeolite),
            new SmallOre("sulfur", -60, -8, 8, Materials.Sulfur));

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
