package gregtech.content.worldgen;

import gregtech.GregTechConfig;
import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.content.worldgen.GTBedrockOres.BedrockOre;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import gregtech.content.worldgen.OreSourceCatalog.Kind;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;

/** The active ore features and their terrain envelopes for the recipe viewers. */
public record OreGenerationSummary(
        Map<String, Dimension> dimensions,
        Map<String, BedrockTable> bedrock,
        int bedrockDensity,
        Map<Kind, HeightRange> specialDeposits,
        int veinSpacingScalePercent) {
    private static final Map<ChunkGenerator, Features> FEATURES = Collections.synchronizedMap(new WeakHashMap<>());
    private static volatile OreGenerationSummary clientSummary;

    public OreGenerationSummary(
            Map<String, Dimension> dimensions,
            Map<String, BedrockTable> bedrock,
            int bedrockDensity,
            Map<Kind, HeightRange> specialDeposits) {
        this(dimensions, bedrock, bedrockDensity, specialDeposits, OreVeinSettings.DEFAULT_SPACING_SCALE);
    }

    public OreGenerationSummary {
        dimensions = Collections.unmodifiableMap(new LinkedHashMap<>(dimensions));
        bedrock = Collections.unmodifiableMap(new LinkedHashMap<>(bedrock));
        specialDeposits = Map.copyOf(specialDeposits);
        veinSpacingScalePercent = Math.max(
                OreVeinSettings.MIN_SPACING_SCALE,
                Math.min(OreVeinSettings.MAX_SPACING_SCALE, veinSpacingScalePercent));
    }

    public record Dimension(HeightRange heights, boolean veins, boolean smallOres) {
        boolean hasSources() {
            return veins || smallOres;
        }

        boolean supports(Kind kind) {
            return switch (kind) {
                case VEIN -> veins;
                case SMALL_ORE -> smallOres;
                default -> false;
            };
        }
    }

    private record Features(
            boolean veins,
            boolean smallOres,
            boolean bedrock,
            boolean coltan,
            boolean blackSand,
            boolean netherDeposits) {
        private static Features read(ChunkGenerator generator) {
            boolean veins = false,
                    smallOres = false,
                    bedrock = false,
                    coltan = false,
                    blackSand = false,
                    netherDeposits = false;
            for (var biome : generator.getBiomeSource().possibleBiomes()) {
                for (var step : generator.getBiomeGenerationSettings(biome).features()) {
                    for (var holder : step) {
                        var feature = holder.value().feature().value().feature();
                        veins |= feature instanceof GTOreVeinFeature;
                        smallOres |= feature instanceof GTSmallOreFeature;
                        bedrock |= feature instanceof GTBedrockOreFeature;
                        coltan |= feature instanceof GTColtanFeature;
                        blackSand |= feature instanceof GTBlackSandFeature;
                        netherDeposits |= feature instanceof GTNetherDepositFeature;
                    }
                }
            }
            return new Features(veins, smallOres, bedrock, coltan, blackSand, netherDeposits);
        }

        private Dimension ordinary(HeightRange heights, boolean geology, boolean veinsEnabled) {
            return new Dimension(heights, geology && veinsEnabled && veins, geology && smallOres);
        }
    }

    public record BedrockTable(int floor, Map<String, Integer> divisors) {
        public BedrockTable {
            divisors = Collections.unmodifiableMap(new LinkedHashMap<>(divisors));
        }

        private static BedrockTable from(int floor, List<BedrockOre> ores) {
            var divisors = new LinkedHashMap<String, Integer>();
            for (var ore : ores) divisors.put(ore.name(), ore.chance());
            return new BedrockTable(floor, divisors);
        }
    }

    public static HeightRange terrainHeights(LevelHeightAccessor level, ChunkGenerator generator) {
        var build = new HeightRange(level.getMinBuildHeight(), level.getMaxBuildHeight() - 1);
        if (!(generator instanceof NoiseBasedChunkGenerator)) return build;
        int floor = generator.getMinY();
        return build.intersect(new HeightRange(floor, floor + generator.getGenDepth() - 1));
    }

    static Dimension ordinarySources(String dimension, LevelHeightAccessor level, ChunkGenerator generator) {
        if (!GregTechConfig.Worldgen.GEOLOGY.enabled()) return null;
        return FEATURES.computeIfAbsent(generator, Features::read)
                .ordinary(terrainHeights(level, generator), true, GregTechConfig.veinsEnabledIn(dimension));
    }

    public static OreGenerationSummary capture(MinecraftServer server) {
        boolean geology = GregTechConfig.Worldgen.GEOLOGY.enabled();
        boolean deposits = GregTechConfig.Worldgen.DEPOSITS.enabled();
        boolean dungeonMines = GregTechConfig.Worldgen.DUNGEONS.enabled() && GTDungeonGenerator.miningBedrockEnabled();
        var dimensions = new LinkedHashMap<String, Dimension>();
        var bedrock = new LinkedHashMap<String, BedrockTable>();
        int density = 0;
        var special = new EnumMap<Kind, HeightRange>(Kind.class);
        for (var level : server.getAllLevels()) {
            String name = level.dimension().location().toString();
            boolean overworld = level.dimension() == Level.OVERWORLD;
            var generator = level.getChunkSource().getGenerator();
            var heights = terrainHeights(level, generator);
            if (heights.isEmpty()) continue;
            var features = FEATURES.computeIfAbsent(generator, Features::read);
            var ordinary = features.ordinary(heights, geology, GregTechConfig.veinsEnabledIn(name));
            if (ordinary.hasSources()) dimensions.put(name, ordinary);
            int floor = level.getMinBuildHeight();
            if (features.bedrock() && heights.min() == floor) {
                var generation = GTBedrockOreDimensions.generation(name, ordinary);
                if (!generation.ores().isEmpty()) {
                    bedrock.put(name, BedrockTable.from(floor, generation.ores()));
                    density = generation.density();
                }
            }
            if (overworld) {
                boolean dungeon = dungeonMines
                        && level.structureManager().shouldGenerateStructures()
                        && level.getChunkSource().getGeneratorState().possibleStructureSets().stream()
                                .flatMap(set -> set.value().structures().stream())
                                .anyMatch(entry -> entry.structure().value() instanceof GTDungeonStructure);
                special.putAll(overworldSpecialDeposits(
                        heights,
                        new HeightRange(floor, level.getMaxBuildHeight() - 1),
                        level.getSeaLevel(),
                        geology && features.coltan(),
                        GregTechConfig.Worldgen.BEDROCK_ORES.enabled(),
                        dungeon,
                        deposits && features.blackSand()));
            } else if (level.dimension() == Level.NETHER && deposits && features.netherDeposits()) {
                special.putAll(netherSpecialDeposits(heights));
            }
        }
        return new OreGenerationSummary(
                dimensions, bedrock, density, special, GregTechConfig.oreVeins().spacingScalePercent());
    }

    public boolean includes(OreSourceCatalog.Source source) {
        if (source.kind().specialDeposit()) return specialDeposits.containsKey(source.kind());
        if (source.kind() == OreSourceCatalog.Kind.BEDROCK) {
            var table = bedrock.get(source.dimension());
            return table != null && table.divisors().containsKey(source.name());
        }
        var dimension = dimensions.get(source.dimension());
        return dimension != null
                && dimension.supports(source.kind())
                && !source.availableHeights(dimension.heights()).isEmpty();
    }

    boolean includesVein(String dimension, GTOreVeins.OreVein vein) {
        var active = dimensions.get(dimension);
        if (active == null || !active.veins()) return false;
        var heights = vein.heights(dimension);
        return !heights.intersect(active.heights()).isEmpty()
                || GTOreVeins.reserveHeights(dimension, heights, active.heights())
                        .isPresent();
    }

    private static Map<Kind, HeightRange> overworldSpecialDeposits(
            HeightRange terrain,
            HeightRange build,
            int seaLevel,
            boolean coltan,
            boolean coltanBedrock,
            boolean dungeonMines,
            boolean blackSand) {
        var out = new EnumMap<Kind, HeightRange>(Kind.class);
        boolean hasBedrockFloor = terrain.min() == build.min();
        var floor = new HeightRange(build.min(), build.min());
        if (coltan) {
            var band = SpecialOreDeposits.COLTAN_HEIGHTS.intersect(terrain);
            if (!band.isEmpty()) out.put(Kind.COLTAN_FIELD, band);
            if (hasBedrockFloor && coltanBedrock) out.put(Kind.COLTAN_BEDROCK, floor);
        }
        if (hasBedrockFloor && dungeonMines) out.put(Kind.DUNGEON_BEDROCK, floor);
        if (blackSand) {
            var sand = OreSourceCatalog.blackSandHeights(seaLevel).intersect(terrain);
            if (!sand.isEmpty()) out.put(Kind.BLACK_SAND, sand);
        }
        return out;
    }

    private static Map<Kind, HeightRange> netherSpecialDeposits(HeightRange terrain) {
        var out = new EnumMap<Kind, HeightRange>(Kind.class);
        var quartz = OreSourceCatalog.NETHER_QUARTZ_HEIGHTS.intersect(terrain);
        if (!quartz.isEmpty()) out.put(Kind.NETHER_QUARTZ, quartz);
        var crystals = OreSourceCatalog.netherCrystalHeights(terrain);
        if (!crystals.isEmpty()) out.put(Kind.NETHER_CRYSTALS, crystals);
        return out;
    }

    public static void acceptClientSummary(OreGenerationSummary summary) {
        clientSummary = summary;
    }

    public static OreGenerationSummary received() {
        return clientSummary;
    }

    /** Uses the connected world's summary when available and a catalog preview otherwise. */
    public static OreGenerationSummary current() {
        var installed = clientSummary;
        if (installed != null) return installed;
        var overworldHeights = OreSourceCatalog.defaultTerrain(OreVeinDeclaration.OVERWORLD);
        boolean geology = GregTechConfig.Worldgen.GEOLOGY.enabled();
        boolean deposits = GregTechConfig.Worldgen.DEPOSITS.enabled();
        var special = overworldSpecialDeposits(
                overworldHeights,
                overworldHeights,
                OreSourceCatalog.DEFAULT_OVERWORLD_SEA_LEVEL,
                geology,
                GregTechConfig.Worldgen.BEDROCK_ORES.enabled(),
                GregTechConfig.Worldgen.DUNGEONS.enabled() && GTDungeonGenerator.miningBedrockEnabled(),
                deposits);
        if (deposits) {
            special.putAll(netherSpecialDeposits(OreSourceCatalog.defaultTerrain(OreVeinDeclaration.NETHER)));
        }
        var catalog = OreSourceCatalog.current();
        var names = new LinkedHashSet<>(catalog.veinDimensions());
        names.addAll(catalog.smallOreDimensions());
        var dimensions = new LinkedHashMap<String, Dimension>();
        if (geology) {
            for (String name : names) {
                var dimension = new Dimension(
                        OreSourceCatalog.defaultTerrain(name),
                        GregTechConfig.veinsEnabledIn(name)
                                && catalog.veinDimensions().contains(name),
                        catalog.smallOreDimensions().contains(name));
                if (dimension.hasSources()) dimensions.put(name, dimension);
            }
        }
        var bedrock = new LinkedHashMap<String, BedrockTable>();
        int density = 0;
        for (String name : catalog.bedrockDimensions()) {
            var generation = GTBedrockOreDimensions.generation(name, dimensions.get(name));
            if (!generation.ores().isEmpty()) {
                bedrock.put(name, BedrockTable.from(OreSourceCatalog.defaultBedrockFloor(name), generation.ores()));
                density = generation.density();
            }
        }
        return new OreGenerationSummary(
                dimensions, bedrock, density, special, GregTechConfig.oreVeins().spacingScalePercent());
    }
}
