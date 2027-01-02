package gregtech.api.energy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.machine.MachineFace;
import java.util.List;
import org.junit.jupiter.api.Test;

class EnergyInputTest {
    @Test
    void withFacesResolvesCanonicalFacesAndRejectsDuplicates() {
        EnergyInput input = EnergyInput.builder(EnergyType.EU, 32).build();
        EnergyInput resolved = input.withFaces(List.of(MachineFace.FRONT, MachineFace.TOP));
        assertEquals(List.of(MachineFace.TOP, MachineFace.FRONT), resolved.faces());
        assertThrows(
                IllegalArgumentException.class,
                () -> input.withFaces(List.of(MachineFace.FRONT, MachineFace.FRONT)));
        assertThrows(
                IllegalArgumentException.class,
                () -> EnergyInput.builder(EnergyType.EU, 32).faces((List<MachineFace>) null));
    }

    @Test
    void zeroCapacityRemainsUnspecifiedAndStableAcrossWithFaces() {
        EnergyInput zeroCapacity = EnergyInput.builder(EnergyType.EU, 32)
                .capacity(0)
                .faces(MachineFace.FRONT)
                .build();
        assertFalse(zeroCapacity.capacitySpecified());
        assertEquals(zeroCapacity, zeroCapacity.withFaces(zeroCapacity.faces()));
    }

    @Test
    void rangeAndAnyPacketBoundsAreValidated() {
        EnergyInput ranged = EnergyInput.builder(EnergyType.EU, 32).range(1, 4).build();
        assertTrue(ranged.rangeSpecified());
        assertThrows(
                IllegalArgumentException.class,
                () -> EnergyInput.builder(EnergyType.EU, 32).range(0, 0).build());
        assertThrows(
                IllegalArgumentException.class,
                () -> new EnergyInput(EnergyType.EU, 32, 1, 64, false, List.of(), 0, true));
    }
}
