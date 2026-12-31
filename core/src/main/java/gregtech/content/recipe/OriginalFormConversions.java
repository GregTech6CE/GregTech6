/* Gregorius Techneticies / GregTech-6 Team source data, LGPL-3.0-or-later. */
package gregtech.content.recipe;

import gregtech.engine.material.FormIdentity;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Hand-transcribed from {@code Loader_Recipes_Handlers} and {@code OP}; no generator is kept.
 * Intentionally omits the 14 {@code gcd(inputCount, outputCount) > 1} integer-multiple
 * {@code AdvancedCraftingXToY} rows (see {@code docs/decisions/parity/README.md}).
 */
public final class OriginalFormConversions {
    private OriginalFormConversions() {}

    /** Historical GT6 processing prefixes, not separate identities for the host of a native ore. */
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

    public static int oreYield(String prefix) {
        return STANDARD_ORES.contains(prefix) ? 1 : DENSE_ORES.contains(prefix) ? 2 : 0;
    }

    public record Conversion(String input, int inputCount, String output, int outputCount, boolean single) {}

    public static final FormIdentity.Key UNKNOWN = new FormIdentity.Key("", "");
    public static final List<Conversion> FIXED = List.of(
            new Conversion("oreRaw", 1, "gem", 1, true),
            new Conversion("oreRaw", 1, "rawOreChunk", 3, true),
            new Conversion("crushed", 1, "crushedTiny", 9, true),
            new Conversion("crushed", 1, "gemFlawed", 1, true),
            new Conversion("crushedPurified", 1, "crushedPurifiedTiny", 9, true),
            new Conversion("crushedPurified", 1, "gemFlawed", 1, true),
            new Conversion("crushedCentrifuged", 1, "crushedCentrifugedTiny", 9, true),
            new Conversion("crushedCentrifuged", 1, "gemFlawed", 1, true),
            new Conversion("ingot", 1, "nugget", 9, true),
            new Conversion("ingot", 1, "chunkGt", 4, true),
            new Conversion("billet", 1, "nugget", 6, true),
            new Conversion("dust", 1, "dustTiny", 9, true),
            new Conversion("dust", 1, "dustSmall", 4, true),
            new Conversion("dustTiny", 1, "dustDiv72", 8, true),
            new Conversion("dustSmall", 1, "dustDiv72", 18, true),
            new Conversion("blockRaw", 1, "oreRaw", 9, true),
            new Conversion("blockDust", 1, "dust", 9, true),
            new Conversion("blockDust", 1, "dustSmall", 36, true),
            new Conversion("blockIngot", 1, "ingot", 9, true),
            new Conversion("blockIngot", 1, "chunkGt", 36, true),
            new Conversion("blockGem", 1, "gem", 9, true),
            new Conversion("blockPlate", 1, "plate", 9, true),
            new Conversion("blockPlateGem", 1, "plateGem", 9, true),
            new Conversion("rawOreChunk", 3, "oreRaw", 1, false),
            new Conversion("crushedTiny", 9, "crushed", 1, false),
            new Conversion("crushedPurifiedTiny", 9, "crushedPurified", 1, false),
            new Conversion("crushedCentrifugedTiny", 9, "crushedCentrifuged", 1, false),
            new Conversion("ingot", 2, "billet", 3, false),
            new Conversion("ingot", 9, "blockIngot", 1, false),
            new Conversion("billet", 3, "ingot", 2, false),
            new Conversion("chunkGt", 4, "ingot", 1, false),
            new Conversion("chunkGt", 8, "billet", 3, false),
            new Conversion("nugget", 6, "billet", 1, false),
            new Conversion("nugget", 9, "ingot", 1, false),
            new Conversion("dustDiv72", 8, "dustTiny", 1, false),
            new Conversion("dustTiny", 9, "dust", 1, false),
            new Conversion("dustSmall", 4, "dust", 1, false),
            new Conversion("oreRaw", 9, "blockRaw", 1, false),
            new Conversion("dust", 9, "blockDust", 1, false),
            new Conversion("gem", 9, "blockGem", 1, false),
            new Conversion("plate", 9, "blockPlate", 1, false),
            new Conversion("plateGem", 9, "blockPlateGem", 1, false),
            new Conversion("plateTiny", 5, "casingSmall", 1, false),
            new Conversion("plateTiny", 9, "casingSmall", 2, false),
            new Conversion("plateGemTiny", 5, "casingSmall", 1, false),
            new Conversion("plateGemTiny", 9, "casingSmall", 2, false));

    public static FormConversionSelector selector(Conversion conversion) {
        if (!conversion.single()) return FormConversionSelector.NONE;
        int variants = 0, offset = 0;
        for (Conversion candidate : FIXED)
            if (candidate.single() && candidate.input().equals(conversion.input())) {
                if (candidate.equals(conversion)) offset = variants;
                variants++;
            }
        return new FormConversionSelector(Math.max(1, variants), offset);
    }

    private static final Map<String, List<Conversion>> RULES_BY_OUTPUT =
            rules().stream().collect(Collectors.groupingBy(Conversion::output));

    private static List<Conversion> rules() {
        var rules = new ArrayList<>(FIXED);
        for (String prefix : STANDARD_ORES) rules.add(new Conversion(prefix, 1, "oreRaw", 1, true));
        for (String prefix : DENSE_ORES) rules.add(new Conversion(prefix, 1, "oreRaw", 2, true));
        return List.copyOf(rules);
    }

    /** Checks for a possible conversion before any ingredient candidates are resolved. */
    public static boolean canReplaceOutput(FormIdentity.Key output, int occupied) {
        if (output.material().isEmpty()) return false;
        for (var rule : RULES_BY_OUTPUT.getOrDefault(output.prefix(), List.of())) {
            if (rule.inputCount() == occupied) return true;
        }
        return false;
    }

    /** The source constructors replace plain shaped/shapeless recipes; their output count is irrelevant. */
    public static boolean replaces(
            List<FormIdentity.Key> grid,
            int width,
            int height,
            boolean shapeless,
            boolean gtOwned,
            FormIdentity.Key output) {
        if (gtOwned || output == null || output.material().isEmpty()) return false;
        var occupied = grid.stream().filter(Objects::nonNull).toList();
        if (occupied.isEmpty()) return false;
        FormIdentity.Key input = occupied.get(0);
        if (input.material().isEmpty()) return false;
        for (Conversion rule : RULES_BY_OUTPUT.getOrDefault(output.prefix(), List.of())) {
            if (occupied.size() != rule.inputCount() || !input.prefix().equals(rule.input())) continue;
            if (!shapeless && !rule.single() && rule.inputCount() != 9) {
                // Source XToY accepts the special full 3x3 input array with its upper-left 2x2 occupied.
                if (rule.inputCount() != 4
                        || width != 3
                        || height != 3
                        || grid.size() != 9
                        || grid.get(2) != null
                        || grid.get(5) != null
                        || grid.get(6) != null
                        || grid.get(7) != null
                        || grid.get(8) != null) continue;
            }
            if (!rule.single() && !output.material().equals(input.material())) continue;
            if (occupied.stream()
                    .allMatch(form -> form.prefix().equals(input.prefix())
                            && (rule.single() || form.material().equals(input.material())))) return true;
        }
        return false;
    }
}
