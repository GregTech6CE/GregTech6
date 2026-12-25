package gregtech.platform.forge;

import gregtech.GregTechConfig;
import gregtech.bootstrap.PlatformBootstrap;
import gregtech.bridge.platform.ModBus;
import gregtech.content.registry.*;
import gregtech.platform.forge.enchantment.GTEnchantments;
import gregtech.platform.forge.fluid.FluidBootstrap;
import gregtech.platform.forge.network.GTPackets;
import gregtech.platform.forge.recipe.ForgePotionBrewing;
import gregtech.platform.forge.recipe.ToolBootstrap;
import gregtech.platform.forge.registry.GTDecorBlocks;
import gregtech.platform.forge.registry.GTIconSetBlocks;
import gregtech.platform.forge.registry.GTMiscBlocks;
import gregtech.platform.forge.registry.OreBlockEntity;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLPaths;

public final class ForgeContent implements PlatformBootstrap {
    private final FMLJavaModLoadingContext context;

    public ForgeContent(FMLJavaModLoadingContext context) {
        this.context = context;
    }

    @Override
    public void bind() {
        GTPackets.register();
        SpecialOreBlocks.bind(GTIconSetBlocks::all);
        GregTechConfig.prepareDirectory(FMLPaths.CONFIGDIR.get());
        context.registerConfig(ModConfig.Type.COMMON, GregTechConfig.SPEC.nativeSpec(), GregTechConfig.COMMON_FILE);
        context.registerConfig(
                ModConfig.Type.CLIENT, GregTechConfig.CLIENT_SPEC.nativeSpec(), GregTechConfig.CLIENT_FILE);
    }

    @Override
    public void blocks(ContentRegistrar registrar) {
        FluidBootstrap.register(registrar);
        // This catalog also binds black sand blocks and treated wood plates before the machine families.
        GTIconSetBlocks.registerAll(registrar);
        GTDecorBlocks.registerAll();
        GTMiscBlocks.registerAll(registrar);
    }

    @Override
    public void remainingBlocks(ContentRegistrar registrar) {
        OreBlockEntity.register(registrar);
    }

    @Override
    public void queueRecipes() {
        ToolBootstrap.register();
    }

    @Override
    public void submit(ModBus bus) {
        IEventBus raw = bus.raw();
        ToolBootstrap.submit(raw);
        GTEnchantments.register(raw);
        raw.addListener((FMLLoadCompleteEvent event) -> ForgePotionBrewing.probe());
    }

    @Override
    public void registerVanillaInteractions() {
        ForgePotionBrewing.registerExtraIngredients();
    }
}
