package gregtech.content.fluid;

import gregtech.content.data.FluidCatalog;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.List;

/** Static and material-derived fluid definitions, prepared before Forge registration. */
public final class FluidDefinitions {
    private static final List<String> WORLD_FLUID_PATHS = List.of(
            "liquid_extra_heavy_oil",
            "liquid_heavy_oil",
            "liquid_medium_oil",
            "liquid_light_oil",
            "gas_natural_gas",
            "watergeothermal");

    private FluidDefinitions() {}

    /** Registry paths of the source fluids that have world blocks. */
    public static List<String> worldFluidPaths() {
        return WORLD_FLUID_PATHS;
    }

    public static void prepare() {
        FluidCatalog.bootstrap();
        registerGoldenBottleFluids();
        // Phase corrections live in the canonical material definitions, before READY freezes them.
        FluidCatalog.registerGeneratedMoltenFluids(GTMaterialRegistry.allMaterials());

        // ---- generated gas./liquid. fluids for gaseous/liquid materials (chemistry chains) ----
        FluidCatalog.registerGeneratedGasLiquidFluids(GTMaterialRegistry.allMaterials());
        // Material factories depend on initialized stats, and must finalize before native holders.
        FluidCatalog.finalizeMaterialFluidProperties();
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
