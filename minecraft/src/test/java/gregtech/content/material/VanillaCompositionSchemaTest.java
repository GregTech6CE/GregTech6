package gregtech.content.material;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import gregtech.api.mod.ModData;
import gregtech.engine.material.GTMaterialRegistry;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Verifies {@link VanillaCompositionLoader#validateRow} rejects malformed composition declarations. */
class VanillaCompositionSchemaTest {
    @BeforeAll
    static void initMaterials() {
        try {
            ModData.bindPresence(id -> false);
        } catch (IllegalStateException ignored) {
        }
        GTMaterialRegistry.init();
        GTMaterialRegistry.postInit();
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
    void invalidRowsAreRejectedWithSpecificDiagnostics(String item, String json, String expectedDiagnostic) {
        var errors = VanillaCompositionLoader.validateRow(
                item, JsonParser.parseString(json).getAsJsonObject());
        assertTrue(
                errors.stream().anyMatch(error -> error.contains(expectedDiagnostic)),
                () -> item + " did not report '" + expectedDiagnostic + "': " + errors);
    }
}
