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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
        WorldgenDatapackConfig.resetToDefaults();
        AddonOreVeins.publish(List.of(), GTMaterialRegistry::get, Set.of());
    }

    @Test
    void acceptsMaterialsWithOresFormWithoutBuiltinWorldgen() {
        var jade = GTMaterialRegistry.get("Jade").resolve();
        assertTrue(MaterialForms.has(jade, "ORES"));
        assertTrue(BlockMaterialPrefix.ore.isValidFor(jade));
        assertTrue(OreSourceCatalog.current().sources(jade).isEmpty());

        var submission = new AddonOreVeins.Submission(
                "planets",
                List.of(new OreVeinDeclaration(
                        "mars_jade",
                        "planets:mars",
                        10,
                        40,
                        20,
                        3,
                        16,
                        "Jade",
                        "Jade",
                        "Jade",
                        "Jade",
                        HeightCoordinates.ABSOLUTE)),
                List.of(new SmallOreDeclaration(
                        "mars_small_jade", "planets:mars", 10, 60, 4, "Jade", HeightCoordinates.ABSOLUTE)),
                List.of(new BedrockOreDeclaration(
                        "mars_bedrock_jade", "planets:mars", "Jade", 8000, "planets:martian_lily")));

        AddonOreVeins.publish(List.of(submission), GTMaterialRegistry::get, Set.of());

        var catalog = OreSourceCatalog.current();
        assertEquals(1, catalog.veins("planets:mars").size());
        assertEquals(1, catalog.smallOres("planets:mars").size());
        assertEquals(
                1,
                catalog.bedrockOres("planets:mars", OreSourceCatalog.Geology.DISABLED)
                        .size());
        assertEquals(
                jade,
                catalog.bedrockOres("planets:mars", OreSourceCatalog.Geology.DISABLED)
                        .get(0)
                        .material());
    }

    @Test
    void rejectsNonOreAlloysAndReportsSmallOreLabel() {
        var brass = GTMaterialRegistry.get("Brass").resolve();
        assertTrue(MaterialPrefix.ingot.isValidFor(brass));
        assertFalse(MaterialPrefix.crushed.isValidFor(brass));
        assertFalse(BlockMaterialPrefix.blockRaw.isValidFor(brass));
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

    @Test
    void acceptsIronAndRejectsOreProcessingOnlyOrRetiredBuiltinOres() {
        var iron = GTMaterialRegistry.get("Fe").resolve();
        assertTrue(MaterialForms.has(iron, "ORES"));
        assertTrue(BlockMaterialPrefix.ore.isValidFor(iron));
        var ironVein = new AddonOreVeins.Submission(
                "planets",
                List.of(new OreVeinDeclaration(
                        "mars_iron",
                        "planets:mars",
                        10,
                        40,
                        20,
                        3,
                        16,
                        "Fe",
                        "Fe",
                        "Fe",
                        "Fe",
                        HeightCoordinates.ABSOLUTE)),
                List.of(),
                List.of());
        AddonOreVeins.publish(List.of(ironVein), GTMaterialRegistry::get, Set.of());
        assertEquals(1, OreSourceCatalog.current().veins("planets:mars").size());

        for (String name : List.of("Aluminium", "Adamantine")) {
            var material = GTMaterialRegistry.get(name).resolve();
            assertFalse(MaterialForms.has(material, "ORES"), name);
            assertFalse(BlockMaterialPrefix.ore.isValidFor(material), name);
            var submission = new AddonOreVeins.Submission(
                    "planets",
                    List.of(new OreVeinDeclaration(
                            "mars_" + name.toLowerCase(java.util.Locale.ROOT),
                            "planets:mars",
                            10,
                            40,
                            20,
                            3,
                            16,
                            name,
                            name,
                            name,
                            name,
                            HeightCoordinates.ABSOLUTE)),
                    List.of(),
                    List.of());
            var error = assertThrows(
                    IllegalStateException.class,
                    () -> AddonOreVeins.publish(List.of(submission), GTMaterialRegistry::get, Set.of()),
                    name);
            assertTrue(error.getMessage().contains("material '" + name + "' has no ore"), error.getMessage());
        }
    }

    @Test
    void rejectsAddonVeinCollidingWithBuiltinNetherVein() {
        String builtinNetherName = GTOreVeins.NETHER_VEINS.get(0).name();
        var duplicateNether = new AddonOreVeins.Submission(
                "nether_addon",
                List.of(new OreVeinDeclaration(
                        builtinNetherName,
                        OreVeinDeclaration.NETHER,
                        16,
                        80,
                        40,
                        3,
                        16,
                        "Adamantine",
                        "Adamantine",
                        "Adamantine",
                        "Adamantine",
                        HeightCoordinates.ABSOLUTE)),
                List.of(),
                List.of());
        var error = assertThrows(
                IllegalStateException.class,
                () -> AddonOreVeins.publish(List.of(duplicateNether), GTMaterialRegistry::get, Set.of()));
        assertTrue(error.getMessage().contains("ore vein '" + builtinNetherName + "'"), error.getMessage());
        assertTrue(error.getMessage().contains(OreVeinDeclaration.NETHER), error.getMessage());
        assertTrue(error.getMessage().contains("a built-in vein"), error.getMessage());
    }

    @Test
    void datapackOverridesFilterAddonVeinsSmallOresBedrockAndRegionalPlans() {
        var jade = GTMaterialRegistry.get("Jade").resolve();
        var submission = new AddonOreVeins.Submission(
                "planets",
                List.of(
                        new OreVeinDeclaration(
                                "ow_jade",
                                OreVeinDeclaration.OVERWORLD,
                                -32,
                                32,
                                40,
                                3,
                                16,
                                "Jade",
                                "Jade",
                                "Jade",
                                "Jade",
                                HeightCoordinates.ABSOLUTE),
                        new OreVeinDeclaration(
                                "mars_alpha",
                                "planets:mars",
                                10,
                                40,
                                20,
                                3,
                                16,
                                "Jade",
                                "Jade",
                                "Jade",
                                "Jade",
                                HeightCoordinates.ABSOLUTE),
                        new OreVeinDeclaration(
                                "mars_beta",
                                "planets:mars",
                                10,
                                40,
                                30,
                                3,
                                16,
                                "Jade",
                                "Jade",
                                "Jade",
                                "Jade",
                                HeightCoordinates.ABSOLUTE)),
                List.of(
                        new SmallOreDeclaration(
                                "ow_small_jade",
                                OreVeinDeclaration.OVERWORLD,
                                -32,
                                32,
                                4,
                                "Jade",
                                HeightCoordinates.ABSOLUTE),
                        new SmallOreDeclaration(
                                "mars_small_jade", "planets:mars", 10, 60, 4, "Jade", HeightCoordinates.ABSOLUTE)),
                List.of());

        AddonOreVeins.publish(List.of(submission), GTMaterialRegistry::get, Set.of());

        var initial = OreSourceCatalog.current();
        assertTrue(initial.veins(OreVeinDeclaration.OVERWORLD).stream()
                .anyMatch(v -> v.name().equals("ow_jade")));
        var derivedBedrock =
                initial.bedrockOres(OreVeinDeclaration.OVERWORLD, OreSourceCatalog.Geology.DISABLED).stream()
                        .filter(b -> b.material().resolve() == jade)
                        .findFirst()
                        .orElseThrow();
        assertEquals(List.of("ow_jade"), BedrockVeinMapping.ownersOf(derivedBedrock));
        assertEquals(100, BedrockVeinMapping.weightPercent(derivedBedrock, WorldgenDatapackConfig.current()));

        var warnings = new ArrayList<String>();
        String disableAndScaleOverride = """
                {
                  "veins": {
                    "minecraft:overworld": {
                      "ow_jade": [0, 0, 0, 0]
                    },
                    "planets:mars": {
                      "mars_alpha": [0, 0, 0, 0],
                      "mars_beta": [100, 200, 100, 100]
                    }
                  },
                  "small_ores": {
                    "minecraft:overworld": {
                      "ow_small_jade": false
                    },
                    "planets:mars": {
                      "mars_small_jade": false
                    }
                  }
                }
                """;
        var disabledCfg = WorldgenDatapackConfig.merge(Map.of(), List.of(disableAndScaleOverride), warnings::add);
        assertTrue(warnings.isEmpty(), "Unexpected datapack warnings: " + warnings);
        WorldgenDatapackConfig.install(disabledCfg);
        OreSourceCatalog.reloadDatapack();

        var afterDisable = OreSourceCatalog.current();
        assertFalse(afterDisable.veins(OreVeinDeclaration.OVERWORLD).stream()
                .anyMatch(v -> v.name().equals("ow_jade")));
        assertFalse(afterDisable.smallOres(OreVeinDeclaration.OVERWORLD).stream()
                .anyMatch(s -> s.name().equals("ow_small_jade")));
        assertTrue(afterDisable.bedrockOres(OreVeinDeclaration.OVERWORLD, OreSourceCatalog.Geology.DISABLED).stream()
                .noneMatch(b -> b.material().resolve() == jade));
        assertEquals(0, BedrockVeinMapping.weightPercent(derivedBedrock, disabledCfg));

        assertEquals(
                List.of("mars_beta"),
                afterDisable.veins("planets:mars").stream()
                        .map(GTOreVeins.OreVein::name)
                        .toList());
        assertTrue(afterDisable.smallOres("planets:mars").isEmpty());
        var marsPlans = afterDisable.regionalPlans("planets:mars");
        assertEquals(1, marsPlans.size());
        assertFalse(marsPlans.get(0).includes("mars_alpha"));
        assertTrue(marsPlans.get(0).includes("mars_beta"));
        assertEquals(60, marsPlans.get(0).weightOf("mars_beta"));

        String bedrockOnlyAndDisableMars = """
                {
                  "veins": {
                    "minecraft:overworld": {
                      "ow_jade": [0, 0, 0, 200]
                    },
                    "planets:mars": {
                      "mars_alpha": [0, 0, 0, 0],
                      "mars_beta": [0, 0, 0, 0]
                    }
                  }
                }
                """;
        var bedrockOnlyCfg = WorldgenDatapackConfig.merge(Map.of(), List.of(bedrockOnlyAndDisableMars), warnings::add);
        assertTrue(warnings.isEmpty(), "Unexpected datapack warnings: " + warnings);
        WorldgenDatapackConfig.install(bedrockOnlyCfg);
        OreSourceCatalog.reloadDatapack();

        var afterBedrockOnly = OreSourceCatalog.current();
        assertFalse(afterBedrockOnly.veins(OreVeinDeclaration.OVERWORLD).stream()
                .anyMatch(v -> v.name().equals("ow_jade")));
        assertTrue(
                afterBedrockOnly.bedrockOres(OreVeinDeclaration.OVERWORLD, OreSourceCatalog.Geology.DISABLED).stream()
                        .anyMatch(b -> b.material().resolve() == jade));
        assertEquals(200, BedrockVeinMapping.weightPercent(derivedBedrock, bedrockOnlyCfg));
        assertTrue(afterBedrockOnly.regionalPlans("planets:mars").isEmpty());

        String reenableSmallOre = """
                {
                  "small_ores": {
                    "minecraft:overworld": {
                      "ow_small_jade": true
                    },
                    "planets:mars": {
                      "mars_small_jade": {
                        "enabled": true
                      }
                    }
                  }
                }
                """;
        var reenabledCfg = WorldgenDatapackConfig.merge(
                Map.of(), List.of(disableAndScaleOverride, reenableSmallOre), warnings::add);
        assertTrue(warnings.isEmpty(), "Unexpected datapack warnings: " + warnings);
        WorldgenDatapackConfig.install(reenabledCfg);
        OreSourceCatalog.reloadDatapack();

        var afterReenable = OreSourceCatalog.current();
        assertTrue(afterReenable.smallOres(OreVeinDeclaration.OVERWORLD).stream()
                .anyMatch(s -> s.name().equals("ow_small_jade")));
        assertTrue(afterReenable.smallOres("planets:mars").stream()
                .anyMatch(s -> s.name().equals("mars_small_jade")));
    }
}
