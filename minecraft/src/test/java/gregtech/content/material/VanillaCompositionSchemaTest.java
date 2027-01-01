package gregtech.content.material;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.lenient;

import com.google.gson.JsonParser;
import gregtech.content.data.MaterialPrefix;
import gregtech.engine.material.VanillaUnificationDefinitions;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Per-function unit tests for {@link VanillaCompositionLoader#validateRow}. */
@ExtendWith(MockitoExtension.class)
class VanillaCompositionSchemaTest {
    @Mock
    private Predicate<String> materialExists;

    @Mock
    private Function<String, MaterialPrefix> prefixLookup;

    @Mock
    private Function<String, Optional<VanillaUnificationDefinitions.Entry>> inheritedEntry;

    @BeforeEach
    void stubKnownEntries() {
        lenient().when(materialExists.test("Iron")).thenReturn(true);
        lenient().when(prefixLookup.apply("ingot")).thenReturn(MaterialPrefix.ingot);
        lenient()
                .when(inheritedEntry.apply("iron_ingot"))
                .thenReturn(Optional.of(
                        new VanillaUnificationDefinitions.Entry("iron_ingot", MaterialPrefix.ingot, "Iron", 1)));
        lenient()
                .when(inheritedEntry.apply("iron_ore"))
                .thenReturn(Optional.of(new VanillaUnificationDefinitions.Entry("iron_ore", null, "Iron", 1)));
        lenient().when(inheritedEntry.apply("missing_inherit")).thenReturn(Optional.empty());
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "unknown_material   | {\"components\":{\"NotAMaterial\":1}}                                      | unknown material",
                "invalid_amount     | {\"components\":{\"Iron\":0}}                                              | must be positive",
                "unknown_prefix     | {\"components\":{\"Iron\":1},\"prefix\":\"not_a_prefix\"}                  | unknown prefix",
                "missing_inherit    | {\"components\":{\"Iron\":1},\"inherit\":\"vanilla-unification\"}          | no vanilla-unification declaration",
                "contradictory_keys | {\"components\":{\"Iron\":1},\"prefix\":\"ingot\",\"inherit\":\"vanilla-unification\"} | mutually exclusive"
            })
    void validateRowRejectsMalformedDeclarationsWithSpecificDiagnostics(
            String item, String json, String expectedDiagnostic) {
        var errors = VanillaCompositionLoader.validateRow(
                item, JsonParser.parseString(json).getAsJsonObject(), materialExists, prefixLookup, inheritedEntry);
        assertTrue(
                errors.stream().anyMatch(error -> error.contains(expectedDiagnostic)),
                () -> item + " did not report '" + expectedDiagnostic + "': " + errors);
    }

    @Test
    void validateRowAcceptsValidPrefixAndInheritedDeclarationsIncludingNullPrefix() {
        var withoutForm = JsonParser.parseString("{\"components\":{\"Iron\":1},\"prefix\":null}")
                .getAsJsonObject();
        assertTrue(VanillaCompositionLoader.validateRow(
                        "iron_shard", withoutForm, materialExists, prefixLookup, inheritedEntry)
                .isEmpty());
        var withPrefix = JsonParser.parseString("{\"components\":{\"Iron\":1},\"prefix\":\"ingot\"}")
                .getAsJsonObject();
        var withInherit = JsonParser.parseString("{\"components\":{\"Iron\":1},\"inherit\":\"vanilla-unification\"}")
                .getAsJsonObject();

        assertTrue(VanillaCompositionLoader.validateRow(
                        "iron_ingot", withPrefix, materialExists, prefixLookup, inheritedEntry)
                .isEmpty());
        assertTrue(VanillaCompositionLoader.validateRow(
                        "iron_ingot", withInherit, materialExists, prefixLookup, inheritedEntry)
                .isEmpty());
        assertTrue(VanillaCompositionLoader.validateRow(
                        "iron_ore", withInherit, materialExists, prefixLookup, inheritedEntry)
                .isEmpty());
    }
}
