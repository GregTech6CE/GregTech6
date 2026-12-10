package gregtech.content.fluid;

import gregtech.content.data.FluidCatalog;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.List;

/** Static and material-derived fluid definitions, prepared before material views and native registration. */
public final class FluidDefinitions {
    private static final List<String> WORLD_FLUID_PATHS = List.of(
            "liquid_extra_heavy_oil",
            "liquid_heavy_oil",
            "liquid_medium_oil",
            "liquid_light_oil",
            "gas_natural_gas",
            "watergeothermal");

    private FluidDefinitions() {}

    private static boolean prepared;

    /** Registry paths of the source fluids that have world blocks. */
    public static List<String> worldFluidPaths() {
        return WORLD_FLUID_PATHS;
    }

    public static synchronized void prepare() {
        if (prepared) return;
        if (GTMaterialRegistry.registrationPhase() != GTMaterialRegistry.RegistrationPhase.FINALIZING)
            throw new IllegalStateException("Material fluid definitions require finalized materials");
        FluidCatalog.bootstrap();
        registerGoldenBottleFluids();
        FluidCatalog.registerGeneratedMoltenFluids(GTMaterialRegistry.allMaterials());
        FluidCatalog.registerGeneratedGasLiquidFluids(GTMaterialRegistry.allMaterials());
        FluidCatalog.finalizeMaterialFluidProperties();
        prepared = true;
    }

    /** GT6 {@code Loader_Fluids}: unconditional FL.create declarations. */
    private static void registerGoldenBottleFluids() {
        long base = FluidCatalog.FluidFlags.LIQUID
                | FluidCatalog.FluidFlags.SIMPLE
                | FluidCatalog.FluidFlags.FOOD
                | FluidCatalog.FluidFlags.ENCHANTED_EFFECT;
        for (String name : new String[] {
            "goldencarrotjuice",
            "potion.goldenapplejuice",
            "potion.goldencider",
            "potion.idunsapplejuice",
            "potion.notchesbrew"
        }) {
            long flags = base
                    | (name.endsWith("cider") || name.endsWith("brew")
                            ? FluidCatalog.FluidFlags.ALCOHOLIC | FluidCatalog.FluidFlags.CIDER
                            : FluidCatalog.FluidFlags.JUICE
                                    | (name.equals("goldencarrotjuice") ? 0 : FluidCatalog.FluidFlags.FRUIT_JUICE));
            if (FluidCatalog.get(name) == null)
                FluidCatalog.registerDefinition(
                        name,
                        new FluidCatalog.FluidEntry(
                                name,
                                FluidCatalog.FluidTextureMode.DEDICATED,
                                null,
                                0,
                                false,
                                true,
                                false,
                                1000,
                                1000,
                                15,
                                300,
                                flags));
        }
    }
}
