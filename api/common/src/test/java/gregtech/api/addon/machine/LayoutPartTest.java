package gregtech.api.addon.machine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.energy.EnergyInput;
import gregtech.api.energy.EnergyType;
import gregtech.api.machine.MachineFace;
import org.junit.jupiter.api.Test;

class LayoutPartTest {
    @Test
    void conditionPartsPreserveBufferAndDrain() {
        EnergyInput input = EnergyInput.builder(EnergyType.HU, 32)
                .range(16, 64)
                .faces(MachineFace.BOTTOM)
                .capacity(128)
                .build();
        LayoutPart part = LayoutPart.builder("heater", "Iron")
                .hardness(2)
                .energyInput(input)
                .condition(32)
                .build();
        assertTrue(part.condition());
        assertEquals(32, part.conditionPerTick());
        assertEquals(input, part.energyInput());
        assertFalse(LayoutPart.builder("wall", "Iron").hardness(2).build().condition());
    }

    @Test
    void conditionAndEnergyInputMustMatchValidBounds() {
        EnergyInput input = EnergyInput.builder(EnergyType.HU, 32)
                .range(16, 64)
                .faces(MachineFace.BOTTOM)
                .capacity(128)
                .build();
        assertThrows(
                IllegalArgumentException.class,
                () -> LayoutPart.builder("heater", "Iron").hardness(2).condition(32).build());
        assertThrows(
                IllegalArgumentException.class,
                () -> LayoutPart.builder("heater", "Iron").hardness(2).energyInput(input).build());
        assertThrows(
                IllegalArgumentException.class,
                () -> LayoutPart.builder("heater", "Iron")
                        .hardness(2)
                        .energyInput(input)
                        .condition(129)
                        .build());
    }

    @Test
    void rejectsInvalidMaterialNamesAndNullTexture() {
        for (String bad : new String[] {"iron ingot", "gt:iron", ""}) {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> LayoutPart.builder("part", bad).hardness(1).build());
        }
        assertThrows(
                IllegalArgumentException.class,
                () -> LayoutPart.builder("part", "Iron").hardness(1).texture(null).build());
    }
}
