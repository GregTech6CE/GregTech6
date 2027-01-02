package gregtech.testjunit;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
//? if >=1.21.1 {
/*import java.util.List;
import java.util.Map;
import net.neoforged.fml.loading.LoadingModList;
*///?}

/**
 * Single JUnit-only entry point for initializing read-only vanilla Minecraft registries
 * ({@code Items.*}, {@code Blocks.*}, {@code Fluids.*}, {@code ItemStack}, {@code RegistryAccess.EMPTY})
 * without Mockito or ModLauncher.
 *
 * <p>Mod registries ({@code GTBlocks}/{@code GTItems}), bound {@code TagKey}s, real
 * {@code RecipeManager}s, and full 1.21.1 {@code HolderLookup.Provider}s are not initialized here;
 * tests requiring them belong in GameTest or behind a thin seam.
 */
public final class VanillaTestBootstrap {
    private static volatile boolean bootstrapped;

    private VanillaTestBootstrap() {}

    public static void ensureBootstrapped() {
        if (bootstrapped) {
            return;
        }
        synchronized (VanillaTestBootstrap.class) {
            if (bootstrapped) {
                return;
            }
            SharedConstants.tryDetectVersion();
//? if >=1.21.1 {
            /*if (LoadingModList.get() == null) {
                LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
            }
            Bootstrap.bootStrap();
*///?} else {
            try {
                Bootstrap.bootStrap();
            } catch (ExceptionInInitializerError error) {
                // NetworkHooks.init() runs at the very end of Forge's Bootstrap.bootStrap() and
                // requires ModLauncher; BuiltInRegistries and GameData.vanillaSnapshot() are already
                // initialized before it runs. Rethrow any unrelated initializer failure.
                if (!isNetworkHooksInitFailure(error)) {
                    throw error;
                }
            }
//?}
            bootstrapped = true;
        }
    }

//? if <1.21.1 {
    private static boolean isNetworkHooksInitFailure(Throwable error) {
        for (Throwable current = error; current != null; current = current.getCause()) {
            for (StackTraceElement frame : current.getStackTrace()) {
                if ("net.minecraftforge.network.NetworkHooks".equals(frame.getClassName())) {
                    return true;
                }
            }
        }
        return false;
    }
//?}
}
