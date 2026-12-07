package gregtech.content.block.stone;

import static gregtech.api.material.GTValues.U;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Ore-host prefixes and gangue composition. */
public final class OreHostFacts {
    private OreHostFacts() {}

    public record HostProfile(String sourcePrefix, String gangueMaterial, long gangueAmount, boolean hexoriumAdjusted) {
        public HostProfile {
            Objects.requireNonNull(sourcePrefix);
            if (gangueAmount < 0) throw new IllegalArgumentException("Negative gangue amount");
            if (gangueAmount > 0) Objects.requireNonNull(gangueMaterial);
        }

        public boolean hasGangue() {
            return gangueAmount > 0;
        }
    }

    private static final Map<String, HostProfile> HOSTS = createHosts();

    public static HostProfile hostProfile(String nativeHostId) {
        return nativeHostId == null ? null : HOSTS.get(nativeHostId);
    }

    private static Map<String, HostProfile> createHosts() {
        var result = new LinkedHashMap<String, HostProfile>();
        host(result, "oreVanillastone", "Stone", false, "stone");
        host(result, "oreVanillagranite", "Granite", false, "granite", "stone_granite");
        host(result, "oreDiorite", "Diorite", false, "diorite", "stone_diorite");
        host(result, "oreAndesite", "Andesite", false, "andesite", "stone_andesite");
        host(result, "oreDeepslate", "Deepslate", true, "deepslate");
        host(result, "oreNetherrack", "Netherrack", true, "netherrack");
        host(result, "oreEndstone", "Endstone", false, "end_stone");
        host(result, "oreBlackgranite", "GraniteBlack", false, "stone_granite_black");
        host(result, "oreRedgranite", "GraniteRed", false, "stone_granite_red");
        host(result, "oreKomatiite", "Komatiite", true, "stone_komatiite");
        host(result, "oreBasalt", "Basalt", true, "stone_basalt");
        host(result, "oreMarble", "Marble", false, "stone_marble");
        host(result, "oreLimestone", "Limestone", false, "stone_limestone");
        host(result, "oreShale", "Shale", false, "stone_shale");
        host(result, "oreSlate", "Slate", false, "stone_slate");
        host(result, "oreGreenschist", "Greenschist", false, "stone_greenschist");
        host(result, "oreBlueschist", "Blueschist", false, "stone_blueschist");
        host(result, "oreLightprismarine", "Prismarine", false, "stone_prismarine_light");
        host(result, "oreDarkprismarine", "PrismarineDark", false, "stone_prismarine_dark");
        host(result, "oreKimberlite", "Kimberlite", false, "stone_kimberlite");
        host(result, "oreQuartzite", "Quartzite", false, "stone_quartzite");
        if (result.put("sandstone", new HostProfile("oreSandstone", null, 0, false)) != null)
            throw new IllegalStateException("Duplicate host sandstone");
        if (result.put("tuff", new HostProfile("oreTuff", null, 0, false)) != null)
            throw new IllegalStateException("Duplicate host tuff");
        portHost(result, "gypsum", "Gypsum");
        portHost(result, "salt", "Salt");
        return Map.copyOf(result);
    }

    private static void host(
            Map<String, HostProfile> result,
            String prefix,
            String canonicalName,
            boolean adjusted,
            String... nativeHostIds) {
        var profile = new HostProfile(prefix, canonicalName, 4 * U, adjusted);
        for (String host : nativeHostIds)
            if (result.put(host, profile) != null) throw new IllegalStateException("Duplicate host " + host);
    }

    private static void portHost(Map<String, HostProfile> result, String stone, String name) {
        String host = "stone_" + stone;
        String prefix = "portOre" + Character.toUpperCase(stone.charAt(0)) + stone.substring(1);
        if (result.put(host, new HostProfile(prefix, name, 4 * U, false)) != null)
            throw new IllegalStateException("Duplicate host " + host);
    }
}
