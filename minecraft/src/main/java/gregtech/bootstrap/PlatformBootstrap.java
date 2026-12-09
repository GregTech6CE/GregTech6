package gregtech.bootstrap;

import gregtech.content.recipe.RecipePublication;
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

    ContentRegistration.PlatformContent content();

    void queuePlatformRegistries();

    void submit();

    /** Loader-specific item and block compositions, after the shared submissions. */
    void registerPlatformCompositions();

    /** The node's runtime crafting contribution, registered while CONTENT is still open. */
    RecipePublication.Contribution runtimeCrafting();

    default void mainThreadSetup() {}

    default void onLoadComplete() {}
}
