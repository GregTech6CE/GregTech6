package gregtech;

import com.mojang.logging.LogUtils;
import gregtech.bootstrap.InitializationStep;
import gregtech.bootstrap.content.DataBootstrap;
import gregtech.bootstrap.content.MaterialBootstrap;
import gregtech.bootstrap.content.ToolBootstrap;
import gregtech.bootstrap.registration.MaterialItemRegistration;
import gregtech.bootstrap.registration.MaterialLinkBootstrap;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.mod.SetupOnce;
import gregtech.network.GTPackets;
import java.io.InputStream;
import java.util.Properties;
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
    public static final String API_VERSION;
    private static final SetupOnce SHARED_SETUP = new SetupOnce();

    public GregTech(FMLJavaModLoadingContext context) {
        gregtech.engine.addon.AddonCoreServices.bind();
        gregtech.engine.addon.AddonPlatformServices.bind();
        gregtech.engine.addon.AddonLoaderServices.bind();
        gregtech.api.mod.ModData.bindPresence(
                id -> net.minecraftforge.fml.ModList.get().isLoaded(NAMESPACE.equals(id) ? MODID : id));
        GTMaterialRegistry.setLogSink((warning, message) -> {
            if (warning) LOGGER.warn(message);
            else LOGGER.info(message);
        });
        IEventBus modEventBus = context.getModEventBus();

        GTPackets.register();

        // Base data must precede material items and dependent blocks.
        initialize("content", new DataBootstrap(), new MaterialBootstrap());

        // Shared content order plus the Forge-only families; then one submission for every register.
        gregtech.platform.forge.ForgeContent content = new gregtech.platform.forge.ForgeContent(modEventBus);
        content.bootstrap();
        initialize("tools", new ToolBootstrap());
        content.submit();

        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(this::loadComplete);

        GregTechConfig.prepareDirectory(net.minecraftforge.fml.loading.FMLPaths.CONFIGDIR.get());
        context.registerConfig(ModConfig.Type.COMMON, GregTechConfig.SPEC, GregTechConfig.COMMON_FILE);
        context.registerConfig(ModConfig.Type.CLIENT, GregTechConfig.CLIENT_SPEC, GregTechConfig.CLIENT_FILE);
    }

    private static void initialize(String phase, InitializationStep... steps) {
        for (InitializationStep step : steps) {
            try {
                step.run();
            } catch (RuntimeException failure) {
                String name = step.getClass().getSimpleName();
                LOGGER.error("[{}] {} initialization failed at {}", MODID, phase, name, failure);
                throw new IllegalStateException(phase + " initialization failed: " + name, failure);
            }
        }
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        SHARED_SETUP.run(GregTech::finishSharedSetup);
        event.enqueueWork(() -> {
            gregtech.content.registry.GTProjectiles.registerDispensers();
            gregtech.content.registry.GTDungeonBlocks.registerPotPlants();
            gregtech.content.recipe.ForgePotionBrewing.registerExtraIngredients();
        });
    }

    private static void finishSharedSetup() {
        initialize("material linking", new MaterialLinkBootstrap(), new MaterialItemRegistration());
        gregtech.engine.material.MaterialFormContent.publish();
        gregtech.content.recipe.GTBumbleBeeRecipes.register();
        gregtech.content.recipe.GTBumbleBeeRecipes.registerDisplayRows();
        gregtech.content.recipe.MachineRecipeBootstrap.load();
        gregtech.api.addon.GregTechAddons.dispatchRecipesReady(
                new gregtech.api.addon.GregTechAddon.Context("forge", "1.20.1"));
        gregtech.engine.addon.ExclusiveOutputMaps.audit();
        gregtech.content.multiblock.PlainStructureBlocks.resolve();
        gregtech.content.registry.MultiblockRegistration.validate();
        LOGGER.info("GT addon API {} ready: {}", API_VERSION, gregtech.api.addon.GregTechAddons.registeredIds());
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
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(NAMESPACE, path.toLowerCase());
    }

    private void loadComplete(final net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent event) {
        gregtech.content.recipe.ForgePotionBrewing.probe();
    }

    static {
        Properties properties = new Properties();
        try (InputStream stream =
                GregTech.class.getClassLoader().getResourceAsStream("META-INF/gt6ce-api/api-version")) {
            properties.load(stream);
        } catch (Exception e) {
            throw new RuntimeException("Failed to load API version", e);
        }
        API_VERSION = properties.getProperty("api_version");
    }
}
