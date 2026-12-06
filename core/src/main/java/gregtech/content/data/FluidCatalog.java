package gregtech.content.data;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.content.data.generated.MaterialForms;
import gregtech.content.material.MaterialFactKeys;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Fluid name registry from GT6 FL.java. */
public class FluidCatalog {
    protected FluidCatalog() {}

    // =======================================================================
    // Fluid category flags — matching original GT6 CS.FluidsGT sets
    // =======================================================================

    public static final class FluidFlags {
        private FluidFlags() {}

        public static final long LIQUID = 1L << 0;
        public static final long GAS_FLAG = 1L << 1;
        public static final long PLASMA = 1L << 2;
        public static final long SIMPLE = 1L << 3;
        public static final long HIDDEN = 1L << 4;
        public static final long ENCHANTED_EFFECT = 1L << 5;
        public static final long MAGIC = 1L << 6;
        public static final long VOID_OVERFLOW = 1L << 7;
        public static final long AIR = 1L << 8;
        public static final long OXYGEN = 1L << 9;
        public static final long LIQUID_OXYGEN = 1L << 10;
        public static final long STEAM = 1L << 11;
        public static final long POWER_CONDUCTING = 1L << 12;
        public static final long LUBRICANT = 1L << 13;
        public static final long THERMOS = 1L << 14;
        public static final long FOOD = 1L << 16;
        public static final long JUICE = 1L << 17;
        public static final long FRUIT_JUICE = 1L << 18;
        public static final long CITRUS_JUICE = 1L << 19;
        public static final long WATER = 1L << 20;
        public static final long BATH = 1L << 21;
        public static final long HONEY = 1L << 22;
        public static final long MILK = 1L << 23;
        public static final long TEA = 1L << 24;
        public static final long COOKING_OIL = 1L << 25;
        public static final long SLIME = 1L << 26;
        public static final long ALCOHOLIC = 1L << 27;
        public static final long VINEGAR = 1L << 28;
        public static final long RUM = 1L << 29;
        public static final long WINE = 1L << 30;
        public static final long BEER = 1L << 31;
        public static final long CIDER = 1L << 32;
        public static final long SPIRIT = 1L << 33;
        public static final long BRANDY = 1L << 34;
        public static final long LIQUOR = 1L << 35;
        public static final long LIQUEUR = 1L << 36;
        public static final long WHISKEY = 1L << 37;
        public static final long DYE = 1L << 38;
        public static final long BROKEN = 1L << 39;
        public static final long INFINITE = 1L << 40;
        public static final long NONSTANDARD = 1L << 41;
    }

    /** How a fluid is drawn in-world (crucibles, tanks, cells). */
    public enum FluidTextureMode {
        DEDICATED,
        GENERIC_MOLTEN,
        VANILLA_LAVA
    }

    /** GT6 default environment temperature in Kelvin. */
    public static final int DEF_ENV_TEMP = 300;

    public record FluidEntry(
            String registryName,
            FluidTextureMode textureMode,
            String materialKey,
            int tintArgb,
            boolean tintTexture,
            boolean glint,
            boolean gas,
            int density,
            int viscosity,
            int luminosity,
            int temperature,
            long flags) {
        public FluidEntry(String registryName) {
            this(
                    registryName,
                    FluidTextureMode.DEDICATED,
                    null,
                    0,
                    true,
                    false,
                    false,
                    0,
                    0,
                    0,
                    DEF_ENV_TEMP,
                    FluidFlags.LIQUID);
        }

        public FluidEntry withMaterial(String key) {
            return new FluidEntry(
                    registryName,
                    textureMode,
                    key,
                    tintArgb,
                    tintTexture,
                    glint,
                    gas,
                    density,
                    viscosity,
                    luminosity,
                    temperature,
                    flags);
        }

        public FluidEntry withGlint() {
            return new FluidEntry(
                    registryName,
                    textureMode,
                    materialKey,
                    tintArgb,
                    tintTexture,
                    true,
                    gas,
                    density,
                    viscosity,
                    luminosity,
                    temperature,
                    flags | FluidFlags.ENCHANTED_EFFECT);
        }

        public FluidEntry withGas() {
            return new FluidEntry(
                    registryName,
                    textureMode,
                    materialKey,
                    tintArgb,
                    tintTexture,
                    glint,
                    true,
                    density,
                    viscosity,
                    luminosity,
                    temperature,
                    (flags | FluidFlags.GAS_FLAG) & ~FluidFlags.LIQUID);
        }

        public FluidEntry withDensity(int v) {
            return new FluidEntry(
                    registryName,
                    textureMode,
                    materialKey,
                    tintArgb,
                    tintTexture,
                    glint,
                    gas,
                    v,
                    viscosity,
                    luminosity,
                    temperature,
                    flags);
        }

        public FluidEntry withViscosity(int v) {
            return new FluidEntry(
                    registryName,
                    textureMode,
                    materialKey,
                    tintArgb,
                    tintTexture,
                    glint,
                    gas,
                    density,
                    v,
                    luminosity,
                    temperature,
                    flags);
        }

        public FluidEntry withLuminosity(int v) {
            return new FluidEntry(
                    registryName,
                    textureMode,
                    materialKey,
                    tintArgb,
                    tintTexture,
                    glint,
                    gas,
                    density,
                    viscosity,
                    v,
                    temperature,
                    flags);
        }

        public FluidEntry withTemperature(int v) {
            return new FluidEntry(
                    registryName,
                    textureMode,
                    materialKey,
                    tintArgb,
                    tintTexture,
                    glint,
                    gas,
                    density,
                    viscosity,
                    luminosity,
                    v,
                    flags);
        }

        public FluidEntry withFlags(long v) {
            return new FluidEntry(
                    registryName,
                    textureMode,
                    materialKey,
                    tintArgb,
                    tintTexture,
                    glint,
                    gas,
                    density,
                    viscosity,
                    luminosity,
                    temperature,
                    flags | v);
        }

        public boolean hasFlag(long f) {
            return (flags & f) != 0;
        }

        public boolean isHidden() {
            return hasFlag(FluidFlags.HIDDEN);
        }

        /** Registry identity, independent of the sprite used to draw this fluid. */
        public boolean isVanillaLava() {
            return "lava".equals(registryName);
        }

        public boolean usesVanillaFluid() {
            return isVanillaLava();
        }
    }

    private static final Map<String, FluidEntry> REGISTRY = new LinkedHashMap<>();
    /** Original createMolten provenance, not inferred from a sprite or a late material binding. */
    private static final java.util.Set<String> MOLTEN_FACTORY_FIELDS = new java.util.LinkedHashSet<>();

    private static final java.util.Set<FluidEntry> MOLTEN_FACTORY_DEFINITIONS =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    /**
     * Generated key aliases: GT6 asks for "the material's gas/liquid" regardless of which of the two
     * states registered the fluid first, so {@code GenGas_X}/{@code GenLiquid_X} may both exist while
     * only one canonical field owns the fluid.
     */
    private static final Map<String, String> GENERATED_ALIASES = new LinkedHashMap<>();
    /** Dedicated gameplay fluids whose IDs differ from their material names. */
    private static final Map<String, String> MATERIAL_FLUIDS =
            Map.of("WaterDistilled", "DistW", "Ethanol", "BioEthanol", "OliveOil", "Oil_Olive", "Lava", "Lava");
    /** Materials whose fluid is a vanilla fluid and must not get a GT-generated phase. */
    private static final java.util.Set<String> VANILLA_FLUID_MATERIALS = java.util.Set.of("Water");
    /** Materials whose generated phase fluid is retired and must not reappear. */
    private static final java.util.Set<String> RETIRED_FLUID_MATERIALS = java.util.Set.of(
            "Pyrotheum", "Cryotheum", "Petrotheum", "Aerotheum", "FreshWater", "SeaWater", "HolyWater");
    /** Materials whose molten phase is retired while their gas/liquid phase stays. */
    private static final java.util.Set<String> RETIRED_MOLTEN_MATERIALS =
            java.util.Set.of("Cryolite", "LithiumChloride", "LithiumChlorate", "AluminiumFluoride", "Mercury");
    /** Exact entries actually created by the gas/liquid material factory, never external preemptions.
     * Registration-phase bookkeeping only; follows the catalog's existing single-threaded lifecycle. */
    private static final Map<String, FluidEntry> GENERATED_PHASE_DEFINITIONS = new LinkedHashMap<>();
    /** Exact material-molten factory entries; external same-name/key definitions never gain ownership. */
    private static final Map<String, FluidEntry> GENERATED_MOLTEN_DEFINITIONS = new LinkedHashMap<>();
    /** Registry name -> material name for fluids whose declaration carries no {@code materialKey}. */
    private static final Map<String, String> BOUND_MATERIALS = new LinkedHashMap<>();

    private static boolean definitionsClosed;
    private static boolean importedFieldsReconciled;

    /** Canonical field for a generated alias key ({@code GenGas_Hydrogen} -> {@code Hydrogen}). */
    public static String canonicalField(String field) {
        String target = GENERATED_ALIASES.get(field);
        return target == null ? field : target;
    }

    /** New content path. Legacy aliases remain accepted by the private import helper. */
    public static FluidEntry registerDefinition(String key, FluidEntry entry) {
        java.util.Objects.requireNonNull(entry, "Fluid definition");
        if (definitionsClosed) throw new IllegalStateException("Fluid definitions are already submitted to Forge");
        if (key == null || key.isBlank() || REGISTRY.containsKey(key))
            throw new IllegalArgumentException("Duplicate or empty fluid key: " + key);
        if (entry.registryName() == null
                || !entry.registryName().matches("[a-z0-9/._-]+")
                || entry.textureMode() == null
                || entry.temperature() < 0
                || entry.viscosity() < 0
                || entry.luminosity() < 0
                || entry.luminosity() > 15) throw new IllegalArgumentException("Invalid fluid definition: " + key);
        if (entry.gas() && entry.hasFlag(FluidFlags.LIQUID))
            throw new IllegalArgumentException("Fluid cannot be marked both liquid and gas: " + key);
        String path = sanitizePath(entry.registryName());
        for (FluidEntry existing : REGISTRY.values()) {
            String other = sanitizePath(existing.registryName());
            if (path.equals(other) || path.equals(other + "_flowing") || other.equals(path + "_flowing"))
                throw new IllegalArgumentException("Fluid source/flowing ID collision: " + path + " / " + other);
        }
        return register(key, entry);
    }

    public static void closeDefinitions() {
        definitionsClosed = true;
    }

    public static String sanitizeTextureId(String registryName) {
        return registryName.toLowerCase(Locale.ROOT).replace(' ', '_');
    }

    /** Converts a fluid registry name to a valid 1.20.1 ResourceLocation path segment. */
    public static String sanitizePath(String registryName) {
        return sanitizeTextureId(registryName).replace('-', '_').replace('.', '_');
    }

    private static FluidEntry register(String field, FluidEntry entry) {
        REGISTRY.put(field, entry);
        return entry;
    }

    private static FluidEntry fluid(String field, String registryName) {
        return register(field, new FluidEntry(registryName));
    }

    private static FluidEntry fluid(String field, String registryName, FluidTextureMode mode) {
        return register(
                field,
                new FluidEntry(
                        registryName,
                        mode,
                        null,
                        0,
                        mode != FluidTextureMode.VANILLA_LAVA,
                        false,
                        false,
                        0,
                        0,
                        0,
                        DEF_ENV_TEMP,
                        FluidFlags.LIQUID));
    }

    private static FluidEntry fluidMolten(String field, String registryName, String materialKey) {
        return register(
                field,
                new FluidEntry(
                        registryName,
                        FluidTextureMode.GENERIC_MOLTEN,
                        materialKey,
                        0,
                        true,
                        false,
                        false,
                        0,
                        0,
                        0,
                        DEF_ENV_TEMP,
                        FluidFlags.LIQUID));
    }

    private static FluidEntry fluidTinted(String field, String registryName, int tintArgb) {
        return register(
                field,
                new FluidEntry(
                        registryName,
                        FluidTextureMode.DEDICATED,
                        null,
                        tintArgb,
                        true,
                        false,
                        false,
                        0,
                        0,
                        0,
                        DEF_ENV_TEMP,
                        FluidFlags.LIQUID));
    }

    /** Original GT6 {@code FL.createMolten(Material, IIcon, FluidType...)} */
    @SuppressWarnings("unused")
    private static FluidEntry createMolten(GTMaterial material) {
        String name = material.getName();
        MOLTEN_FACTORY_FIELDS.add("GenMolten_" + name);
        FluidEntry entry = register(
                "GenMolten_" + name,
                new FluidEntry(
                        "molten." + name.toLowerCase(Locale.ROOT),
                        FluidTextureMode.GENERIC_MOLTEN,
                        name,
                        0,
                        true,
                        false,
                        false,
                        0,
                        0,
                        0,
                        (int) material.getMeltingPoint(),
                        FluidFlags.LIQUID));
        // GT6's molten fluids know their material too (FL.createMolten stores it); without the binding a
        // material's tag would miss its own fluid container items.
        bindMaterial("GenMolten_" + name, material);
        return entry;
    }

    // =======================================================================
    // Dye colour name tables
    // =======================================================================

    public static final String[] DYE_OREDICTS_POST = {
        "White", "Orange", "Magenta", "LightBlue", "Yellow", "Lime", "Pink", "Gray",
        "LightGray", "Cyan", "Purple", "Blue", "Brown", "Green", "Red", "Black"
    };

    public static final String[] DYE_NAMES = {
        "White", "Orange", "Magenta", "Light Blue", "Yellow", "Lime", "Pink", "Gray",
        "Light Gray", "Cyan", "Purple", "Blue", "Brown", "Green", "Red", "Black"
    };

    // =======================================================================
    // Error / Special / Magical
    // =======================================================================

    public static final FluidEntry Error = fluid("Error", "error").withFlags(FluidFlags.HIDDEN),
            MatterNeutral =
                    fluid("MatterNeutral", "neutralmatter")
                            .withTemperature(1)
                            .withGlint()
                            .withDensity(-5000)
                            .withLuminosity(15),
            MatterCharged =
                    fluid("MatterCharged", "chargedmatter")
                            .withTemperature(1)
                            .withGlint()
                            .withDensity(-5000)
                            .withLuminosity(15),
            NitroFuel = fluid("NitroFuel", "nitrofuel"),
            Mcguffium = fluid("Mcguffium", "mcguffium"),

            // =======================================================================
            // Elemental gases
            // =======================================================================

            Oxygen = fluid("Oxygen", "oxygen").withGas().withFlags(FluidFlags.SIMPLE | FluidFlags.OXYGEN),
            Nitrogen = fluid("Nitrogen", "nitrogen").withGas(),
            Hydrogen = fluid("Hydrogen", "hydrogen").withGas(),
            Deuterium = fluid("Deuterium", "deuterium").withGas(),
            Tritium = fluid("Tritium", "tritium").withGas(),
            Helium = fluid("Helium", "helium").withGas(),
            Helium_3 = fluid("Helium_3", "helium-3").withGas(),
            Neon = fluid("Neon", "neon").withGas(),
            Argon = fluid("Argon", "argon").withGas(),
            CarbonDioxide = fluid("CarbonDioxide", "carbondioxide").withGas(),
            Methane = fluid("Methane", "methane").withGas().withFlags(FluidFlags.SIMPLE),
            Propane = fluid("Propane", "propane").withGas().withDensity(-1000).withFlags(FluidFlags.SIMPLE),
            Butane = fluid("Butane", "butane").withGas().withDensity(-1000).withFlags(FluidFlags.SIMPLE),
            Ethylene = fluid("Ethylene", "ethylene").withGas(),
            Propylene = fluid("Propylene", "propylene").withGas(),
            Gas_Natural =
                    fluid("Gas_Natural", "gas_natural_gas")
                            .withGas()
                            .withDensity(-500)
                            .withFlags(FluidFlags.SIMPLE),

            // =======================================================================
            // Air variants
            // =======================================================================

            Air = fluid("Air", "air").withGas().withFlags(FluidFlags.SIMPLE | FluidFlags.AIR),
            Air_End =
                    fluid("Air_End", "enderair")
                            .withGas()
                            .withTemperature(280)
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.AIR),
            Air_Nether =
                    fluid("Air_Nether", "netherair")
                            .withGas()
                            .withTemperature(370)
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.AIR),

            // =======================================================================
            // Steam / hot gas variants
            // =======================================================================

            Steam =
                    fluid("Steam", "steam")
                            .withGas()
                            .withDensity(-1000)
                            .withTemperature(373)
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.STEAM | FluidFlags.POWER_CONDUCTING),
            Hot_Helium =
                    fluid("Hot_Helium", "hothelium")
                            .withGas()
                            .withTemperature(1150)
                            .withFlags(FluidFlags.POWER_CONDUCTING),
            Hot_Carbon_Dioxide =
                    fluid("Hot_Carbon_Dioxide", "hotcarbondioxide")
                            .withGas()
                            .withTemperature(950)
                            .withFlags(FluidFlags.POWER_CONDUCTING),

            // =======================================================================
            // Liquefied gases
            // =======================================================================

            Liquid_Oxygen =
                    fluid("Liquid_Oxygen", "liquidoxygen")
                            .withTemperature(85)
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.LIQUID_OXYGEN),

            // =======================================================================
            // Water
            // =======================================================================

            DistW =
                    fluid("DistW", "ic2distilledwater")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.WATER | FluidFlags.BATH),
            Water_Geothermal =
                    fluid("Water_Geothermal", "watergeothermal")
                            .withFlags(FluidFlags.SIMPLE
                                    | FluidFlags.FOOD
                                    | FluidFlags.WATER
                                    | FluidFlags.BATH
                                    | FluidFlags.THERMOS),
            MnWtr =
                    fluid("MnWtr", "potion.mineralwater")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.WATER),
            Ice =
                    fluid("Ice", "ice")
                            .withFlags(FluidFlags.SIMPLE
                                    | FluidFlags.FOOD
                                    | FluidFlags.WATER
                                    | FluidFlags.BATH
                                    | FluidFlags.THERMOS),
            Mineralsoda = fluid("Mineralsoda", "mineralsoda").withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD),
            Soda = fluid("Soda", "soda").withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD),

            // =======================================================================
            // Salt / waste
            // =======================================================================

            Saltwater = fluid("Saltwater", "saltwater").withFlags(FluidFlags.SIMPLE),
            // =======================================================================
            // Milk / Honey / Sap / Cream
            // =======================================================================

            Milk = fluid("Milk", "milk").withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.MILK),
            Milk_Spoiled =
                    fluid("Milk_Spoiled", "spoiledmilk")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.MILK),
            Honey = fluid("Honey", "honey").withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.HONEY),
            Honeydew =
                    fluid("Honeydew", "honeydew").withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.ALCOHOLIC),
            Ambrosia =
                    fluid("Ambrosia", "potion.ambrosia")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.ALCOHOLIC),
            RoyalJelly = fluid("RoyalJelly", "royaljelly").withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD),
            Sap_Rainbow =
                    fluid("Sap_Rainbow", "rainbowsap")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.MAGIC),
            Sap_Maple = fluid("Sap_Maple", "maplesap").withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD),
            Syrup_Maple = fluid("Syrup_Maple", "maplesyrup").withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD),
            Cream = fluid("Cream", "grcmilk.cream").withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD),
            // GT6 Loader_Recipes_Food's coffee chain (FL.make_("potion.coffee", …) and friends):
            // the recipes themselves are already transpiled, this registers the fluids they name.
            Coffee = fluid("Coffee", "potion.coffee").withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD),
            Coffee_Dark = fluid("Coffee_Dark", "potion.darkcoffee").withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD),
            CafeAuLait = fluid("CafeAuLait", "potion.cafeaulait").withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD),
            CafeAuLait_Dark =
                    fluid("CafeAuLait_Dark", "potion.darkcafeaulait").withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD),
            LaitAuCafe = fluid("LaitAuCafe", "potion.laitaucafe").withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD),
            ChocolateMilk =
                    fluid("ChocolateMilk", "potion.chocolatemilk").withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD),
            ChocolateMilk_Dark =
                    fluid("ChocolateMilk_Dark", "potion.darkchocolatemilk")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD),
            Cream_Chocolate = fluid("Cream_Chocolate", "chocolatecream").withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD),
            Cream_Nutella = fluid("Cream_Nutella", "nutella").withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD),

            // =======================================================================
            // Juices
            // =======================================================================

            Juice_Lemon =
                    fluid("Juice_Lemon", "binnie.juicelemon")
                            .withFlags(FluidFlags.SIMPLE
                                    | FluidFlags.FOOD
                                    | FluidFlags.JUICE
                                    | FluidFlags.FRUIT_JUICE
                                    | FluidFlags.CITRUS_JUICE),
            Juice_Melon =
                    fluid("Juice_Melon", "melonjuice")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.JUICE | FluidFlags.FRUIT_JUICE),
            Juice_Raspberry =
                    fluid("Juice_Raspberry", "raspberryjuice")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.JUICE | FluidFlags.FRUIT_JUICE),
            Juice_Blackberry =
                    fluid("Juice_Blackberry", "blackberryjuice")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.JUICE | FluidFlags.FRUIT_JUICE),
            Juice_Blueberry =
                    fluid("Juice_Blueberry", "blueberryjuice")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.JUICE | FluidFlags.FRUIT_JUICE),
            Juice_Gooseberry =
                    fluid("Juice_Gooseberry", "gooseberryjuice")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.JUICE | FluidFlags.FRUIT_JUICE),
            Juice_Strawberry =
                    fluid("Juice_Strawberry", "strawberryjuice")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.JUICE | FluidFlags.FRUIT_JUICE),
            Juice_Apple =
                    fluid("Juice_Apple", "binnie.juiceapple")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.JUICE | FluidFlags.FRUIT_JUICE),
            Juice_Ananas =
                    fluid("Juice_Ananas", "binnie.juicepineapple")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.JUICE | FluidFlags.FRUIT_JUICE),
            Juice_Banana =
                    fluid("Juice_Banana", "binnie.juicebanana")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.JUICE | FluidFlags.FRUIT_JUICE),
            Juice_Cranberry =
                    fluid("Juice_Cranberry", "binnie.juicecranberry")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.JUICE | FluidFlags.FRUIT_JUICE),
            Juice_Pomegranate =
                    fluid("Juice_Pomegranate", "pomegranatejuice")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.JUICE | FluidFlags.FRUIT_JUICE),
            Juice_Carrot =
                    fluid("Juice_Carrot", "binnie.juicecarrot")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.JUICE),
            Juice_Tomato =
                    fluid("Juice_Tomato", "binnie.juicetomato")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.JUICE),
            Juice_Beet =
                    fluid("Juice_Beet", "beetjuice").withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.JUICE),
            Juice_Pumpkin =
                    fluid("Juice_Pumpkin", "pumpkinjuice")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.JUICE),
            Juice_Cucumber =
                    fluid("Juice_Cucumber", "cucumberjuice")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.JUICE),
            Juice_Onion =
                    fluid("Juice_Onion", "onionjuice")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.JUICE),
            Juice_Reed =
                    fluid("Juice_Reed", "reedwater").withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.JUICE),
            Juice_Cactus =
                    fluid("Juice_Cactus", "cactuswater")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.JUICE),

            // =======================================================================
            // Smoothies
            // =======================================================================

            Smoothie_Melon =
                    fluid("Smoothie_Melon", "melonsmoothie")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.THERMOS),
            Smoothie_Raspberry =
                    fluid("Smoothie_Raspberry", "raspberrysmoothie")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.THERMOS),
            Smoothie_Blackberry =
                    fluid("Smoothie_Blackberry", "blackberrysmoothie")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.THERMOS),
            Smoothie_Blueberry =
                    fluid("Smoothie_Blueberry", "blueberrysmoothie")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.THERMOS),
            Smoothie_Apple =
                    fluid("Smoothie_Apple", "applesmoothie")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.THERMOS),
            Smoothie_Cranberry =
                    fluid("Smoothie_Cranberry", "cranberrysmoothie")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.THERMOS),
            // =======================================================================
            // Mashes
            // =======================================================================

            // =======================================================================
            // Teas / Soft drinks / Sauces / Condiments
            // =======================================================================

            Tea =
                    fluid("Tea", "tea")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.THERMOS | FluidFlags.TEA),
            Tea_Sweet =
                    fluid("Tea_Sweet", "sweettea")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.THERMOS | FluidFlags.TEA),
            Lemonade = fluid("Lemonade", "potion.lemonade").withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD),
            Grenade_Juice =
                    fluid("Grenade_Juice", "potion.cavejohnsonsgrenadejuice")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD),
            Ketchup = fluid("Ketchup", "ketchup").withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD),
            Mayo = fluid("Mayo", "mayo").withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD),
            Soup_Mushroom = fluid("Soup_Mushroom", "mushroomsoup").withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD),
            Vinegar_Apple =
                    fluid("Vinegar_Apple", "applevinegar")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.ALCOHOLIC | FluidFlags.VINEGAR),
            Vinegar_Cane =
                    fluid("Vinegar_Cane", "canevinegar")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.ALCOHOLIC | FluidFlags.VINEGAR),

            // =======================================================================
            // Wines
            // =======================================================================

            Wine_Lemon =
                    fluid("Wine_Lemon", "limoncello")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.ALCOHOLIC | FluidFlags.WINE),
            Wine_Banana =
                    fluid("Wine_Banana", "binnie.winebanana")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.ALCOHOLIC | FluidFlags.WINE),
            Wine_Carrot =
                    fluid("Wine_Carrot", "binnie.winecarrot")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.ALCOHOLIC | FluidFlags.WINE),
            Wine_Cranberry =
                    fluid("Wine_Cranberry", "binnie.winecranberry")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.ALCOHOLIC | FluidFlags.WINE),
            Wine_Tomato =
                    fluid("Wine_Tomato", "binnie.winetomato")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.ALCOHOLIC | FluidFlags.WINE),
            // =======================================================================
            // Ciders
            // =======================================================================

            Cider_Apple =
                    fluid("Cider_Apple", "binnie.ciderapple")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.ALCOHOLIC | FluidFlags.CIDER),
            Cider_Ananas =
                    fluid("Cider_Ananas", "binnie.winepineapple")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.ALCOHOLIC | FluidFlags.CIDER),

            // =======================================================================
            // Beers / Ales / Stouts
            // =======================================================================

            // =======================================================================
            // Liquors / Liqueurs / Spirits / Brandies / Whiskeys
            // =======================================================================

            Rum_White =
                    fluid("Rum_White", "binnie.rumwhite")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.ALCOHOLIC | FluidFlags.RUM),
            Rum_Dark =
                    fluid("Rum_Dark", "binnie.rumdark")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.ALCOHOLIC | FluidFlags.RUM),
            Mead = fluid("Mead", "mead").withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.ALCOHOLIC),
            ShortMead =
                    fluid("ShortMead", "short.mead")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.ALCOHOLIC),
            Alcopops =
                    fluid("Alcopops", "potion.alcopops")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.ALCOHOLIC),

            // =======================================================================
            // Oils
            // =======================================================================

            Oil_Frying =
                    fluid("Oil_Frying", "hotfryingoil")
                            .withTemperature(400)
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.COOKING_OIL | FluidFlags.BATH),
            Oil_Seed =
                    fluid("Oil_Seed", "seedoil")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.COOKING_OIL | FluidFlags.BATH),
            Oil_Sunflower =
                    fluid("Oil_Sunflower", "sunfloweroil")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.COOKING_OIL | FluidFlags.BATH),
            Oil_Olive =
                    fluid("Oil_Olive", "binnie.juiceolive")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.COOKING_OIL | FluidFlags.BATH),
            Oil_Nut =
                    fluid("Oil_Nut", "nutoil")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.COOKING_OIL | FluidFlags.BATH),
            Oil_Lin =
                    fluid("Oil_Lin", "linoil")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.COOKING_OIL | FluidFlags.BATH),
            Oil_Hemp =
                    fluid("Oil_Hemp", "hempoil")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.COOKING_OIL | FluidFlags.BATH),
            Oil_Fish =
                    fluid("Oil_Fish", "fishoil")
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.COOKING_OIL | FluidFlags.BATH),
            Oil_Creosote = fluid("Oil_Creosote", "creosote").withFlags(FluidFlags.SIMPLE | FluidFlags.BATH),
            Oil_Soulsand = fluid("Oil_Soulsand", "soulsandoil").withDensity(650).withFlags(FluidFlags.SIMPLE),
            Oil_Light = fluid("Oil_Light", "liquid_light_oil").withDensity(600).withFlags(FluidFlags.SIMPLE),
            Oil_Normal = fluid("Oil_Normal", "oil").withFlags(FluidFlags.SIMPLE),
            Oil_Medium =
                    fluid("Oil_Medium", "liquid_medium_oil").withDensity(700).withFlags(FluidFlags.SIMPLE),
            Oil_Heavy = fluid("Oil_Heavy", "liquid_heavy_oil").withDensity(800).withFlags(FluidFlags.SIMPLE),
            Oil_ExtraHeavy =
                    fluid("Oil_ExtraHeavy", "liquid_extra_heavy_oil")
                            .withDensity(900)
                            .withFlags(FluidFlags.SIMPLE),

            // =======================================================================
            // Fuels / Petrochemicals
            // =======================================================================

            Petrol = fluid("Petrol", "petrol").withFlags(FluidFlags.SIMPLE),
            Fuel = fluid("Fuel", "fuel").withFlags(FluidFlags.SIMPLE),
            Diesel = fluid("Diesel", "diesel").withFlags(FluidFlags.SIMPLE),
            Kerosine = fluid("Kerosine", "kerosine").withFlags(FluidFlags.SIMPLE),
            BioFuel = fluid("BioFuel", "biofuel").withFlags(FluidFlags.SIMPLE),
            BioEthanol = fluid("BioEthanol", "bioethanol").withFlags(FluidFlags.SIMPLE),
            Biomass = fluid("Biomass", "biomass").withFlags(FluidFlags.SIMPLE),

            // =======================================================================
            // Industrial chemicals / Materials
            // =======================================================================

            Lubricant = fluid("Lubricant", "lubricant").withFlags(FluidFlags.SIMPLE | FluidFlags.LUBRICANT),
            Coolant_IC2 = fluid("Coolant_IC2", "ic2coolant").withFlags(FluidFlags.SIMPLE),
            Coolant_IC2_Hot =
                    fluid("Coolant_IC2_Hot", "ic2hotcoolant")
                            .withTemperature(1200)
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.POWER_CONDUCTING),
            Glue = fluid("Glue", "glue").withFlags(FluidFlags.SIMPLE),
            Mercury = fluid("Mercury", "mercury").withMaterial("Mercury").withFlags(FluidFlags.SIMPLE),
            Latex = fluid("Latex", "latex").withTemperature(DEF_ENV_TEMP).withFlags(FluidFlags.SIMPLE),
            Resin = fluid("Resin", "resin").withFlags(FluidFlags.SIMPLE),
            Resin_Spruce = fluid("Resin_Spruce", "spruceresin").withFlags(FluidFlags.SIMPLE),
            Resin_Rubber = fluid("Resin_Rubber", "fluidrubbertreesap").withFlags(FluidFlags.SIMPLE),
            Turpentine = fluid("Turpentine", "turpentine").withFlags(FluidFlags.SIMPLE),
            Concrete = fluid("Concrete", "concrete").withFlags(FluidFlags.SIMPLE),
            CFoam = fluid("CFoam", "ic2constructionfoam"),
            Glass = fluid("Glass", "glass").withTemperature(1200).withFlags(FluidFlags.SIMPLE),
            Sluice = fluid("Sluice", "sluicejuice").withFlags(FluidFlags.SIMPLE),

            // =======================================================================
            // Molten salts / reactor fluids
            // =======================================================================

            Thorium_Salt = fluid("Thorium_Salt", "thoriumsalt").withTemperature(600),
            Hot_Molten_Sodium =
                    fluid("Hot_Molten_Sodium", "hotmoltensodium")
                            .withTemperature(1100)
                            .withFlags(FluidFlags.POWER_CONDUCTING),
            Hot_Molten_Tin =
                    fluid("Hot_Molten_Tin", "hotmoltentin")
                            .withTemperature(2800)
                            .withFlags(FluidFlags.POWER_CONDUCTING),
            Hot_Heavy_Water =
                    fluid("Hot_Heavy_Water", "hotheavywater")
                            .withTemperature(600)
                            .withFlags(FluidFlags.POWER_CONDUCTING),
            Hot_Semi_Heavy_Water =
                    fluid("Hot_Semi_Heavy_Water", "hotsemiheavywater")
                            .withTemperature(550)
                            .withFlags(FluidFlags.POWER_CONDUCTING),
            Hot_Tritiated_Water =
                    fluid("Hot_Tritiated_Water", "hottritiatedwater")
                            .withTemperature(650)
                            .withFlags(FluidFlags.POWER_CONDUCTING),
            Hot_Molten_LiCl =
                    fluid("Hot_Molten_LiCl", "hotmoltenlicl")
                            .withTemperature(1600)
                            .withFlags(FluidFlags.POWER_CONDUCTING),

            // =======================================================================
            // Mob / organic drops
            // =======================================================================

            Slime_Green =
                    fluid("Slime_Green", "slime").withFlags(FluidFlags.SIMPLE | FluidFlags.FOOD | FluidFlags.SLIME),
            InkSquid = fluid("InkSquid", "squidink").withFlags(FluidFlags.SIMPLE),

            // =======================================================================
            // Magical / elemental fluids
            // =======================================================================

            Blaze =
                    fluid("Blaze", "blaze")
                            .withGlint()
                            .withLuminosity(15)
                            .withTemperature(4000)
                            .withFlags(FluidFlags.MAGIC),
            FieryBlood =
                    fluid("FieryBlood", "fieryblood")
                            .withGlint()
                            .withLuminosity(10)
                            .withTemperature(1500)
                            .withFlags(FluidFlags.MAGIC),
            FieryTears =
                    fluid("FieryTears", "fierytears")
                            .withGlint()
                            .withLuminosity(10)
                            .withTemperature(1500)
                            .withFlags(FluidFlags.MAGIC),
            Ender =
                    fluidMolten("Ender", "molten.enderpearl", "EnderPearl")
                            .withGlint()
                            .withTemperature(2723)
                            .withLuminosity(5)
                            .withFlags(FluidFlags.MAGIC),
            Dragon_Breath =
                    fluid("Dragon_Breath", "dragonbreath")
                            .withGlint()
                            .withGas()
                            .withDensity(100)
                            .withLuminosity(5)
                            .withFlags(FluidFlags.SIMPLE | FluidFlags.MAGIC | FluidFlags.BATH),

            // =======================================================================
            // Lava variants
            // =======================================================================

            Lava = fluid("Lava", "lava", FluidTextureMode.VANILLA_LAVA).withFlags(FluidFlags.SIMPLE),
            Lava_Pahoehoe =
                    fluid("Lava_Pahoehoe", "ic2pahoehoelava")
                            .withTemperature(1200)
                            .withLuminosity(10)
                            .withDensity(50000)
                            .withViscosity(250000)
                            .withFlags(FluidFlags.SIMPLE),

            // =======================================================================
            // Molten materials (explicit)
            // =======================================================================

            Redstone =
                    fluidMolten("Redstone", "molten.redstone", "Redstone")
                            .withLuminosity(5)
                            .withTemperature(500),
            Plastic = fluidMolten("Plastic", "molten.plastic", "Plastic").withTemperature(423);
    // EnderPearl molten already covered by Ender above — skip duplicate registry name

    // =======================================================================
    // Dye fluids
    // =======================================================================

    public static final FluidEntry[] DYE_FLUIDS_WATER = new FluidEntry[16];
    public static final FluidEntry[] DYE_FLUIDS_FLOWER = new FluidEntry[16];
    public static final FluidEntry[] DYE_FLUIDS_CHEMICAL = new FluidEntry[16];
    public static final FluidEntry[] DYED_C_FOAMS = new FluidEntry[16];
    public static final FluidEntry[] DYED_C_FOAMS_OWNED = new FluidEntry[16];

    static {
        for (byte i = 0; i < 16; i++) {
            String post = DYE_OREDICTS_POST[i].toLowerCase(Locale.ROOT);
            DYE_FLUIDS_WATER[i] = register(
                    "Dye_Water_" + DYE_OREDICTS_POST[i],
                    new FluidEntry(
                            "dye.watermixed." + post,
                            FluidTextureMode.DEDICATED,
                            null,
                            0,
                            true,
                            false,
                            false,
                            0,
                            0,
                            0,
                            DEF_ENV_TEMP,
                            FluidFlags.LIQUID | FluidFlags.SIMPLE | FluidFlags.DYE));
            DYE_FLUIDS_FLOWER[i] = register(
                    "Dye_Flower_" + DYE_OREDICTS_POST[i],
                    new FluidEntry(
                            "dye.flower." + post,
                            FluidTextureMode.DEDICATED,
                            null,
                            0,
                            true,
                            false,
                            false,
                            0,
                            0,
                            0,
                            DEF_ENV_TEMP,
                            FluidFlags.LIQUID | FluidFlags.SIMPLE | FluidFlags.DYE));
            DYE_FLUIDS_CHEMICAL[i] = register(
                    "Dye_Chemical_" + DYE_OREDICTS_POST[i],
                    new FluidEntry(
                            "dye.chemical." + post,
                            FluidTextureMode.DEDICATED,
                            null,
                            0,
                            true,
                            false,
                            false,
                            0,
                            0,
                            0,
                            DEF_ENV_TEMP,
                            FluidFlags.LIQUID | FluidFlags.SIMPLE | FluidFlags.DYE));
            DYED_C_FOAMS[i] = register(
                    "CFoam_Dyed_" + DYE_OREDICTS_POST[i],
                    new FluidEntry(
                            "cfoam." + post,
                            FluidTextureMode.DEDICATED,
                            null,
                            0,
                            true,
                            false,
                            false,
                            0,
                            0,
                            0,
                            DEF_ENV_TEMP,
                            FluidFlags.LIQUID));
            DYED_C_FOAMS_OWNED[i] = register(
                    "CFoam_DyedOwned_" + DYE_OREDICTS_POST[i],
                    new FluidEntry(
                            "cfoam.owned." + post,
                            FluidTextureMode.DEDICATED,
                            null,
                            0,
                            true,
                            false,
                            false,
                            0,
                            0,
                            0,
                            DEF_ENV_TEMP,
                            FluidFlags.LIQUID));
        }
    }

    // =======================================================================
    // createMolten entries
    // =======================================================================

    public static final FluidEntry Molten_Chocolate = createMolten("Chocolate"),
            Molten_Cheese = createMolten("Cheese"),
            Molten_Sugar = createMolten("Sugar"),
            Molten_Rubber = createMolten("Rubber"),
            Molten_Wax = createMolten("Wax"),
            Molten_WaxBee = createMolten("WaxBee"),
            Molten_WaxParaffin = createMolten("WaxParaffin"),
            Molten_WaxPlant = createMolten("WaxPlant");

    private static FluidEntry createMolten(String materialName) {
        MOLTEN_FACTORY_FIELDS.add("GenMolten_" + materialName);
        return register(
                "GenMolten_" + materialName,
                new FluidEntry(
                        "molten." + materialName.toLowerCase(Locale.ROOT),
                        FluidTextureMode.GENERIC_MOLTEN,
                        materialName,
                        0,
                        true,
                        false,
                        false,
                        0,
                        0,
                        0,
                        DEF_ENV_TEMP,
                        FluidFlags.LIQUID | FluidFlags.SIMPLE));
    }

    // =======================================================================
    // Registry
    // =======================================================================

    // Capture only static declarations, after the last declaration/array initializer and before
    // external registration or material generation can run. Immutable with* copies reconciled by
    // bootstrap retain their path; a later material binding does not transfer registry ownership.
    private static final java.util.Set<String> BUILT_IN_PATHS = REGISTRY.values().stream()
            .map(entry -> sanitizePath(entry.registryName()))
            .collect(java.util.stream.Collectors.toUnmodifiableSet());

    /** Whether this registry path came from the built-in fluid directory, not material generation. */
    public static boolean isBuiltInDefinition(FluidEntry entry) {
        return entry != null && BUILT_IN_PATHS.contains(sanitizePath(entry.registryName()));
    }

    /** Factory provenance, distinct from static-directory ownership. Equal copied records are not proof. */
    public static boolean isGeneratedGasLiquidDefinition(String field, FluidEntry entry) {
        if (field == null || entry == null) return false;
        String canonical = canonicalField(field);
        return get(field) == entry
                && REGISTRY.get(canonical) == entry
                && GENERATED_PHASE_DEFINITIONS.get(canonical) == entry;
    }

    /** Exact material-molten factory provenance, not a name/texture or equal-record test. */
    public static boolean isGeneratedMoltenDefinition(String field, FluidEntry entry) {
        return field != null
                && entry != null
                && canonicalField(field).equals(field)
                && get(field) == entry
                && GENERATED_MOLTEN_DEFINITIONS.get(field) == entry;
    }

    public static Map<String, FluidEntry> all() {
        return Map.copyOf(REGISTRY);
    }

    /**
     * Missing imported MOLTEN declarations are material facts. Fluid generation only consumes the
     * typed process; MELTING, METAL, item forms, targets and overrides are not inferred from it.
     */
    private static boolean hasSourceMoltenPhase(GTMaterial material) {
        if (!gregtech.engine.material.GTMaterialRegistry.isCoreMaterial(material)) return false;
        return MaterialFactKeys.value(material, MaterialFactKeys.SOURCE_MOLTEN_FLUID)
                .orElse(false);
    }

    /**
     * GT6 Loader_Fluids registers a molten fluid for every material carrying
     * {@code TD.ItemGenerator.MOLTEN}; the port's metal/alloy properties are a wider approximation, so
     * the source flag is added as positive evidence for materials those properties miss (Carbon,
     * Sulfur, the chloride/carbonate salts, the glowstones, hematite, …).
     */
    public static void registerGeneratedMoltenFluids(Collection<GTMaterial> materials) {
        for (GTMaterial raw : materials) {
            GTMaterial material = raw.resolve();
            if (RETIRED_FLUID_MATERIALS.contains(material.getName())
                    || RETIRED_MOLTEN_MATERIALS.contains(material.getName())) continue;
            if (material.getName().equals("Lava")) {
                GENERATED_ALIASES.put("GenMolten_Lava", "Lava");
                bindMaterial("Lava", material);
                continue;
            }
            if (!material.isValid() || material.getId() <= 0 || material.has(MaterialProperty.HIDDEN)) {
                continue;
            }
            if (!material.has(MaterialProperty.MOLTEN)
                    && !material.has(MaterialProperty.METAL)
                    && !material.has(MaterialProperty.ALLOY)
                    && !MaterialForms.has(material, "MOLTEN")
                    && !hasSourceMoltenPhase(material)) {
                continue;
            }
            String field = "GenMolten_" + material.getName();
            String registryName = "molten." + material.getName().toLowerCase(Locale.ROOT);
            // A public same-field declaration with a different path is still externally owned.
            if (REGISTRY.containsKey(field) || hasRegistryName(registryName)) {
                continue;
            }
            int tint = moltenTint(material);
            int temp = (int) material.getMeltingPoint();
            MOLTEN_FACTORY_FIELDS.add("GenMolten_" + material.getName());
            FluidEntry generated = register(
                    field,
                    new FluidEntry(
                            registryName,
                            FluidTextureMode.GENERIC_MOLTEN,
                            material.getName(),
                            tint,
                            true,
                            false,
                            false,
                            0,
                            0,
                            0,
                            temp,
                            FluidFlags.LIQUID));
            GENERATED_MOLTEN_DEFINITIONS.put(field, generated);
        }
    }

    /**
     * GT6 generated a gas/liquid fluid for every material in those states; the chemistry chains
     * (SO2, H2SO4, Cl, ...) consume these.
     * <p>
     * GT6 names them after the material and <em>reuses</em> whatever fluid already carries that name:
     * {@code FL.createGas}/{@code FL.createLiquid} use {@code aMaterial.mNameInternal.toLowerCase()}
     * (FL) and {@code FL.create} falls back to {@code FluidRegistry.getFluid(aName)}
     * when the name is taken (FL), after which the very same fluid is stored as both the
     * material's gas and its liquid. The port used to invent {@code gas.<material>} / {@code liquid.<material>}
     * names, which produced three fluids for one material (e.g. {@code hydrogen} from the dedicated
     * {@code FL.Hydrogen} entry plus an orphaned {@code gas_hydrogen} and {@code liquid_hydrogen}).
     * <p>
     * So: a material that already has a dedicated fluid entry keeps it (and now gets its material bound
     * for tinting), and only materials without one get a single generated fluid named after the material.
     */
    public static void registerGeneratedGasLiquidFluids(Collection<GTMaterial> materials) {
        for (GTMaterial raw : materials) {
            GTMaterial material = raw.resolve();
            if (RETIRED_FLUID_MATERIALS.contains(material.getName())
                    || VANILLA_FLUID_MATERIALS.contains(material.getName())) continue;
            if (!material.isValid() || material.getId() <= 0 || material.has(MaterialProperty.HIDDEN)) {
                continue;
            }
            // GT6's Loader_Fluids loop registers gas/liquid fluids from the same TD.ItemGenerator
            // flags (GASES/LIQUID); the port's phase properties are the approximation, the flag is
            // positive evidence only.
            boolean gas = material.has(MaterialProperty.GAS) || MaterialForms.has(material, "GASES");
            boolean liquid = material.has(MaterialProperty.LIQUID) || MaterialForms.has(material, "LIQUID");
            if (!gas && !liquid) continue;
            String lower = material.getName().toLowerCase(Locale.ROOT);
            String dedicated = MATERIAL_FLUIDS.getOrDefault(material.getName(), fieldOfRegistryName(lower));
            if (dedicated != null) {
                bindMaterial(dedicated, material);
                GENERATED_ALIASES.put("GenGas_" + material.getName(), dedicated);
                GENERATED_ALIASES.put("GenLiquid_" + material.getName(), dedicated);
                continue;
            }
            String field = gas ? "GenGas_" + material.getName() : "GenLiquid_" + material.getName();
            if (REGISTRY.containsKey(field)) continue;
            // These legacy port IDs represent original molten salts despite their LIQUID workaround.
            // Preserve the IDs/flags and recipe identity; only restore the original factory metadata.
            if (switch (material.getName()) {
                case "Cryolite", "AluminiumFluoride", "LithiumChloride", "LithiumChlorate" -> true;
                default -> false;
            }) MOLTEN_FACTORY_FIELDS.add(field);
            long flags = gas ? FluidFlags.GAS_FLAG : FluidFlags.LIQUID;
            FluidEntry generated = register(
                    field,
                    new FluidEntry(
                            lower,
                            FluidTextureMode.DEDICATED,
                            material.getName(),
                            0,
                            true,
                            false,
                            gas,
                            0,
                            0,
                            0,
                            DEF_ENV_TEMP,
                            flags));
            GENERATED_PHASE_DEFINITIONS.put(field, generated);
            // GT6 keeps one fluid object for both states, so the other generated key aliases it.
            GENERATED_ALIASES.put((gas ? "GenLiquid_" : "GenGas_") + material.getName(), field);
        }
    }

    /**
     * Finalize material-dependent factory properties only after material initialization.
     * Static Molten_* fields are immutable declaration snapshots; get()/all() are the canonical
     * prepared definitions used for native registration and runtime metadata. Do not reflect-write
     * final fields or infer molten properties from GENERIC_MOLTEN textures: dedicated declarations
     * such as Ender and Redstone explicitly specify different temperature/light values.
     */
    public static void finalizeMaterialFluidProperties() {
        if (definitionsClosed) throw new IllegalStateException("Material fluid properties after registration");
        MOLTEN_FACTORY_DEFINITIONS.clear();
        for (String field : MOLTEN_FACTORY_FIELDS) {
            FluidEntry entry = REGISTRY.get(field);
            if (entry == null || entry.materialKey() == null) continue;
            GTMaterial material = gregtech.engine.material.GTMaterialRegistry.get(entry.materialKey())
                    .resolve();
            if (!material.isValid()) continue;
            int melting = material.getMeltingPoint();
            // Original FL.createMolten: literal 300 K floor, bounded below the boiling point.
            int temperature =
                    melting <= 0 ? 1000 : melting < 300 ? Math.min(300, material.getBoilingPoint() - 1) : melting;
            FluidEntry finalized = entry.withTemperature(temperature).withLuminosity(10);
            REGISTRY.put(field, finalized);
            MOLTEN_FACTORY_DEFINITIONS.add(finalized);
            if (GENERATED_PHASE_DEFINITIONS.get(field) == entry) GENERATED_PHASE_DEFINITIONS.put(field, finalized);
            if (GENERATED_MOLTEN_DEFINITIONS.get(field) == entry) GENERATED_MOLTEN_DEFINITIONS.put(field, finalized);
        }
    }

    /** Molten salts retain their legacy liquid IDs and dedicated textures, but can still be cast. */
    public static boolean isMoltenFactoryDefinition(FluidEntry entry) {
        return MOLTEN_FACTORY_DEFINITIONS.contains(entry);
    }

    /** Field key of the entry carrying this registry name, or null. */
    private static String fieldOfRegistryName(String registryName) {
        for (Map.Entry<String, FluidEntry> entry : REGISTRY.entrySet()) {
            if (entry.getValue().registryName().equalsIgnoreCase(registryName)) return entry.getKey();
        }
        return null;
    }

    /** GT6 {@code FL.create(material)} stores the material on the fluid; the port binds it for tinting. */
    private static void bindMaterial(String field, GTMaterial material) {
        // The declaration objects are immutable and shadowed by public static fields which the test
        // suite compares against the registry, so the binding is kept beside the entry instead of
        // replacing it (see FluidVisualPolicy#material).
        FluidEntry entry = REGISTRY.get(field);
        if (entry == null || entry.materialKey() != null) return;
        BOUND_MATERIALS.put(entry.registryName().toLowerCase(Locale.ROOT), material.getName());
    }

    /** Material bound to a fluid registry name without a {@code materialKey} on the declaration. */
    public static String boundMaterial(String registryName) {
        return registryName == null ? null : BOUND_MATERIALS.get(registryName.toLowerCase(Locale.ROOT));
    }

    private static int moltenTint(GTMaterial material) {
        return gregtech.engine.fluid.FluidTintRules.moltenTint(material);
    }

    private static boolean hasRegistryName(String registryName) {
        for (FluidEntry entry : REGISTRY.values()) {
            String wanted = sanitizePath(registryName), existing = sanitizePath(entry.registryName());
            if (wanted.equals(existing)
                    || wanted.equals(existing + "_flowing")
                    || existing.equals(wanted + "_flowing")) {
                return true;
            }
        }
        return false;
    }

    public static FluidEntry get(String field) {
        FluidEntry direct = REGISTRY.get(field);
        if (direct != null) return direct;
        String canonical = canonicalField(field);
        return canonical.equals(field) ? null : REGISTRY.get(canonical);
    }

    public static void bootstrap() {
        if (REGISTRY.isEmpty()) {
            throw new IllegalStateException("FL failed to initialize");
        }
        if (importedFieldsReconciled) return;
        // The imported declarations register first, then chain immutable withGas/withTemperature
        // copies into their public fields. Publish those FINAL definitions once, before Forge
        // takes its snapshot. Generated definitions already register their final value directly.
        if (definitionsClosed) throw new IllegalStateException("Fluid import reconciliation after registration");
        try {
            for (var field : FluidCatalog.class.getFields()) {
                if (field.getType() != FluidEntry.class || !java.lang.reflect.Modifier.isStatic(field.getModifiers()))
                    continue;
                if (REGISTRY.containsKey(field.getName())) {
                    var finalized = (FluidEntry) field.get(null);
                    if (finalized == null)
                        throw new IllegalStateException("Missing fluid declaration: " + field.getName());
                    REGISTRY.put(field.getName(), finalized);
                }
            }
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot reconcile imported fluid definitions", e);
        }
        importedFieldsReconciled = true;
    }
}
