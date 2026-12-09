package gregtech.platform.forge;

import gregtech.GregTechConfig;
import gregtech.bootstrap.BootDump;
import gregtech.bootstrap.ContentRegistration;
import gregtech.bootstrap.PlatformBootstrap;
import gregtech.bootstrap.SharedRegisters;
import gregtech.bootstrap.content.ForgeFluids;
import gregtech.bootstrap.content.ForgeRecipeSerializers;
import gregtech.bootstrap.registration.MaterialItemRegistration;
import gregtech.bootstrap.registration.MaterialLinkBootstrap;
import gregtech.content.recipe.ForgePotionBrewing;
import gregtech.content.recipe.GTBumbleBeeRecipes;
import gregtech.content.registry.*;
import gregtech.network.GTPackets;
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
    public ContentRegistration.PlatformContent content() {
        return this;
    }

    @Override
    public void queuePlatformRegistries() {
        ForgeRecipeSerializers.queue();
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
        ContentRegistration.platformFamily(registrar, "ForgeFluids", ForgeFluids::register);
        ContentRegistration.platformFamily(registrar, "GTIconSetBlocks", GTIconSetBlocks::registerAll);
        GTDecorBlocks.bindReferences();
        ContentRegistration.platformFamily(registrar, "GTMiscBlocks", GTMiscBlocks::registerAll);
    }

    @Override
    public java.util.Set<String> families() {
        return java.util.Set.of("ForgeFluids", "GTIconSetBlocks", "GTMiscBlocks");
    }

    @Override
    public void submit() {
        SharedRegisters.submit(bus);
        ForgeRecipeSerializers.submit(bus);
        GTEnchantments.register(bus);
    }
}
