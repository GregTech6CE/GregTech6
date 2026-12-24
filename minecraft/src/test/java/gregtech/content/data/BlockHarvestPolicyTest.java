package gregtech.content.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import gregtech.api.material.GTMaterial;
import gregtech.content.tool.ElectricToolCatalog;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Per-function unit tests for harvest level clamping, wooden-hull precedence, tags, and electric tool quality. */
class BlockHarvestPolicyTest {
    @Test
    void sourceBlockParamsLevelPrefersNonNegativeExplicitLevelAndClamps() {
        GTMaterial material = mock(GTMaterial.class);
        assertEquals(0, new SourceBlockProperties.Params(1, "wrench", material, 0, false).level());
        assertEquals(3, new SourceBlockProperties.Params(2, "pickaxe", material, 3, false).level());
        assertEquals(15, new SourceBlockProperties.Params(3, "pickaxe", material, 20, false).level());
        verifyNoInteractions(material);
    }

    @Test
    void sourceBlockParamsLevelFallsBackToMaterialToolQualityAndClamps() {
        GTMaterial low = mock(GTMaterial.class);
        when(low.getToolQuality()).thenReturn(-2);
        GTMaterial mid = mock(GTMaterial.class);
        when(mid.getToolQuality()).thenReturn(4);
        GTMaterial high = mock(GTMaterial.class);
        when(high.getToolQuality()).thenReturn(25);

        assertEquals(0, new SourceBlockProperties.Params(1, "pickaxe", low, -1, false).level());
        assertEquals(4, new SourceBlockProperties.Params(2, "pickaxe", mid, -1, false).level());
        assertEquals(15, new SourceBlockProperties.Params(3, "pickaxe", high, -1, false).level());
    }

    @Test
    void electricToolCatalogQualitiesMatchTierBonus() {
        for (var lv : List.of("electric_wrench", "electric_mining_drill")) {
            assertEquals(0, ElectricToolCatalog.get(lv).quality());
        }
        for (var mv : List.of("electric_wrench_mv", "electric_mining_drill_mv")) {
            assertEquals(1, ElectricToolCatalog.get(mv).quality());
        }
        for (var hv : List.of("electric_wrench_hv", "electric_mining_drill_hv", ElectricToolCatalog.JACKHAMMER_HV_ID)) {
            assertEquals(1, ElectricToolCatalog.get(hv).quality());
        }
    }

    @Test
    void woodenHullMatchesWoodMachineryAndExcludesMetal() {
        for (var wood : List.of("axle_wood_1", "gearbox_wood", "chest_wood")) {
            assertTrue(BlockHarvestNames.woodenHull(wood));
        }
        for (var metal : List.of("axle_steel_1", "smelting_crucible_ad")) {
            assertFalse(BlockHarvestNames.woodenHull(metal));
        }
    }

    @Test
    void tagMapsEveryHarvestToolToNonBlankTag() {
        assertEquals("minecraft:mineable/pickaxe", BlockHarvestPolicy.tag(BlockHarvestPolicy.Tool.PICKAXE));
        assertEquals("gt6ce:mineable/wrench", BlockHarvestPolicy.tag(BlockHarvestPolicy.Tool.WRENCH));
        assertEquals("gt6ce:mineable/wire_cutter", BlockHarvestPolicy.tag(BlockHarvestPolicy.Tool.CUTTER));
        for (var tool : BlockHarvestPolicy.Tool.values()) {
            assertFalse(BlockHarvestPolicy.tag(tool).isBlank());
        }
    }
}
