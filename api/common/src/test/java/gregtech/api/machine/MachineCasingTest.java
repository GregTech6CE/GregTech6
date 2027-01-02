package gregtech.api.machine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class MachineCasingTest {
    @Test
    void builderValidatesTheIdAndMaterial() {
        assertThrows(IllegalArgumentException.class, () -> MachineCasing.builder("Bad ID", "iron").build());
        for (String badMaterial : new String[] {" ", "iron ingot", "gt:iron", ""}) {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> MachineCasing.builder("test_machine", badMaterial).build());
        }
        assertThrows(
                IllegalArgumentException.class,
                () -> MachineCasing.builder("test_machine", "iron")
                        .machineType("Bad Type!")
                        .build());
    }

    @Test
    void resolveRevalidatesTheMachineType() {
        MachineCasing casing = MachineCasing.builder("test_machine", "iron").build();
        assertThrows(IllegalArgumentException.class, () -> casing.resolve("Bad Type!", true, -5));
        assertEquals("addon_machine", casing.resolve("addon_machine", true, 1).machineType());
    }

    @Test
    void slashIdsAreValidUntilTheMachineTypeIsDerived() {
        MachineCasing casing = MachineCasing.builder("addon/casing", "iron").build();
        assertEquals("addon/casing", casing.id());
    }
}
