package gregtech.bootstrap;

import gregtech.bridge.platform.ModBus;

/** Loader-specific operations in the order owned by {@link GregTechBootstrap}. */
public interface PlatformBootstrap extends ContentRegistration.PlatformContent {
    void bind();

    void queueRecipes();

    /** Attaches registers and listeners. Native entries become available at their registry events. */
    void submit(ModBus bus);

    default void registerVanillaInteractions() {}
}
