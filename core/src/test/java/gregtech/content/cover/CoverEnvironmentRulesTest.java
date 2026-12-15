package gregtech.content.cover;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

final class CoverEnvironmentRulesTest {
    @Test
    void opaqueWhitelistMatchesUpstreamOpaqueCovers() {
        for (String behaviour : List.of(
                "material_plate_cover",
                "decorative_panel",
                "panel_asphalt",
                "canvas_cover",
                "blank_cover",
                "crafting_table_cover",
                "warning_cover",
                "drain",
                "air_vent",
                "button_panel_selector")) {
            assertTrue(CoverEnvironmentRules.isOpaque(behaviour), behaviour + " must shield its face");
        }
    }

    @Test
    void nonOpaqueAttachmentsDoNotShieldTheirFace() {
        for (String behaviour : List.of(
                "cover_pump",
                "cover_conveyor",
                "cover_robot_arm",
                "item_filter",
                "fluid_filter",
                "item_retriever_cover",
                "shutter_cover",
                "cover_redstone_torch",
                "cover_redstone_repeater",
                "cover_tag_selector",
                "manual_selector",
                "redstone_selector",
                "redstone_emitter",
                "progress_sensor",
                "energy_sensor",
                "cover_controller",
                "pressure_value")) {
            assertFalse(CoverEnvironmentRules.isOpaque(behaviour), behaviour + " must not count as opaque");
        }
        assertFalse(CoverEnvironmentRules.isOpaque(null));
        assertFalse(CoverEnvironmentRules.isOpaque(""));
        assertFalse(CoverEnvironmentRules.isOpaque("unknown_cover"));
    }
}
