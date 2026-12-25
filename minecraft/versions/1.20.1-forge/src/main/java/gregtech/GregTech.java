package gregtech;

import com.mojang.logging.LogUtils;
import gregtech.bootstrap.GregTechBootstrap;
import gregtech.bridge.platform.ModBus;
import gregtech.compat.guideme.GuideMeBridge;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.platform.forge.ForgeContent;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLLoader;
import org.slf4j.Logger;

@Mod(GregTech.MODID)
public class GregTech {
    public static final String MODID = GregTechIdentity.MOD_ID;
    public static final String NAMESPACE = GregTechIdentity.REGISTRY_NAMESPACE;
    public static final Logger LOGGER = LogUtils.getLogger();

    public GregTech(FMLJavaModLoadingContext context) {
        GregTechBootstrap.start(ModBus.of(context.getModEventBus()), new ForgeContent(context));
        if (FMLLoader.getDist().isClient()) GuideMeBridge.registerClient();
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(NAMESPACE, path.toLowerCase());
    }
}
