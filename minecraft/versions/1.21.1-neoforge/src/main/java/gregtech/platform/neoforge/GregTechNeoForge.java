package gregtech.platform.neoforge;

import com.mojang.logging.LogUtils;
import gregtech.GregTechConfig;
import gregtech.api.addon.GregTechAddon;
import gregtech.api.mod.ModData;
import gregtech.bootstrap.GregTechBootstrap;
import gregtech.content.data.MaterialPrefixes;
import gregtech.content.data.ModReferences;
import gregtech.content.material.MaterialItemCompositions;
import gregtech.content.registry.GTBlackSands;
import gregtech.content.registry.GTSpecialOreBlocks;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.platform.neoforge.registry.NeoContent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;

/** NeoForge lifecycle adapter. Gameplay registrations are added by subsystem ports. */
@Mod(GregTechNeoForge.MOD_ID)
public final class GregTechNeoForge {
    public static final String MOD_ID = GregTechIdentity.MOD_ID;
    public static final String NAMESPACE = GregTechIdentity.REGISTRY_NAMESPACE;
    private static final Logger LOGGER = LogUtils.getLogger();

    public GregTechNeoForge(IEventBus modEventBus, ModContainer modContainer) {
        GregTechBootstrap.bindAddonServices();
        GregTechConfig.prepareDirectory(FMLPaths.CONFIGDIR.get());
        modContainer.registerConfig(ModConfig.Type.COMMON, GregTechConfig.SPEC, GregTechConfig.COMMON_FILE);
        modContainer.registerConfig(ModConfig.Type.CLIENT, GregTechConfig.CLIENT_SPEC, GregTechConfig.CLIENT_FILE);
        // No material/metadata holder may initialize before this platform binding.
        ModData.bindPresence(id -> ModList.get().isLoaded(NAMESPACE.equals(id) ? MOD_ID : id));
        GTMaterialRegistry.setLogSink((warning, message) -> {
            if (warning) LOGGER.warn(message);
            else LOGGER.info(message);
        });
        MaterialPrefixes.bootstrap();
        ModReferences.UNKNOWN.getClass();
        GTMaterialRegistry.init();
        // Shared content order plus the NeoForge-only families; then one submission for every register.
        NeoContent content = new NeoContent(modEventBus);
        content.bootstrap();
        content.submit();
        modEventBus.addListener(this::commonSetup);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        GTSpecialOreBlocks.registerCompositions();
        GTBlackSands.registerCompositions();
        MaterialItemCompositions.registerVanillaBindings();
        MaterialItemCompositions.registerCommon();
        GregTechBootstrap.finishCommonSetup(new GregTechAddon.Context("neoforge", "1.21.1"), addonApiVersion());
        long itemCount = BuiltInRegistries.ITEM.keySet().stream()
                .filter(id -> NAMESPACE.equals(id.getNamespace()))
                .count();
        long blockCount = BuiltInRegistries.BLOCK.keySet().stream()
                .filter(id -> NAMESPACE.equals(id.getNamespace()))
                .count();
        LOGGER.info(
                "{} loaded: {} materials, {} items, {} blocks",
                MOD_ID,
                GTMaterialRegistry.allMaterials().size(),
                itemCount,
                blockCount);
        event.enqueueWork(GregTechBootstrap::registerVanillaInteractions);
    }

    private static String addonApiVersion() {
        return ModList.get()
                .getModContainerById(MOD_ID)
                .map(container -> container.getModInfo().getModProperties().get("apiVersion"))
                .map(Object::toString)
                .orElse("unknown");
    }
}
