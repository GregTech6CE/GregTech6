package gregtech.bootstrap;

import static gregtech.engine.mod.GregTechIdentity.MOD_ID;
import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import com.mojang.logging.LogUtils;
import gregtech.api.addon.GregTechAddon;
import gregtech.api.addon.GregTechAddons;
import gregtech.api.mod.ModData;
import gregtech.bridge.platform.LoaderHooks;
import gregtech.bridge.platform.ModBus;
import gregtech.bridge.registry.ArmorMaterialBridge;
import gregtech.bridge.registry.DeferredRegistry;
import gregtech.content.data.FuelRecipeMaps;
import gregtech.content.data.GregTechTags;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefixes;
import gregtech.content.material.MaterialItemCompositions;
import gregtech.content.multiblock.PlainStructureBlocks;
import gregtech.content.recipe.BuiltinEventCentrifugeRecipes;
import gregtech.content.recipe.GTBumbleBeeRecipes;
import gregtech.content.recipe.MachineRecipeBootstrap;
import gregtech.content.registry.*;
import gregtech.content.worldgen.GTFeatures;
import gregtech.engine.addon.AddonPlatformServices;
import gregtech.engine.addon.ExclusiveOutputMaps;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialFormContent;
import gregtech.engine.recipe.RecipeMap;
import gregtech.platform.EventRegistrar;
import java.util.function.Consumer;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import org.slf4j.Logger;

/** Construction queues content, common setup links native objects, load complete adds fallback rows. */
public final class GregTechBootstrap {
    private static final Logger LOGGER = LogUtils.getLogger();

    private GregTechBootstrap() {}

    public static void start(ModBus bus, PlatformBootstrap platform) {
        bind(platform);
        initializeData();
        GTMaterialRegistry.init();
        ContentRegistration.bootstrap(ContentRegistrar.shared(), platform);
        GTRecipeSerializers.queue();
        submit(bus, platform);
    }

    private static void bind(PlatformBootstrap platform) {
        ModData.bindPresence(LoaderHooks::isModLoaded);
        AddonPlatformServices.bind();
        GTMaterialRegistry.setLogSink((warning, message) -> {
            if (warning) LOGGER.warn(message);
            else LOGGER.info(message);
        });
        platform.bind();
    }

    private static void initializeData() {
        GregTechTags.bootstrap();
        MaterialPrefixes.bootstrap();
        MachineRecipeMaps.bootstrap();
        FuelRecipeMaps.bootstrap();
    }

    private static void submit(ModBus bus, PlatformBootstrap platform) {
        DeferredRegistry.Binder binder = bus.binder();
        GTFluids.register(binder);
        GTItems.register(binder);
        GTBlocks.register(binder);
        GTBlockEntities.register(binder);
        GTMenuTypes.register(binder);
        ArmorMaterialBridge.register(binder);
        binder.register(GTCreativeTabs.TABS);
        binder.register(GTSounds.REGISTRY);
        GTProjectiles.register(binder);
        GTFeatures.register(binder);
        GTRecipeSerializers.register(binder);
        platform.submit(bus);
        EventRegistrar.register(bus);
        bus.onCommonSetup(enqueueWork -> commonSetup(enqueueWork, platform));
        bus.onLoadComplete(enqueueWork -> enqueueWork.accept(BuiltinEventCentrifugeRecipes::registerAfterNativeLoad));
    }

    private static void commonSetup(Consumer<Runnable> enqueueWork, PlatformBootstrap platform) {
        MaterialItemCompositions.registerVanillaBindings();
        MaterialItemCompositions.registerCommon();
        MaterialFormContent.publish();
        GTBumbleBeeRecipes.register();
        GTBumbleBeeRecipes.registerDisplayRows();
        MachineRecipeBootstrap.load();
        GregTechAddons.dispatchRecipesReady(new GregTechAddon.Context(
                LoaderHooks.loaderId(), SharedConstants.getCurrentVersion().getName()));
        ExclusiveOutputMaps.audit();
        PlainStructureBlocks.resolve();
        MultiblockRegistration.validate();
        logRegistration();

        enqueueWork.accept(() -> {
            GTProjectiles.registerDispensers();
            GTDungeonBlocks.registerPotPlants();
            platform.registerVanillaInteractions();
        });
    }

    private static void logRegistration() {
        LOGGER.info("GT addon API {} ready: {}", LoaderHooks.addonApiVersion(), GregTechAddons.registeredIds());
        var collapsed = RecipeMap.collapsedSamples();
        LOGGER.info(
                "Recipe tables: {} rows dropped as collapsed by optimization, per map {}, e.g. {}",
                RecipeMap.collapsedRecipesDropped(),
                RecipeMap.collapsedByMap(),
                collapsed.subList(0, Math.min(8, collapsed.size())));
        long items = BuiltInRegistries.ITEM.keySet().stream()
                .filter(id -> REGISTRY_NAMESPACE.equals(id.getNamespace()))
                .count();
        long blocks = BuiltInRegistries.BLOCK.keySet().stream()
                .filter(id -> REGISTRY_NAMESPACE.equals(id.getNamespace()))
                .count();
        LOGGER.info(
                "{} loaded: {} materials, {} items, {} blocks",
                MOD_ID,
                GTMaterialRegistry.allMaterials().size(),
                items,
                blocks);
        if (items == 0) {
            LOGGER.error("{} registered ZERO items - check MaterialPrefix bootstrap / DeferredRegister", MOD_ID);
        }
    }
}
