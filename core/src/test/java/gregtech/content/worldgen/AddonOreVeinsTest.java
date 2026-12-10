package gregtech.content.worldgen;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.api.addon.worldgen.BedrockOreDeclaration;
import gregtech.api.addon.worldgen.HeightCoordinates;
import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.api.addon.worldgen.SmallOreDeclaration;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.generated.MaterialForms;
import gregtech.content.material.MaterialTestFixture;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.prefix.BlockMaterialPrefix;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link AddonOreVeins} material eligibility and error diagnostics. */
class AddonOreVeinsTest {
    @BeforeAll
    static void initMaterials() {
        MaterialTestFixture.ensureInitialized();
    }

    @AfterEach
    void restoreBuiltinCatalog() {
        AddonOreVeins.publish(List.of(), GTMaterialRegistry::get, Set.of());
    }

    @Test
    void acceptsMaterialsWithOresFormWithoutBuiltinWorldgen() {
        var adamantine = GTMaterialRegistry.get("Adamantine").resolve();
        assertTrue(MaterialForms.has(adamantine, "ORES"));
        assertTrue(BlockMaterialPrefix.ore.isValidFor(adamantine));
        assertTrue(OreSourceCatalog.current().sources(adamantine).isEmpty());

        var submission = new AddonOreVeins.Submission(
                "planets",
                List.of(new OreVeinDeclaration(
                        "mars_adamantine",
                        "planets:mars",
                        10,
                        40,
                        20,
                        3,
                        16,
                        "Adamantine",
                        "Adamantine",
                        "Adamantine",
                        "Adamantine",
                        HeightCoordinates.ABSOLUTE)),
                List.of(new SmallOreDeclaration(
                        "mars_small_adamantine", "planets:mars", 10, 60, 4, "Adamantine", HeightCoordinates.ABSOLUTE)),
                List.of(new BedrockOreDeclaration(
                        "mars_bedrock_adamantine", "planets:mars", "Adamantine", 8000, "planets:martian_lily")));

        AddonOreVeins.publish(List.of(submission), GTMaterialRegistry::get, Set.of());

        var catalog = OreSourceCatalog.current();
        assertEquals(1, catalog.veins("planets:mars").size());
        assertEquals(1, catalog.smallOres("planets:mars").size());
        assertEquals(
                1,
                catalog.bedrockOres("planets:mars", OreSourceCatalog.Geology.DISABLED)
                        .size());
        assertEquals(
                adamantine,
                catalog.bedrockOres("planets:mars", OreSourceCatalog.Geology.DISABLED)
                        .get(0)
                        .material());
    }

    @Test
    void rejectsOreProcessingMaterialsWithoutOreFormAndReportsSmallOreLabel() {
        var brass = GTMaterialRegistry.get("Brass").resolve();
        assertTrue(MaterialPrefix.crushed.isValidFor(brass));
        assertFalse(BlockMaterialPrefix.ore.isValidFor(brass));
        assertFalse(BlockMaterialPrefix.oreSmall.isValidFor(brass));

        var vein = new AddonOreVeins.Submission(
                "planets",
                List.of(new OreVeinDeclaration(
                        "bad_brass_vein",
                        "planets:mars",
                        10,
                        40,
                        20,
                        3,
                        16,
                        "Brass",
                        "Iron",
                        "Iron",
                        "Iron",
                        HeightCoordinates.ABSOLUTE)),
                List.of(),
                List.of());
        var veinError = assertThrows(
                IllegalStateException.class,
                () -> AddonOreVeins.publish(List.of(vein), GTMaterialRegistry::get, Set.of()));
        assertTrue(veinError.getMessage().contains("ore vein 'bad_brass_vein'"), veinError.getMessage());
        assertTrue(veinError.getMessage().contains("material 'Brass' has no ore"), veinError.getMessage());

        var small = new AddonOreVeins.Submission(
                "planets",
                List.of(),
                List.of(new SmallOreDeclaration(
                        "bad_brass_small", "planets:mars", 10, 60, 4, "Brass", HeightCoordinates.ABSOLUTE)),
                List.of());
        var smallError = assertThrows(
                IllegalStateException.class,
                () -> AddonOreVeins.publish(List.of(small), GTMaterialRegistry::get, Set.of()));
        assertTrue(smallError.getMessage().contains("small ore 'bad_brass_small'"), smallError.getMessage());
        assertTrue(smallError.getMessage().contains("material 'Brass' has no ore"), smallError.getMessage());

        var bedrock = new AddonOreVeins.Submission(
                "planets",
                List.of(),
                List.of(),
                List.of(new BedrockOreDeclaration("bad_brass_bedrock", "planets:mars", "Brass", 8000)));
        var bedrockError = assertThrows(
                IllegalStateException.class,
                () -> AddonOreVeins.publish(List.of(bedrock), GTMaterialRegistry::get, Set.of()));
        assertTrue(bedrockError.getMessage().contains("bedrock ore 'bad_brass_bedrock'"), bedrockError.getMessage());
        assertTrue(bedrockError.getMessage().contains("material 'Brass' has no ore"), bedrockError.getMessage());
    }
}
