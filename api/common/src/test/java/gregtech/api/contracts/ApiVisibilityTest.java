package gregtech.api.contracts;

import gregtech.api.internal.AddonRuntime;
import gregtech.api.internal.InstalledService;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;

class ApiVisibilityTest {
    public interface LeakedParent extends AddonRuntime.Services {}

    public static class LeakedField {
        protected List<InstalledService<?>> bindings;
    }

    public static class HiddenField {
        private InstalledService<?> binding;
    }

    @Test
    void publicContractsMustHideHostTypesOutsideMaterialPackagesToo() {
        assertThrows(AssertionError.class, () -> ApiContracts.checkPublicSignatures(LeakedParent.class));
        assertThrows(AssertionError.class, () -> ApiContracts.checkPublicSignatures(LeakedField.class));
        ApiContracts.checkPublicSignatures(HiddenField.class);
    }
}
