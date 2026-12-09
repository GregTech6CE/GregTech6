package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.material.GTMaterial;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.MaterialTestFixture;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.List;
import org.junit.jupiter.api.Test;

class SourceOreMagneticRulesTest {
    @Test
    void bedrockBlockDustRowMatchesOriginalWithoutRetiredAtlarus() {
        SourceOreMagneticRules.BlockRow bedrock = SourceOreMagneticRules.blockRows().stream()
                .filter(row -> "Bedrock".equals(row.input()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing Bedrock blockDust magnetic separator row"));

        assertEquals(1, bedrock.inputCount());
        assertEquals(64, bedrock.power());
        assertEquals(1296, bedrock.ticks());
        assertTrue(bedrock.optimize());
        assertEquals(
                List.of(
                        new SourceOreMagneticRules.Output("Deepslate", MaterialPrefix.dust, 9),
                        new SourceOreMagneticRules.Output("Adamantine", MaterialPrefix.dustTiny, 9),
                        new SourceOreMagneticRules.Output("RareEarth", MaterialPrefix.dustTiny, 18),
                        new SourceOreMagneticRules.Output("Neodymium", MaterialPrefix.dustTiny, 27),
                        new SourceOreMagneticRules.Output("VanadiumPentoxide", MaterialPrefix.dustTiny, 27)),
                bedrock.outputs());
        assertEquals(List.of(7000L, 3000L, 3000L, 3000L, 3000L), bedrock.chances());
        assertFalse(bedrock.outputs().stream()
                .anyMatch(out -> "Atlarus".equals(out.material()) || "Atl".equals(out.material())));
    }

    @Test
    void genericEligibilityStillExcludesBedrock() {
        assertFalse(SourceOreMagneticRules.eligible(true, false, true, true, true, true));
        assertTrue(SourceOreMagneticRules.eligible(true, false, false, true, true, true));
    }

    @Test
    void allBlockRowsReferenceRegisteredMaterialsWithValidForms() {
        MaterialTestFixture.ensureInitialized();
        for (SourceOreMagneticRules.BlockRow row : SourceOreMagneticRules.blockRows()) {
            assertEquals(row.outputs().size(), row.chances().size(), row.input());
            GTMaterial input = GTMaterialRegistry.get(row.input());
            assertTrue(input.isValid(), () -> "Unknown input material " + row.input());
            assertTrue(MaterialPrefix.dust.isValidFor(input), () -> "Missing dust form for " + row.input());
            for (SourceOreMagneticRules.Output output : row.outputs()) {
                GTMaterial material = GTMaterialRegistry.get(output.material());
                assertTrue(material.isValid(), () -> "Unknown output material " + output.material());
                assertTrue(
                        output.prefix().isValidFor(material),
                        () -> "Missing " + output.prefix() + " form for " + output.material());
            }
        }
    }
}
