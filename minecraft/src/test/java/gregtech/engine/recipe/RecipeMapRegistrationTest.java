package gregtech.engine.recipe;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.bridge.platform.Mc;
import gregtech.content.recipe.RecipeMapSpec;
import gregtech.engine.fluid.FluidAmount;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Isolated {@link RecipeMap} registration, removal, addition-capture, collision, display-selection,
 * priority, and adapter provenance contracts on scratch maps.
 */
class RecipeMapRegistrationTest {
    private static final ItemStack[] NO_ITEMS = new ItemStack[0];
    private static final FluidAmount[] NO_FLUIDS = new FluidAmount[0];

    @BeforeAll
    static void bootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
    }

    @Test
    void builderKeepsNormalizationAndRegistrationOptions() {
        String name = "gt.test.recipe.builder";
        var map = map(name);
        try {
            var input = stack(Items.IRON_INGOT, 4);
            var optimized = map.register(RecipeBuilder.of(16, 64)
                    .itemInputs(input)
                    .itemOutputs(stack(Items.GOLD_INGOT, 4), ItemStack.EMPTY)
                    .optimize(true));
            assertNotNull(optimized, "optimized row registered");
            assertEquals(16, optimized.durationTicks, "optimization divides duration");
            assertEquals(16, optimized.energyPerTick, "optimization keeps power");
            assertEquals(1, optimized.itemInputs[0].getCount(), "optimization divides input count");
            assertEquals(4, input.getCount(), "normalization copies caller input stack");
            assertEquals(1, optimized.itemOutputs.length, "normalization trims trailing empty outputs");
            assertEquals(1, optimized.itemOutputs[0].getCount(), "optimization divides output count");

            var display = map.register(
                    RecipeBuilder.of(16, 64)
                            .itemInputs(stack(Items.COPPER_INGOT, 4))
                            .itemOutputs(
                                    stack(Items.GOLD_INGOT, 4),
                                    ItemStack.EMPTY,
                                    stack(Items.DIAMOND, 4),
                                    ItemStack.EMPTY)
                            .chances(10000, 0, 2500, 10000)
                            .optimize(true),
                    RecipeMap.Registration.DISPLAY.withHidden(true));
            assertNotNull(display, "display row registered");
            assertTrue(display.hidden && display.fakeRecipe, "display and hidden flags survive registration");
            assertEquals(64, display.durationTicks, "a chance output prevents optimization");
            assertEquals(3, display.itemOutputs.length, "trailing empty output trimmed, interior empty preserved");
            assertTrue(display.itemOutputs[1].isEmpty(), "interior empty slot preserved");
            assertEquals(2500, display.getOutputChance(2), "interior empty slots preserve chance alignment");
            assertNull(
                    map.findRecipe(List.of(stack(Items.COPPER_INGOT, 4)), List.of(), false, 9, 9),
                    "a display row cannot run in a machine");

            int collapsedBefore = RecipeMap.collapsedByMap().getOrDefault(name, 0);
            var collapsed = map.register(RecipeBuilder.of(16, 16)
                    .itemInputs(stack(Items.BRICK, 1))
                    .itemOutputs(stack(Items.BRICK, 1))
                    .optimize(true));
            assertNull(collapsed, "collapsed row is rejected");
            assertEquals(
                    collapsedBefore + 1,
                    RecipeMap.collapsedByMap().getOrDefault(name, 0),
                    "register records a row collapsed by optimization on the map");
        } finally {
            RecipeMap.unregister(name);
        }
    }

    @Test
    void removalEntryClearsEveryIndex() {
        String name = "gt.test.recipe.removal";
        var map = map(name);
        try {
            var itemRow = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)}, NO_FLUIDS);
            var fluidRow = row(
                    new ItemStack[] {stack(Items.COPPER_INGOT, 1)}, new FluidAmount[] {fluidAmount(Fluids.WATER, 100)});
            assertSame(itemRow, map.addRecipe(itemRow), "item row registered");
            assertSame(fluidRow, map.addRecipe(fluidRow), "fluid row registered");
            assertTrue(map.recipesByInputItem.get(Items.IRON_INGOT).contains(itemRow), "item index holds the row");
            assertTrue(map.recipesByInputFluid.get(waterKey()).contains(fluidRow), "fluid index holds the row");

            assertEquals(2, map.removeAll(List.of(itemRow, fluidRow)), "both rows removed");
            assertTrue(map.recipeRows.isEmpty(), "no stored rows remain");
            assertTrue(map.recipesByInputItem.isEmpty(), "item index is empty");
            assertTrue(map.recipesByInputFluid.isEmpty(), "fluid index is empty");
            assertEquals(0, map.removeAll(List.of(itemRow)), "a second removal is a no-op");
            assertFalse(map.unlink(itemRow), "unlink reports a missing row");
        } finally {
            RecipeMap.unregister(name);
        }
    }

    @Test
    void removalEntryDropsEveryFluidIndexEntry() {
        String name = "gt.test.recipe.removal.zero";
        var map = map(name);
        try {
            // A zero-sized stack normalizes to empty; both empty and non-empty fluid representatives
            // must leave no fluid index entry behind after removal.
            var zero = fluidAmount(Fluids.WATER, 0);
            var row = row(NO_ITEMS, new FluidAmount[] {zero});
            assertSame(row, map.addRecipe(row), "catalyst row registered");
            if (zero.fluid() != Fluids.EMPTY) {
                assertNotNull(map.recipesByInputFluid.get(waterKey()), "indexed by its fluid");
            }
            assertEquals(1, map.removeAll(List.of(row)), "row removed");
            assertTrue(map.recipesByInputFluid.isEmpty(), "no fluid index entry survives the removal");
        } finally {
            RecipeMap.unregister(name);
        }
    }

    @Test
    void captureRecordsOnlySurvivingNewRows() {
        String name = "gt.test.recipe.capture";
        var map = map(name);
        try {
            var first = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)}, NO_FLUIDS);
            var second = row(new ItemStack[] {stack(Items.GOLD_INGOT, 1)}, NO_FLUIDS);
            var third = row(new ItemStack[] {stack(Items.COPPER_INGOT, 1)}, NO_FLUIDS);
            var dropped = row(new ItemStack[] {stack(Items.BRICK, 1)}, NO_FLUIDS);

            var captured = new ArrayList<Recipe>();
            map.captureAdditions(captured, () -> {
                map.add(first);
                map.add(first);
                map.add(dropped);
                map.unlink(dropped);
            });
            assertEquals(List.of(first), captured, "duplicate add and dropped row are not additions");

            var outer = new ArrayList<Recipe>();
            var inner = new ArrayList<Recipe>();
            map.captureAdditions(outer, () -> {
                map.captureAdditions(inner, () -> map.add(second));
                map.add(third);
            });
            assertEquals(List.of(second), inner, "inner scope sees its own addition");
            assertEquals(List.of(second, third), outer, "outer scope sees nested additions");

            var aborted = new ArrayList<Recipe>();
            assertThrows(
                    IllegalStateException.class,
                    () -> map.captureAdditions(aborted, () -> {
                        map.add(row(new ItemStack[] {stack(Items.EMERALD, 1)}, NO_FLUIDS));
                        throw new IllegalStateException("probe");
                    }),
                    "the failure propagates");
            assertTrue(aborted.isEmpty(), "a failing scope records nothing");

            var foreign = new ArrayList<Recipe>();
            var other = row(new ItemStack[] {stack(Items.QUARTZ, 1)}, NO_FLUIDS);
            map.captureAdditions(foreign, () -> {
                var thread = new Thread(() -> map.add(other), "capture-probe");
                thread.start();
                try {
                    thread.join();
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            });
            assertTrue(foreign.isEmpty(), "another thread's row is not captured: " + foreign);
            assertTrue(map.recipeRows.contains(other), "the other thread's row is still registered");
        } finally {
            RecipeMap.unregister(name);
        }
    }

    @Test
    void collisionKeepsCountsAndDistinctInputs() {
        String name = "gt.test.recipe.collision";
        var map = map(name);
        try {
            var existing = row(new ItemStack[] {stack(Items.IRON_INGOT, 2)}, NO_FLUIDS);
            assertSame(existing, map.addRecipe(existing), "base row registered");

            var smaller = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)}, NO_FLUIDS);
            assertSame(smaller, map.addRecipe(smaller), "a smaller count is not covered");

            var covered = row(new ItemStack[] {stack(Items.IRON_INGOT, 2)}, NO_FLUIDS);
            assertNull(map.addRecipe(covered), "the same count is covered");

            var extra = row(new ItemStack[] {stack(Items.IRON_INGOT, 2), stack(Items.GOLD_INGOT, 1)}, NO_FLUIDS);
            assertNull(map.addRecipe(extra), "an extra input still covers the base row");

            var unrelated = row(new ItemStack[] {stack(Items.GOLD_INGOT, 1)}, NO_FLUIDS);
            assertSame(unrelated, map.addRecipe(unrelated), "an unrelated input is accepted");
        } finally {
            RecipeMap.unregister(name);
        }
    }

    @Test
    void collisionFollowsInPlaceInputChange() {
        String name = "gt.test.recipe.collision.mutation";
        var map = map(name);
        try {
            var existing = row(new ItemStack[] {stack(Items.IRON_INGOT, 1), stack(Items.GOLD_INGOT, 1)}, NO_FLUIDS);
            assertSame(existing, map.addRecipe(existing), "base row registered");

            existing.itemInputs[1] = stack(Items.COPPER_INGOT, 1);
            map.invalidateLookup();

            var replaced = row(new ItemStack[] {stack(Items.IRON_INGOT, 1), stack(Items.COPPER_INGOT, 1)}, NO_FLUIDS);
            assertNull(map.addRecipe(replaced), "the changed row still covers the new inputs");

            var original = row(new ItemStack[] {stack(Items.IRON_INGOT, 1), stack(Items.GOLD_INGOT, 1)}, NO_FLUIDS);
            assertSame(original, map.addRecipe(original), "the old input is no longer covered");
        } finally {
            RecipeMap.unregister(name);
        }
    }

    @Test
    void batchCollisionIndexFollowsBaselineReindex() {
        String name = "gt.test.recipe.collision.batch_reindex";
        var map = map(name);
        try {
            var baseline = row(new ItemStack[] {stack(Items.IRON_INGOT, 2)}, NO_FLUIDS);
            var baselineDuplicate = row(new ItemStack[] {stack(Items.IRON_INGOT, 2)}, NO_FLUIDS);
            var temporary = row(new ItemStack[] {stack(Items.DIAMOND, 1)}, NO_FLUIDS);
            var temporaryDuplicate = row(new ItemStack[] {stack(Items.DIAMOND, 1)}, NO_FLUIDS);
            assertSame(baseline, map.addRecipe(baseline), "baseline row registered");
            map.captureBaseline(null);

            assertEquals(
                    List.of(temporary),
                    map.addRecipes(List.of(baselineDuplicate, temporary, temporaryDuplicate)),
                    "batch rejects duplicates of existing rows and rows accepted in that batch");
            assertEquals(1, map.reindexBaseline(), "rebuild restores just the baseline");
            assertSame(baseline, map.findCollision(baselineDuplicate), "collision index retains the rebuilt baseline");
            assertNull(map.findCollision(temporaryDuplicate), "collision index drops rows outside baseline");
            assertEquals(
                    List.of(temporaryDuplicate),
                    map.addRecipes(List.of(temporaryDuplicate)),
                    "a later batch can register the removed input");
        } finally {
            RecipeMap.unregister(name);
        }
    }

    @Test
    void collisionKeepsPresenceAndAnvilRules() {
        String presenceName = "gt.test.recipe.collision.presence";
        var presence = map(presenceName);
        try {
            var existing = row(
                            new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                            new FluidAmount[] {fluidAmount(Fluids.WATER, 1)})
                    .withPresenceFluidInputs(0);
            assertSame(existing, presence.addRecipe(existing), "presence row registered");

            var withoutFluid = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)}, NO_FLUIDS);
            assertSame(withoutFluid, presence.addRecipe(withoutFluid), "a missing presence gate is not covered");

            var withFluid =
                    row(new ItemStack[] {stack(Items.IRON_INGOT, 1)}, new FluidAmount[] {fluidAmount(Fluids.WATER, 0)});
            assertNull(presence.addRecipe(withFluid), "a present fluid covers the gate");
        } finally {
            RecipeMap.unregister(presenceName);
        }

        String anvilName = "gt.recipe.anvil.test";
        var anvil = map(anvilName);
        try {
            var existing = row(new ItemStack[] {stack(Items.IRON_INGOT, 1), ItemStack.EMPTY}, NO_FLUIDS);
            assertSame(existing, anvil.addRecipe(existing), "anvil row registered");

            var compact = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)}, NO_FLUIDS);
            assertSame(compact, anvil.addRecipe(compact), "a different empty work area is not covered");

            var sameSlots = row(new ItemStack[] {stack(Items.IRON_INGOT, 1), ItemStack.EMPTY}, NO_FLUIDS);
            assertNull(anvil.addRecipe(sameSlots), "the same empty work area is covered");
        } finally {
            RecipeMap.unregister(anvilName);
        }
    }

    @Test
    void collisionHandlesZeroAmountFluids() {
        var zero = fluidAmount(Fluids.WATER, 0);
        if (zero.fluid() == Fluids.EMPTY) {
            // FluidAmount normalizes non-positive amounts to EMPTY; nothing can be reached that way.
            return;
        }
        String name = "gt.test.recipe.collision.zero";
        var map = map(name);
        try {
            var catalyst = row(NO_ITEMS, new FluidAmount[] {zero});
            assertSame(catalyst, map.addRecipe(catalyst), "zero-amount catalyst row registered");

            var otherItem = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)}, NO_FLUIDS);
            assertSame(otherItem, map.addRecipe(otherItem), "an unrelated row does not reach it");

            var sameFluid = row(NO_ITEMS, new FluidAmount[] {fluidAmount(Fluids.WATER, 0)});
            assertNull(map.addRecipe(sameFluid), "a shared fluid reaches it");
        } finally {
            RecipeMap.unregister(name);
        }
    }

    @Test
    void collisionFallsBackForManyInputs() {
        String name = "gt.test.recipe.collision.fallback";
        var map = map(name, 12);
        try {
            var existing = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)}, NO_FLUIDS);
            assertSame(existing, map.addRecipe(existing), "base row registered");

            var wide = new ItemStack[] {
                stack(Items.IRON_INGOT, 1),
                stack(Items.GOLD_INGOT, 1),
                stack(Items.COPPER_INGOT, 1),
                stack(Items.BRICK, 1),
                stack(Items.EMERALD, 1),
                stack(Items.REDSTONE, 1),
                stack(Items.LAPIS_LAZULI, 1),
                stack(Items.AMETHYST_SHARD, 1),
                stack(Items.QUARTZ, 1),
                stack(Items.COAL, 1),
                stack(Items.DIAMOND, 1)
            };
            var candidate = row(wide, NO_FLUIDS);
            assertNull(map.addRecipe(candidate), "the pool scan still finds the base row");

            var unrelated = row(new ItemStack[] {stack(Items.GOLD_INGOT, 1), stack(Items.COAL, 1)}, NO_FLUIDS);
            assertSame(unrelated, map.addRecipe(unrelated), "an unrelated wide row is accepted");
        } finally {
            RecipeMap.unregister(name);
        }
    }

    @Test
    void collisionKeepsConditionVariantsAndRejectsDuplicates() {
        String name = "gt.test.recipe.conditions";
        var map = map(name);
        try {
            var base = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)}, NO_FLUIDS);
            assertSame(base, map.addRecipe(base), "base row registered");

            var differentPower = new Recipe(
                    new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                    new ItemStack[] {stack(Items.GOLD_INGOT, 1)},
                    null,
                    NO_FLUIDS,
                    NO_FLUIDS,
                    20,
                    32,
                    0);
            assertSame(
                    differentPower,
                    map.addRecipe(differentPower),
                    "a different energy is a legitimate condition variant");

            var differentSpecial = new Recipe(
                    new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                    new ItemStack[] {stack(Items.GOLD_INGOT, 1)},
                    null,
                    NO_FLUIDS,
                    NO_FLUIDS,
                    20,
                    16,
                    300);
            assertSame(
                    differentSpecial,
                    map.addRecipe(differentSpecial),
                    "a different special value is a legitimate condition variant");
            var visible = new ArrayList<Recipe>();
            map.visitDisplayRows((recipe, index) -> visible.add(recipe));
            assertTrue(
                    visible.containsAll(List.of(base, differentPower, differentSpecial)),
                    "power and special requirements remain distinct in viewers");

            var duplicate = new Recipe(
                    new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                    new ItemStack[] {stack(Items.GOLD_INGOT, 1)},
                    null,
                    NO_FLUIDS,
                    NO_FLUIDS,
                    20,
                    16,
                    0);
            assertNull(map.addRecipe(duplicate), "the same inputs and conditions are still rejected as a duplicate");
        } finally {
            RecipeMap.unregister(name);
        }
    }

    @Test
    void displayTracksSelectionAndRestoresFallbackForItemsAndFluids() {
        String name = "gt.test.recipe.display";
        var map = map(name);
        try {
            for (boolean fluid : new boolean[] {false, true}) {
                var items = fluid ? NO_ITEMS : new ItemStack[] {stack(Items.IRON_INGOT, 1)};
                var fluids = fluid ? new FluidAmount[] {fluidAmount(Fluids.WATER, 100)} : NO_FLUIDS;
                var fallback = row(items, fluids);
                var owner = new Recipe(
                                items,
                                new ItemStack[] {stack(Items.DIAMOND, 1)},
                                new long[] {5000},
                                fluids,
                                NO_FLUIDS,
                                40,
                                16,
                                0)
                        .withPriority(1);
                if (fluid) owner.withCatalystFluidInputs(0);
                else owner.withCatalystInputs(0);
                assertSame(fallback, map.addRecipe(fallback), "consuming fallback registered");
                assertSame(owner, map.addRecipe(owner), "catalyst route registered");
                var visible = new ArrayList<Recipe>();
                map.visitDisplayRows((recipe, index) -> visible.add(recipe));
                assertEquals(List.of(owner), visible, "only the selected yield is displayed");
                map.unlink(owner);
                visible.clear();
                map.visitDisplayRows((recipe, index) -> visible.add(recipe));
                assertEquals(List.of(fallback), visible, "removing the owner restores the fallback");
                map.unlink(fallback);
            }
        } finally {
            RecipeMap.unregister(name);
        }
    }

    @Test
    void lookupPrefersExplicitPriorityOverRegistrationOrder() {
        String name = "gt.test.recipe.priority";
        var map = map(name);
        try {
            var high = new Recipe(
                            new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                            new ItemStack[] {stack(Items.DIAMOND, 1)},
                            null,
                            NO_FLUIDS,
                            NO_FLUIDS,
                            20,
                            16,
                            0)
                    .withPriority(10);
            var low = new Recipe(
                    new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                    new ItemStack[] {stack(Items.GOLD_INGOT, 1)},
                    null,
                    NO_FLUIDS,
                    NO_FLUIDS,
                    20,
                    16,
                    0);
            // Register the winner first, then the loser: the answer must not depend on either order.
            assertSame(high, map.addRecipe(high), "high-priority row registered");
            assertSame(low, map.addRecipe(low), "low-priority row is a distinct variant");

            var found = map.findRecipe(List.of(stack(Items.IRON_INGOT, 1)), List.of(), false, 9, 9);
            assertSame(high, found, "the explicit priority wins regardless of order");

            String reverseName = "gt.test.recipe.priority.reverse";
            var second = map(reverseName);
            try {
                var laterHigh = new Recipe(
                                new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                                new ItemStack[] {stack(Items.DIAMOND, 1)},
                                null,
                                NO_FLUIDS,
                                NO_FLUIDS,
                                20,
                                16,
                                0)
                        .withPriority(10);
                var reverseLow = new Recipe(
                        new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                        new ItemStack[] {stack(Items.GOLD_INGOT, 1)},
                        null,
                        NO_FLUIDS,
                        NO_FLUIDS,
                        20,
                        16,
                        0);
                assertSame(reverseLow, second.addRecipe(reverseLow), "low-priority row registered first");
                assertSame(laterHigh, second.addRecipe(laterHigh), "high-priority row registered later");
                var reverse = second.findRecipe(List.of(stack(Items.IRON_INGOT, 1)), List.of(), false, 9, 9);
                assertSame(laterHigh, reverse, "priority beats later publication order");
            } finally {
                RecipeMap.unregister(reverseName);
            }
        } finally {
            RecipeMap.unregister(name);
        }
    }

    @Test
    void dynamicProvidersFollowPriorityAndFallThrough() {
        String name = "gt.test.recipe.dynamic.priority";
        var map = map(name);
        try {
            var lowRow = new Recipe(
                    new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                    new ItemStack[] {stack(Items.GOLD_INGOT, 1)},
                    null,
                    NO_FLUIDS,
                    NO_FLUIDS,
                    20,
                    16,
                    0);
            var highRow = new Recipe(
                    new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                    new ItemStack[] {stack(Items.DIAMOND, 1)},
                    null,
                    NO_FLUIDS,
                    NO_FLUIDS,
                    20,
                    16,
                    0);
            map.addDynamicRecipes(0, (items, fluids) -> lowRow);
            map.addDynamicRecipes(10, (items, fluids) -> highRow);
            assertArrayEquals(new long[] {10, 0}, map.dynamicProviderPriorities(), "providers are ordered by priority");

            var found = map.findRecipe(List.of(stack(Items.IRON_INGOT, 1)), List.of(), false, 9, 9);
            assertSame(highRow, found, "the higher-priority provider answers first");

            // A provider whose row does not fit the actual input must not hide a later provider.
            String fallthroughName = "gt.test.recipe.dynamic.fallthrough";
            var other = map(fallthroughName);
            try {
                var mismatched = new Recipe(
                        new ItemStack[] {stack(Items.GOLD_INGOT, 1)},
                        new ItemStack[] {stack(Items.DIAMOND, 1)},
                        null,
                        NO_FLUIDS,
                        NO_FLUIDS,
                        20,
                        16,
                        0);
                var fallback = new Recipe(
                        new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                        new ItemStack[] {stack(Items.GOLD_INGOT, 1)},
                        null,
                        NO_FLUIDS,
                        NO_FLUIDS,
                        20,
                        16,
                        0);
                other.addDynamicRecipes(10, (items, fluids) -> mismatched);
                other.addDynamicRecipes(0, (items, fluids) -> fallback);
                var resolved = other.findRecipe(List.of(stack(Items.IRON_INGOT, 1)), List.of(), false, 9, 9);
                assertSame(fallback, resolved, "an unusable high-priority answer falls through");
            } finally {
                RecipeMap.unregister(fallthroughName);
            }
        } finally {
            RecipeMap.unregister(name);
        }
    }

    @Test
    void adapterPublishesDatapackAndAddonRowsWithProvenance() {
        String name = "gt.test.recipe.adapter";
        var map = map(name);
        try {
            var datapack = new Recipe(
                            new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                            new ItemStack[] {stack(Items.GOLD_INGOT, 1)},
                            null,
                            NO_FLUIDS,
                            NO_FLUIDS,
                            20,
                            16,
                            0)
                    .withPriority(5);
            assertSame(
                    datapack, MachineRecipeAdapter.addStatic(map, datapack, "datapack:test"), "datapack row published");
            assertEquals("datapack:test", datapack.source, "datapack provenance recorded");
            assertEquals(5, datapack.priority, "datapack priority recorded");

            var addon = new Recipe(
                    new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                    new ItemStack[] {stack(Items.COPPER_INGOT, 1)},
                    null,
                    NO_FLUIDS,
                    NO_FLUIDS,
                    20,
                    16,
                    0);
            assertSame(
                    addon,
                    MachineRecipeAdapter.addStatic(map, addon, MachineRecipeAdapter.SOURCE_ADDON),
                    "an addon row with another priority is a distinct variant");
            assertEquals(MachineRecipeAdapter.SOURCE_ADDON, addon.source, "addon provenance recorded");
            var found = map.findRecipe(List.of(stack(Items.IRON_INGOT, 1)), List.of(), false, 9, 9);
            assertSame(datapack, found, "the datapack priority outranks the neutral addon row");

            var duplicate = new Recipe(
                            new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                            new ItemStack[] {stack(Items.GOLD_INGOT, 1)},
                            null,
                            NO_FLUIDS,
                            NO_FLUIDS,
                            20,
                            16,
                            0)
                    .withPriority(5);
            assertNull(
                    MachineRecipeAdapter.addStatic(map, duplicate, MachineRecipeAdapter.SOURCE_ADDON),
                    "the adapter still rejects identical conditions");

            String dynamicName = "gt.test.recipe.adapter.dynamic";
            var dynamicMap = map(dynamicName);
            try {
                var low = new Recipe(
                        new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                        new ItemStack[] {stack(Items.GOLD_INGOT, 1)},
                        null,
                        NO_FLUIDS,
                        NO_FLUIDS,
                        20,
                        16,
                        0);
                var high = new Recipe(
                        new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                        new ItemStack[] {stack(Items.DIAMOND, 1)},
                        null,
                        NO_FLUIDS,
                        NO_FLUIDS,
                        20,
                        16,
                        0);
                MachineRecipeAdapter.addDynamic(dynamicMap, 1, (items, fluids) -> low);
                MachineRecipeAdapter.addDynamic(dynamicMap, 9, (items, fluids) -> high);
                assertArrayEquals(
                        new long[] {9, 1},
                        dynamicMap.dynamicProviderPriorities(),
                        "adapter dynamic providers keep priority order");
                assertSame(
                        high,
                        dynamicMap.findRecipe(List.of(stack(Items.IRON_INGOT, 1)), List.of(), false, 9, 9),
                        "the higher-priority adapter provider answers first");
            } finally {
                RecipeMap.unregister(dynamicName);
            }
        } finally {
            RecipeMap.unregister(name);
        }
    }

    @Test
    void presenceAndConsumedFluidRowsCoexist() {
        String name = "gt.test.recipe.presence.consume";
        var map = map(name);
        try {
            var presence = row(
                            new ItemStack[] {stack(Items.IRON_INGOT, 1)},
                            new FluidAmount[] {fluidAmount(Fluids.WATER, 1)})
                    .withPresenceFluidInputs(0);
            var consumed = row(
                    new ItemStack[] {stack(Items.IRON_INGOT, 1)}, new FluidAmount[] {fluidAmount(Fluids.WATER, 100)});
            assertSame(presence, map.addRecipe(presence), "presence row registered");
            assertSame(
                    consumed,
                    map.addRecipe(consumed),
                    "same-input consumed row is a condition variant, not a duplicate");
            assertEquals(2, map.recipeRows.size(), "both condition variants remain");
        } finally {
            RecipeMap.unregister(name);
        }
    }

    @Test
    void guardedRowDoesNotRejectTheWideRow() {
        String name = "gt.test.recipe.guard.wide";
        var map = map(name);
        try {
            var guarded = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)}, NO_FLUIDS)
                    .withItemInputGuard(0, offered -> offered.getCount() == 1);
            var wide = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)}, NO_FLUIDS);
            assertSame(guarded, map.addRecipe(guarded), "guarded row registered");
            assertSame(wide, map.addRecipe(wide), "an opaque guard does not prove the wide row is a duplicate");
            assertEquals(2, map.recipeRows.size(), "both rows remain");
        } finally {
            RecipeMap.unregister(name);
        }
    }

    private static RecipeMap map(String name) {
        return map(name, 9);
    }

    private static RecipeMap map(String name, int inputSlots) {
        assertNull(RecipeMap.RECIPE_MAPS.get(name), "scratch map name is free: " + name);
        return new RecipeMap(RecipeMapSpec.builder(name, "Test", "textures/gui/test")
                .items(inputSlots, 9, 0)
                .fluids(9, 9, 0)
                .build());
    }

    private static Recipe row(ItemStack[] inputs, FluidAmount[] fluidInputs) {
        return new Recipe(
                inputs, new ItemStack[] {stack(Items.GOLD_INGOT, 1)}, null, fluidInputs, NO_FLUIDS, 20, 16, 0);
    }

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count);
    }

    private static FluidAmount fluidAmount(Fluid fluid, int amount) {
        return FluidAmount.of(fluid, amount);
    }

    private static String waterKey() {
        return Mc.fluidId(Fluids.WATER).toString();
    }
}
