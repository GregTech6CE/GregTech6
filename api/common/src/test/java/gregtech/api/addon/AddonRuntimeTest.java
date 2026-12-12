package gregtech.api.addon;

import gregtech.api.internal.AddonRuntime;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AddonRuntimeTest {
    @Test
    void hostQueriesFailBeforeTheRuntimeIsBound() {
        IllegalStateException error = assertThrows(IllegalStateException.class, AddonRuntime::services);
        assertTrue(error.getMessage().contains("not installed"));
    }
}
