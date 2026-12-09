package gregtech.platform.forge;

import gregtech.GregTechConfig;
import gregtech.bootstrap.BootDump;
import gregtech.bootstrap.ContentRegistration;
import gregtech.bootstrap.PlatformBootstrap;
import gregtech.bootstrap.PlatformInfo;
import gregtech.bootstrap.content.FluidBootstrap;
import gregtech.bootstrap.content.ToolBootstrap;
import gregtech.bootstrap.registration.MaterialItemRegistration;
import gregtech.bootstrap.registration.MaterialLinkBootstrap;
import gregtech.content.data.GregTechData;
import gregtech.content.recipe.ForgePotionBrewing;
import gregtech.content.recipe.GTBumbleBeeRecipes;
import gregtech.content.registry.*;
import gregtech.content.worldgen.GTFeatures;
import gregtech.network.GTPackets;
import gregtech.platform.LoaderHooks;
import net.minecraft.SharedConstants;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLPaths;

/**
 * Forge startup adapter: the Forge-only content families, the one register submission point, and
 * the loader steps the shared orchestrator calls.
 */
public final class ForgePlatform implements PlatformBootstrap, ContentRegistration.PlatformContent {
    private final FMLJavaModLoadingContext context;
    private final IEventBus bus;

    public ForgePlatform(FMLJavaModLoadingContext context) {
        this.context = context;
        this.bus = context.getModEventBus();
        BootDump.install();
    }

    @Override
    public PlatformInfo info() {
        return new PlatformInfo(
                LoaderHooks.loaderId(), SharedConstants.getCurrentVersion().getName());
    }

    @Override
    public java.nio.file.Path configDirectory() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public void registerConfigs() {
        context.registerConfig(ModConfig.Type.COMMON, GregTechConfig.SPEC, GregTechConfig.COMMON_FILE);
        context.registerConfig(ModConfig.Type.CLIENT, GregTechConfig.CLIENT_SPEC, GregTechConfig.CLIENT_FILE);
    }

    @Override
    public void registerNetwork() {
        GTPackets.register();
    }

    @Override
    public void initializeDataHolders() {
        GregTechData.init();
    }

    @Override
    public ContentRegistration.PlatformContent content() {
        return this;
    }

    @Override
    public void queuePlatformRegistries() {
        new ToolBootstrap().run();
    }

    @Override
    public void linkMaterials() {
        new MaterialLinkBootstrap().run();
        new MaterialItemRegistration().run();
        gregtech.engine.material.MaterialFormContent.publish();
        GTBumbleBeeRecipes.register();
        GTBumbleBeeRecipes.registerDisplayRows();
    }

    @Override
    public void mainThreadSetup() {
        ForgePotionBrewing.registerExtraIngredients();
    }

    @Override
    public void onLoadComplete() {
        ForgePotionBrewing.probe();
    }

    @Override
    public void blocks(ContentRegistrar registrar) {
        new FluidBootstrap().run();
        GTIconSetBlocks.registerAll(registrar);
        GTBushes.registerAll(registrar);
        GTSurfaceBlocks.initializeDiggables(registrar);
        GTSafes.initialize(registrar);
        GTCraftingTables.initialize(registrar);
        GTStorageContainers.initialize(registrar);
        GTRelaysFilters.initialize(registrar);
        GTMetalChests.initialize(registrar);
        GTBumbleBlocks.initialize(registrar);
        GTManualStations.initialize(registrar);
        GTDecorBlocks.registerAll();
        GTMiscBlocks.registerAll(registrar);
    }

    @Override
    public void machines(ContentRegistrar registrar) {
        GTFluidPipes.registerAll(registrar);
        GTTanks.registerAll(registrar);
        GTBurningBoxes.registerAll(registrar);
        GTSmeltery.register(registrar);
        GTHoppers.register(registrar);
        GTLogisticsWire.register(registrar);
        AddonSensorRegistration.register(registrar);
        GTBasicMachines.registerAll(registrar);
        GTMassStorages.initialize(registrar);
        GTToolBlocks.registerAll(registrar);
    }

    @Override
    public void submit() {
        GTFluids.FLUID_TYPES.register(bus);
        GTFluids.FLUIDS.register(bus);
        GTFluids.registerAddonFluids(bus);
        ToolBootstrap.submit(bus);
        GTItems.ITEMS.register(bus);
        GTItems.registerAddonItems(bus);
        GTBlocks.BLOCKS.register(bus);
        GTBlocks.BLOCK_ITEMS.register(bus);
        GTBlocks.registerAddonBlocks(bus);
        GTBlockEntities.register(bus);
        GTCreativeTabs.TABS.register(bus);
        GTSounds.REGISTRY.register(bus);
        GTMenuTypes.registerAll();
        GTMenuTypes.submit(bus);
        GTProjectiles.register(bus);
        GTFeatures.register(bus);
        GTEnchantments.register(bus);
    }
}
