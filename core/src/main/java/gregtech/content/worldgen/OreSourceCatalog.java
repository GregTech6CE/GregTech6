package gregtech.content.worldgen;

import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.api.material.GTMaterial;
import gregtech.content.block.BlackSandDefinitions;
import gregtech.content.block.SpecialOreDefinitions;
import gregtech.content.material.generated.OreMaterials;
import gregtech.content.worldgen.GTBedrockOres.BedrockOre;
import gregtech.content.worldgen.GTBedrockOres.Depth;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import gregtech.content.worldgen.GTOreVeins.OreVein;
import gregtech.content.worldgen.GTOreVeins.SmallOre;
import gregtech.content.worldgen.OreVeinLayout.RegionalPlan;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/** Linked world generation sources, grouped by the material they provide. */
public final class OreSourceCatalog {
    public enum Kind {
        VEIN,
        SMALL_ORE,
        BEDROCK,
        COLTAN_FIELD,
        COLTAN_BEDROCK,
        DUNGEON_BEDROCK,
        BLACK_SAND,
        NETHER_QUARTZ,
        NETHER_CRYSTALS;

        public boolean specialDeposit() {
            return switch (this) {
                case COLTAN_FIELD, COLTAN_BEDROCK, DUNGEON_BEDROCK, BLACK_SAND, NETHER_QUARTZ, NETHER_CRYSTALS -> true;
                default -> false;
            };
        }

        boolean standaloneBlock() {
            return switch (this) {
                case BLACK_SAND, NETHER_QUARTZ, NETHER_CRYSTALS -> true;
                default -> false;
            };
        }
    }

    public enum Geology {
        DISABLED,
        WITHOUT_VANILLA_ORES,
        WITH_VANILLA_ORES
    }

    public record Source(String dimension, Kind kind, String name, HeightRange heights, String blockId) {
        public boolean enabled(Geology geology) {
            if (kind == Kind.BEDROCK) return true;
            return geology != Geology.DISABLED
                    && (geology == Geology.WITH_VANILLA_ORES
                            || !blockId.startsWith("minecraft:")
                            || !blockId.endsWith("_ore"));
        }

        public HeightRange availableHeights(HeightRange terrain) {
            var primary = heights.intersect(terrain);
            return primary.isEmpty() && kind == Kind.VEIN
                    ? GTOreVeins.reserveHeights(dimension, heights, terrain).orElse(primary)
                    : primary;
        }
    }

    private static final String OVERWORLD = OreVeinDeclaration.OVERWORLD;
    private static final String NETHER = OreVeinDeclaration.NETHER;
    private static final String END = OreVeinDeclaration.END;

    public static final int DEFAULT_OVERWORLD_SEA_LEVEL = 63;
    public static final HeightRange NETHER_QUARTZ_HEIGHTS = new HeightRange(
            NetherDepositRules.QUARTZ_BASE_Y, NetherDepositRules.QUARTZ_BASE_Y + NetherDepositRules.QUARTZ_OPTIONS - 1);

    public static HeightRange blackSandHeights(int seaLevel) {
        return new HeightRange(seaLevel - 12, seaLevel + 1);
    }

    public static HeightRange netherCrystalHeights(HeightRange terrain) {
        return new HeightRange(NetherDepositRules.WATER_LEVEL + 1, terrain.max() - 1).intersect(terrain);
    }

    public static GTMaterial netherCrystalMaterial(String blockId) {
        String suffix = blockId.substring("crystal_ore_".length());
        return GTMaterialRegistry.get(Character.toUpperCase(suffix.charAt(0)) + suffix.substring(1));
    }

    private static volatile OreSourceCatalog linked;
    private static volatile Map<String, List<OreVein>> publishedAddonVeins = Map.of();
    private static volatile Map<String, List<SmallOre>> publishedAddonSmallOres = Map.of();
    private static volatile Map<String, List<BedrockOre>> publishedAddonBedrockOres = Map.of();

    private final Set<GTMaterial> oreForms;
    private final Map<GTMaterial, Set<Source>> sources;
    private final Map<String, List<BedrockOre>> bedrock;
    private final Map<String, List<OreVein>> veins;
    private final Map<String, List<RegionalPlan>> regionalPlans;
    private final Map<String, List<SmallOre>> smallOres;

    private OreSourceCatalog(Builder builder, WorldgenDatapackConfig datapack) {
        veins = freeze(builder.veins);
        var plans = new LinkedHashMap<String, List<RegionalPlan>>();
        veins.forEach((dimension, entries) ->
                plans.put(dimension, OreVeinLayout.regionalPlans(dimension, entries, datapack)));
        regionalPlans = Map.copyOf(plans);
        smallOres = freeze(builder.smallOres);
        oreForms = Collections.unmodifiableSet(builder.oreForms);
        builder.sources.replaceAll((material, entries) -> Collections.unmodifiableSet(entries));
        sources = Collections.unmodifiableMap(builder.sources);
        bedrock = freeze(builder.bedrock);
    }

    /** Available after the material definitions and their links have been installed. */
    public static OreSourceCatalog current() {
        OreSourceCatalog catalog = linked;
        if (catalog == null) throw new IllegalStateException("Ore sources have not been linked yet");
        return catalog;
    }

    static OreSourceCatalog linkedOrNull() {
        return linked;
    }

    static List<OreVein> publishedAddonVeins(String dimension) {
        return publishedAddonVeins.getOrDefault(dimension, List.of());
    }

    static OreSourceCatalog installBuiltins() {
        GTMaterialRegistry.requireCatalogInstalled();
        var builtins = build(Map.of(), Map.of(), Map.of());
        if (linked == null) linked = builtins;
        return builtins;
    }

    static void publish(
            OreSourceCatalog builtins, Map<String, List<OreVein>> veins, Map<String, List<SmallOre>> smallOres) {
        publish(builtins, veins, smallOres, Map.of());
    }

    static void publish(
            OreSourceCatalog builtins,
            Map<String, List<OreVein>> veins,
            Map<String, List<SmallOre>> smallOres,
            Map<String, List<BedrockOre>> bedrockOres) {
        publishedAddonVeins = veins;
        publishedAddonSmallOres = smallOres;
        publishedAddonBedrockOres = bedrockOres;
        linked = veins.isEmpty() && smallOres.isEmpty() && bedrockOres.isEmpty()
                ? builtins
                : build(veins, smallOres, bedrockOres);
    }

    /** Rebuilds the linked catalog from the active {@link WorldgenDatapackConfig} while preserving addon entries. */
    public static void reloadDatapack() {
        if (linked == null) return;
        linked = build(publishedAddonVeins, publishedAddonSmallOres, publishedAddonBedrockOres);
    }

    /** Creates an isolated catalog snapshot with extra addon entries for tests without mutating {@link #current()}. */
    public static OreSourceCatalog withAdditions(
            Map<String, List<OreVein>> addonVeins,
            Map<String, List<SmallOre>> addonSmallOres,
            Map<String, List<BedrockOre>> addonBedrockOres) {
        return build(addonVeins, addonSmallOres, addonBedrockOres);
    }

    /** Creates a self-contained catalog from only the given veins for behavior tests independent of built-in data. */
    static OreSourceCatalog fromVeins(Map<String, List<OreVein>> testVeins) {
        var builder = new Builder();
        testVeins.forEach((dimension, rows) -> rows.forEach(vein -> builder.vein(dimension, vein)));
        return new OreSourceCatalog(builder, WorldgenDatapackConfig.defaults());
    }

    boolean hasOreForm(GTMaterial material) {
        return oreForms.contains(material);
    }

    public Set<GTMaterial> materialsWithSources() {
        return sources.keySet();
    }

    public Set<Source> sources(GTMaterial material) {
        return sources.getOrDefault(material.resolve(), Set.of());
    }

    public Set<String> veinDimensions() {
        return veins.keySet();
    }

    public List<OreVein> veins(String dimension) {
        return veins.getOrDefault(dimension, List.of());
    }

    public List<RegionalPlan> regionalPlans(String dimension) {
        return regionalPlans.getOrDefault(dimension, List.of());
    }

    public Set<String> smallOreDimensions() {
        return smallOres.keySet();
    }

    public List<SmallOre> smallOres(String dimension) {
        return smallOres.getOrDefault(dimension, List.of());
    }

    public Set<String> bedrockDimensions() {
        return bedrock.keySet();
    }

    public List<BedrockOre> bedrockOres(String dimension, Geology geology) {
        return bedrockOres(dimension, geology, defaultTerrain(dimension), source -> true);
    }

    public List<BedrockOre> bedrockOres(
            String dimension, Geology geology, HeightRange terrain, Predicate<Source> active) {
        var ores = bedrock.getOrDefault(dimension, List.of());
        if (!OVERWORLD.equals(dimension) || geology == Geology.DISABLED) return ores;
        return ores.stream()
                .map(ore -> applyDepth(ore, sources(ore.material()), geology, terrain, active))
                .toList();
    }

    public static HeightRange defaultTerrain(String dimension) {
        return switch (dimension) {
            case OVERWORLD -> new HeightRange(-64, 319);
            case NETHER, END -> new HeightRange(0, 127);
            default -> new HeightRange(Integer.MIN_VALUE, Integer.MAX_VALUE);
        };
    }

    /** Baseline bedrock floor used in offline catalog previews; live worlds use {@code Level#getMinBuildHeight()}. */
    public static int defaultBedrockFloor(String dimension) {
        return OVERWORLD.equals(dimension) ? -64 : 0;
    }

    private static <T> Map<String, List<T>> freeze(Map<String, List<T>> buckets) {
        buckets.replaceAll((dimension, entries) -> List.copyOf(entries));
        return Collections.unmodifiableMap(buckets);
    }

    private static BedrockOre applyDepth(
            BedrockOre ore,
            Set<Source> ordinarySources,
            Geology geology,
            HeightRange terrain,
            Predicate<Source> active) {
        int depthBalance = 0;
        for (Source source : ordinarySources) {
            if (!source.dimension().equals(OVERWORLD)
                    || !source.enabled(geology)
                    || source.kind() == Kind.BEDROCK
                    || source.kind().specialDeposit()
                    || !active.test(source)) continue;
            var heights = source.availableHeights(terrain);
            if (heights.isEmpty()) continue;
            int minY = heights.min();
            if (minY < 0) depthBalance--;
            else if (minY >= WorldgenHeights.HEIGHT_ANCHOR_Y) depthBalance++;
        }
        if (depthBalance > 0) {
            return new BedrockOre(ore.name(), ore.material(), ore.chance() * 5 / 4, ore.flowerId(), Depth.SHALLOW);
        }
        if (depthBalance < 0) {
            return new BedrockOre(ore.name(), ore.material(), ore.chance() * 3 / 4, ore.flowerId(), Depth.DEEP);
        }
        return ore;
    }

    private static OreSourceCatalog build(
            Map<String, List<OreVein>> addonVeins,
            Map<String, List<SmallOre>> addonSmallOres,
            Map<String, List<BedrockOre>> addonBedrockOres) {
        var builder = new Builder();
        var datapack = WorldgenDatapackConfig.current();
        for (String dimension : datapack.depositDimensions()) {
            for (OreVein vein : datapack.veins(dimension)) builder.vein(dimension, vein);
        }
        for (OreVein bedrockOnly : datapack.bedrockOnlyVeins(OVERWORLD)) {
            builder.bedrockPrimaryWeights(bedrockOnly);
        }
        addonVeins.forEach((dimension, rows) -> rows.forEach(vein -> {
            var weights = datapack.veinWeights(dimension, vein.name());
            if (weights.anyVeinTierEnabled()) {
                builder.vein(dimension, vein);
            } else if (OVERWORLD.equals(dimension) && weights.bedrock() > 0) {
                builder.bedrockPrimaryWeights(vein);
            }
        }));
        for (String dimension : datapack.smallOreDimensions()) {
            for (SmallOre ore : datapack.smallOres(dimension)) builder.smallOre(dimension, ore);
        }
        addonSmallOres.forEach((dimension, rows) -> rows.forEach(ore -> {
            if (datapack.isSmallOreEnabled(dimension, ore.name())) builder.smallOre(dimension, ore);
        }));

        builder.deriveOverworldBedrock();
        GTBedrockOres.registerFixedDimensions(builder);
        addonBedrockOres.forEach((dimension, rows) -> rows.forEach(
                ore -> builder.bedrock(dimension, ore.name(), ore.material(), ore.chance(), ore.flowerId())));
        builder.specialDeposits();
        return new OreSourceCatalog(builder, datapack);
    }

    static final class Builder {
        private final Set<GTMaterial> oreForms = new LinkedHashSet<>();
        private final Map<GTMaterial, Set<Source>> sources = new LinkedHashMap<>();
        private final Map<String, List<BedrockOre>> bedrock = new LinkedHashMap<>();
        private final Map<String, List<OreVein>> veins = new LinkedHashMap<>();
        private final Map<String, List<SmallOre>> smallOres = new LinkedHashMap<>();
        private final Map<GTMaterial, Integer> primaryWeights = new LinkedHashMap<>();

        private void deriveOverworldBedrock() {
            var candidates = new LinkedHashSet<>(primaryWeights.keySet());
            candidates.addAll(GTBedrockOres.historicalMaterials());
            for (var material : candidates.stream()
                    .sorted(Comparator.comparing(GTMaterial::getName))
                    .toList()) {
                for (var option : GTBedrockOres.overworld(material, primaryWeights.getOrDefault(material, 0))) {
                    bedrock(OVERWORLD, option.name(), material, option.divisor(), option.flower());
                }
            }
        }

        private void bedrockPrimaryWeights(OreVein vein) {
            primaryWeights.merge(vein.top().resolve(), vein.weight(), Math::max);
            primaryWeights.merge(vein.bottom().resolve(), vein.weight(), Math::max);
        }

        private void vein(String dimension, OreVein vein) {
            veins.computeIfAbsent(dimension, key -> new ArrayList<>()).add(vein);
            if (OVERWORLD.equals(dimension)) {
                primaryWeights.merge(vein.top().resolve(), vein.weight(), Math::max);
                primaryWeights.merge(vein.bottom().resolve(), vein.weight(), Math::max);
            }
            var heights = vein.heights(dimension);
            boolean overworld = OVERWORLD.equals(dimension);
            for (GTMaterial material : vein.allMaterials()) {
                String blockId = overworld
                        ? SpecialOreDefinitions.overworldRockOreBlockId(
                                material.resolve().getName())
                        : null;
                source(
                        material,
                        new Source(dimension, Kind.VEIN, vein.name(), heights, blockId == null ? "" : blockId));
            }
        }

        private void smallOre(String dimension, SmallOre ore) {
            smallOres.computeIfAbsent(dimension, key -> new ArrayList<>()).add(ore);
            var heights = ore.heights(dimension, Integer.MIN_VALUE, Integer.MAX_VALUE);
            source(ore.material(), new Source(dimension, Kind.SMALL_ORE, ore.name(), heights, ""));
        }

        private void specialDeposits() {
            var field = new Source(OVERWORLD, Kind.COLTAN_FIELD, "coltan_field", SpecialOreDeposits.COLTAN_HEIGHTS, "");
            SpecialOreDeposits.COLTAN_ROLLS.forEach(material -> source(material, field));
            var floor = new HeightRange(-64, -64);
            source(OreMaterials.Coltan, new Source(OVERWORLD, Kind.COLTAN_BEDROCK, "coltan_centre", floor, ""));
            var dungeon = new Source(OVERWORLD, Kind.DUNGEON_BEDROCK, "dungeon_mine", floor, "");
            SpecialOreDeposits.DUNGEON_ROLLS.forEach(material -> source(material, dungeon));
            var blackSand = blackSandHeights(DEFAULT_OVERWORLD_SEA_LEVEL);
            for (String id : BlackSandDefinitions.IDS) {
                source(
                        GTMaterialRegistry.get(
                                BlackSandDefinitions.SPECS.get(id).material()),
                        new Source(OVERWORLD, Kind.BLACK_SAND, "black_sand", blackSand, id));
            }
            var netherTerrain = defaultTerrain(NETHER);
            source(
                    GTMaterialRegistry.get("NetherQuartz"),
                    new Source(
                            NETHER,
                            Kind.NETHER_QUARTZ,
                            "nether_quartz",
                            NETHER_QUARTZ_HEIGHTS.intersect(netherTerrain),
                            "block_ore_netherquartz"));
            var crystalHeights = netherCrystalHeights(netherTerrain);
            for (String id : NetherDepositRules.CRYSTALS) {
                source(
                        netherCrystalMaterial(id),
                        new Source(NETHER, Kind.NETHER_CRYSTALS, "nether_crystals", crystalHeights, id));
            }
        }

        void bedrock(String dimension, String name, GTMaterial material, int chance, String flower) {
            GTMaterial resolved = validMaterial(material, name);
            var list = bedrock.computeIfAbsent(dimension, key -> new ArrayList<>());
            for (BedrockOre existing : list) {
                if (existing.name().equals(name)) {
                    throw new IllegalStateException("Duplicate bedrock ore '" + name + "' for dimension " + dimension);
                }
            }
            int floor = defaultBedrockFloor(dimension);
            source(resolved, new Source(dimension, Kind.BEDROCK, name, new HeightRange(floor, floor), ""));
            list.add(new BedrockOre(name, resolved, chance, flower));
        }

        private void source(GTMaterial material, Source source) {
            GTMaterial resolved = validMaterial(material, source.name());
            if (!source.kind().standaloneBlock()) oreForms.add(resolved);
            sources.computeIfAbsent(resolved, key -> new LinkedHashSet<>()).add(source);
        }

        private static GTMaterial validMaterial(GTMaterial material, String source) {
            GTMaterial resolved = material.resolve();
            if (!resolved.isValid())
                throw new IllegalStateException("Invalid ore material for worldgen source " + source);
            return resolved;
        }
    }
}
