package gregtech.api.addon.pipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class PipeDeclarationTest {
    @Test
    void acceptsValidPipeDeclarationsAndRejectsInvalidMaterialNames() {
        ItemPipeDeclaration itemPipe = new ItemPipeDeclaration("fast", "Iron", 4, 1);
        FluidPipeDeclaration fluidPipe = new FluidPipeDeclaration("fast", "Iron", 1, true, false, true, false, 0, 0);
        assertEquals("Iron", itemPipe.material());
        assertEquals("Iron", fluidPipe.material());

        for (String bad : new String[] {"iron ingot", "gt:iron", ""}) {
            assertThrows(IllegalArgumentException.class, () -> new ItemPipeDeclaration("fast", bad, 4, 1));
            assertThrows(
                    IllegalArgumentException.class,
                    () -> new FluidPipeDeclaration("fast", bad, 1, true, true, true, true, 0, 0));
        }
    }
}
