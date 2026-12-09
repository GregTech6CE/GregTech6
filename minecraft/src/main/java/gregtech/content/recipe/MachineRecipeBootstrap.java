package gregtech.content.recipe;

import com.mojang.logging.LogUtils;
import gregtech.bootstrap.InitializationStep;
import gregtech.content.data.FuelRecipeMaps;
import gregtech.content.nuclear.ReactorRodRecipes;
import gregtech.content.tool.AnvilRecipeDefinitions;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;
import org.slf4j.Logger;

/**
 * Ordered machine-recipe initialization shared by both loaders.
 * Run after material bindings and forms; addon recipes-ready callbacks run after this completes.
 */
public final class MachineRecipeBootstrap {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final List<String> EXECUTED_STEPS = new ArrayList<>();

    private MachineRecipeBootstrap() {}

    public static void load() {
        gregtech.content.material.MeatItemMaterials.register();
        register("VanillaMaterialUnificationRecipes", VanillaMaterialUnificationRecipes::register);
        runStep("OreProcessingRecipeLoader", new OreProcessingRecipeLoader());
        runStep("PartRecipeLoader", new PartRecipeLoader());
        register("VanillaProcessingRecipes", VanillaProcessingRecipes::register);
        register("DiggableRecipes", DiggableRecipes::register);
        register("VanillaBlockProcessingRecipes", VanillaBlockProcessingRecipes::register);
        register("VanillaStoneMachineRecipes", VanillaStoneMachineRecipes::register);
        register("VanillaWoodProcessingRecipes", VanillaWoodProcessingRecipes::register);
        register("RegisteredWoodSurvivalRecipes", RegisteredWoodSurvivalRecipes::register);
        register("CropProcessingRecipes", CropProcessingRecipes::register);
        register("DyeProcessingRecipes", DyeProcessingRecipes::register);
        register("BathMaterialRecipes", BathMaterialRecipes::register);
        register("TextileFinishingRecipes", TextileFinishingRecipes::register);
        register("BiologicalMaterialRecipes", BiologicalMaterialRecipes::register);
        register("GlowtusProcessingRecipes", GlowtusProcessingRecipes::register);
        register("BedrockFlowerProcessingRecipes", BedrockFlowerProcessingRecipes::register);
        register("SurvivalUtilityRecipes", SurvivalUtilityRecipes::register);
        register("CrucibleSmeltingRecipes", CrucibleSmeltingRecipes::register);
        register("StructuralPartRecipes", StructuralPartRecipes::register);
        register("MachineCasingRecipes", MachineCasingRecipes::register);
        register("CapsuleCellRecipes", CapsuleCellRecipes::register);
        register("PowerCellRecipes", PowerCellRecipes::register);
        register("CapsuleCellRecipes.registerRecycling", CapsuleCellRecipes::registerRecycling);
        register("ImplosionRecipes", ImplosionRecipes::register);
        register("AnvilRecipeDefinitions", AnvilRecipeDefinitions::register);
        register("StoneAndToolSurvivalRecipes", StoneAndToolSurvivalRecipes::register);
        register("StoneVariantRecipes", StoneVariantRecipes::register);
        register("LaserStoneRecipes", LaserStoneRecipes::register);
        register("ElectronicsRecipes", ElectronicsRecipes::register);
        register("WireProcessingRecipes", WireProcessingRecipes::register);
        register("PolymerFormingRecipes", PolymerFormingRecipes::register);
        register("GrapheneNanofabricationRecipes", GrapheneNanofabricationRecipes::register);
        register("ReactorRodRecipes", ReactorRodRecipes::register);
        runStep("AlloyRecipeLoader", new AlloyRecipeLoader());
        runStep("DecompositionRecipeLoader", new DecompositionRecipeLoader());
        // Read-only check; the maps were initialized in DATA.
        runStep("fuel maps", FuelRecipeMaps::verify);
        runStep("FuelRecipeLoader", new FuelRecipeLoader());
        register("ConcreteMixerRecipes", ConcreteMixerRecipes::register);
        register("DynamiteMixerRecipes", DynamiteMixerRecipes::register);
        runStep("FusionRecipeLoader", new FusionRecipeLoader());
        runStep("MatterRecipeLoader", new MatterRecipeLoader());
        register("VanillaRecoveryRecipes", VanillaRecoveryRecipes::register);
        register("VehiclePackagingRecipes", VehiclePackagingRecipes::register);

        // Specific recipes win collisions. Generic form handlers follow them,
        // and the imported bulk tables remain last.
        register("MaterialFormConversionRecipes", MaterialFormConversionRecipes::register);
        register("GenerifierExplicitRecipes", GenerifierExplicitRecipes::register);
        register("GenerifierRecipeFamily", GenerifierRecipeFamily::register);
        register("MortarGrindingRecipes", MortarGrindingRecipes::register);
        register("PressAmmunitionRecipes", PressAmmunitionRecipes::register);
        register("WelderFamilyRecipes", WelderFamilyRecipes::register);
        register("PipeRecipes", PipeRecipes::register);
        register("SharpeningRecipes", SharpeningRecipes::register);
        register("AutoclaveRecipes", AutoclaveRecipes::register);
        register("AnvilShreddingRecipes", AnvilShreddingRecipes::register);
        register("ShredderRecyclingRecipes", ShredderRecyclingRecipes::register);
        register("CrusherFamilyRecipes", CrusherFamilyRecipes::register);
        register("FurnaceSmeltingRecipes", FurnaceSmeltingRecipes::register);
        register("LaserEmitterRecipes", LaserEmitterRecipes::register);
        register("BatteryCellRecipes", BatteryCellRecipes::register);
        register("GTMainRecipes", GTMainRecipes::register);
        register("GTMaterialDataRecipes", GTMaterialDataRecipes::register);
        register("FoodItemRecipes", FoodItemRecipes::register);
        register("CookingOilRecipes", CookingOilRecipes::register);

        // One typed producer per source table; each row names its source loader and ordinal.
        // Explicit priority and condition-aware collisions decide ties, not this registration order.
        runStep("GTChemRecipes", gregtech.content.recipe.generated.GTChemRecipes::register);
        runStep("GTOtherRecipes", gregtech.content.recipe.generated.GTOtherRecipes::register);
        runStep("GTCompoundMixerRecipes", gregtech.content.recipe.generated.GTCompoundMixerRecipes::register);
        runStep("GTFoodRecipes", gregtech.content.recipe.generated.GTFoodRecipes::register);
        runStep("GTExtruderRecipes", gregtech.content.recipe.generated.GTExtruderRecipes::register);
        runStep("GTVanillaRecipes", gregtech.content.recipe.generated.GTVanillaRecipes::register);
        runStep("GTTemporaryRecipes", gregtech.content.recipe.generated.GTTemporaryRecipes::register);
        runStep(
                "GTOreRecipes",
                () -> gregtech.content.recipe.generated.GTOreRecipes.register(
                        gregtech.GregTechConfig.easyU235Extraction()));
        // Comb and technology rows live inside GT6 item classes, outside the loader tables.
        runStep("GTCombRecipes", gregtech.content.recipe.generated.GTCombRecipes::register);
        runStep("GTTechnologyRecipes", gregtech.content.recipe.generated.GTTechnologyRecipes::register);
        runStep("BuiltinEventCentrifugeRecipes", BuiltinEventCentrifugeRecipes::register);
        gregtech.engine.material.ItemMaterialRegistry.validateExplicitSnapshot();
        gregtech.engine.recipe.RecipeDiagnostics.report();
        RecipeDump.afterRegistration();
    }

    private static void register(String name, IntSupplier registration) {
        runStep(name, () -> LOGGER.info("Registered {} recipes from {}", registration.getAsInt(), name));
    }

    private static void runStep(String name, InitializationStep step) {
        long started = System.nanoTime();
        try {
            step.run();
        } catch (RuntimeException failure) {
            throw new IllegalStateException("Machine recipe initialization failed: " + name, failure);
        }
        EXECUTED_STEPS.add(gregtech.bootstrap.BootTimeline.instance().current() + "/" + name);
        long elapsedMillis = (System.nanoTime() - started) / 1_000_000L;
        if (elapsedMillis >= 100) LOGGER.info("Machine recipe initialization: {} took {} ms", name, elapsedMillis);
    }

    /** {@code phase/step} entries in execution order; the startup-order tests read this trace. */
    public static List<String> executedSteps() {
        return List.copyOf(EXECUTED_STEPS);
    }
}
