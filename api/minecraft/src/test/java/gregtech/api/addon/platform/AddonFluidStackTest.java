package gregtech.api.addon.platform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.Test;

class AddonFluidStackTest {
    @Test
    void emptyConstantAndNullNormalization() {
        assertTrue(AddonFluidStack.EMPTY.isEmpty());
        assertEquals(0, AddonFluidStack.EMPTY.amount());
        assertSame(AddonFluidStack.EMPTY, AddonFluidStack.of(null, 100));
        assertSame(AddonFluidStack.EMPTY, AddonFluidStack.of(null, 0));
        assertSame(AddonFluidStack.EMPTY, AddonFluidStack.of(null, -50));
        assertSame(AddonFluidStack.EMPTY, AddonFluidStack.EMPTY.withAmount(500));
        assertSame(AddonFluidStack.EMPTY, AddonFluidStack.EMPTY.withAmount(0));
        assertSame(AddonFluidStack.EMPTY, AddonFluidStack.EMPTY.withAmount(-1));
        assertEquals(AddonFluidStack.EMPTY, AddonFluidStack.of(null, 1));
        assertEquals(0, AddonFluidStack.EMPTY.hashCode());
        assertEquals("AddonFluidStack[EMPTY]", AddonFluidStack.EMPTY.toString());
    }

    @Test
    void addonFluidsShortCircuitsNullAndEmptyStacks() {
        assertFalse(AddonFluids.gas((AddonFluidStack) null));
        assertFalse(AddonFluids.gas(AddonFluidStack.EMPTY));
        assertFalse(AddonFluids.acid((AddonFluidStack) null));
        assertFalse(AddonFluids.acid(AddonFluidStack.EMPTY));
        assertFalse(AddonFluids.plasma((AddonFluidStack) null));
        assertFalse(AddonFluids.plasma(AddonFluidStack.EMPTY));
        assertFalse(AddonFluids.magic((AddonFluidStack) null));
        assertFalse(AddonFluids.magic(AddonFluidStack.EMPTY));
        assertFalse(AddonFluids.simple((AddonFluidStack) null));
        assertFalse(AddonFluids.simple(AddonFluidStack.EMPTY));
    }

    @Test
    void recipeLineHandlesEmptyAndNullFluidArraysWithoutPlatformBinding() {
        assertThrows(IllegalArgumentException.class, () -> AddonRecipes.Line.builder()
                .fluidInputs(AddonFluidStack.EMPTY)
                .build());
        assertThrows(IllegalArgumentException.class, () -> AddonRecipes.Line.builder()
                .fluidInputs((AddonFluidStack) null)
                .build());

        var readEmpty = AddonRecipes.Line.read(
                new ItemStack[0],
                new ItemStack[0],
                new AddonFluidStack[] {null, AddonFluidStack.EMPTY},
                new AddonFluidStack[] {null},
                10,
                16,
                0,
                null,
                null);
        assertEquals(2, readEmpty.fluidInputs().length);
        assertSame(AddonFluidStack.EMPTY, readEmpty.fluidInputs()[0]);
        assertSame(AddonFluidStack.EMPTY, readEmpty.fluidInputs()[1]);
        assertEquals(1, readEmpty.fluidOutputs().length);
        assertSame(AddonFluidStack.EMPTY, readEmpty.fluidOutputs()[0]);

        var same = AddonRecipes.Line.read(
                new ItemStack[0],
                new ItemStack[0],
                new AddonFluidStack[] {AddonFluidStack.EMPTY, AddonFluidStack.EMPTY},
                new AddonFluidStack[] {AddonFluidStack.EMPTY},
                10,
                16,
                0,
                null,
                null);
        assertEquals(readEmpty, same);
        assertEquals(readEmpty.hashCode(), same.hashCode());
    }
}
