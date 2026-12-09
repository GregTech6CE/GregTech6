package gregtech.platform.neoforge;

import gregtech.bootstrap.GregTechBootstrap;
import gregtech.engine.mod.GregTechIdentity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;

/** NeoForge lifecycle adapter. Gameplay registrations are added by subsystem ports. */
@Mod(GregTechNeoForge.MOD_ID)
public final class GregTechNeoForge {
    public static final String MOD_ID = GregTechIdentity.MOD_ID;
    private final NeoPlatform platform;

    public GregTechNeoForge(IEventBus modEventBus, ModContainer modContainer) {
        platform = new NeoPlatform(modEventBus, modContainer);
        GregTechBootstrap.construct(platform);
        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(this::loadComplete);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        GregTechBootstrap.commonSetup(platform, event::enqueueWork);
    }

    private void loadComplete(FMLLoadCompleteEvent event) {
        GregTechBootstrap.loadComplete(platform);
    }
}
