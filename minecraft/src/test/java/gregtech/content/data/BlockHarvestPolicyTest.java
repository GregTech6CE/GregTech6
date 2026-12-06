package gregtech.content.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.mod.ModData;
import gregtech.content.tool.ElectricToolCatalog;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Pure policy checks for source block harvest properties, wooden-hull precedence, tags and powered quality bonus. */
class BlockHarvestPolicyTest {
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
    @CsvSource({
        "smelting_crucible_ad, pickaxe, Ad, false",
        "mold_ad, pickaxe, Ad, true",
        "mold_basin_ad, pickaxe, Ad, false",
        "crucible_crossing_ad, pickaxe, Ad, false",
        "crucible_faucet_ad, pickaxe, Ad, true",
        "smelting_crucible_steel, pickaxe, Steel, false",
        "steam_boiler_titanium, wrench, Ti, false",
        "axle_wood_1, axe, WoodTreated, true",
        "axle_steel_1, wrench, Steel, false"
    })
    void sourceBlockHarvestMatchesMaterialQualityAndHandPolicy(
            String path, String tool, String material, boolean handHarvestable) {
        var params = SourceBlockProperties.block(path).orElseThrow();
        assertEquals(tool, params.tool());
        assertEquals(GTMaterialRegistry.get(material).getToolQuality(), params.level());
        assertEquals(handHarvestable, params.handHarvestable());
    }

    @Test
    void basicMachineExplicitLevelsAndPoweredBonusStayExact() {
        var mixer = SourceBlockProperties.basic("mixer", 1).orElseThrow();
        assertEquals("wrench", mixer.tool());
        assertEquals(GTMaterialRegistry.get("Bronze").getToolQuality(), mixer.level());
        assertFalse(mixer.handHarvestable());
        var hopper = SourceBlockProperties.block("hopper_titanium").orElseThrow();
        assertEquals("wrench", hopper.tool());
        assertEquals(0, hopper.level());
        var mortar = SourceBlockProperties.block("mortar_block").orElseThrow();
        assertEquals(0, mortar.level());
        assertTrue(mortar.handHarvestable());
        for (var lv : List.of("electric_wrench", "electric_mining_drill"))
            assertEquals(0, ElectricToolCatalog.get(lv).quality());
        for (var mv : List.of("electric_wrench_mv", "electric_mining_drill_mv"))
            assertEquals(1, ElectricToolCatalog.get(mv).quality());
        for (var hv : List.of("electric_wrench_hv", "electric_mining_drill_hv"))
            assertEquals(1, ElectricToolCatalog.get(hv).quality());
    }

    @Test
    void woodenHullsOverrideMetalMachineryAndAllToolTagsResolve() {
        for (var wood : List.of("axle_wood_1", "gearbox_wood", "chest_wood"))
            assertTrue(BlockHarvestNames.woodenHull(wood));
        for (var metal : List.of("axle_steel_1", "smelting_crucible_ad"))
            assertFalse(BlockHarvestNames.woodenHull(metal));
        assertEquals("minecraft:mineable/pickaxe", BlockHarvestPolicy.tag(BlockHarvestPolicy.Tool.PICKAXE));
        assertEquals("gt6ce:mineable/wrench", BlockHarvestPolicy.tag(BlockHarvestPolicy.Tool.WRENCH));
        assertEquals("gt6ce:mineable/wire_cutter", BlockHarvestPolicy.tag(BlockHarvestPolicy.Tool.CUTTER));
        for (var tool : BlockHarvestPolicy.Tool.values())
            assertFalse(BlockHarvestPolicy.tag(tool).isBlank());
    }
}
