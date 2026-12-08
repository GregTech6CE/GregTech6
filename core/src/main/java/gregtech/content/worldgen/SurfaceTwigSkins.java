package gregtech.content.worldgen;

import java.util.Map;
import java.util.Objects;

/** Maps {@link SurfaceTwigRules} wood material names to block-atlas textures and tinting mode. */
public final class SurfaceTwigSkins {
    public static final String OAK_TEXTURE = "minecraft:block/oak_log";
    public static final String TINTED_WOOD_TEXTURE = "gt6ce:block/material_icons/wood/blockplate";

    public static final Skin OAK = new Skin(OAK_TEXTURE, false);
    public static final Skin TINTED_WOOD = new Skin(TINTED_WOOD_TEXTURE, true);

    private static final Map<String, Skin> DEDICATED = Map.ofEntries(
            Map.entry("WoodOak", OAK),
            Map.entry("WoodSpruce", new Skin("minecraft:block/spruce_log", false)),
            Map.entry("WoodBirch", new Skin("minecraft:block/birch_log", false)),
            Map.entry("WoodJungle", new Skin("minecraft:block/jungle_log", false)),
            Map.entry("WoodAcacia", new Skin("minecraft:block/acacia_log", false)),
            Map.entry("WoodDarkOak", new Skin("minecraft:block/dark_oak_log", false)),
            Map.entry("WoodDead", new Skin("gt6ce:block/iconsets/log_side_dry", false)),
            Map.entry("WoodRotten", new Skin("gt6ce:block/iconsets/log_side_rotten", false)),
            Map.entry("WoodMossy", new Skin("gt6ce:block/iconsets/log_side_mossy", false)),
            Map.entry("WoodFrozen", new Skin("gt6ce:block/iconsets/log_side_frozen", false)),
            Map.entry("WoodMaple", new Skin("gt6ce:block/iconsets/log_side_maple", false)),
            Map.entry("WoodCoconut", new Skin("gt6ce:block/iconsets/log_side_coconut", false)));

    private SurfaceTwigSkins() {}

    /** Block-atlas sprite ID (without {@code textures/} or {@code .png}) and whether material RGB tinting applies. */
    public record Skin(String texture, boolean tinted) {
        public Skin {
            Objects.requireNonNull(texture, "texture");
        }

        public boolean isDefaultOak() {
            return !tinted && OAK_TEXTURE.equals(texture);
        }
    }

    /** Returns the visual skin for a material name from {@link SurfaceTwigRules#material} ({@code null} = oak). */
    public static Skin forMaterial(String materialName) {
        if (materialName == null) return OAK;
        return DEDICATED.getOrDefault(materialName, TINTED_WOOD);
    }
}
