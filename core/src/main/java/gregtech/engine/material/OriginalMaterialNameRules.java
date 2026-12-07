/**
 * Copyright (c) 2025 GregTech-6 Team
 *
 * This file is part of GregTech.
 *
 * GregTech is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * GregTech is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with GregTech. If not, see <http://www.gnu.org/licenses/>.
 */
package gregtech.engine.material;

import gregtech.api.material.*;
import gregtech.engine.prefix.PrefixRegistry;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** Original GT6 material naming rules; material-specific rows live in {@code data/gt6ce/material_name_rules.tsv}. */
public final class OriginalMaterialNameRules {
    private OriginalMaterialNameRules() {}

    /** Bismuth (Z = 83) is the heaviest stable/quasi-stable periodic-table element in GT6's Native-ore rule. */
    private static final long MAX_STABLE_ATOMIC_NUMBER = 83;

    private static final boolean APRIL = aprilFools(LocalDate.now());
    private static final String RULES_RESOURCE = "/data/gt6ce/material_name_rules.tsv";
    private static final Map<String, List<Rule>> RULES = loadRules();

    public static boolean aprilFools(LocalDate day) {
        return day.getMonthValue() == 4 && day.getDayOfMonth() <= 2;
    }

    public static String name(String prefix, GTMaterial material, Function<GTMaterial, String> displayName) {
        return name(prefix, material, displayName, APRIL);
    }

    /** Null means a port-only or unregistered prefix with no source naming rule. */
    public static String name(
            String prefixName, GTMaterial input, Function<GTMaterial, String> displayName, boolean aprilFools) {
        Prefix prefix = PREFIXES.get(PrefixRegistry.sourceName(prefixName));
        if (prefix == null) return null;
        GTMaterial material = input.resolve();
        String local = displayName.apply(material);

        String delegated = switch (prefix.name()) {
            case "blockRaw" -> "ore";
            case "blockGem" -> "gem";
            case "blockDust" -> "dust";
            case "blockIngot" -> "ingot";
            case "blockPlate" -> "plate";
            case "blockPlateGem" -> "plateGem";
            default -> null;
        };
        if (delegated != null) return prefix.before() + name(delegated, material, displayName, aprilFools);

        if ((material == MaterialSentinels.EMPTY || material.has(MaterialProperty.PARTICLE)) && prefix.has("ORE")) {
            return aprilFools ? "Schrödingers Ore" : "Unidentified Ore";
        }

        if (aprilFools && prefix.name().startsWith("bulletGt")) {
            return material == MaterialSentinels.EMPTY
                    ? prefix.before() + "Bolt Shaft"
                    : prefix.before() + local + " Bolt";
        }

        if (material == MaterialSentinels.EMPTY) {
            String emptyName = switch (prefix.name()) {
                case "arrowGtWood" -> "Headless Wood Arrow";
                case "arrowGtPlastic" -> "Headless Plastic Arrow";
                case "bulletGtSmall" -> "Small Bullet Casing";
                case "bulletGtMedium" -> "Medium Bullet Casing";
                case "bulletGtLarge" -> "Large Bullet Casing";
                default -> prefix.has("ORE_PROCESSING_BASED") ? "Processed Unidentified Ore" : null;
            };
            if (emptyName != null) return emptyName;
        }

        List<Rule> rules = RULES.get(material.getName());
        if (rules != null) {
            for (Rule rule : rules) if (rule.matches(prefix)) return rule.render(prefix, local, displayName);
        }

        if (material.has(MaterialProperty.WOOD)) {
            if (prefix.name().equals("rockGt")) return local;
            if (prefix.name().equals("scrapGt")) return local + " Splinters";
            if (prefix.name().startsWith("bolt")) return "Short " + local + " Stick";
            if (prefix.name().startsWith("stick")) return prefix.before() + local + " Stick";
            if (prefix.has("DUST_BASED")) return prefix.before() + local + " Pulp";
            if (prefix.name().equals("nugget")) return prefix.before() + local + " Chip";
            if (prefix.name().startsWith("plate")) return prefix.before() + local + " Plank";
        }
        if (material.has(MaterialProperty.STONE)) {
            if (prefix.name().equals("rockGt"))
                return local.endsWith("rock") ? local.substring(0, local.length() - 4) + " Rock" : local + " Rock";
            if (prefix.name().equals("scrapGt")) return local + " Pebbles";
        }
        if (isNativeElementMetal(material) && (prefix.has("ORE") || prefix.has("ORE_PROCESSING_BASED"))) {
            return prefix.before() + "Native " + local + prefix.after();
        }

        return prefix.before() + local + prefix.after();
    }

    /**
     * GT6 names ores and ore-processing forms of solid, smithable, non-radioactive elemental metals
     * (atomic number 1..83, excluding isotopes) as {@code Native <Metal> ...} when the ore crushes
     * directly to the element rather than a distinct mineral.
     */
    private static boolean isNativeElementMetal(GTMaterial material) {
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

    private static boolean isIsotope(GTMaterial material) {
        String name = material.getName();
        return name != null && !name.isEmpty() && Character.isDigit(name.charAt(name.length() - 1));
    }

    static Set<String> registeredPrefixes() {
        return PREFIXES.keySet();
    }

    private interface PrefixMatch {
        boolean test(Prefix prefix);
    }

    private record Rule(PrefixMatch match, String template) {
        boolean matches(Prefix prefix) {
            return match.test(prefix);
        }

        String render(Prefix prefix, String local, Function<GTMaterial, String> displayName) {
            String value = template.replace("{before}", prefix.before())
                    .replace("{after}", prefix.after())
                    .replace("{local}", local);
            int start = value.indexOf("{display:");
            while (start >= 0) {
                int end = value.indexOf('}', start);
                if (end < 0) throw new IllegalStateException("Unclosed display placeholder in " + template);
                value = value.substring(0, start)
                        + displayName.apply(GTMaterialRegistry.get(value.substring(start + 9, end)))
                        + value.substring(end + 1);
                start = value.indexOf("{display:", start);
            }
            return value;
        }
    }

    private static Map<String, List<Rule>> loadRules() {
        try (var stream = OriginalMaterialNameRules.class.getResourceAsStream(RULES_RESOURCE)) {
            if (stream == null) throw new IllegalStateException("Missing classpath resource " + RULES_RESOURCE);
            return parseRules(new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8)));
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + RULES_RESOURCE, e);
        }
    }

    private static Map<String, List<Rule>> parseRules(BufferedReader reader) throws IOException {
        Map<String, List<Rule>> rules = new LinkedHashMap<>();
        String line;
        int number = 0;
        while ((line = reader.readLine()) != null) {
            number++;
            String trimmed = line.strip();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue;
            String[] columns = line.split("\t", -1);
            if (columns.length != 3)
                throw new IllegalStateException("Expected 3 columns on line " + number + " of " + RULES_RESOURCE);
            String names = columns[0].strip();
            String condition = columns[1].strip();
            String template = columns[2].strip();
            if (names.isEmpty() || condition.isEmpty() || template.isEmpty())
                throw new IllegalStateException("Empty column on line " + number + " of " + RULES_RESOURCE);
            Rule rule = new Rule(prefixMatch(condition, number), template);
            for (String name : names.split(",")) {
                String key = GTMaterial.sanitize(name.strip());
                if (key.isEmpty())
                    throw new IllegalStateException("Empty material name on line " + number + " of " + RULES_RESOURCE);
                rules.computeIfAbsent(key, ignored -> new ArrayList<>()).add(rule);
            }
        }
        rules.replaceAll((ignored, value) -> List.copyOf(value));
        return Map.copyOf(rules);
    }

    private static PrefixMatch prefixMatch(String condition, int line) {
        if (condition.equals("*")) return prefix -> true;
        if (condition.startsWith("=") && condition.length() > 1) {
            String exact = condition.substring(1);
            return prefix -> prefix.name().equals(exact);
        }
        if (condition.startsWith("#") && condition.length() > 1) {
            String[] tags = condition.substring(1).split("\\|");
            return prefix -> {
                for (String tag : tags) if (prefix.has(tag.strip())) return true;
                return false;
            };
        }
        if (condition.endsWith("*") && condition.length() > 1) {
            String start = condition.substring(0, condition.length() - 1);
            return prefix -> prefix.name().startsWith(start);
        }
        throw new IllegalStateException(
                "Bad prefix condition '" + condition + "' on line " + line + " of " + RULES_RESOURCE);
    }

    private record Prefix(String name, String before, String after, String tag) {
        boolean has(String expected) {
            return !tag.isEmpty() && tag.equals(expected);
        }
    }

    private static Map.Entry<String, Prefix> plain(String name, String before, String after) {
        return Map.entry(name, new Prefix(name, before, after, ""));
    }

    private static Map.Entry<String, Prefix> dust(String name, String before, String after) {
        return Map.entry(name, new Prefix(name, before, after, "DUST_BASED"));
    }

    private static Map.Entry<String, Prefix> ore(String name, String before) {
        return Map.entry(name, new Prefix(name, before, " Ore", "ORE"));
    }

    private static Map.Entry<String, Prefix> oreProc(String name, String before, String after) {
        return Map.entry(name, new Prefix(name, before, after, "ORE_PROCESSING_BASED"));
    }

    /** Active GT6CE prefixes only: 97 generated item forms, 13 block forms, and 29 ore-host forms. */
    private static final Map<String, Prefix> PREFIXES = Map.ofEntries(
            // --- generated item forms (MaterialItemDefinitions.candidatePrefixes, excluding unit) ---
            dust("dust", "", " Dust"),
            dust("dustSmall", "Small Pile of ", " Dust"),
            dust("dustTiny", "Tiny Pile of ", " Dust"),
            dust("dustDiv72", "1/72nd of a Pile of ", " Dust"),
            oreProc("crushed", "Crushed ", " Ore"),
            oreProc("crushedTiny", "Tiny Crushed ", " Ore"),
            oreProc("crushedPurified", "Purified ", " Ore"),
            oreProc("crushedPurifiedTiny", "Tiny Purified ", " Ore"),
            oreProc("crushedCentrifuged", "Refined ", " Ore"),
            oreProc("crushedCentrifugedTiny", "Tiny Refined ", " Ore"),
            oreProc("rockGt", "", " bearing Rock"),
            plain("gemChipped", "Chipped ", ""),
            plain("gemFlawed", "Flawed ", ""),
            plain("gem", "", ""),
            plain("gemFlawless", "Flawless ", ""),
            plain("gemExquisite", "Exquisite ", ""),
            plain("gemLegendary", "Legendary ", ""),
            plain("bouleGt", "", " Boule"),
            plain("nugget", "", " Nugget"),
            plain("chunkGt", "", " Chunk"),
            plain("billet", "", " Billet"),
            plain("ingot", "", " Ingot"),
            plain("ingotDouble", "Double ", " Ingot"),
            plain("ingotTriple", "Triple ", " Ingot"),
            plain("ingotQuadruple", "Quadruple ", " Ingot"),
            plain("ingotQuintuple", "Quintuple ", " Ingot"),
            plain("plateGemTiny", "Tiny Crystalline ", " Plate"),
            plain("plateGem", "Crystalline ", " Plate"),
            plain("plateTiny", "Tiny ", " Plate"),
            plain("plate", "", " Plate"),
            plain("plateDouble", "Double ", " Plate"),
            plain("plateTriple", "Triple ", " Plate"),
            plain("plateQuadruple", "Quadruple ", " Plate"),
            plain("plateQuintuple", "Quintuple ", " Plate"),
            plain("plateDense", "Dense ", " Plate"),
            plain("plateCurved", "Curved ", " Plate"),
            plain("foil", "", " Foil"),
            plain("scrapGt", "", " Scrap"),
            ore("oreRaw", "Raw "),
            plain("stick", "", " Rod"),
            plain("stickLong", "Long ", " Rod"),
            plain("bolt", "", " Bolt"),
            plain("screw", "", " Screw"),
            plain("gearGt", "", " Gear"),
            plain("gearGtSmall", "Small ", " Gear"),
            plain("ring", "", " Ring"),
            plain("chain", "", " Chain"),
            plain("spring", "", " Spring"),
            plain("springSmall", "Small ", " Spring"),
            plain("rotor", "", " Rotor"),
            plain("lens", "", " Lens"),
            plain("round", "", " Round"),
            plain("casingSmall", "", " Item Casing"),
            plain("wireFine", "Fine ", " Wire"),
            plain("minecartWheels", "", " Cart Wheels"),
            plain("railGt", "", " Rail"),
            plain("toolHeadSword", "", " Sword Blade"),
            plain("toolHeadRawSword", "Raw ", " Sword Blade"),
            plain("toolHeadPickaxe", "", " Pickaxe Head"),
            plain("toolHeadRawPickaxe", "Raw ", " Pickaxe Head"),
            plain("toolHeadPickaxeGem", "", " tipped Pickaxe Head"),
            plain("toolHeadConstructionPickaxe", "", " Construction Pickaxe Head"),
            plain("toolHeadBuilderwand", "", " Builder's Wand Cap"),
            plain("toolHeadShovel", "", " Shovel Head"),
            plain("toolHeadRawShovel", "Raw ", " Shovel Head"),
            plain("toolHeadSpade", "", " Spade Head"),
            plain("toolHeadRawSpade", "Raw ", " Spade Head"),
            plain("toolHeadAxe", "", " Axe Head"),
            plain("toolHeadRawAxe", "Raw ", " Axe Head"),
            plain("toolHeadAxeDouble", "", " Double Axe Head"),
            plain("toolHeadRawAxeDouble", "Raw ", " Double Axe Head"),
            plain("toolHeadHoe", "", " Hoe Head"),
            plain("toolHeadRawHoe", "Raw ", " Hoe Head"),
            plain("toolHeadHammer", "", " Hammer Head"),
            plain("toolHeadFile", "", " File Head"),
            plain("toolHeadChisel", "", " Chisel Head"),
            plain("toolHeadRawChisel", "Raw ", " Chisel Head"),
            plain("toolHeadSaw", "", " Saw Blade"),
            plain("toolHeadRawSaw", "Raw ", " Saw Blade"),
            plain("toolHeadDrill", "", " Drill Tip"),
            plain("toolHeadChainsaw", "", " Chainsaw Tip"),
            plain("toolHeadWrench", "", " Wrench Tip"),
            plain("toolHeadScrewdriver", "", " Screwdriver Tip"),
            plain("toolHeadUniversalSpade", "", " Universal Spade Head"),
            plain("toolHeadRawUniversalSpade", "Raw ", " Universal Spade Head"),
            plain("toolHeadSense", "", " Sense Blade"),
            plain("toolHeadRawSense", "Raw ", " Sense Blade"),
            plain("toolHeadPlow", "", " Plow Head"),
            plain("toolHeadRawPlow", "Raw ", " Plow Head"),
            plain("toolHeadBuzzSaw", "", " Buzzsaw Blade"),
            plain("toolHeadArrow", "", " Arrow Head"),
            plain("toolHeadRawArrow", "Raw ", " Arrow Head"),
            plain("arrowGtWood", "", " Arrow"),
            plain("arrowGtPlastic", "Light ", " Arrow"),
            plain("bulletGtSmall", "Small ", " Bullet"),
            plain("bulletGtMedium", "Medium ", " Bullet"),
            plain("bulletGtLarge", "Large ", " Bullet"),
            // --- built-in block forms (BlockPrefixRegistry) ---
            plain("casingMachine", "", " Machine Casing"),
            plain("casingMachineDouble", "Robust ", " Machine Casing"),
            plain("casingMachineQuadruple", "Reinforced ", " Machine Casing"),
            plain("casingMachineDense", "Dense ", " Machine Casing"),
            ore("blockRaw", "Block of "),
            plain("blockGem", "Block of ", ""),
            dust("blockDust", "Block of ", " Dust"),
            plain("blockIngot", "Block of ", " Ingots"),
            plain("blockPlate", "Block of ", " Plates"),
            plain("blockPlateGem", "Block of ", " Gem Plates"),
            plain("blockSolid", "Block of solid ", ""),
            ore("ore", ""),
            ore("oreSmall", "Small "),
            // --- ore-host forms (OreHostStone) ---
            ore("oreAndesite", "Andesite "),
            ore("oreBasalt", "Basalt "),
            ore("oreBedrock", "Bedrock "),
            ore("oreBlackgranite", "Granite "),
            ore("oreBlueschist", "Schist "),
            ore("oreDarkprismarine", "Prismarine "),
            ore("oreDeepslate", "Deepslate "),
            ore("oreDiorite", "Diorite "),
            ore("oreEndstone", "End "),
            ore("oreGravel", "Gravel "),
            ore("oreGreenschist", "Schist "),
            ore("oreGypsum", "Gypsum "),
            ore("oreKimberlite", "Kimberlite "),
            ore("oreKomatiite", "Komatiite "),
            ore("oreLightprismarine", "Prismarine "),
            ore("oreLimestone", "Limestone "),
            ore("oreMarble", "Marble "),
            ore("oreMud", "Mud "),
            ore("oreNetherrack", "Nether "),
            ore("oreQuartzite", "Quartzite "),
            ore("oreRedSand", "Red Sand "),
            ore("oreRedgranite", "Granite "),
            ore("oreSalt", "Salt "),
            ore("oreSand", "Sand "),
            ore("oreSandstone", "Sandstone "),
            ore("oreShale", "Shale "),
            ore("oreSlate", "Slate "),
            ore("oreTuff", "Tuff "),
            ore("oreVanillagranite", "Granite "));
}
