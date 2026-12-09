package gregtech.bootstrap;

import gregtech.api.addon.GregTechAddon;

/** Loader identity reported to addons and the boot report. */
public record PlatformInfo(String loader, String minecraftVersion) {
    public GregTechAddon.Context addonContext() {
        return new GregTechAddon.Context(loader, minecraftVersion);
    }
}
