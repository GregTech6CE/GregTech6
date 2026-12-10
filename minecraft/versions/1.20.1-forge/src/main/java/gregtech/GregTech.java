package gregtech;

import com.mojang.logging.LogUtils;
import gregtech.api.addon.GregTechAddon;
import gregtech.bootstrap.GregTechBootstrap;
import gregtech.bootstrap.content.ToolBootstrap;
import gregtech.content.data.GregTechData;
import gregtech.content.material.MaterialItemCompositions;
import gregtech.content.registry.GTMaterialRegistration;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.network.GTPackets;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;

@Mod(GregTech.MODID)
public class GregTech {
    public static final String MODID = gregtech.engine.mod.GregTechIdentity.MOD_ID;
    public static final String NAMESPACE = gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;
    public static final Logger LOGGER = LogUtils.getLogger();

    public GregTech(FMLJavaModLoadingContext context) {
        GregTechBootstrap.bindAddonServices();
        gregtech.api.mod.ModData.bindPresence(
                id -> net.minecraftforge.fml.ModList.get().isLoaded(NAMESPACE.equals(id) ? MODID : id));
        GTMaterialRegistry.setLogSink((warning, message) -> {
            if (warning) LOGGER.warn(message);
            else LOGGER.info(message);
        });
        IEventBus modEventBus = context.getModEventBus();

        GTPackets.register();

        // Base data must precede material items and dependent blocks.
        GregTechData.init();
        GTMaterialRegistry.init();

        // Shared content order plus the Forge-only families; then one submission for every register.
        gregtech.platform.forge.ForgeContent content = new gregtech.platform.forge.ForgeContent(modEventBus);
        content.bootstrap();
        ToolBootstrap.register();
        content.submit();

        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(this::loadComplete);

        GregTechConfig.prepareDirectory(net.minecraftforge.fml.loading.FMLPaths.CONFIGDIR.get());
        context.registerConfig(ModConfig.Type.COMMON, GregTechConfig.SPEC, GregTechConfig.COMMON_FILE);
        context.registerConfig(ModConfig.Type.CLIENT, GregTechConfig.CLIENT_SPEC, GregTechConfig.CLIENT_FILE);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        MaterialItemCompositions.registerVanillaBindings();
        GTMaterialRegistration.registerAll();
        GregTechBootstrap.finishCommonSetup(new GregTechAddon.Context("forge", "1.20.1"), addonApiVersion());
        // Optimization can drop a row when its inputs and outputs cancel each other out.
        var collapsed = gregtech.engine.recipe.RecipeMap.collapsedSamples();
        LOGGER.info(
                "Recipe tables: {} rows dropped as collapsed by optimization, per map {}, e.g. {}",
                gregtech.engine.recipe.RecipeMap.collapsedRecipesDropped(),
                gregtech.engine.recipe.RecipeMap.collapsedByMap(),
                collapsed.subList(0, Math.min(8, collapsed.size())));

        long itemCount = ForgeRegistries.ITEMS.getKeys().stream()
                .filter(id -> NAMESPACE.equals(id.getNamespace()))
                .count();
        long blockCount = ForgeRegistries.BLOCKS.getKeys().stream()
                .filter(id -> NAMESPACE.equals(id.getNamespace()))
                .count();
        LOGGER.info(
                "{} loaded: {} materials, {} items, {} blocks",
                MODID,
                GTMaterialRegistry.allMaterials().size(),
                itemCount,
                blockCount);
        if (itemCount == 0) {
            LOGGER.error("{} registered ZERO items — check MaterialPrefix bootstrap / DeferredRegister", MODID);
        }

        event.enqueueWork(() -> {
            GregTechBootstrap.registerVanillaInteractions();
            gregtech.content.recipe.ForgePotionBrewing.registerExtraIngredients();
        });
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(NAMESPACE, path.toLowerCase());
    }

    private void loadComplete(final net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent event) {
        gregtech.content.recipe.ForgePotionBrewing.probe();
    }

    private static String addonApiVersion() {
        return net.minecraftforge.fml.ModList.get()
                .getModContainerById(MODID)
                .map(container -> container.getModInfo().getModProperties().get("apiVersion"))
                .map(Object::toString)
                .orElse("unknown");
    }
}
