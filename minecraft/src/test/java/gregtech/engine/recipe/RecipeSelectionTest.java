package gregtech.engine.recipe;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.api.addon.recipe.MaterialUnitIngredient.Rounding;
import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.content.recipe.RecipeMapSpec;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class RecipeSelectionTest {
    @BeforeAll
    static void bootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    private final RecipeMap map = new RecipeMap(RecipeMapSpec.builder("test.recipe.selection", "Test", "test")
            .items(2, 1, 1)
            .build());
    private final ItemStack iron = new ItemStack(Items.IRON_INGOT);
    private final ItemStack copper = new ItemStack(Items.COPPER_INGOT);

    @AfterEach
    void unregister() {
        RecipeMap.unregister(map);
    }

    private static Recipe row(ItemStack input, int ticks, long power) {
        return new Recipe(
                new ItemStack[] {input},
                new ItemStack[] {new ItemStack(Items.GOLD_NUGGET)},
                null,
                null,
                null,
                ticks,
                power,
                0);
    }

    @Test
    void materialBatchesBreakTiesByPublicationNotSlotOrCacheOrder() {
        var first = new MaterialUnitRecipe(
                        row(iron, 10, 16), 0, new GTMaterial(1, "Iron", "Iron", 0), GTValues.U, Rounding.EXACT_RATIO)
                .source(iron, GTValues.U);
        var second = new MaterialUnitRecipe(
                        row(copper, 20, 16),
                        0,
                        new GTMaterial(2, "Copper", "Copper", 0),
                        GTValues.U,
                        Rounding.EXACT_RATIO)
                .source(copper, GTValues.U);
        try {
            assertNotNull(first.publish(map));
            assertNotNull(second.publish(map));
            assertEquals(20, map.findRecipe(List.of(copper), List.of(), false, 2, 1).durationTicks);
            for (var inputs : List.of(List.of(copper, iron), List.of(iron, copper))) {
                var selected = map.findRecipe(inputs, List.of(), false, 2, 1);
                assertEquals(10, selected.durationTicks);
                assertTrue(selected.itemInputs[0].is(Items.IRON_INGOT));
                var fits = map.planRecipe(inputs, List.of(), row -> row.durationTicks == 20 ? row : null);
                assertNotNull(fits);
                assertTrue(fits.itemInputs[0].is(Items.COPPER_INGOT));
            }
            second.template.withPriority(10);
            assertEquals(20, map.findRecipe(List.of(iron, copper), List.of(), false, 2, 1).durationTicks);
            second.template.withPriority(0);
            assertEquals(10, map.findRecipe(List.of(iron, copper), List.of(), false, 2, 1).durationTicks);
            first.template.enabled = false;
            assertEquals(20, map.findRecipe(List.of(iron, copper), List.of(), false, 2, 1).durationTicks);
        } finally {
            second.remove();
            first.remove();
        }
    }

    @Test
    void deviceLimitCanRejectStaticAndDynamicRowsWithoutChangingOrdinaryLookup() {
        var tooExpensive = map.addRecipe(row(iron, 1, 128));
        var next = row(iron, 2, 64);
        var cheap = row(iron, 3, 16);
        map.dynamicRecipes((items, fluids) -> next);
        map.addDynamicRecipes((items, fluids) -> cheap);
        assertSame(tooExpensive, map.findRecipe(List.of(iron), List.of(), false, 1, 1));
        assertSame(cheap, map.planRecipe(List.of(iron), List.of(), row -> row.energyPerTick <= 32 ? row : null));
        assertSame(next, map.planRecipe(List.of(iron), List.of(), row -> row.energyPerTick <= 64 ? row : null));
        assertSame(tooExpensive, map.findRecipe(List.of(iron), List.of(), false, 1, 1));
    }
}
