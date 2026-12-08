package gregtech.content.block.stone;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Saved IDs only; these retired rocks no longer register blocks or ore backgrounds. */
public final class RetiredStoneIds {
    private static final Map<String, String> HOST_TARGETS = Map.ofEntries(
            Map.entry("stone_chalk", "stone"),
            Map.entry("stone_dolomite", "stone"),
            Map.entry("stone_gabbro", "stone"),
            Map.entry("stone_gneiss", "stone"),
            Map.entry("stone_sylvite", "stone"),
            Map.entry("stone_rhyolite", "stone"),
            Map.entry("stone_talc", "stone"),
            Map.entry("stone_oilshale", "stone"),
            Map.entry("stone_granite", "granite"),
            Map.entry("stone_diorite", "diorite"),
            Map.entry("stone_andesite", "andesite"),
            Map.entry("stone_basalt", "basalt"));

    private static final Map<String, String> BLOCK_TARGETS = buildBlockTargets();

    private RetiredStoneIds() {}

    private static final Set<String> MATERIALS = Set.of("Chalk", "Dolomite", "Gabbro", "Gneiss", "Rhyolite");

    public static boolean isMaterial(String name) {
        return MATERIALS.contains(name);
    }

    public static String material(String name) {
        return isMaterial(name) ? "Stone" : name;
    }

    /** Same form, ordinary stone material. The caller resolves forms unavailable for stone. */
    public static String materialPath(String path) {
        for (String name : MATERIALS) {
            String suffix = "_" + name.toLowerCase(java.util.Locale.ROOT);
            if (path.endsWith(suffix)) return path.substring(0, path.length() - suffix.length()) + "_stone";
        }
        return path;
    }

    public static java.util.Map<String, String> materialPaths() {
        java.util.Set<String> prefixes = new java.util.HashSet<>();
        gregtech.engine.prefix.PrefixRegistry.ensurePrefixesLoaded();
        gregtech.engine.prefix.BlockPrefixRegistry.ensurePrefixesLoaded();
        for (var prefix : gregtech.engine.prefix.PrefixRegistry.all())
            if (!prefix.isAddon()) prefixes.add(prefix.getRegistryName());
        for (var prefix : gregtech.engine.prefix.BlockPrefixRegistry.all())
            if (!prefix.isAddon()) prefixes.add(prefix.getRegistryName());
        java.util.Map<String, String> paths = new java.util.HashMap<>();
        for (String prefix : prefixes)
            for (String material : MATERIALS)
                paths.put(prefix + "_" + material.toLowerCase(java.util.Locale.ROOT), prefix + "_stone");
        return java.util.Map.copyOf(paths);
    }

    public static boolean isHost(String id) {
        return id != null && HOST_TARGETS.containsKey(id);
    }

    /** Replacement {@code OreHostStone#id()} for a retired host, or {@code null} if not retired. */
    public static String hostTarget(String id) {
        return id == null ? null : HOST_TARGETS.get(id);
    }

    /** Map of retired {@code gt6ce:} stone block/item paths to their {@code minecraft:} replacement paths. */
    public static Map<String, String> blockTargets() {
        return BLOCK_TARGETS;
    }

    /** Replacement {@code minecraft:} path for a retired stone block/item path, or {@code null} if not retired. */
    public static String blockTarget(String path) {
        return path == null ? null : BLOCK_TARGETS.get(path);
    }

    public static List<String> blockPaths() {
        return List.copyOf(BLOCK_TARGETS.keySet());
    }

    private static Map<String, String> buildBlockTargets() {
        Map<String, String> targets = new LinkedHashMap<>();
        for (var entry : HOST_TARGETS.entrySet()) {
            String host = entry.getKey();
            String rock = entry.getValue();
            for (StoneVariant variant : StoneVariant.values()) {
                String path = host + "_" + variant.registrySuffix();
                targets.put(path, vanillaTarget(rock, variant, false));
                targets.put(path + "_slab", vanillaTarget(rock, variant, true));
            }
        }
        return Map.copyOf(targets);
    }

    private static String vanillaTarget(String rock, StoneVariant variant, boolean slab) {
        return switch (rock) {
            case "granite", "diorite", "andesite" -> {
                String base = variant == StoneVariant.SMOOTH ? "polished_" + rock : rock;
                yield slab ? base + "_slab" : base;
            }
            case "basalt" -> {
                if (variant == StoneVariant.SMOOTH) yield "smooth_basalt";
                if (variant.registrySuffix().startsWith("bricks")) yield "polished_basalt";
                yield "basalt";
            }
            default -> "stone";
        };
    }
}
