package gregtech.compat.guideme;

import gregtech.bridge.platform.LoaderHooks;
import javax.annotation.Nullable;
import net.minecraft.world.entity.player.Player;

/**
 * Isolation boundary for the optional GuideME dependency.
 *
 * <p>Keeps zero {@code guideme.*} imports so callers can safely load this class when GuideME is absent.</p>
 */
public final class GuideMeBridge {
    public static final String MOD_ID = "guideme";

    private GuideMeBridge() {}

    public static boolean isLoaded() {
        return LoaderHooks.isModLoaded(MOD_ID);
    }

    /** Registers the GT6CE guide on the client before {@code RegisterClientReloadListenersEvent}. */
    public static void registerClient() {
        if (isLoaded()) GuideMeClientInit.register();
    }

    /**
     * Opens the GT6CE guide on the client side when GuideME is installed.
     *
     * @param pagePath optional page path (defaults to the {@code gt6ce} namespace); null or blank opens the start page
     * @return {@code true} when GuideME is loaded, {@code false} otherwise
     */
    public static boolean openGuide(Player player, @Nullable String pagePath) {
        if (!isLoaded()) return false;
        if (player != null && player.level().isClientSide()) GuideMeClientInit.openGuide(player, pagePath);
        return true;
    }
}
