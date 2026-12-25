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
        FluidCatalog.registerGeneratedMoltenFluids(GTMaterialRegistry.allMaterials());
        FluidCatalog.registerGeneratedGasLiquidFluids(GTMaterialRegistry.allMaterials());
        FluidCatalog.finalizeMaterialFluidProperties();
        prepared = true;
    }
}
