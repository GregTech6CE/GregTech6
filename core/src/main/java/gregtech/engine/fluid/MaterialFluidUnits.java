package gregtech.engine.fluid;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialProperty;
import gregtech.content.data.FluidCatalog;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialInfoRegistry;
import gregtech.engine.material.MaterialProcessingFlag;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Canonical material-to-fluid phase bindings and exact material-unit to millibucket ratios.
 *
 * <p>GT6 uses {@code 144 mB/U} for standard molten materials and {@code 1000 mB/U} for standard
 * liquids/gases, with explicit exceptions such as Alumina ({@code 504 mB/U}), Blaze
 * ({@code 1296 mB/U}), ConstructionFoam ({@code 100 mB/U}), and Lava ({@code 1000 mB / 9 U}).</p>
 */
public final class MaterialFluidUnits {
    private static final long U = GTValues.U;

    public record Binding(
            String phase, String fluidField, String registryName, long referenceUnits, int referenceMillibuckets) {
        public Binding {
            Objects.requireNonNull(phase, "phase");
            Objects.requireNonNull(fluidField, "fluidField");
            Objects.requireNonNull(registryName, "registryName");
            if (phase.isBlank() || fluidField.isBlank() || registryName.isBlank())
                throw new IllegalArgumentException("Blank material fluid binding field");
            if (referenceUnits <= 0 || referenceMillibuckets <= 0)
                throw new IllegalArgumentException("Non-positive material fluid ratio");
        }
    }

    private record Key(String material, String phase) {}

    private static final Map<Key, Binding> EXPLICIT = buildExplicit();

    private MaterialFluidUnits() {}

    private static Map<Key, Binding> buildExplicit() {
        var map = new LinkedHashMap<Key, Binding>();
        // Molten / dedicated liquid bindings with explicit GT6 unit ratios.
        put(map, "Alumina", "liquid", "GenMolten_Alumina", "molten.alumina", U, 504);
        put(map, "Glass", "liquid", "Glass", "glass", U, 144);
        put(map, "Blaze", "liquid", "Blaze", "blaze", U, 1296);
        put(map, "Plastic", "liquid", "Plastic", "molten.plastic", U, 1000);
        put(map, "Concrete", "liquid", "Concrete", "concrete", U, 144);
        put(map, "EnderPearl", "liquid", "Ender", "molten.enderpearl", U, 144);
        put(map, "Redstone", "liquid", "Redstone", "molten.redstone", U, 144);
        put(map, "Lava", "liquid", "Lava", "lava", 9 * U, 1000);
        put(map, "ConstructionFoam", "liquid", "CFoam", "ic2constructionfoam", U, 100);
        put(map, "Rubber", "liquid", "GenMolten_Rubber", "molten.rubber", U, 144);
        put(map, "Sugar", "liquid", "GenMolten_Sugar", "molten.sugar", U, 144);
        put(map, "Cheese", "liquid", "GenMolten_Cheese", "molten.cheese", U, 144);
        put(map, "Chocolate", "liquid", "GenMolten_Chocolate", "molten.chocolate", U, 144);
        put(map, "Wax", "liquid", "GenMolten_Wax", "molten.wax", U, 144);
        put(map, "WaxBee", "liquid", "GenMolten_WaxBee", "molten.waxbee", U, 144);
        put(map, "WaxParaffin", "liquid", "GenMolten_WaxParaffin", "molten.waxparaffin", U, 144);
        put(map, "WaxPlant", "liquid", "GenMolten_WaxPlant", "molten.waxplant", U, 144);
        put(map, "Cryolite", "liquid", "GenLiquid_Cryolite", "cryolite", U, 144);
        put(map, "AluminiumFluoride", "liquid", "GenLiquid_AluminiumFluoride", "aluminiumfluoride", U, 144);
        put(map, "LithiumChloride", "liquid", "GenLiquid_LithiumChloride", "lithiumchloride", U, 144);
        put(map, "LithiumChlorate", "liquid", "GenLiquid_LithiumChlorate", "lithiumchlorate", U, 144);
        put(map, "Mercury", "liquid", "Mercury", "mercury", U, 144);

        // Dedicated aqueous, organic, acid and vitriol liquids (1000 mB/U).
        put(map, "Water", "liquid", "Water", "water", U, 1000);
        put(map, "Ice", "liquid", "Ice", "ice", U, 1000);
        put(map, "Milk", "liquid", "Milk", "milk", U, 1000);
        put(map, "Honey", "liquid", "Honey", "honey", U, 1000);
        put(map, "Honeydew", "liquid", "Honeydew", "honeydew", U, 1000);
        put(map, "FishOil", "liquid", "Oil_Fish", "fishoil", U, 1000);
        put(map, "Oxygen", "liquid", "Liquid_Oxygen", "liquidoxygen", U, 1000);
        put(map, "Bromine", "liquid", "GenLiquid_Bromine", "bromine", U, 1000);
        put(map, "HeavyWater", "liquid", "GenGas_HeavyWater", "heavywater", U, 1000);
        put(map, "SemiheavyWater", "liquid", "GenGas_SemiheavyWater", "semiheavywater", U, 1000);
        put(map, "TritiatedWater", "liquid", "GenGas_TritiatedWater", "tritiatedwater", U, 1000);
        put(map, "AquaRegia", "liquid", "GenLiquid_AquaRegia", "aquaregia", U, 1000);
        put(map, "SulfuricAcid", "liquid", "GenLiquid_SulfuricAcid", "sulfuricacid", U, 1000);
        put(map, "NitricAcid", "liquid", "GenLiquid_NitricAcid", "nitricacid", U, 1000);
        put(map, "DisulfuricAcid", "liquid", "GenLiquid_DisulfuricAcid", "disulfuricacid", U, 1000);
        put(
                map,
                "HexafluorosilicicAcid",
                "liquid",
                "GenLiquid_HexafluorosilicicAcid",
                "hexafluorosilicicacid",
                U,
                1000);
        put(map, "ChloroauricAcid", "liquid", "GenLiquid_ChloroauricAcid", "chloroauricacid", U, 1000);
        put(map, "ChloroplatinicAcid", "liquid", "GenLiquid_ChloroplatinicAcid", "chloroplatinicacid", U, 1000);
        put(map, "StannicChloride", "liquid", "GenLiquid_StannicChloride", "stannicchloride", U, 1000);
        put(
                map,
                "TitaniumTetrachloride",
                "liquid",
                "GenLiquid_TitaniumTetrachloride",
                "titaniumtetrachloride",
                U,
                1000);
        put(map, "BlackVitriol", "liquid", "GenLiquid_BlackVitriol", "blackvitriol", U, 1000);
        put(map, "BlueVitriol", "liquid", "GenLiquid_BlueVitriol", "bluevitriol", U, 1000);
        put(map, "CyanVitriol", "liquid", "GenLiquid_CyanVitriol", "cyanvitriol", U, 1000);
        put(map, "GrayVitriol", "liquid", "GenLiquid_GrayVitriol", "grayvitriol", U, 1000);
        put(map, "GreenVitriol", "liquid", "GenLiquid_GreenVitriol", "greenvitriol", U, 1000);
        put(map, "PinkVitriol", "liquid", "GenLiquid_PinkVitriol", "pinkvitriol", U, 1000);
        put(map, "RedVitriol", "liquid", "GenLiquid_RedVitriol", "redvitriol", U, 1000);
        put(map, "VitriolOfClay", "liquid", "GenLiquid_VitriolOfClay", "vitriolofclay", U, 1000);
        put(map, "WhiteVitriol", "liquid", "GenLiquid_WhiteVitriol", "whitevitriol", U, 1000);

        // Standard gases (1000 mB/U).
        put(map, "Hydrogen", "gas", "Hydrogen", "hydrogen", U, 1000);
        put(map, "Deuterium", "gas", "Deuterium", "deuterium", U, 1000);
        put(map, "Helium", "gas", "Helium", "helium", U, 1000);
        put(map, "Helium3", "gas", "GenGas_Helium3", "helium3", U, 1000);
        put(map, "Fluorine", "gas", "GenGas_Fluorine", "fluorine", U, 1000);
        put(map, "Chlorine", "gas", "GenGas_Chlorine", "chlorine", U, 1000);
        put(map, "CarbonDioxide", "gas", "CarbonDioxide", "carbondioxide", U, 1000);
        put(map, "HydrochloricAcid", "gas", "GenGas_HydrochloricAcid", "hydrochloricacid", U, 1000);
        put(map, "HydrogenFluoride", "gas", "GenGas_HydrogenFluoride", "hydrogenfluoride", U, 1000);
        put(map, "NitrogenDioxide", "gas", "GenGas_NitrogenDioxide", "nitrogendioxide", U, 1000);
        put(map, "NitrogenMonoxide", "gas", "GenGas_NitrogenMonoxide", "nitrogenmonoxide", U, 1000);
        put(map, "UraniumHexafluoride", "gas", "GenGas_UraniumHexafluoride", "uraniumhexafluoride", U, 1000);
        put(map, "Uranium238Hexafluoride", "gas", "GenGas_Uranium238Hexafluoride", "uranium238hexafluoride", U, 1000);
        put(map, "Uranium235Hexafluoride", "gas", "GenGas_Uranium235Hexafluoride", "uranium235hexafluoride", U, 1000);

        return Map.copyOf(map);
    }

    private static void put(
            Map<Key, Binding> map,
            String material,
            String phase,
            String fluidField,
            String registryName,
            long referenceUnits,
            int referenceMillibuckets) {
        var key = new Key(material, phase);
        if (map.putIfAbsent(key, new Binding(phase, fluidField, registryName, referenceUnits, referenceMillibuckets))
                != null) throw new IllegalStateException("Duplicate material fluid unit binding: " + key);
    }

    /** Explicit phase binding by canonical material name (or alias when the registry is ready). */
    public static Optional<Binding> explicit(String materialName, String phase) {
        if (materialName == null || materialName.isBlank() || phase == null || phase.isBlank()) return Optional.empty();
        var direct = EXPLICIT.get(new Key(materialName, phase));
        if (direct != null) return Optional.of(direct);
        if (GTMaterialRegistry.registrationPhase() == GTMaterialRegistry.RegistrationPhase.READY) {
            GTMaterial resolved = GTMaterialRegistry.get(materialName);
            if (resolved.isValid()) {
                return Optional.ofNullable(
                        EXPLICIT.get(new Key(resolved.resolve().getName(), phase)));
            }
        }
        return Optional.empty();
    }

    /** Explicit phase binding for a material instance. */
    public static Optional<Binding> explicit(GTMaterial material, String phase) {
        if (material == null || !material.isValid() || phase == null || phase.isBlank()) return Optional.empty();
        return Optional.ofNullable(EXPLICIT.get(new Key(material.resolve().getName(), phase)));
    }

    /**
     * Resolves the canonical liquid/molten fluid phase produced by thermal recycling (Melter/Smelter).
     *
     * <p>Uses explicit unit bindings first. Otherwise the material must allow its registered
     * molten or ambient liquid as a thermal recycling output.</p>
     */
    public static Optional<Binding> thermalLiquid(GTMaterial target) {
        if (target == null || !target.isValid()) return Optional.empty();
        GTMaterial resolved = target.resolve();
        if (!resolved.isValid() || resolved.has(MaterialProperty.ANTIMATTER)) return Optional.empty();

        var explicitBinding = EXPLICIT.get(new Key(resolved.getName(), "liquid"));
        if (explicitBinding != null) {
            return FluidCatalog.get(explicitBinding.fluidField()) != null
                    ? Optional.of(explicitBinding)
                    : Optional.empty();
        }

        if (MaterialInfoRegistry.hasProcessingFlag(resolved, MaterialProcessingFlag.THERMAL_MOLTEN)) {
            String field = FluidCatalog.canonicalField("GenMolten_" + resolved.getName());
            var entry = FluidCatalog.get(field);
            if (entry != null && !entry.gas()) {
                var ratio = MoltenMaterialUnits.ratio(resolved);
                return Optional.of(new Binding(
                        "liquid",
                        field,
                        entry.registryName(),
                        Math.multiplyExact(U, ratio.materialUnits()),
                        ratio.millibucketsPerUnit()));
            }
        }

        if (!MaterialInfoRegistry.hasProcessingFlag(resolved, MaterialProcessingFlag.THERMAL_LIQUID))
            return Optional.empty();
        String field = FluidCatalog.canonicalField("GenLiquid_" + resolved.getName());
        var entry = FluidCatalog.get(field);
        return entry != null && !entry.gas()
                ? Optional.of(new Binding("liquid", field, entry.registryName(), U, 1000))
                : Optional.empty();
    }
}
