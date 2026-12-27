package gregtech.compat.emi;

import gregtech.GregTechConfig;

/**
 * Runtime installation state and client config gate for {@code EmiFocusHookMixin}.
 *
 * <p>Intentionally contains zero {@code dev.emi.*} imports so {@code GTOptimizationMixinPlugin}
 * can record mixin installation without triggering EMI class loading.</p>
 */
public final class EmiFocusHook {
    private static volatile boolean hookInstalled;

    private EmiFocusHook() {}

    /** Marks the optional EMI focus mixin as installed during mixin application. */
    public static void markHookInstalled() {
        hookInstalled = true;
    }

    /** Returns {@code true} once {@code EmiFocusHookMixin} has been applied. */
    public static boolean isHookInstalled() {
        return hookInstalled;
    }

    /**
     * Returns {@code true} only when the optional EMI focus mixin is installed and the client
     * configuration switch {@code compat.emi_focus_lookup} is enabled.
     */
    public static boolean isEnabled() {
        return hookInstalled && GregTechConfig.emiFocusLookup();
    }

    /** Package-private reset helper for unit tests. */
    static void setHookInstalledForTesting(boolean installed) {
        hookInstalled = installed;
    }
}
