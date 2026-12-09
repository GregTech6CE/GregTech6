package gregtech;

import com.mojang.logging.LogUtils;
import gregtech.bootstrap.GregTechBootstrap;
import gregtech.platform.forge.ForgePlatform;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(GregTech.MODID)
public class GregTech {
    public static final String MODID = gregtech.engine.mod.GregTechIdentity.MOD_ID;
    public static final String NAMESPACE = gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;
    public static final Logger LOGGER = LogUtils.getLogger();
    private final ForgePlatform platform;

    public GregTech(FMLJavaModLoadingContext context) {
        platform = new ForgePlatform(context);
        GregTechBootstrap.construct(platform);
        context.getModEventBus().addListener(this::commonSetup);
        context.getModEventBus().addListener(this::loadComplete);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        GregTechBootstrap.commonSetup(platform, event::enqueueWork);
    }

    private void loadComplete(final FMLLoadCompleteEvent event) {
        GregTechBootstrap.loadComplete(platform);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(NAMESPACE, path.toLowerCase());
    }
}
