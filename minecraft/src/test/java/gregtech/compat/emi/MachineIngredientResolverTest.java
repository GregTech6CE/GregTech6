package gregtech.compat.emi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockStatic;

import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.recipe.EmiPlayerInventory;
import dev.emi.emi.api.stack.EmiStack;
import gregtech.api.addon.platform.AddonRecipes.InputChoices;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeInputs;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

/** Requires the optional EMI runtime (-PemiSmoke=true), not just its compile-only API. */
@EnabledIf("emiAvailable")
final class MachineIngredientResolverTest {
    static boolean emiAvailable() {
        return MachineIngredientResolverTest.class.getResource("/dev/emi/emi/api/stack/EmiStack.class") != null;
    }

    @BeforeAll
    static void bootstrap() {
        UnifiedCraftingEmiAdapterTest.initBootstrap();
    }

    @Test
    void inventoryTreeAndCyclingSlotMatchMachineItemDemand() {
        WithEmi.checkItemDemand();
    }

    @Test
    void emiInventoryRequiresTheEntireFluidVolume() {
        WithEmi.checkInventory();
    }

    @Test
    void bucketsAreSearchKeysForSingleAndGroupedFluids() {
        WithEmi.checkIngredients();
    }

    // JUnit verifies the outer class before evaluating @EnabledIf, even without EMI installed.
    private static final class WithEmi {
        private static final MachineIngredientResolver RESOLVER =
                new MachineIngredientResolver(new EmiItemCandidates(), Map.of());

        private static MachineEmiRecipe page(int amount, boolean grouped, boolean presence) {
            var map = amount == 3000 ? MachineRecipeMaps.Electrolyzer : MachineRecipeMaps.Centrifuge;
            var recipe = new Recipe(
                    null, null, null, new FluidAmount[] {FluidAmount.of(Fluids.WATER, amount)}, null, 20, 16, 0);
            if (grouped) recipe.withFluidChoices(0, new InputChoices<>(Set.of(Fluids.WATER, Fluids.LAVA), Set.of()));
            if (presence) recipe.withPresenceFluidInputs(0);
            return new MachineEmiRecipe(null, map, recipe, null, RESOLVER);
        }

        static void checkItemDemand() {
            try (var ignored = mockStatic(EmiApi.class)) {
                for (int count : new int[] {4, 2, 8, 24, 1}) {
                    for (boolean grouped : new boolean[] {false, true}) {
                        var items = new ItemStack[] {new ItemStack(Items.IRON_INGOT, count)};
                        var recipe = new Recipe(items, null, null, null, null, 20, 16, 0);
                        if (grouped)
                            recipe.withItemChoices(
                                    0, new InputChoices<>(Set.of(Items.IRON_INGOT, Items.GOLD_INGOT), Set.of()));
                        var page = new MachineEmiRecipe(null, MachineRecipeMaps.Mixer, recipe, null, RESOLVER);
                        var ingredient = page.getInputs().get(0);
                        assertEquals(count, ingredient.getAmount());
                        assertEquals(grouped ? 2 : 1, ingredient.getEmiStacks().size());
                        for (var member : recipe.itemInputMembers(0)) {
                            assertTrue(ingredient.getEmiStacks().stream()
                                    .anyMatch(candidate ->
                                            candidate.getKey() == member.getItem() && candidate.getAmount() == count));
                            for (int offered : new int[] {1, count - 1, count, 2 * count - 1, 2 * count})
                                checkInventory(recipe, page, member.copyWithCount(offered));
                        }
                        if (ingredient instanceof MachineEmiIngredient cycling) {
                            assertEquals(count, cycling.decorated().getAmount());
                            var copy = (MachineEmiIngredient) cycling.copy();
                            assertEquals(count, copy.getEmiStacks().get(0).getAmount());
                            copy.setAmount(count + 1);
                            assertEquals(count + 1, copy.decorated().getAmount());
                            for (var candidate : copy.getEmiStacks()) assertEquals(count + 1, candidate.getAmount());
                            for (var candidate : cycling.getEmiStacks()) assertEquals(count, candidate.getAmount());
                        }
                    }
                }
            }
        }

        private static void checkInventory(Recipe recipe, MachineEmiRecipe page, ItemStack offered) {
            var matcher = new RecipeInputs.Matcher(List.of(offered), List.of());
            var inventory = new EmiPlayerInventory(List.of(EmiStack.of(offered)));
            for (int runs : new int[] {1, 2}) {
                boolean expected = offered.getCount() >= runs * recipe.itemInputs[0].getCount();
                assertEquals(expected, matcher.matches(recipe, runs));
                assertEquals(expected, inventory.canCraft(page, runs));
            }
        }

        static void checkInventory() {
            // No client screen or cursor item in a headless inventory.
            try (var ignored = mockStatic(EmiApi.class)) {
                var bucket = new EmiPlayerInventory(List.of(EmiStack.of(Items.WATER_BUCKET)));
                for (int amount : new int[] {3000, 100000}) {
                    var water = EmiBridge.fluidStack(FluidAmount.of(Fluids.WATER, amount));
                    var shortByOne = new EmiPlayerInventory(List.of(water.copy().setAmount(amount - 1)));
                    var enough = new EmiPlayerInventory(List.of(water));
                    for (boolean grouped : new boolean[] {false, true}) {
                        var page = page(amount, grouped, false);
                        assertFalse(bucket.canCraft(page));
                        assertFalse(shortByOne.canCraft(page));
                        assertTrue(enough.canCraft(page));
                    }
                }
            }
        }

        static void checkIngredients() {
            for (int amount : new int[] {3000, 100000, 250}) {
                for (boolean grouped : new boolean[] {false, true}) {
                    var page = page(amount, grouped, false);
                    assertTrue(page.supportsRecipeTree());
                    assertEquals(1, page.getInputs().size());
                    var ingredient = page.getInputs().get(0);
                    assertEquals(amount, ingredient.getAmount());
                    assertEquals(grouped ? 2 : 1, ingredient.getEmiStacks().size());
                    for (EmiStack candidate : ingredient.getEmiStacks()) {
                        assertTrue(candidate.getKey() == Fluids.WATER || grouped && candidate.getKey() == Fluids.LAVA);
                        assertEquals(amount, candidate.getAmount());
                    }
                    assertTrue(page.getCatalysts().stream()
                            .flatMap(alias -> alias.getEmiStacks().stream())
                            .anyMatch(stack -> stack.getItemStack().is(Items.WATER_BUCKET)));
                    if (ingredient instanceof MachineEmiIngredient cycling)
                        assertEquals(amount, cycling.decorated().getAmount());
                    assertTrue(page(amount, grouped, true).getInputs().isEmpty());
                }
            }
        }
    }
}
