package gregtech.bootstrap;

import com.mojang.logging.LogUtils;
import gregtech.GregTechConfig;
import gregtech.api.addon.GregTechAddons;
import gregtech.api.mod.ModData;
import gregtech.content.material.MaterialItemCompositions;
import gregtech.content.multiblock.PlainStructureBlocks;
import gregtech.content.recipe.GTBumbleBeeRecipes;
import gregtech.content.recipe.MachineRecipeBootstrap;
import gregtech.content.recipe.RecipePublication;
import gregtech.content.registry.ContentRegistrar;
import gregtech.content.registry.GTDungeonBlocks;
import gregtech.content.registry.GTProjectiles;
import gregtech.content.registry.MultiblockRegistration;
import gregtech.engine.addon.AddonCoreServices;
import gregtech.engine.addon.AddonLoaderServices;
import gregtech.engine.addon.AddonPlatformServices;
import gregtech.engine.addon.ExclusiveOutputMaps;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialFormContent;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.engine.mod.SetupOnce;
import gregtech.platform.LoaderHooks;
import java.util.function.Consumer;
import org.slf4j.Logger;

/**
 * The single startup order for both loaders. Platform adapters supply only the steps that differ;
 * shared steps are written here once.
 */
public final class GregTechBootstrap {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final SetupOnce COMMON_SETUP = new SetupOnce();

    private GregTechBootstrap() {}

    public static void construct(PlatformBootstrap platform) {
        BootDump.install();
        BootRunner runner = BootRunner.instance();
        runner.phase(
                BootPhase.BIND,
                runner.step("addon services", GregTechBootstrap::bindAddonServices),
                runner.step(
                        "mod presence",
                        () -> ModData.bindPresence(id -> LoaderHooks.isModLoaded(
                                GregTechIdentity.REGISTRY_NAMESPACE.equals(id) ? GregTechIdentity.MOD_ID : id))),
                runner.step(
                        "material log sink",
                        () -> GTMaterialRegistry.setLogSink((warning, message) -> {
                            if (warning) LOGGER.warn(message);
                            else LOGGER.info(message);
                        })),
                runner.step("config directory", () -> GregTechConfig.prepareDirectory(platform.configDirectory())),
                runner.step("config registration", platform::registerConfigs),
                runner.step("network", platform::registerNetwork));
        runner.phase(BootPhase.DATA, runner.step("data holders", DataHolders::initialize));
        runner.phase(BootPhase.MATERIALS, runner.step("material registry", () -> GTMaterialRegistry.init()));
        runner.phase(
                BootPhase.CONTENT,
                runner.step(
                        "content registration",
                        () -> ContentRegistration.bootstrap(ContentRegistrar.shared(), platform.content())),
                runner.step("platform registries", platform::queuePlatformRegistries),
                runner.step("runtime crafting", () -> RecipePublication.register(platform.runtimeCrafting())));
        runner.phase(
                BootPhase.SUBMIT,
                runner.step("seal content", ContentRegistrar.shared()::seal),
                runner.step("submit", platform::submit));
    }

    public static void commonSetup(PlatformBootstrap platform, Consumer<Runnable> mainThread) {
        BootRunner runner = BootRunner.instance();
        COMMON_SETUP.run(() -> {
            runner.phase(
                    BootPhase.COMPOSITIONS,
                    runner.step("vanilla bindings", MaterialItemCompositions::registerVanillaBindings),
                    runner.step("shared compositions", MaterialItemCompositions::registerCommon),
                    runner.step("platform compositions", platform::registerPlatformCompositions));
            runner.phase(BootPhase.FORMS, runner.step("form content", MaterialFormContent::publish));
            runner.phase(
                    BootPhase.RECIPES,
                    runner.step("bumblebee recipes", GTBumbleBeeRecipes::registerAll),
                    runner.step("machine recipes", MachineRecipeBootstrap::load));
            runner.phase(
                    BootPhase.ADDONS,
                    runner.step(
                            "recipes ready",
                            () -> GregTechAddons.dispatchRecipesReady(
                                    platform.info().addonContext())));
            runner.phase(
                    BootPhase.VERIFY,
                    runner.step("exclusive outputs", ExclusiveOutputMaps::audit),
                    runner.step("structure blocks", PlainStructureBlocks::resolve),
                    runner.step("multiblocks", MultiblockRegistration::validate),
                    runner.step("boot report", BootReport::log));
        });
        mainThread.accept(() -> runner.phase(
                BootPhase.MAIN_THREAD,
                runner.step("dispensers", GTProjectiles::registerDispensers),
                runner.step("pot plants", GTDungeonBlocks::registerPotPlants),
                runner.step("platform main thread", platform::mainThreadSetup)));
    }

    public static void loadComplete(PlatformBootstrap platform) {
        BootRunner runner = BootRunner.instance();
        runner.phase(BootPhase.LOAD_COMPLETE, runner.step("platform load complete", platform::onLoadComplete));
    }

    private static void bindAddonServices() {
        AddonCoreServices.bind();
        AddonPlatformServices.bind();
        AddonLoaderServices.bind();
    }
}
