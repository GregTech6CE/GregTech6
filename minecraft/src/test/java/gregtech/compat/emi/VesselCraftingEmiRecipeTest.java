package gregtech.compat.emi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.stack.StackData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class VesselCraftingEmiRecipeTest {
    @BeforeAll
    static void init() {
        UnifiedCraftingEmiAdapterTest.initBootstrap();
    }

    @Test
    void mapsTopLeft2x2SlotsToCroppedCraftingInput() {
        // 3x3 slots 0, 1, 3, 4 crop to a 2x2 CraftingInput (length 4) at left=0, top=0.
        assertEquals(0, CraftingRecipeCompat.croppedSlotIndex(0, 3, 0, 0, 2, 2));
        assertEquals(1, CraftingRecipeCompat.croppedSlotIndex(1, 3, 0, 0, 2, 2));
        assertEquals(2, CraftingRecipeCompat.croppedSlotIndex(3, 3, 0, 0, 2, 2));
        assertEquals(3, CraftingRecipeCompat.croppedSlotIndex(4, 3, 0, 0, 2, 2));
        assertEquals(-1, CraftingRecipeCompat.croppedSlotIndex(2, 3, 0, 0, 2, 2));
        assertEquals(-1, CraftingRecipeCompat.croppedSlotIndex(5, 3, 0, 0, 2, 2));
    }

    @Test
    void mapsOffsetCroppedSlotsAndRejectsOutOfBounds() {
        // 2x2 recipe shifted to bottom-right (left=1, top=1): 3x3 slots 4, 5, 7, 8 -> 0, 1, 2, 3.
        assertEquals(0, CraftingRecipeCompat.croppedSlotIndex(4, 3, 1, 1, 2, 2));
        assertEquals(1, CraftingRecipeCompat.croppedSlotIndex(5, 3, 1, 1, 2, 2));
        assertEquals(2, CraftingRecipeCompat.croppedSlotIndex(7, 3, 1, 1, 2, 2));
        assertEquals(3, CraftingRecipeCompat.croppedSlotIndex(8, 3, 1, 1, 2, 2));
        assertEquals(-1, CraftingRecipeCompat.croppedSlotIndex(0, 3, 1, 1, 2, 2));
        assertEquals(-1, CraftingRecipeCompat.croppedSlotIndex(3, 3, 1, 1, 2, 2));
    }

    @Test
    void matchesVesselStackRespectsItemAndSubtypeKey() {
        var waterBucket = new ItemStack(Items.WATER_BUCKET);
        var lavaBucket = new ItemStack(Items.LAVA_BUCKET);
        assertTrue(EmiDynamicSupport.matchesVesselStack(waterBucket, new ItemStack(Items.WATER_BUCKET)));
        assertFalse(EmiDynamicSupport.matchesVesselStack(waterBucket, lavaBucket));
        assertFalse(EmiDynamicSupport.matchesVesselStack(ItemStack.EMPTY, waterBucket));

        var taggedA = new ItemStack(Items.BUCKET);
        var tagA = new CompoundTag();
        tagA.putString("fluid", "water");
        StackData.write(taggedA, tagA);
        var taggedB = new ItemStack(Items.BUCKET);
        var tagB = new CompoundTag();
        tagB.putString("fluid", "oil");
        StackData.write(taggedB, tagB);
        assertTrue(EmiDynamicSupport.matchesVesselStack(taggedA, taggedA.copy()));
        assertFalse(EmiDynamicSupport.matchesVesselStack(taggedA, taggedB));
    }
}
