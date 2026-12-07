package gregtech.content.material.catalog;

import java.util.List;

/**
 * Finite purified-acid leaching families from GT6 {@code Loader_Recipes_Ores}.
 * Material phase bindings and unit facts live in the material catalog.
 */
public final class SpecialProcessData {
    private SpecialProcessData() {}

    public enum State {
        LIQUID,
        GAS
    }

    /** The phase selects a recipe material; binding and unit facts live in the material catalog. */
    public enum Phase {
        AQUAREGIA("AquaRegia", State.LIQUID),
        BLUEVITRIOL("BlueVitriol", State.LIQUID),
        CHLOROPLATINICACID("ChloroplatinicAcid", State.LIQUID),
        CHLORINE("Chlorine", State.GAS),
        CYANVITRIOL("CyanVitriol", State.LIQUID),
        GRAYVITRIOL("GrayVitriol", State.LIQUID),
        GREENVITRIOL("GreenVitriol", State.LIQUID),
        HYDROGEN("Hydrogen", State.GAS),
        SULFURICACID("SulfuricAcid", State.LIQUID),
        HYDROCHLORICACID("HydrochloricAcid", State.GAS),
        HYDROGENFLUORIDE("HydrogenFluoride", State.GAS),
        NITROGENMONOXIDE("NitrogenMonoxide", State.GAS),
        PINKVITRIOL("PinkVitriol", State.LIQUID),
        REDVITRIOL("RedVitriol", State.LIQUID),
        VITRIOLOFCLAY("VitriolOfClay", State.LIQUID),
        WATER("Water", State.LIQUID),
        WHITEVITRIOL("WhiteVitriol", State.LIQUID);

        private final String material;
        private final State state;

        Phase(String material, State state) {
            this.material = material;
            this.state = state;
        }

        public String material() {
            return material;
        }

        public State state() {
            return state;
        }
    }

    public record Fluid(Phase phase, long millibuckets) {}

    public enum Tail {
        SELF,
        PLATINUM_GROUP_SLUDGE,
        GRAPHITE
    }

    public record Family(List<String> members, Fluid fluidInput, List<Fluid> fluidOutputs, Tail tail) {
        public Family {
            members = List.copyOf(members);
            fluidOutputs = List.copyOf(fluidOutputs);
        }
    }

    public static final String MNCL2 = "ManganeseChloride";
    public static final String PGS = "PlatinumGroupSludge";
    public static final String GRAPHITE = "Graphite";

    private static final List<Family> FAMILIES = List.of(
            new Family(
                    List.of("Magnesium", "Pyrope", "Peridot", "MagnesiumCarbonate"),
                    f(Phase.SULFURICACID, 3500),
                    List.of(f(Phase.PINKVITRIOL, 3000), f(Phase.HYDROGEN, 1000)),
                    Tail.SELF),
            new Family(
                    List.of("Nickel", "Platinum", "Cooperite", "Garnierite", "Pentlandite"),
                    f(Phase.SULFURICACID, 3500),
                    List.of(f(Phase.CYANVITRIOL, 3000), f(Phase.HYDROGEN, 1000)),
                    Tail.SELF),
            new Family(
                    List.of("Manganese", "Spessartine", "Pyrolusite", "Huebnerite", "Tungstate", "Scheelite"),
                    f(Phase.SULFURICACID, 3500),
                    List.of(f(Phase.GRAYVITRIOL, 3000), f(Phase.HYDROGEN, 1000)),
                    Tail.SELF),
            new Family(
                    List.of(
                            "Hematite",
                            "Chromium",
                            "Pyrite",
                            "Andradite",
                            "Steel",
                            "Ilmenite",
                            "Wolframite",
                            "Chromite",
                            "Magnetite",
                            "BasalticMineralSand",
                            "GraniticMineralSand"),
                    f(Phase.SULFURICACID, 3500),
                    List.of(f(Phase.GREENVITRIOL, 3000), f(Phase.HYDROGEN, 1000)),
                    Tail.SELF),
            new Family(
                    List.of(
                            "Copper",
                            "Gold",
                            "Nikolite",
                            "Azurite",
                            "Malachite",
                            "Chalcopyrite",
                            "Tetrahedrite",
                            "Kesterite",
                            "Stannite"),
                    f(Phase.SULFURICACID, 3500),
                    List.of(f(Phase.BLUEVITRIOL, 3000), f(Phase.HYDROGEN, 1000)),
                    Tail.SELF),
            new Family(
                    List.of("Cobalt", "Cobalt60", "Cobaltite"),
                    f(Phase.SULFURICACID, 3500),
                    List.of(f(Phase.REDVITRIOL, 3000), f(Phase.HYDROGEN, 1000)),
                    Tail.SELF),
            new Family(
                    List.of("Zinc", "Tin", "Antimony", "Sphalerite", "Smithsonite"),
                    f(Phase.SULFURICACID, 3500),
                    List.of(f(Phase.WHITEVITRIOL, 3000), f(Phase.HYDROGEN, 1000)),
                    Tail.SELF),
            new Family(
                    List.of("Almandine", "Bauxite"),
                    f(Phase.SULFURICACID, 10500),
                    List.of(f(Phase.VITRIOLOFCLAY, 8500), f(Phase.HYDROGEN, 3000)),
                    Tail.SELF),
            new Family(
                    List.of(
                            "Ruthenium",
                            "Rhodium",
                            "Palladium",
                            "OsmiumElemental",
                            "Iridium",
                            "Platinum",
                            "Nickel",
                            "Cooperite",
                            "Sperrylite"),
                    f(Phase.AQUAREGIA, 9750),
                    List.of(f(Phase.CHLOROPLATINICACID, 4500), f(Phase.NITROGENMONOXIDE, 1500), f(Phase.WATER, 4125)),
                    Tail.PLATINUM_GROUP_SLUDGE),
            new Family(
                    List.of(
                            "Vanadium",
                            "VanadiumPentoxide",
                            "NiobiumPentoxide",
                            "TantalumPentoxide",
                            "VanadiumMagnetite",
                            "Columbite",
                            "Tantalite",
                            "Coltan"),
                    f(Phase.HYDROGENFLUORIDE, 500),
                    List.of(),
                    Tail.SELF),
            new Family(
                    List.of("Graphite", "Coal", "Lignite"), f(Phase.HYDROGENFLUORIDE, 500), List.of(), Tail.GRAPHITE));

    public static List<Family> families() {
        return FAMILIES;
    }

    private static Fluid f(Phase p, long n) {
        return new Fluid(p, n);
    }
}
