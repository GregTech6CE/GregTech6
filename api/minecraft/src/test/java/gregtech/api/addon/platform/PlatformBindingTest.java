package gregtech.api.addon.platform;

import gregtech.api.addon.platform.internal.AddonPlatform;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlatformBindingTest {
    @Test
    void allFacadesRequireTheSamePlatformBinding() {
        var invalid = assertThrows(IllegalArgumentException.class, () -> AddonPlatform.bind(null));
        assertTrue(invalid.getMessage().contains("addon platform services"));
        var items = assertThrows(IllegalStateException.class, () -> AddonItems.stack("ingot", "Iron"));
        var fluids = assertThrows(IllegalStateException.class, () -> AddonFluids.still("Water", 1000));
        var recipes = assertThrows(IllegalStateException.class, () -> AddonRecipes.map("ElectricBlastFurnace"));
        assertTrue(items.getMessage().contains("not installed"));
        assertEquals(items.getMessage(), fluids.getMessage());
        assertEquals(items.getMessage(), recipes.getMessage());
    }
}
