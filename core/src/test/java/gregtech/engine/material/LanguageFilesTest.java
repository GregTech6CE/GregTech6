package gregtech.engine.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.material.GTMaterial;
import gregtech.content.data.FuelRecipeMapDefinitions;
import gregtech.content.data.MachineRecipeMapDefinitions;
import gregtech.content.material.MaterialTestFixture;
import gregtech.content.recipe.RecipeMapSpec;
import gregtech.engine.prefix.BlockPrefixRegistry;
import gregtech.engine.prefix.PrefixRegistry;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Automated integrity, placeholder parity, recipe-map coverage, overlay-masking, and key-hygiene
 * gate for all {@code assets/gt6ce/lang/*.json} files.
 */
class LanguageFilesTest {
    private static final Path LANG_DIR = Path.of("src/main/resources/assets/gt6ce/lang");

    /** Shipped non-English locales that must explicitly mask every {@code en_us.json} override/hosted-ore key. */
    private static final Set<String> COMPLETE_MASK_LOCALES = Set.of("ja_jp.json", "zh_cn.json");

    private static final List<String> DEAD_LEGACY_PREFIXES =
            List.of("qwertech.", "gt.multiitem.", "gt.blockore.", "gt.blockmachines.", "gt.metaitem.", "gt.item.");

    private static final Pattern FORMAT_PLACEHOLDER = Pattern.compile("%(?:%|(?:(\\d+)\\$)?(?:[0-9.]*[sdifxX]))");

    private static Map<String, Map<String, String>> allLocales;
    private static Map<String, String> enUs;
    private static Set<String> registeredMaterialIds;

    @BeforeAll
    static void loadAllLocales() throws IOException {
        MaterialTestFixture.ensureInitialized();
        registeredMaterialIds = GTMaterialRegistry.allMaterials().stream()
                .map(m -> m.getName().toLowerCase(Locale.ROOT))
                .collect(java.util.stream.Collectors.toUnmodifiableSet());

        Map<String, Map<String, String>> loaded = new TreeMap<>();
        try (Stream<Path> files = Files.list(LANG_DIR)) {
            List<Path> jsonFiles = files.filter(p -> p.getFileName().toString().endsWith(".json"))
                    .sorted()
                    .toList();
            assertFalse(jsonFiles.isEmpty(), "Expected language JSON files in " + LANG_DIR);
            for (Path file : jsonFiles) {
                String name = file.getFileName().toString();
                loaded.put(name, parseStrictJsonObject(name, Files.readString(file, StandardCharsets.UTF_8)));
            }
        }
        allLocales = Map.copyOf(loaded);
        enUs = allLocales.get("en_us.json");
        assertNotNull(enUs, "Missing baseline en_us.json");
    }

    @Test
    void allLanguageFilesAreValidJsonWithZeroDuplicateKeys() {
        assertTrue(allLocales.containsKey("en_us.json"));
        assertTrue(allLocales.containsKey("ja_jp.json"));
        assertTrue(allLocales.containsKey("zh_cn.json"));
        allLocales.forEach((file, entries) -> assertFalse(entries.isEmpty(), file + " must not be empty"));
    }

    @Test
    void allSharedKeysMatchEnUsFormatPlaceholders() {
        List<String> mismatches = new ArrayList<>();
        allLocales.forEach((file, entries) -> {
            if ("en_us.json".equals(file)) return;
            mismatches.addAll(validatePlaceholders(file, entries, enUs));
        });
        assertTrue(
                mismatches.isEmpty(),
                "Format placeholder mismatches (" + mismatches.size() + "):\n"
                        + String.join("\n", mismatches.subList(0, Math.min(20, mismatches.size()))));
    }

    @Test
    void builtInFilterPrefixesHaveLocalizedLabels() {
        List<String> prefixes = new ArrayList<>();
        for (var prefix : PrefixRegistry.all()) {
            if (!prefix.isAddon()) prefixes.add(prefix.getName());
        }
        for (var prefix : BlockPrefixRegistry.all()) {
            if (!prefix.isAddon()) prefixes.add(prefix.getName());
        }
        prefixes.add("capcellcon"); // FilterRules recognizes cells by shape rather than by a material prefix.

        allLocales.forEach((file, entries) -> {
            if (!"en_us.json".equals(file) && !COMPLETE_MASK_LOCALES.contains(file)) return;
            for (String prefix : prefixes) {
                String key = "oredict.prefix." + prefix;
                assertFalse(entries.getOrDefault(key, "").isBlank(), file + " missing " + key);
            }
        });
    }

    @Test
    void allRecipeMapSpecKeysExistInEnUs() throws IllegalAccessException {
        List<String> missing = new ArrayList<>();
        for (RecipeMapSpec spec : MachineRecipeMapDefinitions.all()) {
            if (!enUs.containsKey(spec.internalName)) {
                missing.add("MachineRecipeMapDefinitions: " + spec.internalName);
            }
        }
        for (Field field : FuelRecipeMapDefinitions.class.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) && field.getType() == RecipeMapSpec.class) {
                RecipeMapSpec spec = (RecipeMapSpec) field.get(null);
                if (spec != null && !enUs.containsKey(spec.internalName)) {
                    missing.add("FuelRecipeMapDefinitions." + field.getName() + ": " + spec.internalName);
                }
            }
        }
        assertTrue(missing.isEmpty(), "Missing RecipeMapSpec keys in en_us.json:\n" + String.join("\n", missing));
    }

    @Test
    void enUsAndNonExemptLocalesObeyKeyHygieneAndZeroRedundancy() {
        List<String> enViolations = validateEnUsHygiene(enUs, registeredMaterialIds);
        assertTrue(
                enViolations.isEmpty(),
                "en_us.json hygiene violations (" + enViolations.size() + "):\n"
                        + String.join("\n", enViolations.subList(0, Math.min(20, enViolations.size()))));

        List<String> localeViolations = new ArrayList<>();
        allLocales.forEach((file, entries) -> {
            if ("en_us.json".equals(file)) return;
            localeViolations.addAll(validateNonEnglishLocaleHygiene(file, entries, enUs, registeredMaterialIds));
        });
        assertTrue(
                localeViolations.isEmpty(),
                "Non-English locale hygiene violations (" + localeViolations.size() + "):\n"
                        + String.join("\n", localeViolations.subList(0, Math.min(20, localeViolations.size()))));
    }

    @Test
    void shippedNonEnglishLocalesHaveNonBlankValuesForNonBlankEnUs() {
        List<String> blanks = new ArrayList<>();
        for (String file : COMPLETE_MASK_LOCALES) {
            Map<String, String> entries = allLocales.get(file);
            assertNotNull(entries, "Missing shipped locale: " + file);
            blanks.addAll(validateNonBlankTranslations(file, entries, enUs));
        }
        assertTrue(
                blanks.isEmpty(),
                "Blank translations for non-blank en_us keys (" + blanks.size() + "):\n"
                        + String.join("\n", blanks.subList(0, Math.min(20, blanks.size()))));
    }

    @Test
    void shippedNonEnglishLocalesMaskAllEnUsOverridesAndHostedTemplates() {
        List<String> leaks = new ArrayList<>();
        for (String file : COMPLETE_MASK_LOCALES) {
            Map<String, String> entries = allLocales.get(file);
            assertNotNull(entries, "Missing shipped locale: " + file);
            leaks.addAll(validateEnUsOverlayMasking(file, entries, enUs));
        }
        assertTrue(
                leaks.isEmpty(),
                "Unmasked en_us overrides that would leak English in-game (" + leaks.size() + "):\n"
                        + String.join("\n", leaks.subList(0, Math.min(20, leaks.size()))));
    }

    @Test
    void hygieneGuardsRejectBadKeysAndAllowLaggingLocalesAndRequiredMasks() {
        // Duplicate JSON keys are rejected.
        assertThrows(
                IllegalArgumentException.class, () -> parseStrictJsonObject("dup.json", "{\"a\":\"1\",\"a\":\"2\"}"));

        // Placeholder parity allows positional reordering and valid {1,2} subsets on block.gt6ce.ore_hosted.*.
        assertEquals(extractPlaceholders("%s %s"), extractPlaceholders("%2$s %1$s"));
        assertFalse(extractPlaceholders("%1$s %2$s").equals(extractPlaceholders("%s")));
        assertTrue(validatePlaceholders(
                        "ja_jp.json",
                        Map.of("block.gt6ce.ore_hosted.netherrack", "%1$sの%2$s"),
                        Map.of("block.gt6ce.ore_hosted.netherrack", "Nether %2$s"))
                .isEmpty());
        assertFalse(validatePlaceholders(
                        "bad_host.json",
                        Map.of("block.gt6ce.ore_hosted.netherrack", "%1$s %3$s"),
                        Map.of("block.gt6ce.ore_hosted.netherrack", "Nether %2$s"))
                .isEmpty());

        // Lagging non-English locale (subset of en_us.json) passes hygiene with zero violations.
        Map<String, String> minimalLagging = Map.of(
                "block.gt6ce.ore", "%s руда",
                "block.gt6ce.ore_hosted", "%2$s (%1$s)",
                "block.gt6ce.ore_hosted.sand", "%2$s в песке",
                "material.gt6ce.talc.ore", "Мыльный камень");
        assertTrue(validateNonEnglishLocaleHygiene("ru_ru.json", minimalLagging, enUs, registeredMaterialIds)
                .isEmpty());

        // An oredict.* entry that masks an existing en_us.json override is allowed even if equal to template output.
        Map<String, String> maskedLocale = Map.of(
                "item.gt6ce.stick", "%sの棒",
                "item.gt6ce.stick.wood", "%sの棒",
                "material.gt6ce.woodtreated", "防腐木材",
                "oredict.stickWoodTreated", "防腐木材の棒");
        assertTrue(validateNonEnglishLocaleHygiene("ja_jp.json", maskedLocale, enUs, registeredMaterialIds)
                .isEmpty());

        // Blank translation for a non-blank en_us value is caught; blank-for-blank is allowed.
        List<String> blankViolations = validateNonBlankTranslations(
                "incomplete.json",
                Map.of("item.gt6ce.a", "", "item.gt6ce.b", "   ", "item.gt6ce.c", "", "item.gt6ce.d", "正常"),
                Map.of(
                        "item.gt6ce.a",
                        "NonEmpty",
                        "item.gt6ce.b",
                        "AlsoNonEmpty",
                        "item.gt6ce.c",
                        "",
                        "item.gt6ce.d",
                        "Ok"));
        assertEquals(2, blankViolations.size());
        assertTrue(blankViolations.stream().anyMatch(e -> e.contains("item.gt6ce.a")));
        assertTrue(blankViolations.stream().anyMatch(e -> e.contains("item.gt6ce.b")));

        // Missing en_us override mask is caught by validateEnUsOverlayMasking.
        List<String> maskLeaks = validateEnUsOverlayMasking(
                "incomplete.json",
                Map.of("oredict.dustWheat", "面粉"),
                Map.of(
                        "oredict.dustWheat", "Flour",
                        "oredict.oreBone", "Fossil",
                        "block.gt6ce.ore_hosted.netherrack", "Nether %2$s"));
        assertTrue(maskLeaks.stream().anyMatch(e -> e.contains("oredict.oreBone")));
        assertTrue(maskLeaks.stream().anyMatch(e -> e.contains("block.gt6ce.ore_hosted.netherrack")));

        // Bad keys are rejected: dead prefix, invalid slot, invalid host, hosted-ore expansion, unmasked redundant
        // oredict.
        Map<String, String> bad = new LinkedHashMap<>();
        bad.put("item.gt6ce.dust", "%s Dust");
        bad.put("item.gt6ce.dust.wood", "%s Pulp");
        bad.put("material.gt6ce.oak", "Oak");
        bad.put("qwertech.fake.key", "Dead prefix");
        bad.put("gt.multiitem.01.name", "Dead GT multiitem");
        bad.put("material.gt6ce.iron.ingot", "Disallowed slot");
        bad.put("block.gt6ce.ore_hosted.moon", "Invalid host");
        bad.put("oredict.oreBasaltIron", "Hosted ore expansion");
        bad.put("oredict.dustOak", "Oak Pulp"); // Not in en_us.json and identical to template output -> redundant!

        List<String> errors = validateNonEnglishLocaleHygiene("bad.json", bad, enUs, registeredMaterialIds);
        assertTrue(errors.stream().anyMatch(e -> e.contains("qwertech.fake.key")), () -> errors.toString());
        assertTrue(errors.stream().anyMatch(e -> e.contains("gt.multiitem.01.name")), () -> errors.toString());
        assertTrue(errors.stream().anyMatch(e -> e.contains("material.gt6ce.iron.ingot")), () -> errors.toString());
        assertTrue(errors.stream().anyMatch(e -> e.contains("block.gt6ce.ore_hosted.moon")), () -> errors.toString());
        assertTrue(errors.stream().anyMatch(e -> e.contains("oredict.oreBasaltIron")), () -> errors.toString());
        assertTrue(errors.stream().anyMatch(e -> e.contains("oredict.dustOak")), () -> errors.toString());
    }

    static List<String> validatePlaceholders(String file, Map<String, String> entries, Map<String, String> baseline) {
        List<String> mismatches = new ArrayList<>();
        entries.forEach((key, value) -> {
            String english = baseline.get(key);
            if (english == null) return;
            Map<Integer, Character> actual = extractPlaceholders(value);
            if (key.startsWith("block.gt6ce.ore_hosted.")) {
                // Hosted-ore templates always receive 2 string args (%1$s host, %2$s baseOre);
                // locales may use any subset of {1, 2} (e.g. "Nether %2$s" vs "%1$sの%2$s" vs "%2$s矿沙").
                for (var entry : actual.entrySet()) {
                    int idx = entry.getKey();
                    char conv = entry.getValue();
                    if ((idx != 1 && idx != 2) || conv != 's') {
                        mismatches.add(file + " -> " + key + ": invalid hosted-ore placeholder " + actual + " (" + value
                                + ")");
                        break;
                    }
                }
                return;
            }
            Map<Integer, Character> expected = extractPlaceholders(english);
            if (!expected.equals(actual)) {
                mismatches.add(file + " -> " + key + ": expected " + expected + " (" + english + "), got " + actual
                        + " (" + value + ")");
            }
        });
        return mismatches;
    }

    static List<String> validateNonBlankTranslations(
            String file, Map<String, String> entries, Map<String, String> baseline) {
        List<String> blanks = new ArrayList<>();
        entries.forEach((key, value) -> {
            String english = baseline.get(key);
            if (english != null && !english.isBlank() && value.isBlank()) {
                blanks.add(file + " has blank value for non-blank en_us key: " + key + " (= \"" + english + "\")");
            }
        });
        return blanks;
    }

    static List<String> validateEnUsOverlayMasking(
            String file, Map<String, String> entries, Map<String, String> baseline) {
        List<String> leaks = new ArrayList<>();
        baseline.forEach((key, value) -> {
            boolean isOredictOverride = key.startsWith("oredict.") && !key.startsWith("oredict.prefix.");
            boolean isHostedOverride = key.startsWith("block.gt6ce.ore_hosted.");
            if ((isOredictOverride || isHostedOverride) && !entries.containsKey(key)) {
                leaks.add(file + " missing overlay mask for en_us key: " + key + " (= \"" + value + "\")");
            }
        });
        return leaks;
    }

    static Map<String, String> parseStrictJsonObject(String sourceName, String content) {
        return new StrictFlatJsonParser(sourceName, content).parseObject();
    }

    /** Strict RFC 8259 flat string-map JSON parser that rejects duplicate keys, trailing commas, and non-strings. */
    private static final class StrictFlatJsonParser {
        private final String source;
        private final String input;
        private final int length;
        private int pos;

        StrictFlatJsonParser(String source, String input) {
            this.source = source;
            this.input = input;
            this.length = input.length();
            // Skip optional UTF-8 BOM
            if (this.length > 0 && input.charAt(0) == '\uFEFF') this.pos = 1;
        }

        Map<String, String> parseObject() {
            Map<String, String> result = new LinkedHashMap<>();
            skipWhitespace();
            expect('{');
            skipWhitespace();
            if (peek() == '}') {
                pos++;
                skipWhitespace();
                if (pos != length) throw error("Unexpected trailing content");
                return Map.copyOf(result);
            }
            while (true) {
                skipWhitespace();
                String key = parseString();
                skipWhitespace();
                expect(':');
                skipWhitespace();
                String value = parseString();
                if (result.put(key, value) != null) {
                    throw new IllegalArgumentException("Duplicate JSON key in " + source + ": " + key);
                }
                skipWhitespace();
                char next = peek();
                if (next == ',') {
                    pos++;
                } else if (next == '}') {
                    pos++;
                    break;
                } else {
                    throw error("Expected ',' or '}'");
                }
            }
            skipWhitespace();
            if (pos != length) throw error("Unexpected trailing content");
            return Map.copyOf(result);
        }

        private String parseString() {
            expect('"');
            StringBuilder out = new StringBuilder();
            while (pos < length) {
                char c = input.charAt(pos++);
                if (c == '"') return out.toString();
                if (c < 0x20) throw error("Unescaped control character in string");
                if (c == '\\') {
                    if (pos >= length) throw error("Unterminated escape sequence");
                    char esc = input.charAt(pos++);
                    switch (esc) {
                        case '"', '\\', '/' -> out.append(esc);
                        case 'b' -> out.append('\b');
                        case 'f' -> out.append('\f');
                        case 'n' -> out.append('\n');
                        case 'r' -> out.append('\r');
                        case 't' -> out.append('\t');
                        case 'u' -> {
                            if (pos + 4 > length) throw error("Incomplete \\u escape");
                            String hex = input.substring(pos, pos + 4);
                            pos += 4;
                            try {
                                out.append((char) Integer.parseInt(hex, 16));
                            } catch (NumberFormatException e) {
                                throw error("Invalid \\u escape: " + hex);
                            }
                        }
                        default -> throw error("Invalid escape sequence: \\" + esc);
                    }
                } else {
                    out.append(c);
                }
            }
            throw error("Unterminated string literal");
        }

        private void skipWhitespace() {
            while (pos < length) {
                char c = input.charAt(pos);
                if (c == ' ' || c == '\t' || c == '\r' || c == '\n') pos++;
                else break;
            }
        }

        private char peek() {
            if (pos >= length) throw error("Unexpected end of JSON");
            return input.charAt(pos);
        }

        private void expect(char expected) {
            if (pos >= length || input.charAt(pos) != expected) {
                throw error("Expected '" + expected + "'");
            }
            pos++;
        }

        private IllegalArgumentException error(String message) {
            return new IllegalArgumentException(source + " at offset " + pos + ": " + message);
        }
    }

    static Map<Integer, Character> extractPlaceholders(String text) {
        Map<Integer, Character> slots = new TreeMap<>();
        Matcher matcher = FORMAT_PLACEHOLDER.matcher(text);
        int sequential = 0;
        while (matcher.find()) {
            String token = matcher.group(0);
            if ("%%".equals(token)) continue;
            String explicit = matcher.group(1);
            int index = explicit != null ? Integer.parseInt(explicit) : ++sequential;
            slots.put(index, token.charAt(token.length() - 1));
        }
        return slots;
    }

    static List<String> validateEnUsHygiene(Map<String, String> en, Set<String> materialIds) {
        List<String> violations = new ArrayList<>();
        Map<String, String> scratch = new HashMap<>(en);
        en.forEach((key, value) -> {
            for (String dead : DEAD_LEGACY_PREFIXES) {
                if (key.startsWith(dead)) {
                    violations.add("en_us.json dead legacy prefix: " + key);
                    return;
                }
            }
            if (key.startsWith("oredict.") && !key.startsWith("oredict.prefix.")) {
                validateOredictEntry("en_us.json", key, value, scratch, null, violations);
                return;
            }
            if (key.startsWith("material.gt6ce.")) {
                String suffix = key.substring("material.gt6ce.".length());
                int dot = suffix.indexOf('.');
                if (dot >= 0) {
                    String matId = suffix.substring(0, dot);
                    String slot = suffix.substring(dot + 1);
                    if (!MaterialNameResolver.ALLOWED_SLOTS.contains(slot) || !materialIds.contains(matId)) {
                        violations.add("en_us.json invalid material slot key: " + key);
                    }
                }
            }
            if (key.startsWith("block.gt6ce.ore_hosted.")) {
                String hostId = key.substring("block.gt6ce.ore_hosted.".length());
                if (!MaterialNameResolver.isValidHostId(hostId)) {
                    violations.add("en_us.json invalid ore_hosted host id: " + key);
                }
            }
        });
        return violations;
    }

    static List<String> validateNonEnglishLocaleHygiene(
            String fileName, Map<String, String> entries, Map<String, String> baseline, Set<String> materialIds) {
        List<String> violations = new ArrayList<>();
        Map<String, String> scratch = new HashMap<>(baseline);
        scratch.putAll(entries);

        entries.forEach((key, value) -> {
            for (String dead : DEAD_LEGACY_PREFIXES) {
                if (key.startsWith(dead)) {
                    violations.add(fileName + " dead legacy prefix: " + key);
                    return;
                }
            }
            if (key.startsWith("oredict.") && !key.startsWith("oredict.prefix.")) {
                validateOredictEntry(fileName, key, value, scratch, baseline, violations);
                return;
            }
            if (baseline.containsKey(key)) return;

            if (key.startsWith("material.gt6ce.")) {
                String suffix = key.substring("material.gt6ce.".length());
                int dot = suffix.indexOf('.');
                if (dot > 0) {
                    String matId = suffix.substring(0, dot);
                    String slot = suffix.substring(dot + 1);
                    if (MaterialNameResolver.ALLOWED_SLOTS.contains(slot) && materialIds.contains(matId)) {
                        return;
                    }
                }
                violations.add(fileName + " disallowed non-en_us material key: " + key);
                return;
            }

            if (key.startsWith("block.gt6ce.ore_hosted.")) {
                String hostId = key.substring("block.gt6ce.ore_hosted.".length());
                if (!MaterialNameResolver.isValidHostId(hostId)) {
                    violations.add(fileName + " invalid ore_hosted host id: " + key);
                }
                return;
            }

            violations.add(fileName + " unrecognized non-en_us key: " + key);
        });
        return violations;
    }

    private static void validateOredictEntry(
            String fileName,
            String key,
            String value,
            Map<String, String> scratch,
            Map<String, String> baseline,
            List<String> violations) {
        var parsed = MaterialNameResolver.parseOredictKey(key, LanguageFilesTest::lookupMaterial);
        if (parsed == null) {
            violations.add(fileName + " dead or unparseable oredict key: " + key);
            return;
        }
        if (MaterialNameResolver.hostSpec(parsed.sourcePrefix()) != null) {
            violations.add(fileName + " forbidden hosted-ore oredict expansion: " + key);
            return;
        }
        // In non-English locales, an oredict.* entry that masks an en_us.json override is required to prevent
        // vanilla Minecraft's {**en_us, **locale} base-layer overlay from leaking English in-game.
        if (baseline != null && baseline.containsKey(key)) {
            return;
        }
        String removed = scratch.remove(key);
        try {
            String resolved = new MaterialNameResolver(scratch, LanguageFilesTest::lookupMaterial)
                    .resolve(parsed.sourcePrefix(), parsed.material());
            if (value.equals(resolved)) {
                violations.add(fileName + " redundant oredict key identical to template output: " + key + " = \""
                        + value + "\"");
            }
        } finally {
            if (removed != null) scratch.put(key, removed);
        }
    }

    private static GTMaterial lookupMaterial(String materialName) {
        if ("Empty".equals(materialName)) return gregtech.api.material.MaterialSentinels.EMPTY;
        GTMaterial mat = GTMaterialRegistry.get(materialName);
        return mat != null && mat.isValid() ? mat : null;
    }
}
