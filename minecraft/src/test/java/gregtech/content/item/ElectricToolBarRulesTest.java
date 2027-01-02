package gregtech.content.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.material.GTMaterial;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.MaterialPrefixes;
import gregtech.engine.material.MaterialTagNames;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Pure unit tests for {@link ElectricToolItem} dual-bar visibility/width rules and electric tool tag conventions. */
final class ElectricToolBarRulesTest {
    @BeforeAll
    static void initPrefixes() {
        MaterialPrefixes.bootstrap();
    }

    @Test
    void unwornToolsShowChargeOnlyBetweenEmptyAndFull() {
        assertFalse(ElectricToolItem.isPartiallyCharged(0L, 32_000L));
        assertTrue(ElectricToolItem.isPartiallyCharged(16_000L, 32_000L));
        assertFalse(ElectricToolItem.isPartiallyCharged(32_000L, 32_000L));
        assertFalse(ElectricToolItem.isPartiallyCharged(32_001L, 32_000L));
        assertTrue(ElectricToolItem.isPartiallyCharged(1L, 0L));
    }

    @Test
    void barWidthScalesAndClampsWithinVanillaThirteenPixelRange() {
        assertEquals(0, ElectricToolItem.barWidth(0L, 0L));
        assertEquals(0, ElectricToolItem.barWidth(100L, 0L));
        assertEquals(0, ElectricToolItem.barWidth(0L, 100L));
        assertEquals(7, ElectricToolItem.barWidth(50L, 100L));
        assertEquals(13, ElectricToolItem.barWidth(100L, 100L));
        assertEquals(13, ElectricToolItem.barWidth(200L, 100L));
        assertEquals(0, ElectricToolItem.barWidth(-5L, 100L));
    }

    @Test
    void electricToolChassisAndHeadFormsResolveCanonicalRecipeTags() {
        var steelGalvanized = new GTMaterial(1, "SteelGalvanized", "SteelGalvanized", 0xA0A0A0);
        var steel = new GTMaterial(2, "Steel", "Steel", 0x808080);

        assertEquals(
                "gt6ce:crafting_inputs/long_rods/steel_galvanized",
                MaterialTagNames.canonicalRecipeTag(
                        MaterialPrefix.stickLong.getName(), MaterialTagNames.materialName(steelGalvanized)));
        assertEquals(
                "gt6ce:tool_head_drill/steel",
                MaterialTagNames.canonicalRecipeTag(
                        MaterialPrefix.toolHeadDrill.getName(), MaterialTagNames.materialName(steel)));
        assertEquals(
                "gt6ce:plate_curved/steel_galvanized",
                MaterialTagNames.canonicalRecipeTag(
                        MaterialPrefix.plateCurved.getName(), MaterialTagNames.materialName(steelGalvanized)));
    }
}
