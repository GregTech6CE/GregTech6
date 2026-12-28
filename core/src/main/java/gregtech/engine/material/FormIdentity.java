package gregtech.engine.material;

import gregtech.api.material.GTMaterial;
import gregtech.content.data.MaterialPrefix;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.prefix.PrefixRegistry;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * A resolved role in a recipe. Typed delegates are present only for registered item or block
 * prefixes; host-specific ores and wire sizes also have keys without an item prefix.
 */
public record FormIdentity(
        Key key,
        GTMaterial material,
        Map<String, GTMaterial> roles,
        MaterialPrefix prefix,
        BlockMaterialPrefix blockPrefix,
        String hostId) {
    /** Lossy index projection for conversion rules. A key alone never certifies a component. */
    public record Key(String prefix, String material) {
        public Key {
            prefix = PrefixRegistry.sourceName(prefix);
        }
    }

    public FormIdentity {
        material = material.resolve();
        roles = Map.copyOf(roles);
        if (!key.material().equals(material.getName())
                || (prefix != null
                        && (blockPrefix != null || !key.prefix().equals(PrefixRegistry.sourceName(prefix.getName()))))
                || (blockPrefix != null
                        && hostId == null
                        && !key.prefix().equals(PrefixRegistry.sourceName(blockPrefix.getName()))))
            throw new IllegalArgumentException("Inconsistent form " + key);
    }

    public String name() {
        return key.prefix();
    }

    public static FormIdentity item(MaterialPrefix prefix, GTMaterial material) {
        var parts = prefix.fixedComponents(material);
        Map<String, GTMaterial> roles = Map.of();
        if (!parts.isEmpty()) {
            roles = new LinkedHashMap<>();
            for (var part : parts) roles.put(part.role(), part.material().resolve());
        }
        return new FormIdentity(
                new Key(prefix.getName(), material.resolve().getName()), material, roles, prefix, null, null);
    }

    public static FormIdentity block(BlockMaterialPrefix prefix, GTMaterial material) {
        return new FormIdentity(
                new Key(prefix.getName(), material.resolve().getName()), material, Map.of(), null, prefix, null);
    }

    public static FormIdentity named(String name, GTMaterial material, Map<String, GTMaterial> roles) {
        return new FormIdentity(new Key(name, material.resolve().getName()), material, roles, null, null, null);
    }

    /** Some hosts (notably gravel and mud) have a state id but no corresponding material. */
    public static FormIdentity ore(
            String name, GTMaterial material, BlockMaterialPrefix blockPrefix, String hostId, GTMaterial host) {
        Map<String, GTMaterial> roles = host.isValid() ? Map.of("host", host.resolve()) : Map.of();
        return new FormIdentity(
                new Key(name, material.resolve().getName()), material, roles, null, blockPrefix, hostId);
    }

    public static String wireName(int size, boolean insulated) {
        return String.format(Locale.ROOT, insulated ? "cableGt%02d" : "wireGt%02d", size);
    }

    public static int bareWireSize(String name) {
        if (name.length() != 8
                || !name.startsWith("wireGt")
                || !Character.isDigit(name.charAt(6))
                || !Character.isDigit(name.charAt(7))) return 0;
        int size = (name.charAt(6) - '0') * 10 + name.charAt(7) - '0';
        return size >= 1 && size <= 16 ? size : 0;
    }

    public static final Set<String> STANDARD_ORES = Set.of(
            "ore",
            "oreBlackgranite",
            "oreRedgranite",
            "oreVanillastone",
            "oreVanillagranite",
            "oreAndesite",
            "oreDiorite",
            "oreDeepslate",
            "oreBlackstone",
            "oreMoon",
            "oreMars",
            "oreSpace",
            "orePhobos",
            "oreDeimos",
            "oreVenus",
            "oreMercury",
            "oreCeres",
            "oreJupiter",
            "oreIo",
            "oreEuropa",
            "oreGanymede",
            "oreCallisto",
            "oreSaturn",
            "oreRhea",
            "oreTitan",
            "oreOberon",
            "oreIapetus",
            "oreUranus",
            "oreTitania",
            "oreNeptune",
            "oreTriton",
            "orePluto",
            "oreEris",
            "oreKepler22b",
            "oreHolystone",
            "oreLivingrock",
            "oreDeadrock",
            "oreBetweenstone",
            "orePitstone",
            "oreUmberstone",
            "oreKomatiite",
            "oreBasalt",
            "oreMarble",
            "oreLimestone",
            "oreSiltstone",
            "oreShale",
            "oreSlate",
            "oreGreenschist",
            "oreBlueschist",
            "orePinkschist",
            "oreGrayschist",
            "oreGneiss",
            "oreKimberlite",
            "oreQuartzite",
            "oreNetherrack",
            "oreEndstone",
            "oreSandstone");
    public static final Set<String> DENSE_ORES = Set.of("oreNether", "oreDense", "oreEnd");
}
