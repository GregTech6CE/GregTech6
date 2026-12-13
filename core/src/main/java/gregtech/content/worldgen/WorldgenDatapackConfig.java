package gregtech.content.worldgen;

import gregtech.api.addon.worldgen.HeightCoordinates;
import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.api.material.GTMaterial;
import gregtech.content.block.stone.StoneType;
import gregtech.content.worldgen.GTBedrockOres.BedrockOre;
import gregtech.content.worldgen.GTOreVeins.DepositKind;
import gregtech.content.worldgen.GTOreVeins.Distribution;
import gregtech.content.worldgen.GTOreVeins.OreVein;
import gregtech.content.worldgen.GTOreVeins.SmallOre;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.recipe.data.JsonMaps;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Datapack-backed worldgen configuration shared across game features, prospecting and offline tools.
 *
 * <p>Built-in defaults live under {@code data/gt6ce/gt6ce_worldgen/{indicators,rock_strata,ore_layers,ore_veins,small_ores,bedrock_ores}.json}.
 * Datapacks may replace any base document at {@code data/gt6ce/gt6ce_worldgen/<doc>.json} or contribute
 * partial integer-percent override patches under {@code data/<ns>/gt6ce_worldgen/overrides/*.json}. All
 * weights use {@code 100} as the {@code 1x} baseline and {@code 0} to disable a tier or deposit.
 */
public final class WorldgenDatapackConfig {
    public static final int BASE_WEIGHT = 100;
    public static final int MAX_WEIGHT = 1000;
    public static final String DATA_FOLDER = "gt6ce_worldgen";

    public static final String INDICATORS_DOC = "indicators";
    public static final String ROCK_STRATA_DOC = "rock_strata";
    public static final String ORE_LAYERS_DOC = "ore_layers";
    public static final String ORE_VEINS_DOC = "ore_veins";
    public static final String SMALL_ORES_DOC = "small_ores";
    public static final String BEDROCK_ORES_DOC = "bedrock_ores";

    private static final String RESOURCE_ROOT = "/data/gt6ce/gt6ce_worldgen/";
    private static final Set<String> KNOWN_SHAPES = Set.of("VEINED", "LAYERED", "DIKE", "CLUSTER");
    private static final Set<String> KNOWN_STONE_NAMES = Set.of(
            "GRANITE_BLACK",
            "GRANITE_RED",
            "MARBLE",
            "LIMESTONE",
            "KOMATIITE",
            "GREENSCHIST",
            "BLUESCHIST",
            "KIMBERLITE",
            "QUARTZITE",
            "SLATE",
            "SHALE");
    private static final Map<String, Map<String, Object>> BUNDLED_PARSED_DOCS = loadBundledParsedDocs();
    private static final WorldgenDatapackConfig DEFAULTS = loadBundledDefaults();
    private static volatile WorldgenDatapackConfig active = DEFAULTS;
    private static volatile SyncPayload activeSyncPayload = SyncPayload.EMPTY;

    /** Raw datapack overrides synced from dedicated servers so multiplayer recipe viewers match server worldgen. */
    public record SyncPayload(Map<String, String> baseDocs, List<String> overrideDocs) {
        public static final SyncPayload EMPTY = new SyncPayload(Map.of(), List.of());

        public SyncPayload {
            baseDocs = baseDocs == null || baseDocs.isEmpty()
                    ? Map.of()
                    : Collections.unmodifiableMap(new LinkedHashMap<>(baseDocs));
            overrideDocs = overrideDocs == null || overrideDocs.isEmpty() ? List.of() : List.copyOf(overrideDocs);
        }

        public boolean isEmpty() {
            return baseDocs.isEmpty() && overrideDocs.isEmpty();
        }
    }

    /** Per-tier integer-percent weights {@code [small, medium, large, bedrock]} ({@code 100 = 1x}, {@code 0 = off}). */
    public record VeinWeights(int small, int medium, int large, int bedrock) {
        public static final VeinWeights BASE = new VeinWeights(BASE_WEIGHT, BASE_WEIGHT, BASE_WEIGHT, BASE_WEIGHT);

        public VeinWeights {
            small = clampWeight(small);
            medium = clampWeight(medium);
            large = clampWeight(large);
            bedrock = clampWeight(bedrock);
        }

        public int forScale(OreVeinLayout.Scale scale) {
            return switch (scale) {
                case SMALL -> small;
                case MEDIUM -> medium;
                case LARGE -> large;
            };
        }

        public boolean anyVeinTierEnabled() {
            return small > 0 || medium > 0 || large > 0;
        }
    }

    /** Whole-rock ore layer definition and integer-percent weights ({@code 100 = 1x}, {@code 0 = off}). */
    public record LayerSpec(
            int weight,
            int bedrockWeight,
            int spacing,
            int minY,
            int maxY,
            int baseWeight,
            int density,
            int size,
            String top,
            String bottom,
            String between,
            String spread,
            List<String> spreadPool,
            int minHalfLength,
            int maxHalfLength,
            int minHalfWidth,
            int maxHalfWidth,
            int minHalfHeight,
            int maxHalfHeight,
            int fillPercent,
            int spreadPercent) {
        public LayerSpec {
            weight = clampWeight(weight);
            bedrockWeight = clampWeight(bedrockWeight);
            spacing = Math.max(32, Math.min(512, spacing));
            if (maxY < minY) maxY = minY;
            baseWeight = Math.max(1, baseWeight);
            density = Math.max(1, Math.min(16, density));
            size = Math.max(6, Math.min(64, size));
            top = normalizeMaterialName(top);
            bottom = normalizeMaterialName(bottom);
            between = normalizeMaterialName(between);
            spread = normalizeMaterialName(spread);
            spreadPool = spreadPool == null || spreadPool.isEmpty() ? List.of() : List.copyOf(spreadPool);
            minHalfLength = Math.max(8, Math.min(72, minHalfLength));
            maxHalfLength = Math.max(minHalfLength, Math.min(72, maxHalfLength));
            minHalfWidth = Math.max(4, Math.min(32, minHalfWidth));
            maxHalfWidth = Math.max(minHalfWidth, Math.min(32, maxHalfWidth));
            minHalfHeight = Math.max(2, Math.min(18, minHalfHeight));
            maxHalfHeight = Math.max(minHalfHeight, Math.min(18, maxHalfHeight));
            fillPercent = Math.max(50, Math.min(100, fillPercent));
            spreadPercent = Math.max(0, Math.min(50, spreadPercent));
        }

        public LayerSpec withWeights(int newWeight, int newBedrockWeight) {
            return new LayerSpec(
                    newWeight,
                    newBedrockWeight,
                    spacing,
                    minY,
                    maxY,
                    baseWeight,
                    density,
                    size,
                    top,
                    bottom,
                    between,
                    spread,
                    spreadPool,
                    minHalfLength,
                    maxHalfLength,
                    minHalfWidth,
                    maxHalfWidth,
                    minHalfHeight,
                    maxHalfHeight,
                    fillPercent,
                    spreadPercent);
        }

        public boolean isLayerEnabled() {
            return weight > 0;
        }

        public boolean isBedrockEnabled() {
            return bedrockWeight > 0;
        }

        public boolean hasMaterials() {
            return !top.isEmpty() && !bottom.isEmpty() && !between.isEmpty() && !spread.isEmpty();
        }

        OreVein resolve(String name, Consumer<String> warn) {
            if (!hasMaterials()) return null;
            GTMaterial topMat = resolveMaterial(name, "top", top, warn);
            GTMaterial bottomMat = resolveMaterial(name, "bottom", bottom, warn);
            GTMaterial betweenMat = resolveMaterial(name, "between", between, warn);
            GTMaterial spreadMat = resolveMaterial(name, "spread", spread, warn);
            if (topMat == null || bottomMat == null || betweenMat == null || spreadMat == null) return null;
            var pool = resolveSpreadPool(name, spreadMat, spreadPool, warn);
            return new OreVein(
                    name,
                    minY,
                    maxY,
                    baseWeight,
                    density,
                    size,
                    topMat,
                    bottomMat,
                    betweenMat,
                    spreadMat,
                    HeightCoordinates.ABSOLUTE,
                    spacing,
                    List.of(),
                    pool,
                    DepositKind.LAYER);
        }
    }

    /** Wall-rock-hosted ore vein definition and per-tier integer-percent weights. */
    public record VeinSpec(
            VeinWeights weights,
            String shape,
            int spacing,
            int minY,
            int maxY,
            int baseWeight,
            int density,
            int size,
            String top,
            String bottom,
            String between,
            String spread,
            List<String> spreadPool,
            List<String> hostRocks) {
        public VeinSpec {
            weights = weights == null ? VeinWeights.BASE : weights;
            shape = normalizeShape(shape);
            spacing = Math.max(32, Math.min(512, spacing));
            if (maxY < minY) maxY = minY;
            baseWeight = Math.max(1, baseWeight);
            density = Math.max(1, Math.min(16, density));
            size = Math.max(6, Math.min(64, size));
            top = normalizeMaterialName(top);
            bottom = normalizeMaterialName(bottom);
            between = normalizeMaterialName(between);
            spread = normalizeMaterialName(spread);
            spreadPool = spreadPool == null || spreadPool.isEmpty() ? List.of() : List.copyOf(spreadPool);
            hostRocks = hostRocks == null || hostRocks.isEmpty() ? List.of() : List.copyOf(hostRocks);
        }

        public static VeinSpec weightsOnly(VeinWeights weights) {
            return new VeinSpec(weights, "", 192, -32, 48, 40, 3, 18, "", "", "", "", List.of(), List.of());
        }

        public VeinSpec withWeights(VeinWeights newWeights) {
            return new VeinSpec(
                    newWeights,
                    shape,
                    spacing,
                    minY,
                    maxY,
                    baseWeight,
                    density,
                    size,
                    top,
                    bottom,
                    between,
                    spread,
                    spreadPool,
                    hostRocks);
        }

        public boolean isVeinEnabled() {
            return weights.anyVeinTierEnabled();
        }

        public boolean isBedrockEnabled() {
            return weights.bedrock() > 0;
        }

        public boolean hasMaterials() {
            return !top.isEmpty() && !bottom.isEmpty() && !between.isEmpty() && !spread.isEmpty();
        }

        OreVein resolve(String name, Consumer<String> warn) {
            if (!hasMaterials()) return null;
            GTMaterial topMat = resolveMaterial(name, "top", top, warn);
            GTMaterial bottomMat = resolveMaterial(name, "bottom", bottom, warn);
            GTMaterial betweenMat = resolveMaterial(name, "between", between, warn);
            GTMaterial spreadMat = resolveMaterial(name, "spread", spread, warn);
            if (topMat == null || bottomMat == null || betweenMat == null || spreadMat == null) return null;
            var pool = resolveSpreadPool(name, spreadMat, spreadPool, warn);
            return new OreVein(
                    name,
                    minY,
                    maxY,
                    baseWeight,
                    density,
                    size,
                    topMat,
                    bottomMat,
                    betweenMat,
                    spreadMat,
                    HeightCoordinates.ABSOLUTE,
                    spacing,
                    hostRocks,
                    pool,
                    DepositKind.VEIN);
        }
    }

    /** Pure-data rock stratum record parsed without initializing {@link StoneType} or material bootstrap. */
    public record StratumEntry(
            String id,
            String stoneName,
            StratumShape.Form form,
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
        public StratumEntry {
            id = id == null ? "" : id.trim();
            stoneName = stoneName == null ? "" : stoneName.trim().toUpperCase(Locale.ROOT);
            form = form == null ? StratumShape.Form.BAND : form;
            spacing = Math.max(32, Math.min(512, spacing));
            if (maxY < minY) maxY = minY;
            distribution = distribution == null ? Distribution.TRIANGLE : distribution;
            minHalfLength = Math.max(8, Math.min(72, minHalfLength));
            maxHalfLength = Math.max(minHalfLength, Math.min(72, maxHalfLength));
            minHalfWidth = Math.max(4, Math.min(32, minHalfWidth));
            maxHalfWidth = Math.max(minHalfWidth, Math.min(32, maxHalfWidth));
            minHalfHeight = Math.max(2, Math.min(18, minHalfHeight));
            maxHalfHeight = Math.max(minHalfHeight, Math.min(18, maxHalfHeight));
        }

        RockPocketLayout.Spec resolve() {
            return new RockPocketLayout.Spec(
                    id,
                    StoneType.valueOf(stoneName),
                    RockPocketLayout.Form.valueOf(form.name()),
                    spacing,
                    minY,
                    maxY,
                    distribution,
                    minHalfLength,
                    maxHalfLength,
                    minHalfWidth,
                    maxHalfWidth,
                    minHalfHeight,
                    maxHalfHeight);
        }
    }

    /** Pure GT rock strata table and shallow/deep density percentages ({@code 100 = 1x}). */
    public static final class StrataConfig {
        private final int shallowPercent;
        private final int deepPercent;
        private final List<StratumEntry> entries;
        private volatile List<RockPocketLayout.Spec> resolvedSpecs;

        public StrataConfig(int shallowPercent, int deepPercent, List<StratumEntry> entries) {
            this.shallowPercent = clampWeight(shallowPercent);
            this.deepPercent = clampWeight(deepPercent);
            this.entries = List.copyOf(entries);
        }

        public int shallowPercent() {
            return shallowPercent;
        }

        public int deepPercent() {
            return deepPercent;
        }

        public List<StratumEntry> entries() {
            return entries;
        }

        public List<RockPocketLayout.Spec> specs() {
            var cached = resolvedSpecs;
            if (cached == null) {
                cached = entries.stream().map(StratumEntry::resolve).toList();
                resolvedSpecs = cached;
            }
            return cached;
        }

        public int densityPercentFor(RockPocketLayout.Spec spec) {
            return spec.isDeep() ? deepPercent : shallowPercent;
        }
    }

    /** Per-dimension small ore scatter declaration loaded from {@code small_ores.json}. */
    public record SmallOreSpec(
            boolean enabled,
            String material,
            int minY,
            int maxY,
            int amount,
            Distribution distribution,
            int chunkChanceDivisor) {
        public SmallOreSpec {
            material = normalizeMaterialName(material);
            if (maxY < minY) maxY = minY;
            amount = Math.max(0, Math.min(64, amount));
            distribution = distribution == null ? Distribution.UNIFORM : distribution;
            chunkChanceDivisor = Math.max(1, Math.min(1000, chunkChanceDivisor));
        }

        public static SmallOreSpec toggleOnly(boolean enabled) {
            return new SmallOreSpec(enabled, "", 0, 64, 1, Distribution.UNIFORM, 1);
        }

        public SmallOreSpec withEnabled(boolean newEnabled) {
            return new SmallOreSpec(newEnabled, material, minY, maxY, amount, distribution, chunkChanceDivisor);
        }

        SmallOre resolve(String name, Consumer<String> warn) {
            if (!enabled || amount <= 0 || material.isEmpty()) return null;
            GTMaterial mat = resolveMaterial(name, "material", material, warn);
            if (mat == null) return null;
            return new SmallOre(name, minY, maxY, amount, mat, distribution, chunkChanceDivisor);
        }
    }

    /** Bedrock deposit override or fixed dimension bedrock deposit loaded from {@code bedrock_ores.json}. */
    public record BedrockOreSpec(String name, String material, int divisor, String flowerId, List<String> owners) {
        public BedrockOreSpec {
            name = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
            material = normalizeMaterialName(material);
            divisor = Math.max(0, divisor);
            flowerId = flowerId == null || flowerId.isBlank() ? null : flowerId.trim();
            owners = owners == null || owners.isEmpty() ? List.of() : List.copyOf(owners);
        }

        BedrockOre resolve(Consumer<String> warn) {
            if (divisor <= 0 || material.isEmpty()) return null;
            GTMaterial mat = resolveMaterial(name, "material", material, warn);
            if (mat == null) return null;
            return new BedrockOre(name, mat, divisor, flowerId);
        }
    }

    /** Unified bedrock deposit rules: Overworld historical overrides, ownership aliases, and fixed dimension deposits. */
    public static final class BedrockConfig {
        public static final BedrockConfig EMPTY = new BedrockConfig(Map.of(), Map.of(), Map.of());

        private final Map<String, BedrockOreSpec> overworldOverrides;
        private final Map<String, List<String>> explicitOwners;
        private final Map<String, Map<String, BedrockOreSpec>> byDimension;
        private final Set<String> historicalNames;
        private volatile Map<String, List<BedrockOreSpec>> overridesByMaterial;
        private final Map<String, List<BedrockOre>> resolvedDimensionCache = new ConcurrentHashMap<>();

        public BedrockConfig(
                Map<String, BedrockOreSpec> overworldOverrides,
                Map<String, List<String>> explicitOwners,
                Map<String, Map<String, BedrockOreSpec>> byDimension) {
            this.overworldOverrides = Collections.unmodifiableMap(new LinkedHashMap<>(overworldOverrides));
            var ownersFrozen = new LinkedHashMap<String, List<String>>();
            explicitOwners.forEach((k, v) -> ownersFrozen.put(k.toLowerCase(Locale.ROOT), List.copyOf(v)));
            this.explicitOwners = Collections.unmodifiableMap(ownersFrozen);
            this.byDimension = freezeNested(byDimension);
            this.historicalNames = Collections.unmodifiableSet(new LinkedHashSet<>(this.overworldOverrides.keySet()));
        }

        public Map<String, BedrockOreSpec> overworldOverrides() {
            return overworldOverrides;
        }

        public Map<String, List<String>> explicitOwners() {
            return explicitOwners;
        }

        public Map<String, Map<String, BedrockOreSpec>> byDimension() {
            return byDimension;
        }

        public Set<String> historicalNames() {
            return historicalNames;
        }

        public List<BedrockOreSpec> overridesForMaterial(String materialName) {
            if (materialName == null) return List.of();
            var index = overridesByMaterial;
            if (index == null) {
                var map = new LinkedHashMap<String, List<BedrockOreSpec>>();
                for (var spec : overworldOverrides.values()) {
                    if (spec.divisor() <= 0 || spec.material().isEmpty()) continue;
                    map.computeIfAbsent(spec.material().toLowerCase(Locale.ROOT), ignored -> new ArrayList<>())
                            .add(spec);
                }
                map.replaceAll((k, v) -> List.copyOf(v));
                index = Collections.unmodifiableMap(map);
                overridesByMaterial = index;
            }
            return index.getOrDefault(materialName.toLowerCase(Locale.ROOT), List.of());
        }

        public Set<GTMaterial> historicalMaterials() {
            var out = new LinkedHashSet<GTMaterial>();
            for (var spec : overworldOverrides.values()) {
                if (spec.divisor() <= 0 || spec.material().isEmpty()) continue;
                GTMaterial mat = GTMaterialRegistry.get(spec.material()).resolve();
                if (mat.isValid()) out.add(mat);
            }
            return Collections.unmodifiableSet(out);
        }

        public List<String> explicitOwnersFor(String depositOrMaterialLower) {
            return explicitOwners.get(depositOrMaterialLower);
        }

        public List<String> ownersFor(String dimension, String depositLower, String materialLower) {
            BedrockOreSpec spec = OreVeinDeclaration.OVERWORLD.equals(dimension)
                    ? overworldOverrides.get(depositLower)
                    : byDimension.getOrDefault(dimension, Map.of()).get(depositLower);
            if (spec != null && !spec.owners().isEmpty()) return spec.owners();
            var explicit = explicitOwners.get(depositLower);
            if (explicit != null) return explicit;
            return explicitOwners.get(materialLower);
        }

        public Set<String> fixedDimensions() {
            return byDimension.keySet();
        }

        public List<BedrockOre> dimensionOres(String dimension) {
            return resolvedDimensionCache.computeIfAbsent(dimension, dim -> {
                var specs = byDimension.get(dim);
                if (specs == null || specs.isEmpty()) return List.of();
                var out = new ArrayList<BedrockOre>(specs.size());
                for (var spec : specs.values()) {
                    BedrockOre resolved = spec.resolve(ignored -> {});
                    if (resolved != null) out.add(resolved);
                }
                return List.copyOf(out);
            });
        }
    }

    private final SurfaceIndicatorSettings indicators;
    private final StrataConfig strata;
    private final int intrusionHaloThickness;
    private final int spacingScalePercent;
    private final Map<String, Map<String, LayerSpec>> layersByDimension;
    private final Map<String, Map<String, VeinSpec>> veinSpecsByDimension;
    private final Map<String, Map<String, VeinWeights>> veinsByDimension;
    private final Map<String, Map<String, SmallOreSpec>> smallOresByDimension;
    private final BedrockConfig bedrock;
    private final Map<String, Map<String, String>> shapeByDimension;
    private final Map<String, List<OreVein>> resolvedVeinsCache = new ConcurrentHashMap<>();
    private final Map<String, List<OreVein>> resolvedBedrockOnlyCache = new ConcurrentHashMap<>();
    private final Map<String, List<SmallOre>> resolvedSmallOresCache = new ConcurrentHashMap<>();
    private volatile OreVeinSettings oreVeinSettingsHostOn;
    private volatile OreVeinSettings oreVeinSettingsHostOff;
    private volatile SurfaceIndicatorSettings indicatorSettingsOff;

    private WorldgenDatapackConfig(
            SurfaceIndicatorSettings indicators,
            StrataConfig strata,
            int intrusionHaloThickness,
            int spacingScalePercent,
            Map<String, Map<String, LayerSpec>> layersByDimension,
            Map<String, Map<String, VeinSpec>> veinSpecsByDimension,
            Map<String, Map<String, SmallOreSpec>> smallOresByDimension,
            BedrockConfig bedrock) {
        this.indicators = indicators;
        this.strata = strata;
        this.intrusionHaloThickness = Math.max(0, Math.min(OreVeinSettings.MAX_INTRUSION_HALO, intrusionHaloThickness));
        this.spacingScalePercent = Math.max(
                OreVeinSettings.MIN_SPACING_SCALE, Math.min(OreVeinSettings.MAX_SPACING_SCALE, spacingScalePercent));
        this.layersByDimension = freezeNested(layersByDimension);
        this.veinSpecsByDimension = freezeNested(veinSpecsByDimension);
        var weightsOuter = new LinkedHashMap<String, Map<String, VeinWeights>>(veinSpecsByDimension.size());
        var shapesOuter = new LinkedHashMap<String, Map<String, String>>();
        layersByDimension.forEach((dim, inner) -> {
            var dimShapes = shapesOuter.computeIfAbsent(dim, ignored -> new LinkedHashMap<>());
            inner.keySet().forEach(name -> dimShapes.putIfAbsent(name, "LAYERED"));
        });
        veinSpecsByDimension.forEach((dim, inner) -> {
            var weightsInner = new LinkedHashMap<String, VeinWeights>(inner.size());
            var dimShapes = shapesOuter.computeIfAbsent(dim, ignored -> new LinkedHashMap<>());
            inner.forEach((name, spec) -> {
                weightsInner.put(name, spec.weights());
                if (!spec.shape().isEmpty()) dimShapes.putIfAbsent(name, spec.shape());
            });
            weightsOuter.put(dim, Collections.unmodifiableMap(weightsInner));
        });
        this.veinsByDimension = Collections.unmodifiableMap(weightsOuter);
        this.smallOresByDimension = freezeNested(smallOresByDimension);
        this.bedrock = bedrock == null ? BedrockConfig.EMPTY : bedrock;
        this.shapeByDimension = freezeNested(shapesOuter);
    }

    private static <T> Map<String, Map<String, T>> freezeNested(Map<String, Map<String, T>> source) {
        var outer = new LinkedHashMap<String, Map<String, T>>(source.size());
        source.forEach((dim, inner) -> outer.put(dim, Collections.unmodifiableMap(new LinkedHashMap<>(inner))));
        return Collections.unmodifiableMap(outer);
    }

    private static <T> Map<String, Map<String, T>> copyNested(Map<String, Map<String, T>> source) {
        var outer = new LinkedHashMap<String, Map<String, T>>(source.size());
        source.forEach((dim, inner) -> outer.put(dim, new LinkedHashMap<>(inner)));
        return outer;
    }

    public static WorldgenDatapackConfig defaults() {
        return DEFAULTS;
    }

    public static WorldgenDatapackConfig current() {
        return active;
    }

    public static void install(WorldgenDatapackConfig config) {
        install(config, SyncPayload.EMPTY);
    }

    public static void install(WorldgenDatapackConfig config, SyncPayload syncPayload) {
        active = config == null ? DEFAULTS : config;
        activeSyncPayload = syncPayload == null ? SyncPayload.EMPTY : syncPayload;
    }

    public static SyncPayload currentSyncPayload() {
        return activeSyncPayload;
    }

    public static void resetToDefaults() {
        active = DEFAULTS;
        activeSyncPayload = SyncPayload.EMPTY;
    }

    /** Whether {@code json} is structurally identical to the bundled default document {@code docName}. */
    public static boolean isBundledDefault(String docName, String json) {
        var expected = BUNDLED_PARSED_DOCS.get(docName);
        if (expected == null || json == null) return false;
        try {
            return expected.equals(JsonMaps.object(json));
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    /** Canonicalizes legacy vein aliases (such as {@code "iodinesalt"} -> {@code "salt"}). */
    public static String canonicalDepositName(String name) {
        if (name == null) return "";
        String trimmed = name.trim();
        if ("iodinesalt".equalsIgnoreCase(trimmed)) return "salt";
        if ("gt6ce:chromite".equalsIgnoreCase(trimmed)) return "chromite";
        return trimmed;
    }

    public SurfaceIndicatorSettings indicators() {
        return indicators;
    }

    public StrataConfig strata() {
        return strata;
    }

    public int intrusionHaloThickness() {
        return intrusionHaloThickness;
    }

    public int spacingScalePercent() {
        return spacingScalePercent;
    }

    public Map<String, Map<String, LayerSpec>> layersByDimension() {
        return layersByDimension;
    }

    public LayerSpec layer(String name) {
        return layer(OreVeinDeclaration.OVERWORLD, name);
    }

    public LayerSpec layer(String dimension, String name) {
        var dimMap = layersByDimension.get(dimension);
        return dimMap == null ? null : dimMap.get(canonicalDepositName(name));
    }

    public Map<String, Map<String, VeinSpec>> veinSpecsByDimension() {
        return veinSpecsByDimension;
    }

    public VeinSpec veinSpec(String dimension, String name) {
        var dimMap = veinSpecsByDimension.get(dimension);
        return dimMap == null ? null : dimMap.get(canonicalDepositName(name));
    }

    public Map<String, Map<String, VeinWeights>> veinsByDimension() {
        return veinsByDimension;
    }

    public VeinWeights veinWeights(String dimension, String name) {
        var dimMap = veinsByDimension.get(dimension);
        if (dimMap == null) return VeinWeights.BASE;
        VeinWeights weights = dimMap.get(canonicalDepositName(name));
        return weights != null ? weights : VeinWeights.BASE;
    }

    /** All dimensions declaring at least one whole-rock ore layer or ore vein in this datapack config. */
    public Set<String> depositDimensions() {
        var dims = new LinkedHashSet<String>(layersByDimension.keySet());
        dims.addAll(veinSpecsByDimension.keySet());
        return Collections.unmodifiableSet(dims);
    }

    /** Lazily resolves all whole-rock layers and ore veins declared for {@code dimension} after material bootstrap. */
    public List<OreVein> veins(String dimension) {
        return resolvedVeinsCache.computeIfAbsent(dimension, dim -> resolveVeins(dim, ignored -> {}));
    }

    /** Resolves enabled layers and veins for {@code dimension}, reporting unknown material references via {@code warn}. */
    public List<OreVein> resolveVeins(String dimension, Consumer<String> warn) {
        Consumer<String> sink = warn == null ? ignored -> {} : warn;
        var out = new ArrayList<OreVein>();
        var layers = layersByDimension.get(dimension);
        if (layers != null) {
            layers.forEach((name, spec) -> {
                if (!spec.isLayerEnabled()) return;
                OreVein resolved = spec.resolve(name, sink);
                if (resolved != null) out.add(resolved);
            });
        }
        var veins = veinSpecsByDimension.get(dimension);
        if (veins != null) {
            veins.forEach((name, spec) -> {
                if (!spec.isVeinEnabled()) return;
                OreVein resolved = spec.resolve(name, sink);
                if (resolved != null) out.add(resolved);
            });
        }
        return List.copyOf(out);
    }

    /**
     * Resolves deposits in {@code dimension} whose ordinary tiers are disabled ({@code 0}) while their
     * bedrock weight stays positive, so Overworld bedrock derivation preserves primary weights without
     * registering disabled deposits as ordinary veins.
     */
    public List<OreVein> bedrockOnlyVeins(String dimension) {
        return resolvedBedrockOnlyCache.computeIfAbsent(dimension, dim -> {
            Consumer<String> sink = ignored -> {};
            var out = new ArrayList<OreVein>();
            var layers = layersByDimension.get(dim);
            if (layers != null) {
                layers.forEach((name, spec) -> {
                    if (spec.isLayerEnabled() || !spec.isBedrockEnabled()) return;
                    OreVein resolved = spec.resolve(name, sink);
                    if (resolved != null) out.add(resolved);
                });
            }
            var veins = veinSpecsByDimension.get(dim);
            if (veins != null) {
                veins.forEach((name, spec) -> {
                    if (spec.isVeinEnabled() || !spec.isBedrockEnabled()) return;
                    OreVein resolved = spec.resolve(name, sink);
                    if (resolved != null) out.add(resolved);
                });
            }
            return List.copyOf(out);
        });
    }

    /** Returns the configured shape name ({@code VEINED/LAYERED/DIKE/CLUSTER}) for a deposit in {@code dimension}, or {@code null}. */
    public String shapeName(String dimension, String depositName) {
        String key = canonicalDepositName(depositName);
        var dimShapes = shapeByDimension.get(dimension);
        return dimShapes == null ? null : dimShapes.get(key);
    }

    /** Returns the configured shape name for a deposit, checking Overworld first then other dimensions. */
    public String shapeName(String depositName) {
        String overworld = shapeName(OreVeinDeclaration.OVERWORLD, depositName);
        if (overworld != null) return overworld;
        String key = canonicalDepositName(depositName);
        for (var entry : shapeByDimension.entrySet()) {
            if (OreVeinDeclaration.OVERWORLD.equals(entry.getKey())) continue;
            String found = entry.getValue().get(key);
            if (found != null) return found;
        }
        return null;
    }

    public Map<String, Map<String, SmallOreSpec>> smallOresByDimension() {
        return smallOresByDimension;
    }

    public Set<String> smallOreDimensions() {
        return smallOresByDimension.keySet();
    }

    /** Lazily resolves all enabled small ores declared for {@code dimension} after material bootstrap. */
    public List<SmallOre> smallOres(String dimension) {
        return resolvedSmallOresCache.computeIfAbsent(dimension, dim -> resolveSmallOres(dim, ignored -> {}));
    }

    /** Resolves enabled small ores for {@code dimension}, reporting unknown material references via {@code warn}. */
    public List<SmallOre> resolveSmallOres(String dimension, Consumer<String> warn) {
        Consumer<String> sink = warn == null ? ignored -> {} : warn;
        var specs = smallOresByDimension.get(dimension);
        if (specs == null || specs.isEmpty()) return List.of();
        var out = new ArrayList<SmallOre>(specs.size());
        specs.forEach((name, spec) -> {
            SmallOre resolved = spec.resolve(name, sink);
            if (resolved != null) out.add(resolved);
        });
        return List.copyOf(out);
    }

    /** Whether an addon-contributed small ore {@code name} in {@code dimension} stays enabled under datapack overrides. */
    public boolean isSmallOreEnabled(String dimension, String name) {
        var specs = smallOresByDimension.get(dimension);
        if (specs == null || name == null) return true;
        SmallOreSpec spec = specs.get(name.trim());
        return spec == null || (spec.enabled() && spec.amount() > 0);
    }

    public BedrockConfig bedrock() {
        return bedrock;
    }

    /** Returns cached runtime {@link OreVeinSettings} applying top-level host matching switch from common config. */
    public OreVeinSettings oreVeinSettings(boolean hostMatchingEnabled) {
        if (hostMatchingEnabled) {
            OreVeinSettings cached = oreVeinSettingsHostOn;
            if (cached == null) {
                cached = new OreVeinSettings(
                        true, intrusionHaloThickness, spacingScalePercent, layersByDimension, veinsByDimension);
                oreVeinSettingsHostOn = cached;
            }
            return cached;
        }
        OreVeinSettings cached = oreVeinSettingsHostOff;
        if (cached == null) {
            cached = new OreVeinSettings(
                    false, intrusionHaloThickness, spacingScalePercent, layersByDimension, veinsByDimension);
            oreVeinSettingsHostOff = cached;
        }
        return cached;
    }

    /** Returns cached runtime {@link SurfaceIndicatorSettings} gated by the top-level master switch from common config. */
    public SurfaceIndicatorSettings indicatorSettings(boolean masterEnabled) {
        if (masterEnabled) return indicators;
        SurfaceIndicatorSettings cached = indicatorSettingsOff;
        if (cached == null) {
            cached = new SurfaceIndicatorSettings(
                    false,
                    indicators.surfaceEnabled(),
                    indicators.surfaceDensityPercent(),
                    indicators.layerEnabled(),
                    indicators.layerDensityPercent(),
                    indicators.layerMaxHeightAbove(),
                    indicators.veinEnabled(),
                    indicators.veinDensityPercent(),
                    indicators.veinMaxHeightAbove(),
                    indicators.veinMaxDepthBelow(),
                    indicators.bedrockEnabled(),
                    indicators.bedrockDensityPercent(),
                    indicators.bedrockFlowerChancePercent(),
                    indicators.fluidSpringEnabled(),
                    indicators.fluidSpringDensityPercent());
            indicatorSettingsOff = cached;
        }
        return cached;
    }

    /**
     * Scales a base stratified spacing by integer-percent frequency weight ({@code 100 = 1x}, {@code 0 = disabled}).
     * Because 2D area density scales with {@code 1 / spacing^2}, frequency weight {@code w} divides spacing
     * by {@code sqrt(w / 100)}.
     */
    public static int scaleSpacingByWeight(int baseSpacing, int weightPercent, int minSpacing, int maxSpacing) {
        if (weightPercent <= 0) return 0;
        if (weightPercent == BASE_WEIGHT) return Math.max(minSpacing, Math.min(maxSpacing, baseSpacing));
        int scaled = (int) Math.round(baseSpacing / Math.sqrt(weightPercent / (double) BASE_WEIGHT));
        return Math.max(minSpacing, Math.min(maxSpacing, scaled));
    }

    /** Scales a bedrock divisor inversely by integer-percent weight ({@code 100 = 1x}, {@code 0 = disabled}). */
    public static int scaleBedrockDivisor(int baseDivisor, int weightPercent) {
        if (weightPercent <= 0) return 0;
        if (weightPercent == BASE_WEIGHT) return Math.max(1, baseDivisor);
        return Math.max(1, (int) Math.round(baseDivisor * (double) BASE_WEIGHT / weightPercent));
    }

    /**
     * Merges optional base datapack documents (keyed by {@code indicators}, {@code rock_strata},
     * {@code ore_layers}, {@code ore_veins}, {@code small_ores}, {@code bedrock_ores}) and ordered partial
     * override JSON documents on top of bundled defaults. Invalid entries emit warnings and fall back
     * individually without aborting load.
     */
    public static WorldgenDatapackConfig merge(
            Map<String, String> baseDocuments, List<String> overrideDocuments, Consumer<String> warnings) {
        Consumer<String> warn = warnings == null ? ignored -> {} : warnings;
        SurfaceIndicatorSettings ind = DEFAULTS.indicators;
        StrataConfig strataCfg = DEFAULTS.strata;
        int haloT = DEFAULTS.intrusionHaloThickness;
        int spacingScale = DEFAULTS.spacingScalePercent;
        var layerMap = copyNested(DEFAULTS.layersByDimension);
        var veinMap = copyNested(DEFAULTS.veinSpecsByDimension);
        var smallOreMap = copyNested(DEFAULTS.smallOresByDimension);
        var bedrockOverworld = new LinkedHashMap<String, BedrockOreSpec>(DEFAULTS.bedrock.overworldOverrides());
        var bedrockOwners = new LinkedHashMap<String, List<String>>(DEFAULTS.bedrock.explicitOwners());
        var bedrockDims = copyNested(DEFAULTS.bedrock.byDimension());

        if (baseDocuments != null) {
            if (baseDocuments.containsKey(INDICATORS_DOC)) {
                try {
                    ind = parseIndicators(JsonMaps.object(baseDocuments.get(INDICATORS_DOC)), ind, warn);
                } catch (RuntimeException e) {
                    warn.accept("Failed to parse gt6ce_worldgen/indicators.json: " + e.getMessage());
                }
            }
            if (baseDocuments.containsKey(ROCK_STRATA_DOC)) {
                try {
                    strataCfg = parseStrata(JsonMaps.object(baseDocuments.get(ROCK_STRATA_DOC)), strataCfg, warn);
                } catch (RuntimeException e) {
                    warn.accept("Failed to parse gt6ce_worldgen/rock_strata.json: " + e.getMessage());
                }
            }
            if (baseDocuments.containsKey(ORE_LAYERS_DOC)) {
                try {
                    var root = JsonMaps.object(baseDocuments.get(ORE_LAYERS_DOC));
                    if (readBool(root, "replace", false)) layerMap.clear();
                    parseLayers(root, layerMap, warn);
                } catch (RuntimeException e) {
                    warn.accept("Failed to parse gt6ce_worldgen/ore_layers.json: " + e.getMessage());
                }
            }
            if (baseDocuments.containsKey(ORE_VEINS_DOC)) {
                try {
                    var root = JsonMaps.object(baseDocuments.get(ORE_VEINS_DOC));
                    if (readBool(root, "replace", false)) veinMap.clear();
                    var parsed = parseVeins(root, haloT, spacingScale, veinMap, warn);
                    haloT = parsed[0];
                    spacingScale = parsed[1];
                } catch (RuntimeException e) {
                    warn.accept("Failed to parse gt6ce_worldgen/ore_veins.json: " + e.getMessage());
                }
            }
            if (baseDocuments.containsKey(SMALL_ORES_DOC)) {
                try {
                    var root = JsonMaps.object(baseDocuments.get(SMALL_ORES_DOC));
                    if (readBool(root, "replace", false)) smallOreMap.clear();
                    parseSmallOres(root, smallOreMap, warn);
                } catch (RuntimeException e) {
                    warn.accept("Failed to parse gt6ce_worldgen/small_ores.json: " + e.getMessage());
                }
            }
            if (baseDocuments.containsKey(BEDROCK_ORES_DOC)) {
                try {
                    var root = JsonMaps.object(baseDocuments.get(BEDROCK_ORES_DOC));
                    if (readBool(root, "replace", false)) {
                        bedrockOverworld.clear();
                        bedrockOwners.clear();
                        bedrockDims.clear();
                    }
                    parseBedrockOres(root, bedrockOverworld, bedrockOwners, bedrockDims, warn);
                } catch (RuntimeException e) {
                    warn.accept("Failed to parse gt6ce_worldgen/bedrock_ores.json: " + e.getMessage());
                }
            }
        }

        if (overrideDocuments != null) {
            for (String json : overrideDocuments) {
                try {
                    var root = JsonMaps.object(json);
                    if (root.get("indicators") instanceof Map<?, ?> indObj) {
                        ind = parseIndicators(asMap(indObj), ind, warn);
                    }
                    if (root.get("strata") instanceof Map<?, ?> strataObj) {
                        strataCfg = parseStrata(asMap(strataObj), strataCfg, warn);
                    }
                    if (root.get("layers") instanceof Map<?, ?> layersObj) {
                        applyDimensionLayerOverrides(asMap(layersObj), layerMap, warn);
                    }
                    if (root.get("veins") instanceof Map<?, ?> veinsObj) {
                        applyDimensionVeinOverrides(asMap(veinsObj), veinMap, warn);
                    }
                    if (root.get("small_ores") instanceof Map<?, ?> smallObj) {
                        applyDimensionSmallOreOverrides(asMap(smallObj), smallOreMap, warn);
                    }
                    if (root.get("bedrock_ores") instanceof Map<?, ?> bedrockObj) {
                        parseBedrockOres(asMap(bedrockObj), bedrockOverworld, bedrockOwners, bedrockDims, warn);
                    }
                    if (root.containsKey("intrusion_halo_thickness")) {
                        haloT = readInt(root, "intrusion_halo_thickness", haloT, 0, OreVeinSettings.MAX_INTRUSION_HALO);
                    }
                    if (root.containsKey("spacing_scale_percent")) {
                        spacingScale = readInt(
                                root,
                                "spacing_scale_percent",
                                spacingScale,
                                OreVeinSettings.MIN_SPACING_SCALE,
                                OreVeinSettings.MAX_SPACING_SCALE);
                    }
                } catch (RuntimeException e) {
                    warn.accept("Failed to parse gt6ce_worldgen/overrides patch: " + e.getMessage());
                }
            }
        }

        return new WorldgenDatapackConfig(
                ind,
                strataCfg,
                haloT,
                spacingScale,
                layerMap,
                veinMap,
                smallOreMap,
                new BedrockConfig(bedrockOverworld, bedrockOwners, bedrockDims));
    }

    private static Map<String, Map<String, Object>> loadBundledParsedDocs() {
        var docs = new LinkedHashMap<String, Map<String, Object>>(6);
        for (String doc : List.of(
                INDICATORS_DOC, ROCK_STRATA_DOC, ORE_LAYERS_DOC, ORE_VEINS_DOC, SMALL_ORES_DOC, BEDROCK_ORES_DOC)) {
            docs.put(doc, JsonMaps.object(readBundled(doc + ".json")));
        }
        return Collections.unmodifiableMap(docs);
    }

    private static WorldgenDatapackConfig loadBundledDefaults() {
        var warnings = new ArrayList<String>();
        SurfaceIndicatorSettings ind = parseIndicators(
                JsonMaps.object(readBundled(INDICATORS_DOC + ".json")),
                SurfaceIndicatorSettings.DEFAULTS,
                warnings::add);
        StrataConfig strataCfg = parseStrata(
                JsonMaps.object(readBundled(ROCK_STRATA_DOC + ".json")),
                new StrataConfig(BASE_WEIGHT, BASE_WEIGHT, List.of()),
                warnings::add);
        var layers = new LinkedHashMap<String, Map<String, LayerSpec>>();
        parseLayers(JsonMaps.object(readBundled(ORE_LAYERS_DOC + ".json")), layers, warnings::add);
        var veins = new LinkedHashMap<String, Map<String, VeinSpec>>();
        int[] veinGlobals = parseVeins(
                JsonMaps.object(readBundled(ORE_VEINS_DOC + ".json")),
                3,
                OreVeinSettings.DEFAULT_SPACING_SCALE,
                veins,
                warnings::add);
        var smallOres = new LinkedHashMap<String, Map<String, SmallOreSpec>>();
        parseSmallOres(JsonMaps.object(readBundled(SMALL_ORES_DOC + ".json")), smallOres, warnings::add);
        var bedrockOverworld = new LinkedHashMap<String, BedrockOreSpec>();
        var bedrockOwners = new LinkedHashMap<String, List<String>>();
        var bedrockDims = new LinkedHashMap<String, Map<String, BedrockOreSpec>>();
        parseBedrockOres(
                JsonMaps.object(readBundled(BEDROCK_ORES_DOC + ".json")),
                bedrockOverworld,
                bedrockOwners,
                bedrockDims,
                warnings::add);
        if (!warnings.isEmpty()) {
            throw new IllegalStateException("Invalid bundled worldgen datapack defaults: " + warnings);
        }
        return new WorldgenDatapackConfig(
                ind,
                strataCfg,
                veinGlobals[0],
                veinGlobals[1],
                layers,
                veins,
                smallOres,
                new BedrockConfig(bedrockOverworld, bedrockOwners, bedrockDims));
    }

    private static String readBundled(String fileName) {
        String path = RESOURCE_ROOT + fileName;
        try (InputStream stream = WorldgenDatapackConfig.class.getResourceAsStream(path)) {
            if (stream == null) throw new IllegalStateException("Missing bundled resource: " + path);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Failed reading bundled resource: " + path, e);
        }
    }

    private static SurfaceIndicatorSettings parseIndicators(
            Map<String, Object> root, SurfaceIndicatorSettings base, Consumer<String> warn) {
        boolean surfaceEnabled = base.surfaceEnabled();
        int surfaceDensity = base.surfaceDensityPercent();
        boolean layerEnabled = base.layerEnabled();
        int layerDensity = base.layerDensityPercent();
        int layerMaxHeight = base.layerMaxHeightAbove();
        boolean veinEnabled = base.veinEnabled();
        int veinDensity = base.veinDensityPercent();
        int veinMaxHeight = base.veinMaxHeightAbove();
        int veinMaxDepth = base.veinMaxDepthBelow();
        boolean bedrockEnabled = base.bedrockEnabled();
        int bedrockDensity = base.bedrockDensityPercent();
        int bedrockFlowerChance = base.bedrockFlowerChancePercent();
        boolean fluidEnabled = base.fluidSpringEnabled();
        int fluidDensity = base.fluidSpringDensityPercent();

        if (root.get("surface") instanceof Map<?, ?> m) {
            var map = asMap(m);
            surfaceEnabled = readBool(map, "enabled", surfaceEnabled);
            surfaceDensity =
                    readInt(map, "density_percent", surfaceDensity, 0, SurfaceIndicatorSettings.MAX_DENSITY_PERCENT);
        }
        if (root.get("layer") instanceof Map<?, ?> m) {
            var map = asMap(m);
            layerEnabled = readBool(map, "enabled", layerEnabled);
            layerDensity =
                    readInt(map, "density_percent", layerDensity, 0, SurfaceIndicatorSettings.MAX_DENSITY_PERCENT);
            layerMaxHeight = readInt(map, "max_height_above", layerMaxHeight, 0, 384);
        }
        if (root.get("vein") instanceof Map<?, ?> m) {
            var map = asMap(m);
            veinEnabled = readBool(map, "enabled", veinEnabled);
            veinDensity = readInt(map, "density_percent", veinDensity, 0, SurfaceIndicatorSettings.MAX_DENSITY_PERCENT);
            veinMaxHeight = readInt(map, "max_height_above", veinMaxHeight, 0, 384);
            veinMaxDepth = readInt(map, "max_depth_below", veinMaxDepth, 0, 384);
        }
        if (root.get("bedrock") instanceof Map<?, ?> m) {
            var map = asMap(m);
            bedrockEnabled = readBool(map, "enabled", bedrockEnabled);
            bedrockDensity =
                    readInt(map, "density_percent", bedrockDensity, 0, SurfaceIndicatorSettings.MAX_DENSITY_PERCENT);
            bedrockFlowerChance = readInt(map, "flower_chance_percent", bedrockFlowerChance, 0, 100);
        }
        if (root.get("fluid_spring") instanceof Map<?, ?> m) {
            var map = asMap(m);
            fluidEnabled = readBool(map, "enabled", fluidEnabled);
            fluidDensity =
                    readInt(map, "density_percent", fluidDensity, 0, SurfaceIndicatorSettings.MAX_DENSITY_PERCENT);
        }
        return new SurfaceIndicatorSettings(
                true,
                surfaceEnabled,
                surfaceDensity,
                layerEnabled,
                layerDensity,
                layerMaxHeight,
                veinEnabled,
                veinDensity,
                veinMaxHeight,
                veinMaxDepth,
                bedrockEnabled,
                bedrockDensity,
                bedrockFlowerChance,
                fluidEnabled,
                fluidDensity);
    }

    private static StrataConfig parseStrata(Map<String, Object> root, StrataConfig base, Consumer<String> warn) {
        int shallow = readInt(root, "shallow_percent", base.shallowPercent(), 0, MAX_WEIGHT);
        int deep = readInt(root, "deep_percent", base.deepPercent(), 0, MAX_WEIGHT);
        List<StratumEntry> entries = base.entries();
        if (root.get("strata") instanceof List<?> list) {
            var parsed = new ArrayList<StratumEntry>(list.size());
            for (Object entry : list) {
                if (!(entry instanceof Map<?, ?> raw)) {
                    warn.accept("Skipping non-object entry in rock_strata.json");
                    continue;
                }
                var map = asMap(raw);
                try {
                    String id = String.valueOf(map.get("id")).trim();
                    String stoneName = String.valueOf(map.get("stone")).trim().toUpperCase(Locale.ROOT);
                    if (!KNOWN_STONE_NAMES.contains(stoneName)) {
                        throw new IllegalArgumentException("Unknown stone type: " + stoneName);
                    }
                    StratumShape.Form form = StratumShape.Form.valueOf(
                            String.valueOf(map.get("form")).trim().toUpperCase(Locale.ROOT));
                    int spacing = readInt(map, "spacing", 96, 32, 512);
                    int minY = readInt(map, "min_y", -32, -2032, 2031);
                    int maxY = readInt(map, "max_y", 72, minY, 2031);
                    Distribution dist = map.containsKey("distribution")
                            ? Distribution.valueOf(String.valueOf(map.get("distribution"))
                                    .trim()
                                    .toUpperCase(Locale.ROOT))
                            : Distribution.TRIANGLE;
                    int[] len = readPair(map, "half_length", 34, 48);
                    int[] wid = readPair(map, "half_width", 10, 16);
                    int[] hgt = readPair(map, "half_height", 5, 9);
                    parsed.add(new StratumEntry(
                            id, stoneName, form, spacing, minY, maxY, dist, len[0], len[1], wid[0], wid[1], hgt[0],
                            hgt[1]));
                } catch (RuntimeException e) {
                    warn.accept("Skipping invalid rock stratum spec: " + e.getMessage());
                }
            }
            if (!parsed.isEmpty()) entries = parsed;
        }
        return new StrataConfig(shallow, deep, entries);
    }

    private static void parseLayers(
            Map<String, Object> root, Map<String, Map<String, LayerSpec>> target, Consumer<String> warn) {
        if (root.get("dimensions") instanceof Map<?, ?> dims) {
            applyDimensionLayerOverrides(asMap(dims), target, warn);
        } else if (root.get("layers") instanceof Map<?, ?> legacy) {
            applyLayerOverrides(
                    asMap(legacy),
                    target.computeIfAbsent(OreVeinDeclaration.OVERWORLD, ignored -> new LinkedHashMap<>()),
                    warn);
        }
    }

    private static void applyDimensionLayerOverrides(
            Map<String, Object> raw, Map<String, Map<String, LayerSpec>> target, Consumer<String> warn) {
        for (var entry : raw.entrySet()) {
            String key = entry.getKey().trim();
            Object val = entry.getValue();
            if (isDimensionKey(key) && val instanceof Map<?, ?> perDim) {
                var dimMap = target.computeIfAbsent(key, ignored -> new LinkedHashMap<>());
                applyLayerOverrides(asMap(perDim), dimMap, warn);
            } else {
                warn.accept(
                        "Ore layer entries must be grouped under a dimension id (e.g. \"minecraft:overworld\"), got: "
                                + key);
            }
        }
    }

    private static void applyLayerOverrides(
            Map<String, Object> raw, Map<String, LayerSpec> target, Consumer<String> warn) {
        for (var entry : raw.entrySet()) {
            String key = canonicalDepositName(entry.getKey());
            Object val = entry.getValue();
            LayerSpec existing = target.get(key);
            if (val instanceof Number n) {
                if (existing == null) {
                    warn.accept("Ignoring scalar override for unknown ore layer: " + key);
                    continue;
                }
                int w = clampWeight(n.intValue());
                target.put(key, existing.withWeights(w, w));
            } else if (val instanceof List<?> arr) {
                if (existing == null) {
                    warn.accept("Ignoring array override for unknown ore layer: " + key);
                    continue;
                }
                if (arr.size() != 2 || !(arr.get(0) instanceof Number a) || !(arr.get(1) instanceof Number b)) {
                    warn.accept("Invalid layer weight array for " + key + " (expected [layer, bedrock])");
                    continue;
                }
                target.put(key, existing.withWeights(a.intValue(), b.intValue()));
            } else if (val instanceof Map<?, ?> obj) {
                var m = asMap(obj);
                int weight = readInt(m, "weight", existing != null ? existing.weight() : BASE_WEIGHT, 0, MAX_WEIGHT);
                int bedrockW = readInt(
                        m, "bedrock_weight", existing != null ? existing.bedrockWeight() : weight, 0, MAX_WEIGHT);
                int spacing = readInt(m, "spacing", existing != null ? existing.spacing() : 144, 32, 512);
                int minY = readInt(m, "min_y", existing != null ? existing.minY() : 8, -2032, 2031);
                int maxY = readInt(m, "max_y", existing != null ? existing.maxY() : 76, minY, 2031);
                int baseWeight = readInt(m, "base_weight", existing != null ? existing.baseWeight() : 60, 1, 1000);
                int density = readInt(m, "density", existing != null ? existing.density() : 4, 1, 16);
                int size = readInt(m, "size", existing != null ? existing.size() : 26, 6, 64);
                String top = readString(m, "top", existing != null ? existing.top() : "");
                String bottom = readString(m, "bottom", existing != null ? existing.bottom() : top);
                String between = readString(m, "between", existing != null ? existing.between() : top);
                String spread = readString(m, "spread", existing != null ? existing.spread() : between);
                List<String> spreadPool =
                        readStringList(m, "spread_pool", existing != null ? existing.spreadPool() : List.of());
                int[] len = readPair(
                        m,
                        "half_length",
                        existing != null ? existing.minHalfLength() : 26,
                        existing != null ? existing.maxHalfLength() : 40);
                int[] wid = readPair(
                        m,
                        "half_width",
                        existing != null ? existing.minHalfWidth() : 10,
                        existing != null ? existing.maxHalfWidth() : 16);
                int[] hgt = readPair(
                        m,
                        "half_height",
                        existing != null ? existing.minHalfHeight() : 4,
                        existing != null ? existing.maxHalfHeight() : 7);
                int fill = readInt(m, "fill_percent", existing != null ? existing.fillPercent() : 100, 50, 100);
                int spreadPercent =
                        readInt(m, "spread_percent", existing != null ? existing.spreadPercent() : 3, 0, 50);
                target.put(
                        key,
                        new LayerSpec(
                                weight,
                                bedrockW,
                                spacing,
                                minY,
                                maxY,
                                baseWeight,
                                density,
                                size,
                                top,
                                bottom,
                                between,
                                spread,
                                spreadPool,
                                len[0],
                                len[1],
                                wid[0],
                                wid[1],
                                hgt[0],
                                hgt[1],
                                fill,
                                spreadPercent));
            } else {
                warn.accept("Invalid ore layer entry for " + key);
            }
        }
    }

    private static int[] parseVeins(
            Map<String, Object> root,
            int baseHalo,
            int baseSpacingScale,
            Map<String, Map<String, VeinSpec>> target,
            Consumer<String> warn) {
        int halo = readInt(root, "intrusion_halo_thickness", baseHalo, 0, OreVeinSettings.MAX_INTRUSION_HALO);
        int spacingScale = readInt(
                root,
                "spacing_scale_percent",
                baseSpacingScale,
                OreVeinSettings.MIN_SPACING_SCALE,
                OreVeinSettings.MAX_SPACING_SCALE);
        if (root.get("dimensions") instanceof Map<?, ?> dims) {
            applyDimensionVeinOverrides(asMap(dims), target, warn);
        } else if (root.get("veins") instanceof Map<?, ?> legacy) {
            applyVeinOverrides(
                    asMap(legacy),
                    target.computeIfAbsent(OreVeinDeclaration.OVERWORLD, ignored -> new LinkedHashMap<>()),
                    warn);
        }
        return new int[] {halo, spacingScale};
    }

    private static void applyDimensionVeinOverrides(
            Map<String, Object> raw, Map<String, Map<String, VeinSpec>> target, Consumer<String> warn) {
        for (var entry : raw.entrySet()) {
            String key = entry.getKey().trim();
            Object val = entry.getValue();
            if (isDimensionKey(key) && val instanceof Map<?, ?> perDim) {
                var dimMap = target.computeIfAbsent(key, ignored -> new LinkedHashMap<>());
                applyVeinOverrides(asMap(perDim), dimMap, warn);
            } else {
                warn.accept("Vein entries must be grouped under a dimension id (e.g. \"minecraft:overworld\"), got: "
                        + key);
            }
        }
    }

    private static boolean isDimensionKey(String key) {
        int colon = key.indexOf(':');
        return colon > 0 && colon < key.length() - 1;
    }

    private static void applyVeinOverrides(
            Map<String, Object> raw, Map<String, VeinSpec> target, Consumer<String> warn) {
        for (var entry : raw.entrySet()) {
            String key = canonicalDepositName(entry.getKey());
            Object val = entry.getValue();
            VeinSpec existing = target.get(key);
            if (val instanceof List<?> arr) {
                VeinWeights parsed = parseWeightArray(key, arr, warn);
                if (parsed != null) {
                    target.put(key, existing != null ? existing.withWeights(parsed) : VeinSpec.weightsOnly(parsed));
                }
            } else if (val instanceof Map<?, ?> obj) {
                var m = asMap(obj);
                VeinWeights curWeights = existing != null ? existing.weights() : VeinWeights.BASE;
                VeinWeights weights;
                if (m.get("weights") instanceof List<?> arr) {
                    VeinWeights parsed = parseWeightArray(key, arr, warn);
                    weights = parsed != null ? parsed : curWeights;
                } else {
                    weights = new VeinWeights(
                            readInt(m, "small", curWeights.small(), 0, MAX_WEIGHT),
                            readInt(m, "medium", curWeights.medium(), 0, MAX_WEIGHT),
                            readInt(m, "large", curWeights.large(), 0, MAX_WEIGHT),
                            readInt(m, "bedrock", curWeights.bedrock(), 0, MAX_WEIGHT));
                }
                String shape = readString(m, "shape", existing != null ? existing.shape() : "");
                if (!shape.isEmpty() && !KNOWN_SHAPES.contains(shape.toUpperCase(Locale.ROOT))) {
                    warn.accept("Unknown vein shape '" + shape + "' for " + key + "; ignoring");
                    shape = existing != null ? existing.shape() : "";
                }
                int spacing = readInt(m, "spacing", existing != null ? existing.spacing() : 192, 32, 512);
                int minY = readInt(m, "min_y", existing != null ? existing.minY() : -32, -2032, 2031);
                int maxY = readInt(m, "max_y", existing != null ? existing.maxY() : 48, minY, 2031);
                int baseWeight = readInt(m, "base_weight", existing != null ? existing.baseWeight() : 40, 1, 1000);
                int density = readInt(m, "density", existing != null ? existing.density() : 3, 1, 16);
                int size = readInt(m, "size", existing != null ? existing.size() : 18, 6, 64);
                String top = readString(m, "top", existing != null ? existing.top() : "");
                String bottom = readString(m, "bottom", existing != null ? existing.bottom() : top);
                String between = readString(m, "between", existing != null ? existing.between() : top);
                String spread = readString(m, "spread", existing != null ? existing.spread() : between);
                List<String> spreadPool =
                        readStringList(m, "spread_pool", existing != null ? existing.spreadPool() : List.of());
                List<String> hostRocks =
                        readStringList(m, "host_rocks", existing != null ? existing.hostRocks() : List.of());
                target.put(
                        key,
                        new VeinSpec(
                                weights,
                                shape,
                                spacing,
                                minY,
                                maxY,
                                baseWeight,
                                density,
                                size,
                                top,
                                bottom,
                                between,
                                spread,
                                spreadPool,
                                hostRocks));
            } else {
                warn.accept("Invalid vein entry for " + key + " (expected object or [small, medium, large, bedrock])");
            }
        }
    }

    private static void parseSmallOres(
            Map<String, Object> root, Map<String, Map<String, SmallOreSpec>> target, Consumer<String> warn) {
        if (root.get("dimensions") instanceof Map<?, ?> dims) {
            applyDimensionSmallOreOverrides(asMap(dims), target, warn);
        }
    }

    private static void applyDimensionSmallOreOverrides(
            Map<String, Object> raw, Map<String, Map<String, SmallOreSpec>> target, Consumer<String> warn) {
        for (var entry : raw.entrySet()) {
            String key = entry.getKey().trim();
            Object val = entry.getValue();
            if (isDimensionKey(key) && val instanceof Map<?, ?> perDim) {
                var dimMap = target.computeIfAbsent(key, ignored -> new LinkedHashMap<>());
                applySmallOreOverrides(asMap(perDim), dimMap, warn);
            } else {
                warn.accept(
                        "Small ore entries must be grouped under a dimension id (e.g. \"minecraft:overworld\"), got: "
                                + key);
            }
        }
    }

    private static void applySmallOreOverrides(
            Map<String, Object> raw, Map<String, SmallOreSpec> target, Consumer<String> warn) {
        for (var entry : raw.entrySet()) {
            String key = entry.getKey().trim();
            Object val = entry.getValue();
            SmallOreSpec existing = target.get(key);
            if (val instanceof Boolean b) {
                target.put(key, existing != null ? existing.withEnabled(b) : SmallOreSpec.toggleOnly(b));
            } else if (val instanceof Map<?, ?> obj) {
                var m = asMap(obj);
                boolean enabled = readBool(m, "enabled", existing == null || existing.enabled());
                String material = readString(m, "material", existing != null ? existing.material() : "");
                int minY = readInt(m, "min_y", existing != null ? existing.minY() : 0, -2032, 2031);
                int maxY = readInt(m, "max_y", existing != null ? existing.maxY() : 64, minY, 2031);
                int amount = readInt(m, "amount", existing != null ? existing.amount() : 1, 0, 64);
                Distribution dist = existing != null ? existing.distribution() : Distribution.UNIFORM;
                if (m.get("distribution") instanceof String s && !s.isBlank()) {
                    try {
                        dist = Distribution.valueOf(s.trim().toUpperCase(Locale.ROOT));
                    } catch (IllegalArgumentException e) {
                        warn.accept("Unknown small ore distribution '" + s + "' for " + key);
                    }
                }
                int divisor = readInt(
                        m, "chunk_chance_divisor", existing != null ? existing.chunkChanceDivisor() : 1, 1, 1000);
                target.put(key, new SmallOreSpec(enabled, material, minY, maxY, amount, dist, divisor));
            } else {
                warn.accept("Invalid small ore entry for " + key);
            }
        }
    }

    private static void parseBedrockOres(
            Map<String, Object> root,
            Map<String, BedrockOreSpec> overworldOverrides,
            Map<String, List<String>> explicitOwners,
            Map<String, Map<String, BedrockOreSpec>> byDimension,
            Consumer<String> warn) {
        if (root.get("overworld_overrides") instanceof Map<?, ?> ow) {
            applyBedrockEntries(asMap(ow), overworldOverrides, warn);
        }
        if (root.get("explicit_owners") instanceof Map<?, ?> owners) {
            for (var entry : asMap(owners).entrySet()) {
                String k = entry.getKey().trim().toLowerCase(Locale.ROOT);
                if (entry.getValue() instanceof List<?> list) {
                    var mapped = new ArrayList<String>(list.size());
                    for (Object item : list) {
                        if (item instanceof String s && !s.isBlank()) mapped.add(canonicalDepositName(s));
                    }
                    explicitOwners.put(k, List.copyOf(mapped));
                } else {
                    warn.accept("Invalid bedrock explicit_owners entry for " + k);
                }
            }
        }
        if (root.get("dimensions") instanceof Map<?, ?> dims) {
            for (var entry : asMap(dims).entrySet()) {
                String dimKey = entry.getKey().trim();
                if (isDimensionKey(dimKey) && entry.getValue() instanceof Map<?, ?> perDim) {
                    var dimMap = byDimension.computeIfAbsent(dimKey, ignored -> new LinkedHashMap<>());
                    applyBedrockEntries(asMap(perDim), dimMap, warn);
                } else {
                    warn.accept(
                            "Bedrock ore entries must be grouped under a dimension id (e.g. \"minecraft:the_nether\"), got: "
                                    + dimKey);
                }
            }
        }
    }

    private static void applyBedrockEntries(
            Map<String, Object> raw, Map<String, BedrockOreSpec> target, Consumer<String> warn) {
        for (var entry : raw.entrySet()) {
            String key = entry.getKey().trim().toLowerCase(Locale.ROOT);
            Object val = entry.getValue();
            BedrockOreSpec existing = target.get(key);
            if (val instanceof Number n) {
                if (existing == null) {
                    warn.accept("Ignoring scalar divisor override for unknown bedrock ore: " + key);
                    continue;
                }
                target.put(
                        key,
                        new BedrockOreSpec(
                                key,
                                existing.material(),
                                Math.max(0, n.intValue()),
                                existing.flowerId(),
                                existing.owners()));
            } else if (val instanceof Map<?, ?> obj) {
                var m = asMap(obj);
                String material = readString(m, "material", existing != null ? existing.material() : "");
                int divisor = readInt(m, "divisor", existing != null ? existing.divisor() : 8000, 0, Integer.MAX_VALUE);
                String flower = m.containsKey("flower")
                        ? (m.get("flower") instanceof String s && !s.isBlank() ? s.trim() : null)
                        : (existing != null ? existing.flowerId() : null);
                List<String> owners =
                        readStringList(m, "owners", existing != null ? existing.owners() : List.of()).stream()
                                .map(WorldgenDatapackConfig::canonicalDepositName)
                                .toList();
                target.put(key, new BedrockOreSpec(key, material, divisor, flower, owners));
            } else {
                warn.accept("Invalid bedrock ore entry for " + key);
            }
        }
    }

    private static String normalizeShape(String shape) {
        if (shape == null || shape.isBlank()) return "";
        String upper = shape.trim().toUpperCase(Locale.ROOT);
        return KNOWN_SHAPES.contains(upper) ? upper : "";
    }

    private static String normalizeMaterialName(String name) {
        return name == null ? "" : name.trim();
    }

    private static GTMaterial resolveMaterial(String deposit, String slot, String name, Consumer<String> warn) {
        GTMaterial mat = GTMaterialRegistry.get(name).resolve();
        if (!mat.isValid()) {
            warn.accept("Unknown material '" + name + "' for " + slot + " in deposit '" + deposit + "'");
            return null;
        }
        return mat;
    }

    private static List<GTMaterial> resolveSpreadPool(
            String deposit, GTMaterial spreadMat, List<String> extras, Consumer<String> warn) {
        if (extras.isEmpty()) return List.of(spreadMat);
        var merged = new ArrayList<GTMaterial>(1 + extras.size());
        merged.add(spreadMat);
        for (String extra : extras) {
            GTMaterial resolved = resolveMaterial(deposit, "spread_pool", extra, warn);
            if (resolved != null) merged.add(resolved);
        }
        return merged;
    }

    private static String readString(Map<String, Object> map, String key, String fallback) {
        Object val = map.get(key);
        if (val instanceof String s && !s.isBlank()) return s.trim();
        return fallback;
    }

    private static List<String> readStringList(Map<String, Object> map, String key, List<String> fallback) {
        if (!(map.get(key) instanceof List<?> list)) return fallback;
        var out = new ArrayList<String>(list.size());
        for (Object item : list) {
            if (item instanceof String s && !s.isBlank()) out.add(s.trim());
        }
        return List.copyOf(out);
    }

    private static VeinWeights parseWeightArray(String key, List<?> arr, Consumer<String> warn) {
        if (arr.size() != 4
                || !(arr.get(0) instanceof Number s)
                || !(arr.get(1) instanceof Number m)
                || !(arr.get(2) instanceof Number l)
                || !(arr.get(3) instanceof Number b)) {
            warn.accept(
                    "Invalid vein weight array for " + key + " (expected 4 integers [small, medium, large, bedrock])");
            return null;
        }
        return new VeinWeights(s.intValue(), m.intValue(), l.intValue(), b.intValue());
    }

    private static int clampWeight(int value) {
        return Math.max(0, Math.min(MAX_WEIGHT, value));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Map<?, ?> map) {
        return (Map<String, Object>) map;
    }

    private static boolean readBool(Map<String, Object> map, String key, boolean fallback) {
        return map.get(key) instanceof Boolean b ? b : fallback;
    }

    private static int readInt(Map<String, Object> map, String key, int fallback, int min, int max) {
        if (!(map.get(key) instanceof Number n)) return fallback;
        return Math.max(min, Math.min(max, n.intValue()));
    }

    private static int[] readPair(Map<String, Object> map, String key, int defaultMin, int defaultMax) {
        if (map.get(key) instanceof List<?> list
                && list.size() == 2
                && list.get(0) instanceof Number a
                && list.get(1) instanceof Number b) {
            int lo = a.intValue();
            int hi = Math.max(lo, b.intValue());
            return new int[] {lo, hi};
        }
        return new int[] {defaultMin, defaultMax};
    }
}
