package gregtech.content.worldgen;

/** Tunable large-vein host-rock matching, intrusion halo and bonus-cell settings. */
public record OreVeinSettings(boolean hostMatchingEnabled, int intrusionHaloThickness, int bonusCellChance) {
    public static final int MAX_INTRUSION_HALO = 6;
    public static final OreVeinSettings DEFAULTS = new OreVeinSettings(true, 3, 8);

    public OreVeinSettings {
        intrusionHaloThickness = Math.max(0, Math.min(MAX_INTRUSION_HALO, intrusionHaloThickness));
        bonusCellChance = Math.max(0, bonusCellChance);
    }
}
