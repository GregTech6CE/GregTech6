package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.api.energy.EnergyType;
import gregtech.api.machine.MachineFace;
import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.content.data.BasicMachineCraftingRecipes;
import gregtech.content.data.MachineRecipeMapDefinitions;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.SourceBlockProperties;
import gregtech.content.machine.BasicMachineCatalog;
import gregtech.content.material.MaterialTestFixture;
import gregtech.content.recipe.ArcWeldingRules.GasRoute;
import gregtech.content.recipe.ArcWeldingRules.ShieldingTier;
import gregtech.engine.machine.BasicMachineParameters;
import gregtech.engine.machine.OrthogonalMachineModels;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialInfoRegistry;
import gregtech.engine.material.MaterialProcessingFlag;
import gregtech.engine.recipe.data.JsonMaps;
import gregtech.engine.resource.StackGroupCatalog;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class ArcWeldingRulesTest {
    @BeforeAll
    static void bootstrapMaterials() {
        MaterialTestFixture.ensureInitialized();
    }

    @Test
    void shieldingTiersClassifyCo2InertAndLaserOnlyMaterials() {
        for (String name : List.of(
                "Iron",
                "WroughtIron",
                "Steel",
                "SteelGalvanized",
                "Copper",
                "AnnealedCopper",
                "Bronze",
                "Brass",
                "Invar",
                "Lead",
                "Tin")) {
            GTMaterial mat = GTMaterialRegistry.get(name);
            assertNotNull(mat, "material missing: " + name);
            assertEquals(ShieldingTier.CO2_OR_INERT, ArcWeldingRules.shieldingTier(mat), name);
            assertEquals(List.of(GasRoute.CO2, GasRoute.INERT), ArcWeldingRules.gasRoutes(mat), name);
        }

        for (String name : List.of("Aluminium", "StainlessSteel", "Chromium", "Titanium", "Tungstensteel")) {
            GTMaterial mat = GTMaterialRegistry.get(name);
            assertNotNull(mat, "material missing: " + name);
            assertEquals(ShieldingTier.INERT_ONLY, ArcWeldingRules.shieldingTier(mat), name);
            assertEquals(List.of(GasRoute.INERT), ArcWeldingRules.gasRoutes(mat), name);
        }

        for (String name : List.of("Tungsten", "Ta4HfC5", "Adamantium", "Wood", "Diamond")) {
            GTMaterial mat = GTMaterialRegistry.get(name);
            assertNotNull(mat, "material missing: " + name);
            assertEquals(ShieldingTier.LASER_ONLY, ArcWeldingRules.shieldingTier(mat), name);
            assertFalse(ArcWeldingRules.isWeldable(mat), name);
            assertTrue(ArcWeldingRules.gasRoutes(mat).isEmpty(), name);
        }
    }

    @Test
    void welderFamilyFilterExcludesRotorsAndKeepsOtherRows() {
        long rotors = WelderFamilyRecipeRows.ROWS.stream()
                .filter(row -> row.output() == MaterialPrefix.rotor)
                .count();
        assertTrue(rotors > 0, "WelderFamilyRecipeRows must still contain rotor rows for Laser Welder");
        for (var row : WelderFamilyRecipeRows.ROWS) {
            assertEquals(row.output() != MaterialPrefix.rotor, ArcWeldingRules.allowsWelderRow(row));
        }
        assertEquals(4, ArcWeldingRules.MULTI_PLATE_ROWS.size());
        assertEquals(
                MaterialPrefix.plateDouble,
                ArcWeldingRules.MULTI_PLATE_ROWS.get(0).output());
        assertEquals(
                MaterialPrefix.plateQuintuple,
                ArcWeldingRules.MULTI_PLATE_ROWS.get(3).output());
    }

    @Test
    void arcWelderIsFasterThanLaserWelderAndInertGasBeatsCo2() {
        GTMaterial steel = GTMaterialRegistry.get("Steel");
        GTMaterial copper = GTMaterialRegistry.get("Copper");
        long casingUnits = 8L * GTValues.U;

        long laserSteel = 64L * 8L * (steel.getToolQuality() + 1L);
        long arcSteelCo2 = ArcWeldingRules.ticks(steel, casingUnits, GasRoute.CO2);
        long arcSteelInert = ArcWeldingRules.ticks(steel, casingUnits, GasRoute.INERT);
        assertTrue(arcSteelCo2 * 2 < laserSteel, "hard steel casing should be >2x faster than Laser Welder");
        assertTrue(arcSteelInert < arcSteelCo2, "inert shielding gas grants speed bonus over CO2");

        assertTrue(MaterialInfoRegistry.hasProcessingFlag(copper, MaterialProcessingFlag.FURNACE));
        long laserCopper = 16L * 8L;
        long arcCopperCo2 = ArcWeldingRules.ticks(copper, casingUnits, GasRoute.CO2);
        long arcCopperInert = ArcWeldingRules.ticks(copper, casingUnits, GasRoute.INERT);
        assertTrue(arcCopperCo2 < laserCopper);
        assertTrue(arcCopperInert < arcCopperCo2);

        assertEquals(200, ArcWeldingRules.gasAmountMb(casingUnits, GasRoute.CO2));
        assertEquals(80, ArcWeldingRules.gasAmountMb(casingUnits, GasRoute.INERT));
        assertTrue(ArcWeldingRules.wallTicks(GasRoute.INERT) < ArcWeldingRules.wallTicks(GasRoute.CO2));
        assertTrue(ArcWeldingRules.wallTicks(GasRoute.CO2) < 256L);
    }

    @Test
    void arcWelderCatalogCoversFiveEuTiersFacesCraftingAndHarvestProps() {
        List<BasicMachineParameters> tiers = BasicMachineCatalog.specifications().stream()
                .filter(entry -> entry.machineName().equals("arcwelder"))
                .toList();
        assertEquals(5, tiers.size(), "LV..IV arcwelder must register 5 tiers");
        assertEquals(1, MachineRecipeMapDefinitions.ArcWelder.minimumFluidInputs);

        int[] expectedParallel = {1, 2, 4, 8, 16};
        String[] expectedIds = {
            "arcwelder_galvanized_steel",
            "arcwelder_aluminium",
            "arcwelder_stainless_steel",
            "arcwelder_chromium",
            "arcwelder_titanium"
        };
        for (int i = 0; i < 5; i++) {
            BasicMachineParameters entry = tiers.get(i);
            assertEquals(expectedIds[i], entry.id());
            assertEquals(EnergyType.EU, entry.energy().type());
            assertEquals(i + 1, entry.energy().tier());
            assertEquals(expectedParallel[i], entry.options().parallelLimit());
            assertEquals(
                    Set.of(MachineFace.TOP, MachineFace.LEFT),
                    entry.faceConfig().itemInputs());
            assertEquals(MachineFace.LEFT, entry.faceConfig().itemAutoInput());
            assertEquals(Set.of(MachineFace.RIGHT), entry.faceConfig().itemOutputs());
            assertEquals(MachineFace.RIGHT, entry.faceConfig().itemAutoOutput());
            assertEquals(
                    Set.of(MachineFace.LEFT, MachineFace.TOP),
                    entry.faceConfig().fluidInputs());
            assertEquals(MachineFace.TOP, entry.faceConfig().fluidAutoInput());
            assertEquals(Set.of(MachineFace.BACK), entry.faceConfig().energyInputs());
            assertNotNull(BasicMachineCraftingRecipes.arcWelder(i + 1));
            assertEquals(20601 + i, BasicMachineCatalog.sourceId("arcwelder", i + 1));
            assertTrue(SourceBlockProperties.basic("arcwelder", i + 1).isPresent());
        }

        // EMI stack group lists Arc Welders strictly in LV -> MV -> HV -> EV -> IV order.
        var group = StackGroupCatalog.entry("functional_arcwelder");
        assertNotNull(group);
        assertEquals(
                List.of(
                        "item:gt6ce:arcwelder_galvanized_steel",
                        "item:gt6ce:arcwelder_aluminium",
                        "item:gt6ce:arcwelder_stainless_steel",
                        "item:gt6ce:arcwelder_chromium",
                        "item:gt6ce:arcwelder_titanium"),
                group.contents());

        // Three-state orthogonal machine models use distinct idle / running / active front overlays.
        var idleModel = OrthogonalMachineModels.get("block/machine/basic/arcwelder");
        var runningModel = OrthogonalMachineModels.get("block/machine/basic/arcwelder_running");
        var activeModel = OrthogonalMachineModels.get("block/machine/basic/arcwelder_active");
        assertNotNull(idleModel);
        assertNotNull(runningModel);
        assertNotNull(activeModel);
        assertEquals("basicmachines/arcwelder/overlay/front", idleModel.overlayFace(2));
        assertEquals("basicmachines/arcwelder/overlay_running/front", runningModel.overlayFace(2));
        assertEquals("basicmachines/arcwelder/overlay_active/front", activeModel.overlayFace(2));
    }

    @Test
    void phase2AndPhase3LocalizationKeysExistInBothEnglishAndChinese() throws Exception {
        Map<String, Object> en = loadLang("/assets/gt6ce/lang/en_us.json");
        Map<String, Object> zh = loadLang("/assets/gt6ce/lang/zh_cn.json");
        List<String> keys = List.of(
                "block.gt6ce.arcwelder_galvanized_steel",
                "block.gt6ce.arcwelder_aluminium",
                "block.gt6ce.arcwelder_stainless_steel",
                "block.gt6ce.arcwelder_chromium",
                "block.gt6ce.arcwelder_titanium",
                "emi.group.gt6ce.functional_arcwelder",
                "gt.recipe.arcwelder",
                "tag.fluid.gt6ce.inert_shielding_gases",
                "jade.gt6ce.omni.auto_hammer_strike_mode",
                "jade.gt6ce.omni.auto_hammer_strike_contact_face",
                "jade.gt6ce.omni.auto_hammer_strike_force_top",
                "jade.gt6ce.omni.auto_hammer_strike_force_small",
                "jade.gt6ce.omni.auto_hammer_strike_force_big",
                "jade.gt6ce.omni.auto_hammer_readiness_mode",
                "jade.gt6ce.omni.auto_hammer_readiness_non_empty",
                "jade.gt6ce.omni.auto_hammer_readiness_single_slot",
                "jade.gt6ce.omni.auto_hammer_readiness_both_slots",
                "tooltip.gt6ce.auto_hammer.screwdriver",
                "tooltip.gt6ce.auto_hammer.monkey_wrench");
        for (String key : keys) {
            assertInstanceOf(String.class, en.get(key), "Missing en_us key: " + key);
            assertFalse(((String) en.get(key)).isBlank(), "Blank en_us key: " + key);
            assertInstanceOf(String.class, zh.get(key), "Missing zh_cn key: " + key);
            assertFalse(((String) zh.get(key)).isBlank(), "Blank zh_cn key: " + key);
        }
    }

    private static Map<String, Object> loadLang(String resource) throws Exception {
        try (var stream = ArcWeldingRulesTest.class.getResourceAsStream(resource)) {
            assertNotNull(stream, "Missing resource: " + resource);
            return JsonMaps.object(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        }
    }
}
