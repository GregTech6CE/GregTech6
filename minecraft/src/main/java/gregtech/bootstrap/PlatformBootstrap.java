package gregtech.bootstrap;

import java.nio.file.Path;

/**
 * Loader-specific startup work called by {@link GregTechBootstrap}. Signatures use version-neutral
 * types; each implementation owns its event bus and mod container.
 */
public interface PlatformBootstrap {
    default PlatformInfo info() {
        return PlatformInfo.current();
    }

    Path configDirectory();

    void registerConfigs();

    void registerNetwork();

    /** Transitional: the pre-orchestrator data holders; removed once each platform owns them. */
    void initializeDataHolders();

    ContentRegistration.PlatformContent content();

    void queuePlatformRegistries();

    void submit();

    /** Transitional: every step before {@code MachineRecipeBootstrap.load()}; removed in a later pass. */
    void linkMaterials();

    default void verify() {}

    default void mainThreadSetup() {}

    default void onLoadComplete() {}
}
