package gregtech.content.cover;

import java.util.Set;

/** GT6 {@code ICover#isOpaque}: covers that physically shield their machine face from environmental hazards. */
public final class CoverEnvironmentRules {
    /**
     * Cover behaviour ids whose upstream implementations are opaque: {@code AbstractCoverDefault} texture/canvas/plate
     * covers (including {@code CoverCrafting}, blank and warning covers) plus the three attachments that explicitly
     * override {@code ICover#isOpaque} ({@code CoverDrain}, {@code CoverVent}, {@code CoverSelectorButtonPanel}).
     */
    private static final Set<String> OPAQUE = Set.of(
            "material_plate_cover",
            "decorative_panel",
            "panel_asphalt",
            "canvas_cover",
            "blank_cover",
            "crafting_table_cover",
            "warning_cover",
            "drain",
            "air_vent",
            "button_panel_selector");

    private CoverEnvironmentRules() {}

    public static boolean isOpaque(String behaviour) {
        return behaviour != null && OPAQUE.contains(behaviour);
    }
}
