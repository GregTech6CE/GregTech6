package gregtech.engine.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import gregtech.api.addon.platform.AddonRecipes.InputChoices;
import gregtech.content.recipe.RecipeMapSpec;
import gregtech.engine.fluid.FluidAmount;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.List;
import java.util.Set;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests for grouped-input indexing in {@link RecipeCollisionIndex}. */
final class RecipeCollisionIndexTest {
    private static final ItemStack[] NO_ITEMS = new ItemStack[0];
    private static final FluidAmount[] NO_FLUIDS = new FluidAmount[0];

    @BeforeAll
    static void bootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    private static RecipeMap newMap(String name) {
        return new RecipeMap(RecipeMapSpec.builder(name, "Test", "textures/gui/test")
                .items(9, 9, 0)
                .fluids(9, 9, 0)
                .build());
    }

    private static Recipe row(ItemStack[] items, FluidAmount[] fluids) {
        return new Recipe(items, new ItemStack[] {new ItemStack(Items.STONE)}, null, fluids, NO_FLUIDS, 20, 16, 0);
    }

    private static InputChoices<Fluid> fluidChoices(Fluid... fluids) {
        return new InputChoices<>(Set.of(fluids), Set.of());
    }

    private static InputChoices<Item> itemChoices(Item... items) {
        return new InputChoices<>(Set.of(items), Set.of());
    }

    private static Recipe bruteForceGroupedCollision(RecipeMap map, Recipe candidate) {
        for (Recipe existing : map.recipeRows) {
            if (!candidate.hasGroupedInputs() && !existing.hasGroupedInputs()) continue;
            if (RecipeCollisionIndex.conditionsEqual(existing, candidate)
                    && RecipeTagInputs.covers(existing, candidate)) {
                return existing;
            }
        }
        return null;
    }

    @Test
    void concreteItemWithGroupedFluidDetectsCollisionsAndLifecycleCleanup() {
        String name = "gt.test.collision.grouped_fluid";
        var map = newMap(name);
        try {
            var waters = fluidChoices(Fluids.WATER, Fluids.LAVA);
            var narrowWater = fluidChoices(Fluids.WATER);

            var ironWater = row(
                            new ItemStack[] {new ItemStack(Items.IRON_INGOT, 1)},
                            new FluidAmount[] {FluidAmount.of(Fluids.WATER, 100)})
                    .withFluidChoices(0, waters);
            var copperWater = row(
                            new ItemStack[] {new ItemStack(Items.COPPER_INGOT, 1)},
                            new FluidAmount[] {FluidAmount.of(Fluids.WATER, 100)})
                    .withFluidChoices(0, waters);
            assertSame(ironWater, map.addRecipe(ironWater));
            assertSame(copperWater, map.addRecipe(copperWater));

            var ironNarrow = row(
                            new ItemStack[] {new ItemStack(Items.IRON_INGOT, 1)},
                            new FluidAmount[] {FluidAmount.of(Fluids.WATER, 100)})
                    .withFluidChoices(0, narrowWater);
            assertSame(ironWater, map.findCollision(ironNarrow));
            assertSame(bruteForceGroupedCollision(map, ironNarrow), map.findCollision(ironNarrow));

            var ironConcreteLava = row(
                    new ItemStack[] {new ItemStack(Items.IRON_INGOT, 1)},
                    new FluidAmount[] {FluidAmount.of(Fluids.LAVA, 100)});
            assertSame(ironWater, map.findCollision(ironConcreteLava));
            assertSame(bruteForceGroupedCollision(map, ironConcreteLava), map.findCollision(ironConcreteLava));

            var goldWater = row(
                            new ItemStack[] {new ItemStack(Items.GOLD_INGOT, 1)},
                            new FluidAmount[] {FluidAmount.of(Fluids.WATER, 100)})
                    .withFluidChoices(0, waters);
            assertNull(map.findCollision(goldWater));
            assertNull(bruteForceGroupedCollision(map, goldWater));

            map.unlink(ironWater);
            assertNull(map.findCollision(ironNarrow));
            assertNull(map.findCollision(ironConcreteLava));

            map.captureBaseline(Set.of());
            map.reindexBaseline();
            assertSame(copperWater, map.findCollision(copperWater));
            assertNull(map.findCollision(ironNarrow));

            map.removeAll(List.copyOf(map.recipeRows));
            assertNull(map.findCollision(copperWater));
        } finally {
            RecipeMap.unregister(name);
        }
    }

    @Test
    void pureFluidGroupedAndConcreteRowsUseNoItemIndex() {
        String name = "gt.test.collision.pure_fluid";
        var map = newMap(name);
        try {
            var waters = fluidChoices(Fluids.WATER, Fluids.LAVA);
            var fluidOnly = row(NO_ITEMS, new FluidAmount[] {FluidAmount.of(Fluids.WATER, 100)})
                    .withFluidChoices(0, waters);
            assertSame(fluidOnly, map.addRecipe(fluidOnly));

            // Non-grouped candidate hits groupedNoItemRows.
            var fluidOnlyConcrete = row(NO_ITEMS, new FluidAmount[] {FluidAmount.of(Fluids.LAVA, 100)});
            assertSame(fluidOnly, map.findCollision(fluidOnlyConcrete));
            assertSame(bruteForceGroupedCollision(map, fluidOnlyConcrete), map.findCollision(fluidOnlyConcrete));

            // Grouped candidate hits allNoItemRows.
            var fluidOnlyNarrow = row(NO_ITEMS, new FluidAmount[] {FluidAmount.of(Fluids.WATER, 100)})
                    .withFluidChoices(0, fluidChoices(Fluids.WATER));
            assertSame(fluidOnly, map.findCollision(fluidOnlyNarrow));
            assertSame(bruteForceGroupedCollision(map, fluidOnlyNarrow), map.findCollision(fluidOnlyNarrow));

            map.unlink(fluidOnly);
            assertNull(map.findCollision(fluidOnlyConcrete));
            assertNull(map.findCollision(fluidOnlyNarrow));
        } finally {
            RecipeMap.unregister(name);
        }
    }

    @Test
    void groupedItemRowsCoverConcreteAndMixedCandidatesEvenWhenConcreteBucketIsEmpty() {
        String name = "gt.test.collision.grouped_item";
        var map = newMap(name);
        try {
            var waters = fluidChoices(Fluids.WATER, Fluids.LAVA);
            var fuelGroup = itemChoices(Items.COAL, Items.CHARCOAL);
            var fuelWater = row(
                            new ItemStack[] {new ItemStack(Items.COAL, 1)},
                            new FluidAmount[] {FluidAmount.of(Fluids.WATER, 100)})
                    .withItemChoices(0, fuelGroup)
                    .withFluidChoices(0, waters);
            fuelWater.exactItemInputs = true;
            assertSame(fuelWater, map.addRecipe(fuelWater));

            // Non-grouped exact candidate with empty concrete bucket must still fall through to groupedItemRows.
            var exactCharcoalLava = row(
                    new ItemStack[] {new ItemStack(Items.CHARCOAL, 1)},
                    new FluidAmount[] {FluidAmount.of(Fluids.LAVA, 100)});
            exactCharcoalLava.exactItemInputs = true;
            assertSame(fuelWater, map.findCollision(exactCharcoalLava));
            assertSame(bruteForceGroupedCollision(map, exactCharcoalLava), map.findCollision(exactCharcoalLava));

            // Grouped-fluid + concrete-item candidate also falls through to groupedItemRows.
            var charcoalWater = row(
                            new ItemStack[] {new ItemStack(Items.CHARCOAL, 1)},
                            new FluidAmount[] {FluidAmount.of(Fluids.WATER, 100)})
                    .withFluidChoices(0, fluidChoices(Fluids.WATER));
            charcoalWater.exactItemInputs = true;
            assertSame(fuelWater, map.findCollision(charcoalWater));
            assertSame(bruteForceGroupedCollision(map, charcoalWater), map.findCollision(charcoalWater));

            // Mixed concrete + grouped-item candidate covered by a purely concrete existing row (before/after lazy
            // build).
            var concretePair =
                    row(new ItemStack[] {new ItemStack(Items.IRON_INGOT, 1), new ItemStack(Items.BRICK, 1)}, NO_FLUIDS);
            assertSame(concretePair, map.addRecipe(concretePair));
            var mixedSingleton = row(
                            new ItemStack[] {new ItemStack(Items.IRON_INGOT, 1), new ItemStack(Items.BRICK, 1)},
                            NO_FLUIDS)
                    .withItemChoices(1, itemChoices(Items.BRICK));
            assertSame(concretePair, map.findCollision(mixedSingleton));
            assertSame(bruteForceGroupedCollision(map, mixedSingleton), map.findCollision(mixedSingleton));
        } finally {
            RecipeMap.unregister(name);
        }
    }

    @Test
    void pureGroupedItemCandidateScansConcreteRowsAndTracksInvalidationAndDirectMutations() {
        String name = "gt.test.collision.pure_grouped_item";
        var map = newMap(name);
        try {
            var plainBrick = row(new ItemStack[] {new ItemStack(Items.BRICK, 1)}, NO_FLUIDS);
            assertSame(plainBrick, map.addRecipe(plainBrick));

            var singletonBrickGroup = row(new ItemStack[] {new ItemStack(Items.BRICK, 1)}, NO_FLUIDS)
                    .withItemChoices(0, itemChoices(Items.BRICK));
            assertSame(plainBrick, map.findCollision(singletonBrickGroup));
            assertSame(bruteForceGroupedCollision(map, singletonBrickGroup), map.findCollision(singletonBrickGroup));

            // In-place mutation + invalidateLookup refreshes grouped indexes.
            plainBrick.itemInputs[0] = new ItemStack(Items.FLINT, 1);
            map.invalidateLookup();
            assertNull(map.findCollision(singletonBrickGroup));
            var singletonFlintGroup = row(new ItemStack[] {new ItemStack(Items.FLINT, 1)}, NO_FLUIDS)
                    .withItemChoices(0, itemChoices(Items.FLINT));
            assertSame(plainBrick, map.findCollision(singletonFlintGroup));

            // Direct mutation of recipeRows triggers ensureFreshIndex().
            var directGrouped = row(
                            new ItemStack[] {new ItemStack(Items.DIAMOND, 1)},
                            new FluidAmount[] {FluidAmount.of(Fluids.WATER, 100)})
                    .withFluidChoices(0, fluidChoices(Fluids.WATER, Fluids.LAVA));
            map.recipeRows.add(directGrouped);
            var diamondLava = row(
                    new ItemStack[] {new ItemStack(Items.DIAMOND, 1)},
                    new FluidAmount[] {FluidAmount.of(Fluids.LAVA, 100)});
            assertSame(directGrouped, map.findCollision(diamondLava));
        } finally {
            RecipeMap.unregister(name);
        }
    }

    @Test
    void duplicateItemsMultiConcreteShortCircuitAndAnvilEmptySlotsStayExact() {
        String name = "gt.recipe.anvil.collision_test";
        var map = newMap(name);
        try {
            var waters = fluidChoices(Fluids.WATER, Fluids.LAVA);

            // Duplicate concrete items [IRON_INGOT, IRON_INGOT] + clean unlink.
            var twinIron = row(
                            new ItemStack[] {new ItemStack(Items.IRON_INGOT, 1), new ItemStack(Items.IRON_INGOT, 1)},
                            new FluidAmount[] {FluidAmount.of(Fluids.WATER, 50)})
                    .withFluidChoices(0, waters);
            assertSame(twinIron, map.addRecipe(twinIron));

            var twinIronConcrete = row(
                    new ItemStack[] {new ItemStack(Items.IRON_INGOT, 1), new ItemStack(Items.IRON_INGOT, 1)},
                    new FluidAmount[] {FluidAmount.of(Fluids.LAVA, 50)});
            assertSame(twinIron, map.findCollision(twinIronConcrete));
            map.unlink(twinIron);
            assertNull(map.findCollision(twinIronConcrete));

            // Multi-concrete short-circuit when one item bucket is absent + anvil empty slot exactness.
            var ironEmpty = row(
                            new ItemStack[] {new ItemStack(Items.IRON_INGOT, 1), ItemStack.EMPTY},
                            new FluidAmount[] {FluidAmount.of(Fluids.WATER, 50)})
                    .withFluidChoices(0, waters);
            assertSame(ironEmpty, map.addRecipe(ironEmpty));

            var ironAndGold = row(
                    new ItemStack[] {new ItemStack(Items.IRON_INGOT, 1), new ItemStack(Items.GOLD_INGOT, 1)},
                    new FluidAmount[] {FluidAmount.of(Fluids.LAVA, 50)});
            assertNull(map.findCollision(ironAndGold));
            assertNull(bruteForceGroupedCollision(map, ironAndGold));

            var ironEmptyConcrete = row(
                    new ItemStack[] {new ItemStack(Items.IRON_INGOT, 1), ItemStack.EMPTY},
                    new FluidAmount[] {FluidAmount.of(Fluids.LAVA, 50)});
            assertSame(ironEmpty, map.findCollision(ironEmptyConcrete));
        } finally {
            RecipeMap.unregister(name);
        }
    }

    @Test
    void batchRegistrationAndFakeOrGuardedExclusionsMatchSemantics() {
        String name = "gt.test.collision.batch_and_exclusions";
        var map = newMap(name);
        try {
            var waters = fluidChoices(Fluids.WATER, Fluids.LAVA);

            // Fake, guarded, and same-item-predicated rows never cover other rows.
            var fakeRow = row(
                            new ItemStack[] {new ItemStack(Items.IRON_INGOT, 1)},
                            new FluidAmount[] {FluidAmount.of(Fluids.WATER, 100)})
                    .withFluidChoices(0, waters);
            assertSame(fakeRow, map.addRecipe(fakeRow, RecipeMap.Registration.DISPLAY));

            var guardedRow = row(
                            new ItemStack[] {new ItemStack(Items.COPPER_INGOT, 1)},
                            new FluidAmount[] {FluidAmount.of(Fluids.WATER, 100)})
                    .withFluidChoices(0, waters)
                    .withItemInputGuard(0, stack -> true);
            assertSame(guardedRow, map.addRecipe(guardedRow));

            var predicatedRow = row(
                            new ItemStack[] {new ItemStack(Items.GOLD_INGOT, 1)},
                            new FluidAmount[] {FluidAmount.of(Fluids.WATER, 100)})
                    .withFluidChoices(0, waters)
                    .withSameItemInputPredicate(0, stack -> true);
            assertSame(predicatedRow, map.addRecipe(predicatedRow));

            assertNull(map.findCollision(row(
                    new ItemStack[] {new ItemStack(Items.IRON_INGOT, 1)},
                    new FluidAmount[] {FluidAmount.of(Fluids.LAVA, 100)})));
            assertNull(map.findCollision(row(
                    new ItemStack[] {new ItemStack(Items.COPPER_INGOT, 1)},
                    new FluidAmount[] {FluidAmount.of(Fluids.LAVA, 100)})));
            assertNull(map.findCollision(row(
                    new ItemStack[] {new ItemStack(Items.GOLD_INGOT, 1)},
                    new FluidAmount[] {FluidAmount.of(Fluids.LAVA, 100)})));

            // In-batch grouped-fluid, pure-fluid grouped, and grouped-item rows must cover later concrete rows in the
            // same addRecipes batch.
            var inBatchGroupedFluid = row(
                            new ItemStack[] {new ItemStack(Items.IRON_INGOT, 1)},
                            new FluidAmount[] {FluidAmount.of(Fluids.WATER, 100)})
                    .withFluidChoices(0, waters);
            var coveredByGroupedFluid = row(
                    new ItemStack[] {new ItemStack(Items.IRON_INGOT, 1)},
                    new FluidAmount[] {FluidAmount.of(Fluids.LAVA, 100)});
            var inBatchPureFluid = row(NO_ITEMS, new FluidAmount[] {FluidAmount.of(Fluids.WATER, 100)})
                    .withFluidChoices(0, waters);
            var coveredByPureFluid = row(NO_ITEMS, new FluidAmount[] {FluidAmount.of(Fluids.LAVA, 100)});
            var inBatchGroupedItem = row(
                            new ItemStack[] {new ItemStack(Items.COAL, 1)},
                            new FluidAmount[] {FluidAmount.of(Fluids.WATER, 100)})
                    .withItemChoices(0, itemChoices(Items.COAL, Items.CHARCOAL))
                    .withFluidChoices(0, waters);
            inBatchGroupedItem.exactItemInputs = true;
            var coveredByGroupedItem = row(
                    new ItemStack[] {new ItemStack(Items.CHARCOAL, 1)},
                    new FluidAmount[] {FluidAmount.of(Fluids.LAVA, 100)});
            coveredByGroupedItem.exactItemInputs = true;

            var accepted = map.addRecipes(List.of(
                    inBatchGroupedFluid,
                    coveredByGroupedFluid,
                    inBatchPureFluid,
                    coveredByPureFluid,
                    inBatchGroupedItem,
                    coveredByGroupedItem));
            assertEquals(List.of(inBatchGroupedFluid, inBatchPureFluid, inBatchGroupedItem), accepted);
        } finally {
            RecipeMap.unregister(name);
        }
    }
}
