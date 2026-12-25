package gregtech.platform.neoforge;

import gregtech.bootstrap.GregTechBootstrap;
import gregtech.bridge.platform.ModBus;
import gregtech.compat.guideme.GuideMeBridge;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.platform.neoforge.registry.NeoContent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLLoader;

@Mod(GregTechNeoForge.MOD_ID)
public final class GregTechNeoForge {
    public static final String MOD_ID = GregTechIdentity.MOD_ID;
    public static final String NAMESPACE = GregTechIdentity.REGISTRY_NAMESPACE;

    public GregTechNeoForge(IEventBus modEventBus, ModContainer modContainer) {
        GregTechBootstrap.start(ModBus.of(modEventBus), new NeoContent(modContainer));
        if (FMLLoader.getDist().isClient()) GuideMeBridge.registerClient();
    }
}
