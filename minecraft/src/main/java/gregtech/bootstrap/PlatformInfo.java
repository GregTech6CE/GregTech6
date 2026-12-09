package gregtech.bootstrap;

import gregtech.api.addon.GregTechAddon;
import gregtech.platform.LoaderHooks;
import net.minecraft.SharedConstants;

/** Loader identity reported to addons and the boot report. */
public record PlatformInfo(String loader, String minecraftVersion) {
    public static PlatformInfo current() {
        return new PlatformInfo(
                LoaderHooks.loaderId(), SharedConstants.getCurrentVersion().getName());
    }

    public GregTechAddon.Context addonContext() {
        return new GregTechAddon.Context(loader, minecraftVersion);
    }
}
