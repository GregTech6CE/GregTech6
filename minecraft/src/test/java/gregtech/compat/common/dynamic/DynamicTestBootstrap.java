package gregtech.compat.common.dynamic;

import static org.mockito.Mockito.mockStatic;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.common.util.flag.FeatureFlagLoader;
*///?} else {
import net.minecraftforge.network.NetworkHooks;
//?}

/** Shared dual-node registry bootstrap for JUnit tests constructing vanilla {@code ItemStack}s. */
public final class DynamicTestBootstrap {
    private static volatile boolean bootstrapped;

    private DynamicTestBootstrap() {}

    public static void ensureBootstrapped() {
        if (bootstrapped) {
            return;
        }
        synchronized (DynamicTestBootstrap.class) {
            if (bootstrapped) {
                return;
            }
            SharedConstants.tryDetectVersion();
//? if >=1.21.1 {
            /*try (var ignored = mockStatic(FeatureFlagLoader.class)) {
                Bootstrap.bootStrap();
            }
*///?} else {
            try (var ignored = mockStatic(NetworkHooks.class)) {
                Bootstrap.bootStrap();
            }
//?}
            bootstrapped = true;
        }
    }
}
