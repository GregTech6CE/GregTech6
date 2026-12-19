package gregtech.bootstrap;

import static gregtech.engine.mod.GregTechIdentity.MOD_ID;
import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import com.mojang.logging.LogUtils;
import gregtech.api.addon.GregTechAddon;
import gregtech.api.addon.GregTechAddons;
import gregtech.api.mod.ModData;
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
import gregtech.platform.LoaderHooks;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import org.slf4j.Logger;
//? if >=1.21.1 {
/*import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
*///?} else {
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;
//?}

/** Construction queues content, common setup links native objects, load complete adds fallback rows. */
public final class GregTechBootstrap {
    private static final Logger LOGGER = LogUtils.getLogger();

    private GregTechBootstrap() {}

    public static void start(IEventBus bus, PlatformBootstrap platform) {
        bind(platform);
        initializeData();
        GTMaterialRegistry.init();
        ContentRegistration.bootstrap(ContentRegistrar.shared(), platform);
        platform.queueRecipes();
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

    private static void submit(IEventBus bus, PlatformBootstrap platform) {
        GTFluids.FLUID_TYPES.register(bus);
        GTFluids.FLUIDS.register(bus);
        GTFluids.registerAddonFluids(bus);
        GTItems.ITEMS.register(bus);
        GTItems.registerAddonItems(bus);
        GTBlocks.BLOCKS.register(bus);
        GTBlocks.BLOCK_ITEMS.register(bus);
        GTBlocks.registerAddonBlocks(bus);
        GTBlockEntities.register(bus);
        GTMenuTypes.submit(bus);
        GTCreativeTabs.TABS.register(bus);
        GTSounds.REGISTRY.register(bus);
        DeferredRegistry.Binder binder = DeferredRegistry.binder(bus);
        GTProjectiles.register(binder);
        GTFeatures.register(binder);
        platform.submit(bus);
        EventRegistrar.register(bus);
        bus.addListener((FMLCommonSetupEvent event) -> commonSetup(event, platform));
        bus.addListener((FMLLoadCompleteEvent event) ->
                event.enqueueWork(BuiltinEventCentrifugeRecipes::registerAfterNativeLoad));
    }

    private static void commonSetup(FMLCommonSetupEvent event, PlatformBootstrap platform) {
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

        event.enqueueWork(() -> {
            GTProjectiles.registerDispensers();
            GTDungeonBlocks.registerPotPlants();
            platform.registerVanillaInteractions();
        });
    }

    private static void logRegistration() {
        LOGGER.info("GT addon API {} ready: {}", LoaderHooks.addonApiVersion(), GregTechAddons.registeredIds());
        var collapsed = RecipeMap.collapsedSamples();
        LOGGER.info("Recipe tables: {} rows dropped as collapsed by optimization, per map {}, e.g. {}",
                RecipeMap.collapsedRecipesDropped(), RecipeMap.collapsedByMap(),
                collapsed.subList(0, Math.min(8, collapsed.size())));
        long items = BuiltInRegistries.ITEM.keySet().stream()
                .filter(id -> REGISTRY_NAMESPACE.equals(id.getNamespace()))
                .count();
        long blocks = BuiltInRegistries.BLOCK.keySet().stream()
                .filter(id -> REGISTRY_NAMESPACE.equals(id.getNamespace()))
                .count();
        LOGGER.info("{} loaded: {} materials, {} items, {} blocks",
                MOD_ID, GTMaterialRegistry.allMaterials().size(), items, blocks);
        if (items == 0) LOGGER.error("{} registered ZERO items - check MaterialPrefix bootstrap / DeferredRegister", MOD_ID);
    }
}
