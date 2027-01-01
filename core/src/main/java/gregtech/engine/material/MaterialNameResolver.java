package gregtech.engine.material;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.api.material.MaterialSentinels;
import gregtech.api.material.MaterialTextureSet;
import gregtech.content.data.MaterialPrefix;
import gregtech.engine.prefix.PrefixRegistry;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Pure-Java multilingual material form AST builder and evaluator over raw language storage maps.
 *
 * <p>Composes immutable {@link NameExpr} ASTs across a fixed allowlist of 5 objective semantic
 * domains ({@code wood}, {@code stone}, {@code native}, {@code polymer}, {@code fuel}) and 3
 * material lexical slots ({@code ore}, {@code dust}, {@code rock}). In Minecraft, these ASTs
 * compile directly to wire-safe vanilla {@code Component.translatableWithFallback} trees with zero
 * {@code ClientLanguage} mixin interception; in pure-Java tests and hygiene validators, they
 * evaluate via {@link NameExprEvaluator}.
 */
public final class MaterialNameResolver {
    public static final Set<String> ALLOWED_DOMAINS = Set.of("wood", "stone", "native", "polymer", "fuel");
    public static final Set<String> ALLOWED_SLOTS = Set.of("ore", "dust", "rock");

    /** Bismuth (Z = 83) is the heaviest stable/quasi-stable periodic-table element in GT6's Native-ore rule. */
    private static final long MAX_STABLE_ATOMIC_NUMBER = 83;

    /** Host-ore metadata used to compose {@code block.gt6ce.ore_hosted} expressions in pure Java. */
    public record HostSpec(String orePrefix, String hostId, String hostTranslationKey, String fallbackName) {
        public HostSpec {
            Objects.requireNonNull(orePrefix, "orePrefix");
            Objects.requireNonNull(hostId, "hostId");
            Objects.requireNonNull(hostTranslationKey, "hostTranslationKey");
            Objects.requireNonNull(fallbackName, "fallbackName");
        }
    }

    /** Parsed components of an {@code oredict.<prefix><Material>} key. */
    public record ParsedOredictKey(String sourcePrefix, GTMaterial material) {}

    private static final Set<String> ITEM_PREFIXES = Set.of(
            "dust",
            "dustSmall",
            "dustTiny",
            "dustDiv72",
            "crushed",
            "crushedTiny",
            "crushedPurified",
            "crushedPurifiedTiny",
            "crushedCentrifuged",
            "crushedCentrifugedTiny",
            "rockGt",
            "gemChipped",
            "gemFlawed",
            "gem",
            "gemFlawless",
            "gemExquisite",
            "gemLegendary",
            "bouleGt",
            "nugget",
            "chunkGt",
            "billet",
            "ingot",
            "ingotDouble",
            "ingotTriple",
            "ingotQuadruple",
            "ingotQuintuple",
            "plateGemTiny",
            "plateGem",
            "plateTiny",
            "plate",
            "plateDouble",
            "plateTriple",
            "plateQuadruple",
            "plateQuintuple",
            "plateDense",
            "plateCurved",
            "foil",
            "scrapGt",
            "oreRaw",
            "stick",
            "stickLong",
            "bolt",
            "screw",
            "gearGt",
            "gearGtSmall",
            "ring",
            "chain",
            "spring",
            "springSmall",
            "rotor",
            "lens",
            "round",
            "casingSmall",
            "wireFine",
            "minecartWheels",
            "railGt",
            "toolHeadSword",
            "toolHeadRawSword",
            "toolHeadPickaxe",
            "toolHeadRawPickaxe",
            "toolHeadPickaxeGem",
            "toolHeadConstructionPickaxe",
            "toolHeadBuilderwand",
            "toolHeadShovel",
            "toolHeadRawShovel",
            "toolHeadSpade",
            "toolHeadRawSpade",
            "toolHeadAxe",
            "toolHeadRawAxe",
            "toolHeadAxeDouble",
            "toolHeadRawAxeDouble",
            "toolHeadHoe",
            "toolHeadRawHoe",
            "toolHeadHammer",
            "toolHeadFile",
            "toolHeadChisel",
            "toolHeadRawChisel",
            "toolHeadSaw",
            "toolHeadRawSaw",
            "toolHeadDrill",
            "toolHeadChainsaw",
            "toolHeadWrench",
            "toolHeadScrewdriver",
            "toolHeadUniversalSpade",
            "toolHeadRawUniversalSpade",
            "toolHeadSense",
            "toolHeadRawSense",
            "toolHeadPlow",
            "toolHeadRawPlow",
            "toolHeadBuzzSaw",
            "toolHeadArrow",
            "toolHeadRawArrow",
            "arrowGtWood",
            "arrowGtPlastic",
            "bulletGtSmall",
            "bulletGtMedium",
            "bulletGtLarge");

    private static final Set<String> BLOCK_PREFIXES = Set.of(
            "casingMachine",
            "casingMachineDouble",
            "casingMachineQuadruple",
            "casingMachineDense",
            "blockRaw",
            "blockGem",
            "blockDust",
            "blockIngot",
            "blockPlate",
            "blockPlateGem",
            "blockSolid",
            "ore",
            "oreSmall");

    private static final Set<String> EMPTY_AMMO_PREFIXES =
            Set.of("arrowGtWood", "arrowGtPlastic", "bulletGtSmall", "bulletGtMedium", "bulletGtLarge");

    private static final Set<String> UNIDENTIFIED_ORE_PREFIXES = Set.of("ore", "oreSmall", "oreRaw");
    private static final Set<String> ORE_SLOT_PREFIXES = Set.of("ore", "oreSmall", "oreRaw", "blockRaw");

    private static final Set<String> CRUSHED_PREFIXES = Set.of(
            "crushed",
            "crushedTiny",
            "crushedPurified",
            "crushedPurifiedTiny",
            "crushedCentrifuged",
            "crushedCentrifugedTiny");

    private static final Set<String> DUST_SLOT_PREFIXES =
            Set.of("dust", "dustSmall", "dustTiny", "dustDiv72", "blockDust");

    private static final Map<String, HostSpec> HOSTS_BY_PREFIX = buildHostMap();
    private static final Map<String, HostSpec> HOSTS_BY_ID = HOSTS_BY_PREFIX.values().stream()
            .collect(Collectors.toUnmodifiableMap(HostSpec::hostId, Function.identity()));
    private static final Set<String> VALID_HOST_IDS = HOSTS_BY_ID.keySet();
    private static final Set<String> REGISTERED_PREFIXES = buildRegisteredPrefixes();
    private static final List<String> BUILTIN_PREFIXES_DESC = buildBuiltinPrefixesDesc();

    private final Map<String, String> storage;
    private final Function<String, GTMaterial> materialLookup;

    public MaterialNameResolver(Map<String, String> storage) {
        this(storage, MaterialNameResolver::defaultMaterialLookup);
    }

    public MaterialNameResolver(Map<String, String> storage, Function<String, GTMaterial> materialLookup) {
        this.storage = Objects.requireNonNull(storage, "storage");
        this.materialLookup = Objects.requireNonNull(materialLookup, "materialLookup");
    }

    /** Active built-in GT6CE prefixes: 97 item forms, 13 block forms, and 27 ore-host forms. */
    public static Set<String> registeredPrefixes() {
        return REGISTERED_PREFIXES;
    }

    public static HostSpec hostSpec(String sourcePrefix) {
        return sourcePrefix == null ? null : HOSTS_BY_PREFIX.get(sourcePrefix);
    }

    public static HostSpec hostSpecById(String hostId) {
        return hostId == null ? null : HOSTS_BY_ID.get(hostId);
    }

    public static Set<String> validHostIds() {
        return VALID_HOST_IDS;
    }

    public static boolean isValidHostId(String hostId) {
        return hostId != null && VALID_HOST_IDS.contains(hostId);
    }

    public static boolean isActivePrefix(String prefixName) {
        if (prefixName == null || prefixName.isEmpty()) return false;
        String source = PrefixRegistry.sourceName(prefixName);
        if (REGISTERED_PREFIXES.contains(source)) return true;
        try {
            return PrefixRegistry.byName(prefixName) != null;
        } catch (IllegalStateException notPublishedYet) {
            return false;
        }
    }

    /**
     * GT6 names ores and ore-processing forms of solid, smithable, non-radioactive elemental metals
     * (atomic number 1..83, excluding isotopes) as {@code Native <Metal> ...} when the ore crushes
     * directly to the element rather than a distinct mineral.
     */
    public static boolean isNativeElementMetal(GTMaterial input) {
        if (input == null) return false;
        GTMaterial material = input.resolve();
        long protons = material.getProtons();
        GTMaterial crushing = material.getTargetCrushingMaterial();
        return material.has(MaterialProperty.ELEMENT)
                && protons > 0
                && protons <= MAX_STABLE_ATOMIC_NUMBER
                && !isIsotope(material)
                && material.getMeltingPoint() > 273
                && crushing != null
                && crushing.resolve() == material
                && material.has(MaterialProperty.SMITHABLE);
    }

    /**
     * Objective domain classification strictly from {@link GTMaterial} properties, texture set, and
     * host processing flags — never hardcoded material name lists.
     */
    public static String domainFor(GTMaterial input, String prefixName) {
        if (input == null) return null;
        GTMaterial material = input.resolve();
        String sourcePrefix = prefixName == null ? "" : PrefixRegistry.sourceName(prefixName);
        if (material.has(MaterialProperty.WOOD)) return "wood";
        if (material.has(MaterialProperty.STONE)) return "stone";
        if (isOreOrOreProcessing(sourcePrefix) && isNativeElementMetal(material)) return "native";
        if (isPolymer(material)) return "polymer";
        if (isFuel(material)) return "fuel";
        return null;
    }

    /**
     * Maps prefix families to the 3 allowlisted material lexical slots ({@code ore}, {@code dust},
     * {@code rock}), or {@code null} for regular forms.
     */
    public static String slotFor(String prefixName, GTMaterial input) {
        if (prefixName == null) return null;
        String sourcePrefix = PrefixRegistry.sourceName(prefixName);
        if (ORE_SLOT_PREFIXES.contains(sourcePrefix) || HOSTS_BY_PREFIX.containsKey(sourcePrefix)) {
            return "ore";
        }
        if (CRUSHED_PREFIXES.contains(sourcePrefix)) {
            // Fool's gold disguise applies only to raw/block ore forms (#ORE), never crushed ore.
            if (input != null && "Pyrite".equals(input.resolve().getName())) return null;
            return "ore";
        }
        if (DUST_SLOT_PREFIXES.contains(sourcePrefix)
                || (sourcePrefix.startsWith("crateGt") && sourcePrefix.endsWith("Dust"))) {
            return "dust";
        }
        if ("rockGt".equals(sourcePrefix)) {
            return "rock";
        }
        return null;
    }

    /**
     * Builds the immutable {@link NameExpr} AST for a built-in {@code (prefixName, material)} pair,
     * or {@code null} for unknown/addon prefixes whose template lives outside the built-in catalog.
     */
    public static NameExpr expressionFor(String prefixName, GTMaterial input) {
        if (prefixName == null || input == null) return null;
        String sourcePrefix = PrefixRegistry.sourceName(prefixName);
        GTMaterial material = input.resolve();
        String oredictKey = PrefixRegistry.sourceTranslationKey(sourcePrefix, input.getName());

        if (isEmptyMaterial(material)) {
            if (EMPTY_AMMO_PREFIXES.contains(sourcePrefix)) {
                return new NameExpr.Override(
                        oredictKey,
                        new NameExpr.Key("item.gt6ce." + MaterialPrefix.camelToSnake(sourcePrefix) + "_empty"));
            }
            if (UNIDENTIFIED_ORE_PREFIXES.contains(sourcePrefix)) {
                return new NameExpr.Override(
                        oredictKey, new NameExpr.Key("block.gt6ce.ore_unidentified", "Unidentified Ore"));
            }
            if (CRUSHED_PREFIXES.contains(sourcePrefix) || "rockGt".equals(sourcePrefix)) {
                return new NameExpr.Override(
                        oredictKey,
                        new NameExpr.Key("item.gt6ce.ore_processed_unidentified", "Processed Unidentified Ore"));
            }
        } else if (material.has(MaterialProperty.PARTICLE) && UNIDENTIFIED_ORE_PREFIXES.contains(sourcePrefix)) {
            return new NameExpr.Override(
                    oredictKey, new NameExpr.Key("block.gt6ce.ore_unidentified", "Unidentified Ore"));
        }

        HostSpec host = HOSTS_BY_PREFIX.get(sourcePrefix);
        if (host != null) {
            return hostedOreExpression(input, false, host.hostId(), host.hostTranslationKey(), host.fallbackName());
        }

        if ("rockGt".equals(sourcePrefix)
                && material.has(MaterialProperty.STONE)
                && !material.has(MaterialProperty.WOOD)) {
            if ("Stone".equals(material.getName())) {
                return new NameExpr.Override(oredictKey, new NameExpr.Key("item.gt6ce.pebble_stone", "Stone Rock"));
            }
            return new NameExpr.Override(
                    oredictKey,
                    new NameExpr.Format(
                            "item.gt6ce.rock_gt",
                            "stone",
                            new NameExpr.Material(materialId(material), "rock", material.getDisplayNameFallback())));
        }

        String baseKey = baseTemplateKey(sourcePrefix);
        if (baseKey == null) return null;
        String domain = domainFor(material, sourcePrefix);
        String slot = slotFor(sourcePrefix, material);
        NameExpr matExpr = new NameExpr.Material(materialId(material), slot, material.getDisplayNameFallback());
        return new NameExpr.Override(oredictKey, new NameExpr.Format(baseKey, domain, matExpr));
    }

    /**
     * Builds the immutable {@link NameExpr} AST for an ore block (normal or small, plain stone or
     * hosted in a rock/sediment background).
     */
    public static NameExpr hostedOreExpression(
            GTMaterial input, boolean small, String hostId, String hostTranslationKey, String hostFallbackName) {
        Objects.requireNonNull(input, "input");
        String basePrefix = small ? "oreSmall" : "ore";
        NameExpr baseExpr = expressionFor(basePrefix, input);
        if (hostId == null || hostId.isEmpty() || "stone".equals(hostId)) {
            return baseExpr;
        }
        String effectiveHostKey = hostTranslationKey;
        String effectiveFallback = hostFallbackName;
        HostSpec known = HOSTS_BY_ID.get(hostId);
        if (known != null) {
            if (effectiveHostKey == null) effectiveHostKey = known.hostTranslationKey();
            if (effectiveFallback == null) effectiveFallback = known.fallbackName();
        }
        NameExpr hostExpr = new NameExpr.Key(effectiveHostKey, effectiveFallback);
        NameExpr hosted = new NameExpr.Format("block.gt6ce.ore_hosted", hostId, hostExpr, baseExpr);
        if (!small && known != null) {
            String hostOredictKey = PrefixRegistry.sourceTranslationKey(known.orePrefix(), input.getName());
            return new NameExpr.Override(hostOredictKey, hosted);
        }
        return hosted;
    }

    /** Evaluates an {@code oredict.<prefix><Material>} key directly against raw {@code storage}. */
    public String resolve(String key) {
        if (key == null || !key.startsWith("oredict.") || key.startsWith("oredict.prefix.")) return null;
        String direct = storage.get(key);
        if (direct != null) return direct;
        ParsedOredictKey parsed = parseOredictKey(key, materialLookup);
        if (parsed == null) return null;
        return resolve(parsed.sourcePrefix(), parsed.material());
    }

    /** Evaluates {@link #expressionFor(String, GTMaterial)} against raw {@code storage}. */
    public String resolve(String prefixName, GTMaterial input) {
        NameExpr expr = expressionFor(prefixName, input);
        if (expr != null) {
            String evaluated = NameExprEvaluator.eval(expr, storage);
            if (evaluated != null) return evaluated;
        }
        return resolveAddonPrefixFallback(PrefixRegistry.sourceName(prefixName), input);
    }

    /** Evaluates {@link #hostedOreExpression} against raw {@code storage}. */
    public String resolveHostedOre(
            GTMaterial input, boolean small, String hostId, String hostTranslationKey, String hostFallbackName) {
        if (input == null) return null;
        return NameExprEvaluator.eval(
                hostedOreExpression(input, small, hostId, hostTranslationKey, hostFallbackName), storage);
    }

    public static ParsedOredictKey parseOredictKey(String key, Function<String, GTMaterial> materialLookup) {
        if (key == null || !key.startsWith("oredict.") || key.startsWith("oredict.prefix.")) return null;
        String remainder = key.substring("oredict.".length());
        if (remainder.isEmpty()) return null;

        for (String prefix : BUILTIN_PREFIXES_DESC) {
            if (remainder.length() > prefix.length() && remainder.startsWith(prefix)) {
                String matName = remainder.substring(prefix.length());
                GTMaterial material = materialLookup.apply(matName);
                if (material != null) {
                    return new ParsedOredictKey(PrefixRegistry.sourceName(prefix), material);
                }
            }
        }

        List<MaterialPrefix> addons = addonPrefixesDesc();
        for (MaterialPrefix addon : addons) {
            String prefix = addon.getName();
            if (remainder.length() > prefix.length() && remainder.startsWith(prefix)) {
                String matName = remainder.substring(prefix.length());
                GTMaterial material = materialLookup.apply(matName);
                if (material != null) {
                    return new ParsedOredictKey(prefix, material);
                }
            }
        }
        return null;
    }

    private String resolveAddonPrefixFallback(String sourcePrefix, GTMaterial input) {
        if (input == null) return null;
        MaterialPrefix addon = lookupAddonPrefix(sourcePrefix);
        if (addon == null) return null;
        GTMaterial material = input.resolve();
        String key = PrefixRegistry.sourceTranslationKey(sourcePrefix, input.getName());
        String direct = storage.get(key);
        if (direct != null) return direct;
        String matName = NameExprEvaluator.eval(
                new NameExpr.Material(
                        materialId(material), slotFor(sourcePrefix, material), material.getDisplayNameFallback()),
                storage);
        if (matName == null) return null;
        String tpl = storage.get("item." + addon.itemNamespace() + "." + addon.getRegistryName());
        return tpl != null
                ? NameExprEvaluator.substitute(tpl, new String[] {matName})
                : addon.displayPrefix() + matName + addon.displaySuffix();
    }

    private static String baseTemplateKey(String sourcePrefix) {
        if (BLOCK_PREFIXES.contains(sourcePrefix)) {
            return "block.gt6ce." + MaterialPrefix.camelToSnake(sourcePrefix);
        }
        if ("casingSmall".equals(sourcePrefix)) {
            return "item.gt6ce.item_casing";
        }
        if (ITEM_PREFIXES.contains(sourcePrefix)) {
            return "item.gt6ce." + MaterialPrefix.camelToSnake(sourcePrefix);
        }
        return null;
    }

    private static MaterialPrefix lookupAddonPrefix(String name) {
        try {
            MaterialPrefix prefix = PrefixRegistry.byName(name);
            return prefix != null && prefix.isAddon() ? prefix : null;
        } catch (IllegalStateException notPublishedYet) {
            return null;
        }
    }

    private static List<MaterialPrefix> addonPrefixesDesc() {
        try {
            List<MaterialPrefix> addons = PrefixRegistry.addonPrefixes();
            if (addons.isEmpty()) return List.of();
            var sorted = new ArrayList<>(addons);
            sorted.sort(
                    Comparator.comparingInt((MaterialPrefix p) -> p.getName().length())
                            .reversed());
            return sorted;
        } catch (IllegalStateException notPublishedYet) {
            return List.of();
        }
    }

    private static boolean isIsotope(GTMaterial material) {
        String name = material.getName();
        return name != null && !name.isEmpty() && Character.isDigit(name.charAt(name.length() - 1));
    }

    private static boolean isOreOrOreProcessing(String sourcePrefix) {
        return ORE_SLOT_PREFIXES.contains(sourcePrefix)
                || CRUSHED_PREFIXES.contains(sourcePrefix)
                || HOSTS_BY_PREFIX.containsKey(sourcePrefix)
                || "rockGt".equals(sourcePrefix);
    }

    private static boolean isPolymer(GTMaterial material) {
        return material.getTextureSet() == MaterialTextureSet.RUBBER
                || MaterialInfoRegistry.hasProcessingFlag(material, MaterialProcessingFlag.BOUNCY);
    }

    private static boolean isFuel(GTMaterial material) {
        return material.getTextureSet() == MaterialTextureSet.LIGNITE
                && material.has(MaterialProperty.FLAMMABLE)
                && !material.has(MaterialProperty.METAL)
                && !material.has(MaterialProperty.WOOD);
    }

    private static boolean isEmptyMaterial(GTMaterial material) {
        return material == MaterialSentinels.EMPTY || "Empty".equals(material.getName());
    }

    private static String materialId(GTMaterial material) {
        return material.getName().toLowerCase(Locale.ROOT);
    }

    private static GTMaterial defaultMaterialLookup(String materialName) {
        if ("Empty".equals(materialName)) return MaterialSentinels.EMPTY;
        GTMaterial mat = GTMaterialRegistry.get(materialName);
        return mat != null && mat.isValid() ? mat : null;
    }

    private static Set<String> buildRegisteredPrefixes() {
        var all = new java.util.LinkedHashSet<String>();
        all.addAll(ITEM_PREFIXES);
        all.addAll(BLOCK_PREFIXES);
        all.addAll(HOSTS_BY_PREFIX.keySet());
        return Set.copyOf(all);
    }

    private static List<String> buildBuiltinPrefixesDesc() {
        var prefixes = new ArrayList<>(REGISTERED_PREFIXES);
        prefixes.add("itemCasing");
        prefixes.sort(Comparator.comparingInt(String::length).reversed().thenComparing(Comparator.naturalOrder()));
        return List.copyOf(prefixes);
    }

    private static Map<String, HostSpec> buildHostMap() {
        var map = new LinkedHashMap<String, HostSpec>();
        addHost(map, "oreAndesite", "andesite", "material.gt6ce.andesite", "Andesite");
        addHost(map, "oreBasalt", "basalt", "material.gt6ce.basalt", "Basalt");
        addHost(map, "oreBedrock", "bedrock", "material.gt6ce.bedrock", "Bedrock");
        addHost(map, "oreBlackgranite", "stone_granite_black", "material.gt6ce.graniteblack", "Black Granite");
        addHost(map, "oreBlueschist", "stone_blueschist", "material.gt6ce.blueschist", "Blue Schist");
        addHost(map, "oreDeepslate", "deepslate", "material.gt6ce.deepslate", "Deepslate");
        addHost(map, "oreDiorite", "diorite", "material.gt6ce.diorite", "Diorite");
        addHost(map, "oreEndstone", "end_stone", "material.gt6ce.endstone", "Endstone");
        addHost(map, "oreGravel", "gravel", "block.minecraft.gravel", "Gravel");
        addHost(map, "oreGreenschist", "stone_greenschist", "material.gt6ce.greenschist", "Green Schist");
        addHost(map, "oreGypsum", "gypsum", "material.gt6ce.gypsum", "Gypsum");
        addHost(map, "oreKimberlite", "stone_kimberlite", "material.gt6ce.kimberlite", "Kimberlite");
        addHost(map, "oreKomatiite", "stone_komatiite", "material.gt6ce.komatiite", "Komatiite");
        addHost(map, "oreLimestone", "stone_limestone", "material.gt6ce.limestone", "Limestone");
        addHost(map, "oreMarble", "stone_marble", "material.gt6ce.marble", "Marble");
        addHost(map, "oreMud", "mud", "material.gt6ce.mud", "Mud");
        addHost(map, "oreNetherrack", "netherrack", "material.gt6ce.netherrack", "Netherrack");
        addHost(map, "oreQuartzite", "stone_quartzite", "material.gt6ce.quartzite", "Quartzite");
        addHost(map, "oreRedSand", "red_sand", "material.gt6ce.redsand", "Red Sand");
        addHost(map, "oreRedgranite", "stone_granite_red", "material.gt6ce.granitered", "Red Granite");
        addHost(map, "oreSalt", "salt", "material.gt6ce.salt", "Salt");
        addHost(map, "oreSand", "sand", "material.gt6ce.sand", "Sand");
        addHost(map, "oreSandstone", "sandstone", "block.minecraft.sandstone", "Sandstone");
        addHost(map, "oreShale", "stone_shale", "material.gt6ce.shale", "Shale");
        addHost(map, "oreSlate", "stone_slate", "material.gt6ce.slate", "Slate");
        addHost(map, "oreTuff", "tuff", "material.gt6ce.tuff", "Tuff");
        addHost(map, "oreVanillagranite", "granite", "material.gt6ce.granite", "Granite");
        return Map.copyOf(map);
    }

    private static void addHost(
            Map<String, HostSpec> map, String orePrefix, String hostId, String hostKey, String fallbackName) {
        map.put(orePrefix, new HostSpec(orePrefix, hostId, hostKey, fallbackName));
    }
}
