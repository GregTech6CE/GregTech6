package gregtech.content.worldgen;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.api.addon.worldgen.HeightCoordinates;
import gregtech.api.addon.worldgen.OreVeinDeclaration;
import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.content.block.SpecialOreDefinitions;
import gregtech.content.block.stone.StoneType;
import gregtech.content.material.MaterialTestFixture;
import gregtech.content.material.Materials;
import gregtech.content.worldgen.GTOreVeins.HeightRange;
import gregtech.content.worldgen.GTOreVeins.OreVein;
import gregtech.content.worldgen.OreVeinLayout.Center;
import gregtech.content.worldgen.OreVeinLayout.Role;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests for 3D stratified vein determinism, standalone GT6 mineral coverage, and addon weight mapping. */
class OreVeinPlanningTest {
    private static Set<String> validHosts;

    @BeforeAll
    static void initMaterials() {
        MaterialTestFixture.ensureInitialized();
        validHosts = buildValidHosts();
    }

    @Test
    void overworldStratifiedVeinsAreOrderIndependentAcrossChunks() {
        long seed = 918273645L;
        var chunks = new ArrayList<int[]>();
        for (int cx = 10; cx <= 16; cx++) {
            for (int cz = 10; cz <= 16; cz++) chunks.add(new int[] {cx, cz});
        }
        var forward = sampleOverworldChunks(GTOreVeins.OVERWORLD_VEINS, seed, chunks);
        var reversed = new ArrayList<>(chunks);
        Collections.reverse(reversed);
        var backward = sampleOverworldChunks(GTOreVeins.OVERWORLD_VEINS, seed, reversed);

        assertFalse(forward.isEmpty(), "Expected overlapping veins across sampled chunks");
        assertEquals(forward, backward);
    }

    @Test
    void lowWeightAddonVeinMapsToBoundedSpacingAndGuaranteedCore() {
        var lowWeight = new OreVein(
                "rare_addon",
                -40,
                20,
                1,
                3,
                16,
                Materials.Iron,
                Materials.Copper,
                Materials.Gold,
                Materials.Tin,
                HeightCoordinates.ABSOLUTE);
        int spacing = lowWeight.effectiveSpacing(OreVeinSettings.DEFAULTS);
        assertEquals(GTOreVeins.MAX_AUTO_SPACING, spacing);

        long seed = 424242L;
        var phase = OreVeinLayout.phase(seed, lowWeight.name(), spacing);
        for (int gx = -1; gx <= 1; gx++) {
            for (int gz = -1; gz <= 1; gz++) {
                Center c = OreVeinLayout.stratifiedCenter(seed, lowWeight, spacing, phase, gx, gz);
                assertTrue(c.x() >= gx * spacing + phase.x() && c.x() < (gx + 1) * spacing + phase.x());
                assertTrue(c.z() >= gz * spacing + phase.z() && c.z() < (gz + 1) * spacing + phase.z());
                var body = c.body(new HeightRange(-30, -30));
                assertNotNull(body);
                var roles = EnumSet.noneOf(Role.class);
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        var sample = body.column(c.x() + dx, c.z() + dz).sample(-30);
                        assertNotNull(sample);
                        assertFalse(sample.small(), "Guaranteed core must place standard (non-small) ore");
                        roles.add(sample.role());
                    }
                }
                assertEquals(EnumSet.allOf(Role.class), roles);
            }
        }
    }

    @Test
    void allOverworldVeinsCoverAll11GTStonesAndSeparateConflictingHosts() {
        assertEquals(11, StoneType.values().length);
        assertEquals(46, GTOreVeins.OVERWORLD_VEINS.size());
        assertEquals(
                8, GTOreVeins.OVERWORLD_VEINS.stream().filter(OreVein::isLayer).count());
        assertEquals(9, GTOreVeins.NETHER_VEINS.size());
        assertEquals(5, GTOreVeins.END_VEINS.size());
        var coveredStones = new HashSet<String>();
        var allVeins = new ArrayList<OreVein>();
        allVeins.addAll(GTOreVeins.OVERWORLD_VEINS);
        allVeins.addAll(GTOreVeins.NETHER_VEINS);
        allVeins.addAll(GTOreVeins.END_VEINS);
        for (OreVein vein : allVeins) {
            for (GTMaterial mat : vein.allMaterials()) {
                assertTrue(mat.resolve().isValid(), () -> "Invalid vein material in " + vein.name());
                assertFalse(
                        mat.resolve().has(MaterialProperty.HIDDEN),
                        () -> "Hidden vein material in " + vein.name() + ": " + mat.getName());
            }
            for (String rock : vein.hostRocks()) {
                assertTrue(
                        validHosts.contains(rock),
                        () -> "Vein " + vein.name() + " references unsupported wall rock: " + rock);
                coveredStones.add(rock);
            }
        }
        for (StoneType stone : StoneType.values()) {
            assertTrue(
                    coveredStones.contains(stone.material().getName()),
                    () -> "GT stone type not covered by any Overworld vein hostRocks: " + stone);
        }
        var excludedOverworldMaterials =
                Set.of("BluePhosphorus", "Silver", "Palladium", "Molybdenum", "Neodymium", "Thorium", "Zinc", "Nickel");
        for (OreVein vein : GTOreVeins.OVERWORLD_VEINS) {
            var hosts = Set.copyOf(vein.hostRocks());
            assertFalse(
                    hosts.contains("Greenschist") && hosts.contains("Basalt"),
                    () -> "Greenschist and Basalt should not share vein " + vein.name());
            assertFalse(
                    hosts.contains("GraniteBlack") && hosts.contains("GraniteRed"),
                    () -> "GraniteBlack and GraniteRed should not share vein " + vein.name());
            for (GTMaterial mat : vein.allMaterials()) {
                assertFalse(
                        excludedOverworldMaterials.contains(mat.getName()),
                        () -> "Unexpected non-GT6-stratum material in Overworld vein "
                                + vein.name()
                                + ": "
                                + mat.getName());
            }
            if (vein.name().equals("diamond")) {
                assertFalse(
                        vein.allMaterials().stream().anyMatch(m -> m.getName().equals("Graphite")),
                        "Kimberlite diamond vein must not include Graphite");
            }
            if (vein.name().equals("graphite")) {
                assertEquals("Graphite", vein.top().getName(), "Graphite vein top should be Graphite");
                assertEquals("Graphite", vein.between().getName(), "Graphite vein core layer should be Graphite");
                assertEquals("Asbestos", vein.bottom().getName(), "Graphite vein bottom should carry Asbestos");
            }
            if (vein.name().equals("lapis")) {
                assertFalse(
                        vein.allMaterials().stream().anyMatch(m -> m.getName().equals("Calcite")),
                        "Lapis vein must not place Calcite ore inside Marble/calcite host rock");
            }
            if (vein.name().equals("rocksalt")) {
                assertFalse(
                        vein.allMaterials().stream().anyMatch(m -> m.getName().equals("Lepidolite")),
                        "Sylvite rocksalt layer must not include Lepidolite");
            }
        }
    }

    @Test
    void standaloneGt6OverworldMaterialsHaveSourcesAndNikoliteIsExcluded() {
        var catalog = OreSourceCatalog.current();
        List<String> mustHaveOverworldSources = List.of(
                "Alunite",
                "Amethyst",
                "BalasRuby",
                "Biotite",
                "BlackEye",
                "BlueJasper",
                "BlueTopaz",
                "Bromargyrite",
                "CatsEye",
                "Coal",
                "Diatomite",
                "Dioptase",
                "DragonEye",
                "Ferberite",
                "GreenJasper",
                "HawksEye",
                "Lignite",
                "Mica",
                "Mirabilite",
                "Niter",
                "OceanJasper",
                "OilShale",
                "Opal",
                "Perlite",
                "Phosphorite",
                "PinkDiamond",
                "Pollucite",
                "RainforestJasper",
                "RedJasper",
                "RedPhosphorus",
                "Sapphire",
                "Sphalerite",
                "Spinel",
                "Sulfur",
                "Tanzanite",
                "TigerEye",
                "TigerIron",
                "Topaz",
                "Trona",
                "VanadiumMagnetite",
                "Vermiculite",
                "WhiteFluorite",
                "Wolframite",
                "YellowJasper");
        for (String name : mustHaveOverworldSources) {
            GTMaterial mat = GTMaterialRegistry.get(name).resolve();
            assertTrue(mat.isValid(), () -> "Unknown material: " + name);
            assertTrue(catalog.hasOreForm(mat), () -> "Missing GENERATE_ORE registration for " + name);
            boolean hasOverworldVein = catalog.sources(mat).stream()
                    .anyMatch(s -> s.dimension().equals(OreVeinDeclaration.OVERWORLD)
                            && s.kind() == OreSourceCatalog.Kind.VEIN);
            assertTrue(hasOverworldVein, () -> "Missing Overworld vein source for " + name);
        }
        assertTrue(
                catalog.sources(GTMaterialRegistry.get("Nikolite")).isEmpty(),
                "Nikolite is hidden in standalone GT6 and must not generate without compat mods");
    }

    @Test
    void spreadPoolProducesAllDeclaredCompanionMaterials() {
        var jasper = GTOreVeins.OVERWORLD_VEINS.stream()
                .filter(v -> v.name().equals("jasper"))
                .findFirst()
                .orElseThrow();
        var seen = new HashSet<GTMaterial>();
        for (int i = 0; i < 100; i++) {
            seen.add(Role.SPREAD.material(jasper, WorldgenRandom.step(999L, i)).resolve());
        }
        for (GTMaterial expected : jasper.spreadPool()) {
            assertTrue(seen.contains(expected.resolve()), () -> "Spread pool never selected " + expected.getName());
        }
    }

    @Test
    void overworldThreeTierScalesEnforceRadiusAndIndicatorContracts() {
        var iron = GTOreVeins.OVERWORLD_VEINS.stream()
                .filter(v -> v.name().equals("iron"))
                .findFirst()
                .orElseThrow();
        var redstone = GTOreVeins.OVERWORLD_VEINS.stream()
                .filter(v -> v.name().equals("redstone"))
                .findFirst()
                .orElseThrow();
        assertTrue(redstone.isDeepOverworld());

        for (OreVein vein : GTOreVeins.OVERWORLD_VEINS) {
            int sSmall = vein.effectiveSpacing(
                    OreVeinDeclaration.OVERWORLD, OreVeinSettings.DEFAULTS, OreVeinLayout.Scale.SMALL);
            int sMed = vein.effectiveSpacing(
                    OreVeinDeclaration.OVERWORLD, OreVeinSettings.DEFAULTS, OreVeinLayout.Scale.MEDIUM);
            int sLarge = vein.effectiveSpacing(
                    OreVeinDeclaration.OVERWORLD, OreVeinSettings.DEFAULTS, OreVeinLayout.Scale.LARGE);
            if (vein.isLayer()) {
                assertEquals(0, sSmall, () -> "Whole-rock layer must not use SMALL tier: " + vein.name());
                assertTrue(sMed > 0, () -> "Whole-rock layer must be active on MEDIUM tier: " + vein.name());
                assertEquals(0, sLarge, () -> "Whole-rock layer must not use LARGE tier: " + vein.name());
            } else {
                assertTrue(
                        sSmall > 0 || sMed > 0 || sLarge > 0,
                        () -> "Overworld vein must be active on at least one tier: " + vein.name());
                if (sSmall > 0 && sMed > 0) {
                    assertTrue(sSmall < sMed, () -> "Invalid SMALL/MEDIUM spacing order for " + vein.name());
                }
                if (sMed > 0 && sLarge > 0) {
                    assertTrue(sMed < sLarge, () -> "Invalid MEDIUM/LARGE spacing order for " + vein.name());
                }
                if (sSmall > 0 && sLarge > 0) {
                    assertTrue(sSmall < sLarge, () -> "Invalid SMALL/LARGE spacing order for " + vein.name());
                }
            }

            var smallCenter = new Center(vein, 0, 0, 123L, true, OreVeinLayout.Scale.SMALL);
            var medCenter = new Center(vein, 0, 0, 123L, true, OreVeinLayout.Scale.MEDIUM);
            var largeCenter = new Center(vein, 0, 0, 123L, true, OreVeinLayout.Scale.LARGE);
            assertTrue(
                    smallCenter.radius() >= 6 && smallCenter.radius() <= 8,
                    () -> "Small vein radius out of 6..8 for " + vein.name() + ": " + smallCenter.radius());
            assertTrue(medCenter.radius() > smallCenter.radius());
            assertTrue(largeCenter.radius() > medCenter.radius());
            assertTrue(largeCenter.radius() <= OreVeinLayout.MAX_RADIUS);
        }

        var smallBody = new Center(iron, 0, 0, 77L, true, OreVeinLayout.Scale.SMALL)
                .body(new HeightRange(-40, 48))
                .withHostMatch(OreVeinLayout.HostMatch.INTRUSION, "Shale", 2);
        var medBody = new Center(iron, 0, 0, 77L, true, OreVeinLayout.Scale.MEDIUM)
                .body(new HeightRange(-40, 48))
                .withHostMatch(OreVeinLayout.HostMatch.INTRUSION, "Shale", 3);
        var largeBody = new Center(iron, 0, 0, 77L, true, OreVeinLayout.Scale.LARGE)
                .body(new HeightRange(-40, 48))
                .withHostMatch(OreVeinLayout.HostMatch.INTRUSION, "Shale", 4);
        var smallMarkers = new VeinIndicatorPlanner(smallBody).plan();
        var medMarkers = new VeinIndicatorPlanner(medBody).plan();
        var largeMarkers = new VeinIndicatorPlanner(largeBody).plan();
        assertEquals(1, smallMarkers.size());
        assertEquals(1, new VeinIndicatorPlanner(smallBody).planHostPebbles().size());
        assertTrue(medMarkers.size() >= 2 && medMarkers.size() <= 3);
        assertTrue(largeMarkers.size() >= 3 && largeMarkers.size() <= 5);
        assertTrue(largeMarkers.size() > smallMarkers.size());
    }

    @Test
    void netherAndEndStratifiedVeinsUseStandaloneMaterialsAndDimensionSaltedSpacing() {
        var catalog = OreSourceCatalog.current();
        assertEquals(9, catalog.veins(OreVeinDeclaration.NETHER).size());
        assertEquals(5, catalog.veins(OreVeinDeclaration.END).size());
        assertTrue(catalog.regionalPlans(OreVeinDeclaration.NETHER).isEmpty());
        assertTrue(catalog.regionalPlans(OreVeinDeclaration.END).isEmpty());

        for (OreVein vein : GTOreVeins.NETHER_VEINS) {
            assertEquals(HeightCoordinates.ABSOLUTE, vein.coordinates());
            assertTrue(vein.minY() >= 10 && vein.maxY() <= 116);
            int sSmall = vein.effectiveSpacing(
                    OreVeinDeclaration.NETHER, OreVeinSettings.DEFAULTS, OreVeinLayout.Scale.SMALL);
            int sMed = vein.effectiveSpacing(
                    OreVeinDeclaration.NETHER, OreVeinSettings.DEFAULTS, OreVeinLayout.Scale.MEDIUM);
            int sLarge = vein.effectiveSpacing(
                    OreVeinDeclaration.NETHER, OreVeinSettings.DEFAULTS, OreVeinLayout.Scale.LARGE);
            if ("nether_efrine".equals(vein.name())) {
                assertTrue(sSmall > 0, "nether_efrine should remain enabled in SMALL tier");
                assertEquals(0, sMed, "nether_efrine should disable MEDIUM tier");
                assertEquals(0, sLarge, "nether_efrine should disable LARGE tier");
            } else {
                assertTrue(
                        sMed < vein.baseSpacing(),
                        () -> "Nether medium spacing should tighten base spacing for " + vein.name());
                assertTrue(sSmall < sMed && sMed < sLarge);
            }
        }

        for (OreVein vein : GTOreVeins.END_VEINS) {
            assertEquals(HeightCoordinates.ABSOLUTE, vein.coordinates());
            assertTrue(vein.minY() >= 20 && vein.maxY() <= 72);
            int sSmall =
                    vein.effectiveSpacing(OreVeinDeclaration.END, OreVeinSettings.DEFAULTS, OreVeinLayout.Scale.SMALL);
            int sMed =
                    vein.effectiveSpacing(OreVeinDeclaration.END, OreVeinSettings.DEFAULTS, OreVeinLayout.Scale.MEDIUM);
            int sLarge =
                    vein.effectiveSpacing(OreVeinDeclaration.END, OreVeinSettings.DEFAULTS, OreVeinLayout.Scale.LARGE);
            int expectedMed = WorldgenDatapackConfig.scaleSpacingByWeight(
                    (int) Math.round(vein.baseSpacing() * 1.40),
                    OreVeinSettings.DEFAULTS
                            .veinWeight(OreVeinDeclaration.END, vein.name())
                            .medium(),
                    GTOreVeins.MIN_SMALL_SPACING,
                    GTOreVeins.MAX_LARGE_SPACING);
            assertEquals(expectedMed, sMed);
            assertTrue(sSmall < sMed && sMed < sLarge);
        }

        // Dimension salting separates shared vein names (e.g. cassiterite) between Overworld and End.
        var owCenters = OreVeinLayout.stratifiedCentersInArea(
                1001L, OreVeinDeclaration.OVERWORLD, GTOreVeins.END_VEINS, OreVeinSettings.DEFAULTS, 0, 0, 255, 255);
        var endCenters = OreVeinLayout.stratifiedCentersInArea(
                1001L, OreVeinDeclaration.END, GTOreVeins.END_VEINS, OreVeinSettings.DEFAULTS, 0, 0, 255, 255);
        assertFalse(endCenters.isEmpty());
        assertNotEquals(owCenters, endCenters);
    }

    @Test
    void overworldWholeRockOreMappingCoversAllEightOriginalBlocks() {
        assertEquals("block_ore_anthracite", SpecialOreDefinitions.overworldRockOreBlockId("Coal"));
        assertEquals("block_ore_lignite", SpecialOreDefinitions.overworldRockOreBlockId("Lignite"));
        assertEquals("block_ore_salt", SpecialOreDefinitions.overworldRockOreBlockId("Salt"));
        assertEquals("block_ore_salt", SpecialOreDefinitions.overworldRockOreBlockId("NaCl"));
        assertEquals("block_ore_rocksalt", SpecialOreDefinitions.overworldRockOreBlockId("Sylvite"));
        assertEquals("block_ore_rocksalt", SpecialOreDefinitions.overworldRockOreBlockId("KCl"));
        assertEquals("block_ore_bauxite", SpecialOreDefinitions.overworldRockOreBlockId("Bauxite"));
        assertEquals("block_ore_oil", SpecialOreDefinitions.overworldRockOreBlockId("OilShale"));
        assertEquals("block_ore_oil", SpecialOreDefinitions.overworldRockOreBlockId("Oilshale"));
        assertEquals("block_ore_gypsum", SpecialOreDefinitions.overworldRockOreBlockId("Gypsum"));
        assertEquals("block_ore_milkyquartz", SpecialOreDefinitions.overworldRockOreBlockId("MilkyQuartz"));
        assertNull(SpecialOreDefinitions.overworldRockOreBlockId("NetherQuartz"));
        assertNull(SpecialOreDefinitions.overworldRockOreBlockId("WhiteFluorite"));
        assertNull(SpecialOreDefinitions.overworldRockOreBlockId("Diatomite"));
        assertNull(SpecialOreDefinitions.overworldRockOreBlockId("Hematite"));
    }

    @Test
    void addonShallowOverworldVeinReceivesCoastalReserveHeights() {
        var sample = GTOreVeins.OVERWORLD_VEINS.get(0);
        var addonShallow = new OreVein(
                "addon_shallow_coastal_test",
                30,
                90,
                24,
                4,
                16,
                sample.top(),
                sample.bottom(),
                sample.between(),
                sample.spread(),
                gregtech.api.addon.worldgen.HeightCoordinates.ABSOLUTE,
                List.of());
        var deepOceanTerrain = new HeightRange(-64, 24);
        var reserve = GTOreVeins.reserveHeights(OreVeinDeclaration.OVERWORLD, addonShallow, deepOceanTerrain);
        assertTrue(reserve.isPresent());
        assertEquals(new HeightRange(-32, 22), reserve.get());

        var source = new OreSourceCatalog.Source(
                OreVeinDeclaration.OVERWORLD,
                OreSourceCatalog.Kind.VEIN,
                addonShallow.name(),
                addonShallow.heights(OreVeinDeclaration.OVERWORLD),
                "gt6ce:ore_test");
        assertEquals(new HeightRange(-32, 22), source.availableHeights(deepOceanTerrain));

        var addonDeep = new OreVein(
                "addon_deep_test",
                -40,
                10,
                24,
                4,
                16,
                sample.top(),
                sample.bottom(),
                sample.between(),
                sample.spread(),
                gregtech.api.addon.worldgen.HeightCoordinates.ABSOLUTE,
                List.of());
        assertTrue(GTOreVeins.reserveHeights(OreVeinDeclaration.OVERWORLD, addonDeep, deepOceanTerrain)
                .isEmpty());
    }

    @Test
    void rubySilverMaterialsAndVeinFollowClosedProcessingLoop() {
        GTMaterial pyrargyrite = GTMaterialRegistry.requireInstalled("Pyrargyrite");
        GTMaterial proustite = GTMaterialRegistry.requireInstalled("Proustite");
        GTMaterial silver = GTMaterialRegistry.requireInstalled("Silver");

        assertEquals(9904, pyrargyrite.getId());
        assertEquals(9905, proustite.getId());
        assertEquals(silver, pyrargyrite.getTargetSmeltingMaterial().resolve());
        assertEquals(silver, proustite.getTargetSmeltingMaterial().resolve());
        assertEquals(gregtech.api.material.GTValues.U3, pyrargyrite.getTargetSmeltingAmount());
        assertEquals(gregtech.api.material.GTValues.U3, proustite.getTargetSmeltingAmount());

        assertTrue(gregtech.engine.material.MaterialInfoRegistry.hasProcessingFlag(
                pyrargyrite, gregtech.engine.material.MaterialProcessingFlag.BLACKLISTED_SMELTER));
        assertTrue(gregtech.engine.material.MaterialInfoRegistry.hasProcessingFlag(
                proustite, gregtech.engine.material.MaterialProcessingFlag.BLACKLISTED_SMELTER));
        assertFalse(gregtech.engine.material.MaterialInfoRegistry.hasProcessingFlag(
                pyrargyrite, gregtech.engine.material.MaterialProcessingFlag.WASH_MERCURY));
        assertFalse(gregtech.engine.material.MaterialInfoRegistry.hasProcessingFlag(
                proustite, gregtech.engine.material.MaterialProcessingFlag.WASH_MERCURY));

        assertEquals(
                silver,
                gregtech.content.recipe.SourceOreWashingRules.selectByproduct(
                        pyrargyrite,
                        pyrargyrite.getByProducts().stream()
                                .map(GTMaterial::resolve)
                                .toList(),
                        candidate -> gregtech.engine.material.MaterialInfoRegistry.hasProcessingFlag(
                                candidate, gregtech.engine.material.MaterialProcessingFlag.WASH_MERCURY),
                        candidate -> true));
        assertEquals(
                silver,
                gregtech.content.recipe.SourceOreWashingRules.selectByproduct(
                        proustite,
                        proustite.getByProducts().stream()
                                .map(GTMaterial::resolve)
                                .toList(),
                        candidate -> gregtech.engine.material.MaterialInfoRegistry.hasProcessingFlag(
                                candidate, gregtech.engine.material.MaterialProcessingFlag.WASH_MERCURY),
                        candidate -> true));

        OreVein vein = GTOreVeins.OVERWORLD_VEINS.stream()
                .filter(v -> "ruby_silver".equals(v.name()))
                .findFirst()
                .orElseThrow();
        assertEquals(List.of("Andesite", "Tuff"), vein.hostRocks());
        assertEquals(pyrargyrite, vein.top().resolve());
        assertEquals(proustite, vein.bottom().resolve());
        assertEquals(pyrargyrite, vein.between().resolve());
        assertEquals("Galena", vein.spread().resolve().getName());

        var catalog = OreSourceCatalog.current();
        assertFalse(catalog.sources(pyrargyrite).isEmpty());
        assertFalse(catalog.sources(proustite).isEmpty());
    }

    private static Set<String> buildValidHosts() {
        var hosts = new HashSet<>(List.of("Stone", "Granite", "Diorite", "Andesite", "Basalt", "Deepslate", "Tuff"));
        for (StoneType type : StoneType.values()) hosts.add(type.material().getName());
        return hosts;
    }

    private static Map<String, List<String>> sampleOverworldChunks(List<OreVein> veins, long seed, List<int[]> chunks) {
        var result = new HashMap<String, List<String>>();
        for (int[] chunk : chunks) {
            int minX = chunk[0] << 4, maxX = minX + 15;
            int minZ = chunk[1] << 4, maxZ = minZ + 15;
            var entries = new ArrayList<String>();
            for (Center c : OreVeinLayout.overworldCentersInArea(
                    seed, veins, OreVeinSettings.DEFAULTS, minX, minZ, maxX, maxZ)) {
                var body = c.body(c.vein().heights(OreVeinDeclaration.OVERWORLD));
                if (body == null) continue;
                int clampedX = Math.max(minX, Math.min(maxX, c.x()));
                int clampedZ = Math.max(minZ, Math.min(maxZ, c.z()));
                var col = body.column(clampedX, clampedZ);
                var sample = col == null ? null : col.sample(body.centerY());
                entries.add(c.vein().name() + "@" + c.x() + "," + body.centerY() + "," + c.z() + ":"
                        + (sample == null ? "none" : sample.role() + "/" + sample.small()));
            }
            result.put(chunk[0] + "," + chunk[1], entries);
        }
        return result;
    }
}
