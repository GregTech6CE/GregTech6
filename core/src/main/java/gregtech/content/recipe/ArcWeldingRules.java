package gregtech.content.recipe;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialProperty;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.recipe.WelderFamilyRecipeRows.Row;
import gregtech.engine.material.MaterialInfoRegistry;
import gregtech.engine.material.MaterialProcessingFlag;
import java.util.List;
import java.util.Set;

/**
 * Pure domain rules for the EU Arc Welder (LV–IV): shielding gas classification, direct multi-plate
 * welding rows, shared WelderFamily filtering, and duration/gas scaling.
 *
 * <p>Ultra-refractory metals ({@code >= 3000 K}), rotors, and dense multiblock metal walls remain
 * exclusive to the LU Laser Welder.
 */
public final class ArcWeldingRules {
    public static final long BASE_EUT = 32L;
    public static final int ULTRA_REFRACTORY_KELVIN = 3000;
    public static final int CO2_MB_PER_UNIT = 25;
    public static final int INERT_MB_PER_UNIT = 10;
    public static final String INERT_GAS_TAG_PATH = "inert_shielding_gases";

    public enum ShieldingTier {
        /** Excluded from the Arc Welder; remains exclusive to the LU Laser Welder. */
        LASER_ONLY,
        /** Reactive or high-alloy metals requiring Argon or Helium inert shielding gas. */
        INERT_ONLY,
        /** Early/mid structural metals weldable with CO2 (LV+) or inert gas (HV+ bonus). */
        CO2_OR_INERT
    }

    public enum GasRoute {
        CO2,
        INERT
    }

    /** Direct multi-plate welding rows unique to the Arc Welder (plate x2..5 -> plateDouble..Quintuple). */
    public static final List<Row> MULTI_PLATE_ROWS = List.of(
            new Row(MaterialPrefix.plate, 2, null, 0, 2, MaterialPrefix.plateDouble, null),
            new Row(MaterialPrefix.plate, 3, null, 0, 3, MaterialPrefix.plateTriple, null),
            new Row(MaterialPrefix.plate, 4, null, 0, 4, MaterialPrefix.plateQuadruple, null),
            new Row(MaterialPrefix.plate, 5, null, 0, 5, MaterialPrefix.plateQuintuple, null));

    /**
     * Non-reactive early/mid structural, copper-alloy, solder, and coinage metals compatible with
     * CO2 (MAG) shielding gas in LV–MV. Aluminium alloys, stainless/high-Cr steels, titanium,
     * tungstensteel, and other reactive/high-tier metals require Argon/Helium (MIG) inert gas.
     */
    private static final Set<String> CO2_COMPATIBLE = Set.of(
            "AnnealedCopper",
            "Antimony",
            "ArsenicBronze",
            "ArsenicCopper",
            "BatteryAlloy",
            "Bismuth",
            "BismuthBronze",
            "BlackBronze",
            "BlackSteel",
            "BlueAlloy",
            "BlueSteel",
            "Brass",
            "Bronze",
            "CastIron",
            "CdInAgAlloy",
            "CobaltBrass",
            "ConductiveIron",
            "Constantan",
            "Copper",
            "DamascusSteel",
            "ElectricalSteel",
            "ElectrotineAlloy",
            "Electrum",
            "Gold",
            "Gold198",
            "Invar",
            "Iron",
            "IronMagnetic",
            "Ironwood",
            "Lead",
            "Lumium",
            "Manganese",
            "Nickel",
            "NikolineAlloy",
            "RedAlloy",
            "RedSteel",
            "RedstoneAlloy",
            "RoseGold",
            "Signalum",
            "Silver",
            "SolderingAlloy",
            "Soularium",
            "Steel",
            "SteelGalvanized",
            "SteelMagnetic",
            "SterlingSilver",
            "Tin",
            "TinAlloy",
            "VibrantAlloy",
            "WroughtIron",
            "Zinc");

    private ArcWeldingRules() {}

    public static ShieldingTier shieldingTier(GTMaterial material) {
        if (material == null) return ShieldingTier.LASER_ONLY;
        GTMaterial resolved = material.resolve();
        if (resolved == null
                || !resolved.isValid()
                || !resolved.has(MaterialProperty.SMITHABLE)
                || resolved.has(MaterialProperty.FLAMMABLE)
                || resolved.has(MaterialProperty.ANTIMATTER)) {
            return ShieldingTier.LASER_ONLY;
        }
        if (resolved.getMeltingPoint() >= ULTRA_REFRACTORY_KELVIN) {
            return ShieldingTier.LASER_ONLY;
        }
        return CO2_COMPATIBLE.contains(resolved.getName()) ? ShieldingTier.CO2_OR_INERT : ShieldingTier.INERT_ONLY;
    }

    public static boolean isWeldable(GTMaterial material) {
        return shieldingTier(material) != ShieldingTier.LASER_ONLY;
    }

    public static List<GasRoute> gasRoutes(GTMaterial material) {
        return switch (shieldingTier(material)) {
            case CO2_OR_INERT -> List.of(GasRoute.CO2, GasRoute.INERT);
            case INERT_ONLY -> List.of(GasRoute.INERT);
            case LASER_ONLY -> List.of();
        };
    }

    /** Single-source filter over {@link WelderFamilyRecipeRows#ROWS}: rotors stay laser-exclusive. */
    public static boolean allowsWelderRow(Row row) {
        return row != null && row.output() != MaterialPrefix.rotor;
    }

    /**
     * Arc Welder duration in ticks at {@link #BASE_EUT} (32 EU/t).
     *
     * <p>Easy-heatable metals run at 12 ticks/U (vs 16 ticks/U in the Laser Welder); hard metals
     * drop the Laser Welder's 64x penalty to 16x per {@code (toolQuality + 1)}. Inert shielding
     * gas grants an additional 25 % speed bonus.
     */
    public static long ticks(GTMaterial material, long materialUnits, GasRoute gas) {
        boolean easyHeatable = MaterialInfoRegistry.hasProcessingFlag(material, MaterialProcessingFlag.FURNACE);
        long multiplier = easyHeatable ? 12L : 16L * (Math.max(0, material.getToolQuality()) + 1L);
        long co2Ticks = Math.max(1L, (Math.max(1L, materialUnits) * multiplier + GTValues.U - 1) / GTValues.U);
        return gas == GasRoute.INERT ? Math.max(1L, (co2Ticks * 3L + 3L) / 4L) : co2Ticks;
    }

    /** Non-dense multiblock wall duration (faster than Laser Welder's 256 ticks). */
    public static long wallTicks(GasRoute gas) {
        return gas == GasRoute.INERT ? 120L : 160L;
    }

    /** Shielding gas volume in mB scaled by whole material units. */
    public static int gasAmountMb(long materialUnits, GasRoute gas) {
        long wholeUnits = Math.max(1L, (Math.max(1L, materialUnits) + GTValues.U - 1) / GTValues.U);
        int perUnit = gas == GasRoute.CO2 ? CO2_MB_PER_UNIT : INERT_MB_PER_UNIT;
        return Math.toIntExact(wholeUnits * perUnit);
    }
}
