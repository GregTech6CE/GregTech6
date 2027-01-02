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
    void headedToolsHideBarsWhenFreshEmptyOrFullAndShowDualBarsWhenWornOrPartiallyCharged() {
        // Brand-new uncharged or 100% charged stacks hide bars so creative/viewer icons stay clean.
        assertFalse(ElectricToolItem.showsDualBars(true, 0L, 0L, 32_000L));
        assertFalse(ElectricToolItem.isBarVisible(true, 0L, 0L, 32_000L));
        assertFalse(ElectricToolItem.showsDualBars(true, 0L, 32_000L, 32_000L));
        assertFalse(ElectricToolItem.isBarVisible(true, 0L, 32_000L, 32_000L));

        // Partial charge or any wear reveals dual bars.
        assertTrue(ElectricToolItem.showsDualBars(true, 0L, 16_000L, 32_000L));
        assertTrue(ElectricToolItem.isBarVisible(true, 0L, 16_000L, 32_000L));
        assertTrue(ElectricToolItem.showsDualBars(true, 1L, 32_000L, 32_000L));
        assertTrue(ElectricToolItem.isBarVisible(true, 1L, 32_000L, 32_000L));
        assertTrue(ElectricToolItem.showsDualBars(true, 1L, 0L, 32_000L));
        assertTrue(ElectricToolItem.isBarVisible(true, 1L, 0L, 32_000L));
    }

    @Test
    void headlessChassisNeverShowsDualBarsAndShowsEnergyBarOnlyWhenCharged() {
        assertFalse(ElectricToolItem.showsDualBars(false, 0L, 0L, 32_000L));
        assertFalse(ElectricToolItem.isBarVisible(false, 0L, 0L, 32_000L));
        assertFalse(ElectricToolItem.showsDualBars(false, 50L, 0L, 32_000L));
        assertFalse(ElectricToolItem.isBarVisible(false, 50L, 0L, 32_000L));

        assertFalse(ElectricToolItem.showsDualBars(false, 0L, 1L, 32_000L));
        assertTrue(ElectricToolItem.isBarVisible(false, 0L, 1L, 32_000L));
        assertFalse(ElectricToolItem.showsDualBars(false, 0L, 32_000L, 32_000L));
        assertTrue(ElectricToolItem.isBarVisible(false, 0L, 32_000L, 32_000L));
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
