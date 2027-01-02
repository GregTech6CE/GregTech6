package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.content.data.MaterialPrefix;
import gregtech.engine.material.ItemComposition;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ExternalStorageBlocksTest {
    @BeforeAll
    static void bootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    private static Map<Item, Integer> units(CraftingRecipe... recipes) {
        var quartz = new GTMaterial(1, "Quartz", "Quartz", 0xFFFFFF);
        var other = new GTMaterial(2, "Other", "Other", 0xFFFFFF);
        return ExternalStorageBlocks.units(
                List.of(recipes),
                RegistryAccess.EMPTY,
                Map.of(Items.QUARTZ_BLOCK, quartz),
                Map.of(
                        Items.QUARTZ, List.of(new ItemComposition(quartz, GTValues.U)),
                        Items.DIAMOND, List.of(new ItemComposition(other, GTValues.U)),
                        Items.SUGAR, List.of(new ItemComposition(quartz, GTValues.U / 4))),
                item -> gregtech.engine.material.FormIdentity.item(
                        item == Items.SUGAR ? MaterialPrefix.dustSmall : MaterialPrefix.gem,
                        item == Items.DIAMOND ? other : quartz));
    }

    private static CraftingRecipe pack(int slots, Item... options) {
        return RecipeLookupCompat.shapeless(
                ResourceLocation.withDefaultNamespace("pack"),
                "",
                CraftingBookCategory.MISC,
                new ItemStack(Items.QUARTZ_BLOCK),
                NonNullList.withSize(slots, Ingredient.of(options)));
    }

    private static CraftingRecipe unpack(int count) {
        return RecipeLookupCompat.shapeless(
                ResourceLocation.withDefaultNamespace("unpack"),
                "",
                CraftingBookCategory.MISC,
                new ItemStack(Items.QUARTZ, count),
                NonNullList.withSize(1, Ingredient.of(Items.QUARTZ_BLOCK)));
    }

    @Test
    void acceptsConsistentOrOneWayConversions() {
        assertEquals(4, units(pack(4, Items.QUARTZ), unpack(4)).get(Items.QUARTZ_BLOCK));
        assertEquals(9, units(pack(9, Items.QUARTZ)).get(Items.QUARTZ_BLOCK));
        assertEquals(4, units(unpack(4)).get(Items.QUARTZ_BLOCK));
    }

    @Test
    void rejectsMissingUnsupportedAndConflictingRatiosInEitherOrder() {
        assertTrue(units().isEmpty());
        assertTrue(units(pack(2, Items.QUARTZ)).isEmpty());
        assertTrue(units(unpack(8)).isEmpty());
        assertTrue(units(pack(4, Items.QUARTZ), unpack(9), unpack(4)).isEmpty());
        assertTrue(units(unpack(9), pack(4, Items.QUARTZ)).isEmpty());
        assertTrue(units(pack(9, Items.QUARTZ), pack(4, Items.QUARTZ)).isEmpty());
    }

    @Test
    void everyPackingAlternativeMustBeOneUnitOfTheTaggedMaterial() {
        assertTrue(units(pack(4, Items.QUARTZ, Items.DIAMOND), unpack(4)).isEmpty());
        assertTrue(units(pack(4, Items.SUGAR), unpack(4)).isEmpty());
    }
}
