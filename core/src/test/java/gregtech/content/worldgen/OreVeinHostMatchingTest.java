package gregtech.content.worldgen;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

import gregtech.api.addon.worldgen.HeightCoordinates;
import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.api.material.GTMaterial;
import gregtech.content.block.stone.StoneType;
import gregtech.content.material.MaterialTestFixture;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import gregtech.content.worldgen.GTOreVeins.OreVein;
import gregtech.content.worldgen.OreVeinLayout.HostMatch;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests for eccentric wall-rock envelopes, host selection, fitting and pure rock pockets. */
class OreVeinHostMatchingTest {
    private static final GTMaterial DUMMY_MATERIAL = mock(GTMaterial.class);

    @BeforeAll
    static void initMaterials() {
        MaterialTestFixture.ensureInitialized();
    }

    @Test
    void subBandsSplitsContiguousMatchingHeightIntervals() {
        var rockBands = List.of(new HeightRange(0, 80));
        var exact = OreVeinLayout.subBands(rockBands, 0, y -> (y >= 10 && y <= 24) || (y >= 50 && y <= 55));
        assertEquals(List.of(new HeightRange(10, 24), new HeightRange(50, 55)), exact);
    }

    @Test
    void centerFitClipsBodyToRockBandAndSurfaceMargin() {
        var center = new OreVeinLayout.Center(sampleVein("diamond"), 0, 0, 1234L, true);
        var body = center.fit(
                0,
                0,
                new HeightRange(-56, -12),
                List.of(new HeightRange(-64, 60)),
                60,
                false,
                HostMatch.INTRUSION,
                "Kimberlite",
                3);
        assertNotNull(body);
        assertEquals(HostMatch.INTRUSION, body.hostMatch());
        assertTrue(body.isIntrusive());
        assertEquals("Kimberlite", body.intrusionHost());
        assertTrue(body.minY() >= -56 && body.maxY() <= -12);
    }

    @Test
    void centerFitUnrestrictedClipsToRockBandAndSkipsOpenAir() {
        var deepOcean = new OreVeinLayout.Center(sampleVein("iron"), 0, 0, 1234L, true);
        var seabed = List.of(new HeightRange(-64, 20));
        var fitted = deepOcean.fit(0, 0, new HeightRange(-40, 48), seabed, 20, false, HostMatch.UNRESTRICTED, null, 0);
        assertNotNull(fitted);
        assertEquals(HostMatch.UNRESTRICTED, fitted.hostMatch());
        assertTrue(fitted.maxY() <= 20 - GTOreVeins.SURFACE_MARGIN);

        var sky = new OreVeinLayout.Center(sampleVein("tetrahedrite"), 0, 0, 1234L, true);
        assertNull(sky.fit(
                0,
                0,
                new HeightRange(70, 120),
                List.of(new HeightRange(-64, 63)),
                63,
                false,
                HostMatch.UNRESTRICTED,
                null,
                0));
    }

    @Test
    void withHostMatchClampsThicknessAndDisablesHaloAtZero() {
        var base = new OreVeinLayout.Center(sampleVein("iron"), 32, -48, 555L, true).body(new HeightRange(-20, 20));
        var clamped = base.withHostMatch(HostMatch.INTRUSION, "Basalt", 99);
        assertTrue(clamped.isIntrusive());
        assertEquals(OreVeinSettings.MAX_INTRUSION_HALO, clamped.intrusionThickness());
        assertTrue(clamped.reach() <= OreVeinLayout.MAX_REACH);

        var noHalo = base.withHostMatch(HostMatch.INTRUSION, "Basalt", 0);
        assertFalse(noHalo.isIntrusive());
        assertEquals(base.radius(), noHalo.reach());
        assertFalse(noHalo.containsIntrusion(32, noHalo.centerY(), -48));
    }

    @Test
    void eccentricIntrusionEnvelopeWrapsCoreAndStaysWithinReachForEveryShape() {
        for (String shapeVein : List.of("iron", "bauxite", "gt6ce:chromite", "diamond")) {
            var base =
                    new OreVeinLayout.Center(sampleVein(shapeVein), 32, -48, 555L, true).body(new HeightRange(-20, 20));
            var intrusive = base.withHostMatch(HostMatch.INTRUSION, "Basalt", 3);
            assertTrue(intrusive.reach() <= OreVeinLayout.MAX_REACH);
            assertTrue(Math.hypot(intrusive.haloEccX(), intrusive.haloEccZ()) > 1.0, "Expected non-zero eccentricity");
            assertTrue(intrusive.containsIntrusion(32, intrusive.centerY(), -48));
            assertTrue(intrusive.containsIntrusion(34, intrusive.centerY(), -48));
            assertFalse(intrusive.containsIntrusion(32 + intrusive.reach() + 1, intrusive.centerY(), -48));
            assertFalse(intrusive.containsIntrusion(32, intrusive.haloMaxY() + 1, -48));
        }
    }

    @Test
    void chooseHostRockDistributesAcrossAllDeclaredCandidates() {
        var vein = new OreVein(
                "iodinesalt",
                28,
                72,
                30,
                3,
                24,
                DUMMY_MATERIAL,
                DUMMY_MATERIAL,
                DUMMY_MATERIAL,
                DUMMY_MATERIAL,
                HeightCoordinates.ABSOLUTE,
                List.of("Marble", "Limestone", "Shale"));
        var seen = new HashSet<String>();
        for (int i = 0; i < 60; i++) {
            var center = new OreVeinLayout.Center(vein, i * 16, i * 16, WorldgenRandom.step(12345L, i), true);
            seen.add(OreVeinLayout.chooseHostRock(center));
        }
        assertEquals(Set.of("Marble", "Limestone", "Shale"), seen);
    }

    @Test
    void rockPocketLayoutCoversAll11StonesAcrossAllThreeGeologicalForms() {
        assertEquals(16, RockPocketLayout.SPECS.size());
        var forms = new HashSet<RockPocketLayout.Form>();
        var stones = new HashSet<StoneType>();
        var ids = new HashSet<String>();
        for (var spec : RockPocketLayout.SPECS) {
            forms.add(spec.form());
            stones.add(spec.stone());
            assertTrue(ids.add(spec.id()), "Duplicate rock stratum id: " + spec.id());
        }
        assertEquals(Set.of(RockPocketLayout.Form.SLAB, RockPocketLayout.Form.BAND, RockPocketLayout.Form.DIKE), forms);
        assertEquals(Set.copyOf(Arrays.asList(StoneType.values())), stones);
        assertTrue(RockPocketLayout.SPECS.stream().anyMatch(RockPocketLayout.Spec::isDeep));

        var centers = RockPocketLayout.centersInArea(2026L, -256, -256, 256, 256);
        assertFalse(centers.isEmpty());
        for (var center : centers) {
            var body = RockPocketLayout.fit(center, new HeightRange(-63, 72), 72);
            if (body == null) continue;
            assertTrue(body.contains(center.x(), body.centerY(), center.z()));
            assertFalse(body.contains(center.x() + body.reach() + 2, body.centerY(), center.z()));
            assertTrue(body.reach() <= RockPocketLayout.MAX_REACH);
            assertTrue(body.intersectsArea(
                    (center.x() & ~15), (center.z() & ~15), (center.x() & ~15) + 15, (center.z() & ~15) + 15));
            var pebbles = body.surfacePebbles();
            assertEquals(1, pebbles.size());
        }
    }

    @Test
    void stratumRibbonIntersectsEveryChunkContainingAVoxel() {
        for (var form : StratumShape.Form.values()) {
            var ribbon = StratumShape.Ribbon.of(
                    form, 17.5, 12.0, -23.5, Math.cos(0.7), Math.sin(0.7), 32.0, 10.0, 7.0, 0.25, -0.10, 101L, 202L);
            for (int x = ribbon.minBlockX() - 2; x <= ribbon.maxBlockX() + 2; x += 3) {
                for (int z = ribbon.minBlockZ() - 2; z <= ribbon.maxBlockZ() + 2; z += 3) {
                    boolean hit = false;
                    for (int y = ribbon.minY(); y <= ribbon.maxY(); y += 2) {
                        if (ribbon.contains(x, y, z)) {
                            hit = true;
                            break;
                        }
                    }
                    if (hit) {
                        int cMinX = x & ~15;
                        int cMinZ = z & ~15;
                        assertTrue(
                                ribbon.intersectsArea(cMinX, cMinZ, cMinX + 15, cMinZ + 15),
                                form + " missed chunk intersecting voxel (" + x + ", " + z + ")");
                        assertTrue(x >= ribbon.minBlockX() && x <= ribbon.maxBlockX());
                        assertTrue(z >= ribbon.minBlockZ() && z <= ribbon.maxBlockZ());
                    }
                }
            }
        }
    }

    @Test
    void wholeRockOreLayersAreSelfContainedStrataAndDatapackOverridesArePerDimension() {
        var layers =
                GTOreVeins.OVERWORLD_VEINS.stream().filter(OreVein::isLayer).toList();
        assertEquals(8, layers.size());
        var layerNames = layers.stream().map(OreVein::name).collect(java.util.stream.Collectors.toSet());
        assertEquals(
                Set.of("coal", "lignite", "bauxite", "oilshale", "salt", "rocksalt", "gypsum", "quartz"), layerNames);

        var coal =
                layers.stream().filter(v -> "coal".equals(v.name())).findFirst().orElseThrow();
        var lignite = layers.stream()
                .filter(v -> "lignite".equals(v.name()))
                .findFirst()
                .orElseThrow();
        var oilshale = layers.stream()
                .filter(v -> "oilshale".equals(v.name()))
                .findFirst()
                .orElseThrow();
        assertEquals("Coal", coal.top().resolve().getName());
        assertEquals("Coal", coal.bottom().resolve().getName());
        assertEquals("Coal", coal.between().resolve().getName());
        assertEquals("Lignite", lignite.top().resolve().getName());
        assertEquals("Lignite", lignite.bottom().resolve().getName());
        assertEquals("Lignite", lignite.between().resolve().getName());
        assertEquals("OilShale", oilshale.top().resolve().getName());
        assertEquals("OilShale", oilshale.bottom().resolve().getName());
        assertEquals("OilShale", oilshale.between().resolve().getName());
        assertTrue(OreVeinLayout.isWholeRockSeam(coal));
        assertTrue(coal.hostRocks().isEmpty());
        var center = new OreVeinLayout.Center(coal, 0, 0, 777L, true, OreVeinLayout.Scale.MEDIUM);
        var body = center.body(new HeightRange(4, 92));
        assertNotNull(body);
        assertTrue(body.isLayer());
        assertFalse(body.isIntrusive());
        assertNotNull(body.layerRibbon());
        assertTrue(body.reach() <= OreVeinLayout.MAX_REACH);
        var col = body.column(3, 2);
        assertNotNull(col);
        assertEquals(100, col.fill(), "Expected solid whole-rock coal layer fill");
        int sampled = 0;
        for (int x = body.minBlockX(); x <= body.maxBlockX(); x += 3) {
            for (int z = body.minBlockZ(); z <= body.maxBlockZ(); z += 3) {
                var c = body.column(x, z);
                if (c == null) continue;
                for (int y = body.minY(); y <= body.maxY(); y++) {
                    var s = c.sample(y);
                    if (s != null) {
                        assertFalse(s.small(), "Whole-rock ore layers must not emit poor-ore fringe blocks");
                        sampled++;
                    }
                }
            }
        }
        assertTrue(sampled > 0, "Expected sampled blocks inside whole-rock layer");

        // Deep Overworld veins sample uniformly down near minY so Y = -60..-40 is populated without upper clamping.
        var tungstate = GTOreVeins.OVERWORLD_VEINS.stream()
                .filter(v -> "tungstate".equals(v.name()))
                .findFirst()
                .orElseThrow();
        assertTrue(tungstate.isDeepOverworld());
        int deepCount = 0;
        for (int i = 0; i < 80; i++) {
            var c = new OreVeinLayout.Center(
                    tungstate, i * 32, -i * 16, WorldgenRandom.step(9001L, i), true, OreVeinLayout.Scale.MEDIUM);
            var b = c.body(new HeightRange(tungstate.minY(), tungstate.maxY()));
            assertNotNull(b);
            assertTrue(b.maxY() <= tungstate.maxY());
            if (b.centerY() <= -44) deepCount++;
        }
        assertTrue(deepCount > 10, "Expected deep Overworld veins to reach below Y = -44, got " + deepCount);

        // Per-dimension weights keep Overworld and End cassiterite completely independent.
        var defaults = WorldgenDatapackConfig.defaults();
        assertEquals(
                160,
                defaults.veinWeights(OreVeinDeclaration.OVERWORLD, "cassiterite")
                        .medium());
        assertEquals(
                100, defaults.veinWeights(OreVeinDeclaration.END, "cassiterite").medium());
        assertEquals(
                0, defaults.veinWeights(OreVeinDeclaration.OVERWORLD, "jasper").medium());
        assertEquals(
                0, defaults.veinWeights(OreVeinDeclaration.OVERWORLD, "jasper").large());

        String patch = """
                {
                  "layers": { "minecraft:overworld": { "coal": [200, 150] } },
                  "veins": {
                    "minecraft:overworld": { "cassiterite": [100, 0, 200, 50] },
                    "minecraft:the_end": { "cassiterite": [50, 50, 50, 100] }
                  },
                  "indicators": { "vein": { "density_percent": 40 } },
                  "strata": { "deep_percent": 150 }
                }
                """;
        var warnings = new java.util.ArrayList<String>();
        var merged = WorldgenDatapackConfig.merge(Map.of(), List.of(patch), warnings::add);
        assertTrue(warnings.isEmpty(), "Unexpected warnings: " + warnings);
        assertEquals(200, merged.layer(OreVeinDeclaration.OVERWORLD, "coal").weight());
        assertEquals(150, merged.layer(OreVeinDeclaration.OVERWORLD, "coal").bedrockWeight());
        assertEquals(
                0,
                merged.veinWeights(OreVeinDeclaration.OVERWORLD, "cassiterite").medium());
        assertEquals(
                200,
                merged.veinWeights(OreVeinDeclaration.OVERWORLD, "cassiterite").large());
        assertEquals(
                50, merged.veinWeights(OreVeinDeclaration.END, "cassiterite").medium());
        assertEquals(40, merged.indicators().veinDensityPercent());
        assertEquals(150, merged.strata().deepPercent());

        var settings = merged.oreVeinSettings(true);
        var owCass = GTOreVeins.OVERWORLD_VEINS.stream()
                .filter(v -> "cassiterite".equals(v.name()))
                .findFirst()
                .orElseThrow();
        assertEquals(0, owCass.effectiveSpacing(OreVeinDeclaration.OVERWORLD, settings, OreVeinLayout.Scale.MEDIUM));
        assertTrue(owCass.effectiveSpacing(OreVeinDeclaration.OVERWORLD, settings, OreVeinLayout.Scale.LARGE) > 0);
        assertTrue(owCass.effectiveSpacing(OreVeinDeclaration.END, settings, OreVeinLayout.Scale.MEDIUM) > 0);

        // Bedrock mapping resolves secondary-role historical deposits and respects 4th weight entry.
        var cassBedrock = new GTBedrockOres.BedrockOre(
                "cassiterite", gregtech.content.material.generated.OreMaterials.Cassiterite, 2000, "flower_orechid");
        assertEquals(List.of("cassiterite"), BedrockVeinMapping.ownersOf(cassBedrock, merged));
        assertEquals(50, BedrockVeinMapping.weightPercent(cassBedrock, merged));
        assertEquals(4000, WorldgenDatapackConfig.scaleBedrockDivisor(2000, 50));
        assertEquals(0, WorldgenDatapackConfig.scaleBedrockDivisor(2000, 0));

        // JSON single source of truth covers veins, shapes, small ores and bedrock overrides.
        String customPatch = """
                {
                  "veins": {
                    "minecraft:overworld": {
                      "iron": { "min_y": -56, "shape": "DIKE" },
                      "custom_test_vein": {
                        "weights": [100, 100, 0, 100],
                        "shape": "CLUSTER",
                        "spacing": 200,
                        "min_y": 10,
                        "max_y": 40,
                        "top": "Copper",
                        "bottom": "Tin",
                        "between": "Iron",
                        "spread": "Silver",
                        "host_rocks": ["Marble"]
                      }
                    }
                  },
                  "small_ores": {
                    "minecraft:overworld": {
                      "copper": false,
                      "custom_small": { "material": "Silver", "min_y": 0, "max_y": 40, "amount": 2, "distribution": "TRIANGLE", "chunk_chance_divisor": 2 }
                    }
                  },
                  "bedrock_ores": {
                    "overworld_overrides": {
                      "cassiterite": { "divisor": 4000 }
                    }
                  }
                }
                """;
        var customWarnings = new java.util.ArrayList<String>();
        var withCustom = WorldgenDatapackConfig.merge(Map.of(), List.of(customPatch), customWarnings::add);
        assertTrue(customWarnings.isEmpty(), "Unexpected custom patch warnings: " + customWarnings);
        var resolvedOverworld = withCustom.veins(OreVeinDeclaration.OVERWORLD);
        var editedIron = resolvedOverworld.stream()
                .filter(v -> "iron".equals(v.name()))
                .findFirst()
                .orElseThrow();
        assertEquals(-56, editedIron.minY());
        assertEquals("DIKE", withCustom.shapeName("iron"));
        assertEquals("Hematite", editedIron.top().resolve().getName());
        var customVein = resolvedOverworld.stream()
                .filter(v -> "custom_test_vein".equals(v.name()))
                .findFirst()
                .orElseThrow();
        assertEquals("Copper", customVein.top().resolve().getName());
        assertEquals("CLUSTER", withCustom.shapeName("custom_test_vein"));
        assertEquals(List.of("Marble"), customVein.hostRocks());
        var resolvedSmall = withCustom.smallOres(OreVeinDeclaration.OVERWORLD);
        assertTrue(resolvedSmall.stream().noneMatch(o -> "copper".equals(o.name())));
        assertTrue(resolvedSmall.stream().anyMatch(o -> "custom_small".equals(o.name())));
        assertEquals(
                4000,
                withCustom.bedrock().overworldOverrides().get("cassiterite").divisor());

        // Retired stone names emit warnings and are cleanly skipped; inline bedrock owners and Nether bedrock weights
        // take effect.
        String regressionPatch = """
                {
                  "strata": {
                    "strata": [
                      { "name": "retired_gypsum", "stone": "GYPSUM", "form": "SLAB", "min_y": 0, "max_y": 40, "spacing": 120, "min_half_length": 20, "max_half_length": 30, "min_half_width": 8, "max_half_width": 12, "min_half_height": 3, "max_half_height": 5, "pebbles": 1, "deep": false },
                      { "name": "retired_salt", "stone": "SALT", "form": "SLAB", "min_y": 0, "max_y": 40, "spacing": 120, "min_half_length": 20, "max_half_length": 30, "min_half_width": 8, "max_half_width": 12, "min_half_height": 3, "max_half_height": 5, "pebbles": 1, "deep": false }
                    ]
                  },
                  "veins": {
                    "minecraft:the_nether": { "nether_efrine": [100, 0, 0, 200] }
                  },
                  "bedrock_ores": {
                    "overworld_overrides": {
                      "cassiterite": { "owners": ["gold"] }
                    }
                  }
                }
                """;
        var regWarnings = new java.util.ArrayList<String>();
        var regMerged = WorldgenDatapackConfig.merge(Map.of(), List.of(regressionPatch), regWarnings::add);
        assertEquals(2, regWarnings.size(), "Expected warnings for retired GYPSUM/SALT strata: " + regWarnings);
        assertDoesNotThrow(() -> regMerged.strata().specs());
        assertEquals(List.of("gold"), BedrockVeinMapping.ownersOf(cassBedrock, regMerged));
        var efrineBedrock =
                new GTBedrockOres.BedrockOre("efrine", gregtech.content.material.Materials.Efrine, 2000, null);
        assertEquals(
                List.of("nether_efrine"),
                BedrockVeinMapping.ownersOf(OreVeinDeclaration.NETHER, efrineBedrock, regMerged));
        assertEquals(200, BedrockVeinMapping.weightPercent(OreVeinDeclaration.NETHER, efrineBedrock, regMerged));
    }

    @Test
    void disabledDepositsExcludedFromCatalogAndCrossDimensionShapesStayIsolated() {
        String patch = """
                {
                  "layers": {
                    "minecraft:overworld": {
                      "gypsum": 0,
                      "coal": [0, 100],
                      "oilshale": [0, 200]
                    }
                  },
                  "veins": {
                    "minecraft:overworld": {
                      "lapis": [0, 0, 0, 0],
                      "gold": [0, 0, 0, 100],
                      "limonite": [0, 0, 0, 200],
                      "cassiterite": { "shape": "VEINED" }
                    },
                    "minecraft:the_end": {
                      "cassiterite": { "shape": "DIKE" }
                    }
                  }
                }
                """;
        var warnings = new java.util.ArrayList<String>();
        var merged = WorldgenDatapackConfig.merge(Map.of(), List.of(patch), warnings::add);
        assertTrue(warnings.isEmpty(), "Unexpected warnings: " + warnings);

        assertTrue(WorldgenDatapackConfig.defaults().veins(OreVeinDeclaration.OVERWORLD).stream()
                .anyMatch(v -> "lapis".equals(v.name())));
        // Zero-weight deposits are omitted from ordinary veins, while [0,0,0,>0] / [0,>0] stay in bedrockOnlyVeins.
        var overworldVeins = merged.veins(OreVeinDeclaration.OVERWORLD);
        assertTrue(overworldVeins.stream().noneMatch(v -> "gypsum".equals(v.name())));
        assertTrue(overworldVeins.stream().noneMatch(v -> "coal".equals(v.name())));
        assertTrue(overworldVeins.stream().noneMatch(v -> "oilshale".equals(v.name())));
        assertTrue(overworldVeins.stream().noneMatch(v -> "lapis".equals(v.name())));
        assertTrue(overworldVeins.stream().noneMatch(v -> "gold".equals(v.name())));
        assertTrue(overworldVeins.stream().noneMatch(v -> "limonite".equals(v.name())));
        var bedrockOnly = merged.bedrockOnlyVeins(OreVeinDeclaration.OVERWORLD);
        assertTrue(bedrockOnly.stream().anyMatch(v -> "coal".equals(v.name())));
        assertTrue(bedrockOnly.stream().anyMatch(v -> "oilshale".equals(v.name())));
        assertTrue(bedrockOnly.stream().anyMatch(v -> "gold".equals(v.name())));
        assertTrue(bedrockOnly.stream().anyMatch(v -> "limonite".equals(v.name())));
        assertTrue(bedrockOnly.stream().noneMatch(v -> "gypsum".equals(v.name())));
        assertTrue(bedrockOnly.stream().noneMatch(v -> "lapis".equals(v.name())));

        // BedrockVeinMapping preserves primary-material ownership for bedrock-only and fully disabled deposits without
        // explicit owners.
        var oilshaleBedrock =
                new GTBedrockOres.BedrockOre("oilshale", gregtech.content.material.Materials.OilShale, 4000, null);
        var limoniteBedrock = new GTBedrockOres.BedrockOre(
                "brownlimonite", gregtech.engine.material.GTMaterialRegistry.get("BrownLimonite"), 4000, null);
        var lazuriteBedrock = new GTBedrockOres.BedrockOre(
                "lazurite", gregtech.engine.material.GTMaterialRegistry.get("Lazurite"), 4000, null);
        assertEquals(200, BedrockVeinMapping.weightPercent(OreVeinDeclaration.OVERWORLD, oilshaleBedrock, merged));
        assertEquals(200, BedrockVeinMapping.weightPercent(OreVeinDeclaration.OVERWORLD, limoniteBedrock, merged));
        assertEquals(0, BedrockVeinMapping.weightPercent(OreVeinDeclaration.OVERWORLD, lazuriteBedrock, merged));

        // Per-dimension shapes never shadow each other across dimensions.
        assertEquals("VEINED", merged.shapeName(OreVeinDeclaration.OVERWORLD, "cassiterite"));
        assertEquals("DIKE", merged.shapeName(OreVeinDeclaration.END, "cassiterite"));

        // Verify OreSourceCatalog excludes disabled ordinary veins while still deriving gold bedrock ore.
        try {
            WorldgenDatapackConfig.install(merged);
            OreSourceCatalog.reloadDatapack();
            var catalog = OreSourceCatalog.current();
            assertTrue(catalog.veins(OreVeinDeclaration.OVERWORLD).stream().noneMatch(v -> "lapis".equals(v.name())));
            assertTrue(catalog.veins(OreVeinDeclaration.OVERWORLD).stream().noneMatch(v -> "gold".equals(v.name())));
            assertTrue(catalog.veins(OreVeinDeclaration.OVERWORLD).stream().noneMatch(v -> "gypsum".equals(v.name())));
            assertEquals(
                    OreVeinLayout.Shape.VEINED,
                    OreVeinLayout.Shape.forVein(OreVeinDeclaration.OVERWORLD, "cassiterite"));
            assertEquals(OreVeinLayout.Shape.DIKE, OreVeinLayout.Shape.forVein(OreVeinDeclaration.END, "cassiterite"));
            assertTrue(
                    catalog
                            .bedrockOres(OreVeinDeclaration.OVERWORLD, OreSourceCatalog.Geology.WITH_VANILLA_ORES)
                            .stream()
                            .anyMatch(b -> b.material().resolve().getName().equals("Gold")),
                    "Overworld [0,0,0,100] vein should keep its bedrock derivation");
        } finally {
            WorldgenDatapackConfig.resetToDefaults();
            OreSourceCatalog.reloadDatapack();
        }
    }

    private static OreVein sampleVein(String name) {
        return new OreVein(
                name,
                -40,
                40,
                40,
                4,
                24,
                DUMMY_MATERIAL,
                DUMMY_MATERIAL,
                DUMMY_MATERIAL,
                DUMMY_MATERIAL,
                HeightCoordinates.ABSOLUTE,
                List.of("Basalt"));
    }
}
