package gregtech.engine.material;

import java.util.Map;
import java.util.function.Predicate;

/** Canonical common-tag material names and the alternate spellings other mods still publish. */
public final class MaterialTagAliases {
    private MaterialTagAliases() {}

    /**
     * Pairs copied onto Forge and common tags: aluminium/aluminum, quartz/nether_quartz,
     * sulfur/sulphur, tungsten_steel/tungstensteel, wood_treated/treated_wood. The mod materials
     * follow the spelling their own mod publishes, so both mods' items land in one tag: Botania's
     * {@code elementium}, Twilight Forest's {@code fiery}, and Immersive Engineering's
     * {@code treated_wood}.
     */
    public static final Map<String, String> ALTERNATE_SPELLINGS = Map.of(
            "osmium_elemental", "osmium",
            "adamantium", "ad",
            "aluminium", "aluminum",
            "quartz", "nether_quartz",
            "sulfur", "sulphur",
            "tungsten_steel", "tungstensteel",
            "wood_treated", "treated_wood",
            "elven_elementium", "elementium",
            "fiery_steel", "fiery");

    /** Alternate material spelling for the last segment of a tag path ({@code ingots/elven_elementium}). */
    public static String alternatePath(String path) {
        return nonCollidingAlternatePath(path, ignored -> false);
    }

    /**
     * Alternate material spelling for the last segment of a tag path, returning {@code null} when
     * the alternate spelling is already owned by a distinct registered material.
     */
    public static String nonCollidingAlternatePath(String path, Predicate<String> isRegisteredMaterial) {
        int slash = path.lastIndexOf('/');
        if (slash < 0) return null;
        String alternate = nonCollidingAlternate(path.substring(slash + 1), isRegisteredMaterial);
        return alternate == null ? null : path.substring(0, slash + 1) + alternate;
    }

    /** Alternate spelling of one material name ({@code elven_elementium} → {@code elementium}). */
    public static String alternate(String materialName) {
        return ALTERNATE_SPELLINGS.get(materialName);
    }

    /**
     * Alternate spelling of one material name, returning {@code null} when that alternate name is
     * already owned by a distinct registered material.
     */
    public static String nonCollidingAlternate(String materialName, Predicate<String> isRegisteredMaterial) {
        String alternate = ALTERNATE_SPELLINGS.get(materialName);
        if (alternate == null || isRegisteredMaterial.test(alternate)) return null;
        return alternate;
    }
}
