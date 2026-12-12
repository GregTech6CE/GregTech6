package gregtech.platform.forge;

import gregtech.GregTechConfig;
import gregtech.api.material.GTValues;
import gregtech.bootstrap.PlatformBootstrap;
import gregtech.bootstrap.content.FluidBootstrap;
import gregtech.bootstrap.content.ToolBootstrap;
import gregtech.content.recipe.ForgePotionBrewing;
import gregtech.content.registry.*;
import gregtech.content.worldgen.GTSurfaceFlora;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.network.GTPackets;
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
        GregTechConfig.prepareDirectory(FMLPaths.CONFIGDIR.get());
        context.registerConfig(ModConfig.Type.COMMON, GregTechConfig.SPEC, GregTechConfig.COMMON_FILE);
        context.registerConfig(ModConfig.Type.CLIENT, GregTechConfig.CLIENT_SPEC, GregTechConfig.CLIENT_FILE);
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
    public void queueRecipes() {
        ToolBootstrap.register();
    }

    @Override
    public void submit(IEventBus bus) {
        ToolBootstrap.submit(bus);
        GTEnchantments.register(bus);
        bus.addListener((FMLLoadCompleteEvent event) -> ForgePotionBrewing.probe());
    }

    @Override
    public void registerCompositions() {
        for (String colour : GTSurfaceFlora.GLOWTUS_COLOURS) {
            var glowtus = GTSurfaceFlora.glowtus(colour);
            if (glowtus == null) throw new IllegalStateException("Missing glowtus_" + colour);
            ItemMaterialRegistry.register(
                    glowtus.asItem(), null, gregtech.content.material.Materials.Glowstone, GTValues.U4);
        }
    }

    @Override
    public void registerVanillaInteractions() {
        ForgePotionBrewing.registerExtraIngredients();
    }
}
