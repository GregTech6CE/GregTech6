package gregtech.content.material.catalog;

import gregtech.api.addon.material.MaterialDecompositionRule;
import gregtech.api.addon.material.MaterialDecompositionRule.Route;
import gregtech.api.material.GTValues;
import gregtech.engine.material.MaterialDefinition;
import java.util.*;

/**
 * Canonical decomposition routes and explicit fluid phase bindings for material centrifuge and
 * electrolyser recipes. Registry resolution remains a native-runtime concern.
 */
public final class DecompositionMaterials {
    private DecompositionMaterials() {}

    private record Binding(String registry, long sourceUnits, long millibuckets) {}

    private record PhaseBinding(Binding liquid, Binding gas, boolean keepDust) {
        static PhaseBinding liquid(Binding liquid) {
            return new PhaseBinding(liquid, null, false);
        }

        static PhaseBinding gas(Binding gas) {
            return new PhaseBinding(null, gas, false);
        }

        static PhaseBinding liquidGas(Binding liquid, Binding gas) {
            return new PhaseBinding(liquid, gas, false);
        }

        static PhaseBinding liquidGasKept(Binding liquid, Binding gas) {
            return new PhaseBinding(liquid, gas, true);
        }
    }

    // Canonical route authority; GTMaterial properties are compatibility mirrors created after freezing.
    private static final String CENTRIFUGE_MATERIALS =
            "AluminiumAlloy AluminiumBrass Alumite AnnealedCopper AquaRegia ArsenicBronze ArsenicCopper Basalt "
                    + "BatteryAlloy BismuthBronze BlackBronze BlackSteel BlueAlloy BluePhosphorus BlueSapphire "
                    + "BlueSteel Brass Bronze CastIron CdInAgAlloy Chocolate Cinnabar CobaltBrass CobaltHexahydrate "
                    + "Coltan ConductiveIron Constantan DamascusSteel Diatomite Duranium ElectricalSteel "
                    + "ElectrotineAlloy Electrum EnderEye Enderium EnderiumBase EnergiumCyan EnergiumRed FierySteel "
                    + "Fireleaf FlamascusSteel Flint GarnetSand Glass Glowstone GreenSapphire HSSE HSSG HSSS "
                    + "HeliumNeon HydratedCoal Invar Kanthal Knightmetal Komatiite Lapis Limestone LiveRoot Lumium "
                    + "Magnalium Marble MethaneIce Netherite Nichrome NikolineAlloy Nikolite NiobiumTitanium Niter "
                    + "OilShale OrangeSapphire Osmiridium Phosphorus Pitchblende Porcelain Pumice PurpleSapphire "
                    + "QuartzSand RedAlloy RedPhosphorus RedSteel Redstone RedstoneAlloy RoseGold Ruby Sapphire "
                    + "Shale Signalum SolderingAlloy Soularium StainlessSteel SteelGalvanized Steeleaf SterlingSilver "
                    + "TantalumHafniumCarbide Thaumium TinAlloy TitaniumIridium Trinaquadalloy Trinitanium Tritanium "
                    + "TungstenCarbide Tungstensteel Ultimet VanadiumGallium VanadiumMagnetite VanadiumSteel "
                    + "Vibramantium VibraniumSilver VibraniumSteel WhitePhosphorus WroughtIron YellowSapphire";
    private static final String ELECTROLYSER_MATERIALS =
            "Almandine Alunite Amazonite Amethyst Andradite Apatite Aquamarine Asbestos Azurite BalasRuby Barite "
                    + "Bastnasite Bentonite Biotite Bixbite BlackAventurine BlackEye BlackVitriol BlueAventurine "
                    + "BlueJasper BlueTopaz Bone Bromargyrite BrownAventurine CarbonDioxide CarbonMonoxide "
                    + "CarbonTrioxide Carborundum Cassiterite CatsEye Celestine Ceramic Charcoal Chromite "
                    + "ChromiumDioxide ClayBrown ClayRed Coal CoalCoke Columbite Datolite DiduraniumTrioxide Dioptase "
                    + "DragonEye DuraniumHexaastatide DuraniumHexabromide DuraniumHexachloride DuraniumHexafluoride "
                    + "DuraniumHexaiodide Emerald EnderPearl FerrousChloride Garnierite Glauconite Glycerol Glyceryl "
                    + "Goshenite Granite GraniteBlack GraniteRed GreenAventurine GreenJasper Grossular HawksEye "
                    + "Heliodor HexafluorosilicicAcid HydrogenBorate IodineSalt Kaolinite Kyanite Lazurite Lepidolite "
                    + "Lignite LigniteCoke LithiumHydroxide Malachite Maxixe Methane Mica Monazite Morganite "
                    + "NitroCarbon NitrogenDioxide NitrogenMonoxide Obsidian OceanJasper OnyxBlack OnyxRed Opal "
                    + "Palygorskite Peridot PetroleumCoke Phosphate Phosphorite Pollucite PotassiumFeldspar "
                    + "PotassiumFluoride PotassiumHydroxide PotassiumNitrate Powellite Pyrope RainforestJasper "
                    + "RedAventurine RedJasper SaltedWater Saltwater Smithsonite Sodalite SodiumFluoride "
                    + "SodiumHydroxide SodiumNitrate Sperrylite Spessartine Spinel Spodumene Talc Tantalite Tanzanite "
                    + "TigerEye TigerIron Topaz TritaniumDioxide TritaniumHexaastatide TritaniumHexabromide "
                    + "TritaniumHexachloride TritaniumHexafluoride TritaniumHexaiodide Trona Uvarovite "
                    + "VanadiumPentoxide Vermiculite Wollastonite Wulfenite YellowAventurine YellowJasper "
                    + "YttriumBariumCuprate Zeolite Zircon";
    private static final Map<String, Set<Route>> ROUTES = routes();
    private static final Map<String, PhaseBinding> PHASES = phases();

    private static Map<String, PhaseBinding> phases() {
        var map = new LinkedHashMap<String, PhaseBinding>();
        map.put("Glass", PhaseBinding.liquid(new Binding("glass", GTValues.U, 144)));
        map.put(
                "Glowstone",
                PhaseBinding.liquidGasKept(
                        new Binding("molten.glowstone", GTValues.U, 144), new Binding("glowstone", GTValues.U, 250)));
        for (String name : List.of(
                "Redstone",
                "Nikolite",
                "Electrum",
                "SterlingSilver",
                "RoseGold",
                "Bronze",
                "BlackBronze",
                "BismuthBronze",
                "ArsenicCopper",
                "ArsenicBronze",
                "Brass",
                "CobaltBrass",
                "BlackSteel",
                "BlueSteel",
                "RedSteel",
                "DamascusSteel",
                "Tungstensteel",
                "StainlessSteel",
                "AnnealedCopper",
                "WroughtIron",
                "VanadiumSteel",
                "ElectrotineAlloy",
                "BlueAlloy",
                "RedAlloy",
                "Invar",
                "Constantan",
                "Nichrome",
                "Kanthal",
                "Magnalium",
                "Ultimet",
                "TinAlloy",
                "BatteryAlloy",
                "SolderingAlloy",
                "Ironwood",
                "Knightmetal",
                "FierySteel",
                "Thaumium",
                "Osmiridium",
                "FlamascusSteel",
                "AluminiumBrass",
                "Alumite",
                "Signalum",
                "Lumium",
                "Enderium",
                "EnderiumBase",
                "RedstoneAlloy",
                "NikolineAlloy",
                "Netherite",
                "HSSG",
                "HSSE",
                "HSSS",
                "VanadiumMagnetite")) {
            map.put(name, PhaseBinding.liquid(new Binding("molten." + name.toLowerCase(Locale.ROOT), GTValues.U, 144)));
        }
        map.put("Tritanium", PhaseBinding.liquid(new Binding("molten_tritanium", GTValues.U, 144)));
        map.put("Chocolate", PhaseBinding.liquid(shared("Chocolate", "liquid")));
        map.put("AquaRegia", PhaseBinding.liquid(new Binding("aquaregia", GTValues.U, 1000)));
        map.put(
                "HexafluorosilicicAcid",
                PhaseBinding.liquid(new Binding("hexafluorosilicicacid", GTValues.U, 1000)));
        map.put("BlackVitriol", PhaseBinding.liquid(new Binding("blackvitriol", GTValues.U, 1000)));
        map.put("HeliumNeon", PhaseBinding.gas(new Binding("heliumneon", GTValues.U, 1000)));
        // Ambient liquid/gas phase bindings used for decomposition inputs and outputs.
        map.put("Argon", PhaseBinding.gas(new Binding("argon", GTValues.U, 1000)));
        map.put("Helium", PhaseBinding.gas(shared("Helium", "gas")));
        map.put("HydrochloricAcid", PhaseBinding.gas(new Binding("hydrochloricacid", GTValues.U, 1000)));
        map.put(
                "Ice",
                PhaseBinding.liquidGas(new Binding("ice", GTValues.U, 1000), new Binding("steam", GTValues.U, 160000)));
        map.put("Magic", PhaseBinding.liquid(new Binding("mana", GTValues.U, 250)));
        map.put("Mercury", PhaseBinding.liquid(shared("Mercury", "liquid")));
        map.put("Methane", PhaseBinding.gas(new Binding("methane", GTValues.U, 1000)));
        map.put("Neon", PhaseBinding.gas(new Binding("neon", GTValues.U, 1000)));
        map.put("NitricAcid", PhaseBinding.liquid(new Binding("nitricacid", GTValues.U, 1000)));
        map.put(
                "Oxygen",
                PhaseBinding.liquidGas(
                        new Binding("liquidoxygen", GTValues.U, 1000), new Binding("oxygen", GTValues.U, 1000)));
        map.put(
                "Water",
                PhaseBinding.liquidGas(
                        new Binding("minecraft:water", GTValues.U, 1000), new Binding("steam", GTValues.U, 160000)));
        return Map.copyOf(map);
    }

    private static Binding shared(String material, String phase) {
        var binding = gregtech.engine.fluid.MaterialFluidUnits.explicit(material, phase)
                .orElseThrow(() ->
                        new IllegalStateException("Missing shared fluid binding for " + material + " / " + phase));
        return new Binding(binding.registryName(), binding.referenceUnits(), binding.referenceMillibuckets());
    }

    private static Map<String, Set<Route>> routes() {
        var result = new LinkedHashMap<String, EnumSet<Route>>();
        addRoutes(result, CENTRIFUGE_MATERIALS, Route.CENTRIFUGE);
        addRoutes(result, ELECTROLYSER_MATERIALS, Route.ELECTROLYSER);
        var immutable = new LinkedHashMap<String, Set<Route>>();
        result.forEach((name, routes) -> immutable.put(name, Set.copyOf(routes)));
        return Map.copyOf(immutable);
    }

    private static void addRoutes(Map<String, EnumSet<Route>> target, String names, Route route) {
        for (String name : names.split("\\s+")) {
            if (name.isEmpty()) continue;
            if (target.computeIfAbsent(name, ignored -> EnumSet.noneOf(Route.class))
                    .contains(route))
                throw new IllegalStateException("Duplicate decomposition route " + route + " for " + name);
            target.get(name).add(route);
        }
    }

    /** Creates the one typed decomposition value for a canonical declaration. */
    public static MaterialDecompositionRule rule(MaterialDefinition.Declaration declaration) {
        Set<Route> routes = ROUTES.getOrDefault(declaration.name(), Set.of());
        PhaseBinding phase = PHASES.get(declaration.name());
        if (phase == null && routes.isEmpty()) return null;
        List<MaterialDecompositionRule.FluidBinding> fluids = new ArrayList<>();
        if (phase != null) {
            add(fluids, MaterialDecompositionRule.Phase.LIQUID, phase.liquid());
            add(fluids, MaterialDecompositionRule.Phase.GAS, phase.gas());
        }
        return new MaterialDecompositionRule(routes, fluids, phase != null && phase.keepDust());
    }

    private static void add(
            List<MaterialDecompositionRule.FluidBinding> target,
            MaterialDecompositionRule.Phase phase,
            Binding binding) {
        if (binding != null)
            target.add(new MaterialDecompositionRule.FluidBinding(
                    phase, binding.registry(), binding.sourceUnits(), binding.millibuckets()));
    }
}
