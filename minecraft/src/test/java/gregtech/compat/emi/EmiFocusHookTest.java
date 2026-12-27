package gregtech.compat.emi;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.GregTechConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Verifies {@link EmiFocusHook} state transitions and config gating without requiring EMI on the classpath. */
final class EmiFocusHookTest {
    @AfterEach
    void resetState() {
        EmiFocusHook.setHookInstalledForTesting(false);
        GregTechConfig.overrideEmiFocusLookupForTesting(null);
    }

    @Test
    void disabledUntilMixinReportsInstallation() {
        EmiFocusHook.setHookInstalledForTesting(false);
        GregTechConfig.overrideEmiFocusLookupForTesting(true);

        assertFalse(EmiFocusHook.isHookInstalled());
        assertFalse(EmiFocusHook.isEnabled());
    }

    @Test
    void enabledByDefaultOnceHookInstalledAndRespectsClientConfigToggle() {
        EmiFocusHook.setHookInstalledForTesting(false);
        GregTechConfig.overrideEmiFocusLookupForTesting(null);
        assertTrue(GregTechConfig.emiFocusLookup());

        EmiFocusHook.markHookInstalled();
        assertTrue(EmiFocusHook.isHookInstalled());
        assertTrue(EmiFocusHook.isEnabled());

        GregTechConfig.overrideEmiFocusLookupForTesting(false);
        assertTrue(EmiFocusHook.isHookInstalled());
        assertFalse(EmiFocusHook.isEnabled());

        GregTechConfig.overrideEmiFocusLookupForTesting(true);
        assertTrue(EmiFocusHook.isEnabled());
    }
}
