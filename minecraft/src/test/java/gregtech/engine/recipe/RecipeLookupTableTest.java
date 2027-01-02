package gregtech.engine.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.addon.platform.AddonRecipes;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackData;
import gregtech.content.recipe.RecipeMapSpec;
import gregtech.engine.fluid.FluidAmount;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link RecipeLookupTable}, {@link RecipeMap} indexing, and {@link RecipeTagInputs} coverage rules. */
class RecipeLookupTableTest {
    private static final ItemStack[] NO_ITEMS = new ItemStack[0];
    private static final FluidAmount[] NO_FLUIDS = new FluidAmount[0];
    private static HolderLookup.Provider lookup;

    @BeforeAll
    static void bootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
        lookup = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    @Test
    void cursorMergesSortedBucketsInAscendingOrderWithoutDuplicates() {
        var cursor = new RecipeLookupTable.Cursor(new int[][] {{1, 3, 5}, {}, {0, 3, 4}, {1, 5, 8}});
        var merged = new ArrayList<Integer>();
        int index;
        while ((index = cursor.next()) >= 0) {
            merged.add(index);
        }
        assertEquals(List.of(0, 1, 3, 4, 5, 8), merged);
        assertEquals(-1, cursor.next());
    }

    @Test
    void cursorHandlesEmptyInputs() {
        var none = new RecipeLookupTable.Cursor(new int[0][]);
        assertEquals(-1, none.next());

        var emptyBuckets = new RecipeLookupTable.Cursor(new int[][] {{}, {}});
        assertEquals(-1, emptyBuckets.next());
    }

    @Test
    void emptyTableLifecycleTracksRevisionFlagsAndNullQueries() {
        var table = new RecipeLookupTable(new HashSet<>(), "gt.test.lookup.empty");
        long initialRevision = table.revision();

        assertTrue(table.hasLiveItemPredicates(), "unbuilt table reports conservative live-predicate flag");
        assertTrue(table.hasEmptyOutputRows(), "unbuilt table reports conservative empty-output flag");

        table.rebuildNow();
        assertFalse(table.hasLiveItemPredicates(), "built empty table has no live predicates");
        assertFalse(table.hasEmptyOutputRows(), "built empty table has no empty-output rows");
        assertTrue(table.revision() > initialRevision, "rebuildNow invalidates and advances revision");

        long afterRebuild = table.revision();
        table.invalidate();
        assertTrue(table.revision() > afterRebuild, "invalidate advances revision");
        assertTrue(table.hasLiveItemPredicates(), "invalidated table reverts to conservative live-predicate flag");
        assertTrue(table.hasEmptyOutputRows(), "invalidated table reverts to conservative empty-output flag");

        var itemCandidates = table.admissionCandidates(null);
        assertNotNull(itemCandidates);
        assertTrue(itemCandidates.isEmpty());

        var fluidCandidates = table.fluidInputCandidates(null);
        assertNotNull(fluidCandidates);
        assertTrue(fluidCandidates.isEmpty());
    }

    @Test
    void exactAndFluidLookupUsesIndexAndTracksFlags() {
        String name = "gt.test.lookup.exact_fluid";
        var map = map(name);
        try {
            var singleItem = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)}, NO_FLUIDS);
            var pairItem = row(new ItemStack[] {stack(Items.COPPER_INGOT, 1), stack(Items.COAL, 1)}, NO_FLUIDS);
            var pureFluid = row(NO_ITEMS, new FluidAmount[] {fluid(Fluids.WATER, 100)});
            var presenceFluid =
                    row(NO_ITEMS, new FluidAmount[] {fluid(Fluids.LAVA, 1)}).withPresenceFluidInputs(0);
            var emptyOutput = row(new ItemStack[] {stack(Items.DIAMOND, 1)}, NO_FLUIDS);
            emptyOutput.needsEmptyOutput = true;

            assertSame(singleItem, map.addRecipe(singleItem), "single-item row registered");
            assertSame(pairItem, map.addRecipe(pairItem), "pair-item row registered");
            assertSame(pureFluid, map.addRecipe(pureFluid), "pure-fluid row registered");
            assertSame(presenceFluid, map.addRecipe(presenceFluid), "presence-fluid row registered");
            assertSame(emptyOutput, map.addRecipe(emptyOutput), "empty-output row registered");

            assertTrue(map.hasLiveItemPredicates(), "unbuilt map reports conservative live-predicate flag");
            assertTrue(map.hasEmptyOutputRows(), "unbuilt map reports conservative empty-output flag");

            var waterCandidates = map.fluidInputCandidates(fluid(Fluids.WATER, 100));
            assertNotNull(waterCandidates);
            assertEquals(1, waterCandidates.size(), "fluidInputCandidates finds pure-fluid rows: " + waterCandidates);
            assertTrue(waterCandidates.contains(pureFluid));

            var lavaCandidates = map.fluidInputCandidates(fluid(Fluids.LAVA, 100));
            assertNotNull(lavaCandidates);
            assertEquals(
                    1,
                    lavaCandidates.size(),
                    "fluidInputCandidates includes presence-only fluid rows: " + lavaCandidates);
            assertTrue(lavaCandidates.contains(presenceFluid));

            assertFalse(map.hasLiveItemPredicates(), "built map with no guards/predicates reports false");
            assertTrue(map.hasEmptyOutputRows(), "built map with needsEmptyOutput row reports true");

            assertSame(
                    singleItem,
                    map.findRecipe(List.of(stack(Items.IRON_INGOT, 1)), List.of(), false, 9, 9),
                    "single-item row matches");
            assertSame(
                    pairItem,
                    map.findRecipe(List.of(stack(Items.COAL, 1), stack(Items.COPPER_INGOT, 1)), List.of(), false, 9, 9),
                    "multi-input row matches regardless of slot order");
            assertSame(
                    pureFluid,
                    map.findRecipe(List.of(), List.of(fluid(Fluids.WATER, 100)), false, 9, 9),
                    "pure-fluid row matches");
            assertNull(
                    map.findRecipe(List.of(stack(Items.STICK, 1)), List.of(), false, 9, 9),
                    "unrelated input returns null");

            assertTrue(map.unlink(emptyOutput), "empty-output row unlinked");
            assertTrue(map.hasEmptyOutputRows(), "invalidation resets flag conservatively until next build");
            assertSame(
                    singleItem,
                    map.findRecipe(List.of(stack(Items.IRON_INGOT, 1)), List.of(), false, 9, 9),
                    "lookup rebuilds index after unlink");
            assertFalse(map.hasEmptyOutputRows(), "rebuilt map clears empty-output flag after removal");
        } finally {
            RecipeMap.unregister(name);
        }
    }

    @Test
    void groupedCollisionsKeepStackDataVariants() {
        String name = "gt.test.lookup.grouped_data";
        var map = map(name);
        try {
            var plainWater = row(NO_ITEMS, new FluidAmount[] {fluid(Fluids.WATER, 100)});
            var allWater = row(NO_ITEMS, new FluidAmount[] {fluid(Fluids.WATER, 100)})
                    .withFluidChoices(0, new AddonRecipes.InputChoices<>(Set.of(Fluids.WATER), Set.of()));
            assertSame(plainWater, map.addRecipe(plainWater), "plain fluid row registered");
            assertSame(
                    allWater, map.addRecipe(allWater), "a concrete fluid must leave the other data variants available");

            var tag = new CompoundTag();
            tag.putString("FluidName", "minecraft:water");
            tag.putInt("Amount", 100);
            var data = new CompoundTag();
            data.putBoolean("marked", true);
            tag.put("Tag", data);
            var markedWater = NbtCompat.readFluid(tag, lookup);
            assertSame(
                    allWater,
                    map.findRecipe(List.of(), List.of(markedWater), false, 9, 9),
                    "only the group accepts water with custom data");

            var plainItem = row(new ItemStack[] {stack(Items.FEATHER, 1)}, NO_FLUIDS);
            var allItems = row(new ItemStack[] {stack(Items.FEATHER, 1)}, NO_FLUIDS)
                    .withItemChoices(0, new AddonRecipes.InputChoices<>(Set.of(Items.FEATHER), Set.of()));
            assertTrue(RecipeTagInputs.covers(plainItem, allItems), "a plain item accepts custom data");
            plainItem.exactItemInputs = true;
            allItems.exactItemInputs = true;
            assertSame(plainItem, map.addRecipe(plainItem), "exact item row registered");
            assertSame(allItems, map.addRecipe(allItems), "an exact item must leave the other data variants available");

            var markedItem = stack(Items.FEATHER, 1);
            StackData.putBoolean(markedItem, "marked", true);
            assertSame(
                    allItems,
                    map.findRecipe(List.of(markedItem), List.of(), false, 9, 9),
                    "only the group accepts the marked item");
        } finally {
            RecipeMap.unregister(name);
        }
    }

    @Test
    void groupedCollisionsKeepMixedStacks() {
        String name = "gt.test.lookup.grouped_mixed_stacks";
        var map = map(name);
        try {
            var group = row(new ItemStack[] {stack(Items.FEATHER, 2)}, NO_FLUIDS)
                    .withItemChoices(0, new AddonRecipes.InputChoices<>(Set.of(Items.FEATHER, Items.COAL), Set.of()));
            var plain = row(new ItemStack[] {stack(Items.FEATHER, 2)}, NO_FLUIDS);
            var marked = stack(Items.FEATHER, 1);
            StackData.putBoolean(marked, "marked", true);
            var split = List.of(stack(Items.FEATHER, 1), marked);
            assertNull(
                    RecipeInputs.consume(group, split, List.of(), 1),
                    "grouped slot cannot consume mixed data variants together");
            assertNotNull(
                    RecipeInputs.consume(plain, split, List.of(), 1),
                    "concrete wildcard consumes mixed data variants together");
            assertSame(group, map.addRecipe(group));
            assertNull(map.findCollision(plain), "group does not collide with wildcard row");
            assertSame(plain, map.addRecipe(plain));
            assertSame(
                    plain,
                    map.findRecipe(split, List.of(), false, 2, 1),
                    "registration retains the only row that matches the split inventory");
            assertTrue(
                    RecipeTagInputs.covers(group, row(new ItemStack[] {marked.copyWithCount(2)}, NO_FLUIDS)),
                    "a data-specific requirement already guarantees homogeneous stacks");
        } finally {
            RecipeMap.unregister(name);
        }
    }

    @Test
    void groupedCollisionsMatchDistinctSlotsOnce() {
        var inputs = new ItemStack[12];
        Arrays.setAll(inputs, i -> stack(Items.COAL, 1));
        var candidate = row(inputs, NO_FLUIDS);
        var existing = new Recipe(inputs.clone(), NO_ITEMS, null, NO_FLUIDS, NO_FLUIDS, 20, 16, 0) {
            int comparisons;

            @Override
            public boolean matchesItemInput(int index, ItemStack available) {
                assertTrue(++comparisons <= inputs.length * inputs.length, "each slot pair is tested once");
                return super.matchesItemInput(index, available);
            }
        };
        var group = new AddonRecipes.InputChoices<>(Set.of(Items.COAL, Items.FLINT), Set.of());
        for (int i = 0; i < inputs.length - 1; i++) existing.withItemChoices(i, group);
        existing.itemInputs[inputs.length - 1] = stack(Items.FEATHER, 1);
        assertFalse(RecipeTagInputs.covers(existing, candidate), "the last slot still requires a feather");

        var narrow = row(new ItemStack[] {stack(Items.COAL, 1), stack(Items.COAL, 1)}, NO_FLUIDS)
                .withItemChoices(0, group);
        var pair = row(new ItemStack[] {stack(Items.COAL, 1), stack(Items.FLINT, 1)}, NO_FLUIDS);
        narrow.exactItemInputs = pair.exactItemInputs = true;
        assertTrue(RecipeTagInputs.covers(narrow, pair), "the group can move to flint to free the coal slot");
    }

    @Test
    void unboundTagsDoNotCollapsePrivateInputs() {
        var pending = ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "pending");
        var item = stack(Items.FEATHER, 1);
        var fluid = fluid(Fluids.WATER, 100);
        var itemRow = row(new ItemStack[] {item}, NO_FLUIDS);
        var fluidRow = row(NO_ITEMS, new FluidAmount[] {fluid});
        var itemGroup = row(new ItemStack[] {item}, NO_FLUIDS)
                .withItemChoices(
                        0, new AddonRecipes.InputChoices<>(Set.of(Items.FEATHER), Set.of(ItemTags.create(pending))));
        var fluidGroup = row(NO_ITEMS, new FluidAmount[] {fluid})
                .withFluidChoices(
                        0,
                        new AddonRecipes.InputChoices<>(
                                Set.of(Fluids.WATER), Set.of(TagKey.create(Registries.FLUID, pending))));
        assertFalse(RecipeTagInputs.covers(itemRow, itemGroup), "the unbound item tag can add members");
        assertFalse(RecipeTagInputs.covers(fluidRow, fluidGroup), "the unbound fluid tag can add members");
        assertTrue(
                RecipeTagInputs.covers(itemGroup, itemRow) && RecipeTagInputs.covers(fluidGroup, fluidRow),
                "direct members are available before tag binding");
    }

    @Test
    void containsInputEnforcesGuardsPredicatesFlagsAndDynamicAdmission() {
        String name = "gt.test.lookup.admission_contract";
        var map = map(name);
        try {
            var guarded = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)}, NO_FLUIDS)
                    .withItemInputGuard(0, offered -> offered.getCount() >= 2);
            var predicated = row(new ItemStack[] {stack(Items.GOLD_INGOT, 1)}, NO_FLUIDS)
                    .withSameItemInputPredicate(0, offered -> offered.getCount() == 3);
            var disabled = row(new ItemStack[] {stack(Items.COPPER_INGOT, 1)}, NO_FLUIDS);
            disabled.enabled = false;
            var display = row(new ItemStack[] {stack(Items.BRICK, 1)}, NO_FLUIDS);

            assertSame(guarded, map.addRecipe(guarded), "guarded row registered");
            assertSame(predicated, map.addRecipe(predicated), "predicate row registered");
            assertSame(disabled, map.addRecipe(disabled), "disabled row registered");
            assertSame(display, map.addRecipe(display, RecipeMap.Registration.DISPLAY), "display row registered");

            assertFalse(map.containsInput((ItemStack) null), "null stack is rejected");
            assertFalse(map.containsInput(ItemStack.EMPTY), "empty stack is rejected");
            assertFalse(map.containsInput(stack(Items.IRON_INGOT, 1)), "guard rejects count 1");
            assertTrue(map.containsInput(stack(Items.IRON_INGOT, 2)), "guard admits count 2");
            assertFalse(map.containsInput(stack(Items.GOLD_INGOT, 1)), "same-item predicate rejects count 1");
            assertTrue(map.containsInput(stack(Items.GOLD_INGOT, 3)), "same-item predicate admits count 3");
            assertFalse(map.containsInput(stack(Items.COPPER_INGOT, 1)), "disabled row is rejected");
            assertFalse(map.containsInput(stack(Items.BRICK, 1)), "fake/display row is rejected");
            assertTrue(map.hasLiveItemPredicates(), "built index preserves live-predicate flag");

            map.dynamicInputAdmission(offered -> offered.is(Items.DIAMOND));
            assertTrue(map.containsInput(stack(Items.DIAMOND, 1)), "dynamic admission predicate admits match");
            assertFalse(map.containsInput(stack(Items.EMERALD, 1)), "dynamic admission predicate rejects non-match");

            map.invalidateLookup();
            assertTrue(
                    map.admissionCandidates(stack(Items.IRON_INGOT, 2)).contains(guarded),
                    "admissionCandidates rebuilds lazily after invalidateLookup");
        } finally {
            RecipeMap.unregister(name);
        }
    }

    private static RecipeMap map(String name) {
        assertNull(RecipeMap.RECIPE_MAPS.get(name), "scratch map name is free: " + name);
        return new RecipeMap(RecipeMapSpec.builder(name, "Test", "textures/gui/test")
                .items(9, 9, 0)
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

    private static FluidAmount fluid(Fluid fluid, int amount) {
        return FluidAmount.of(fluid, amount);
    }

    @Test
    void parallelPrebuildIndexesMultipleMapsWithSharedKeyProvider() {
        String nameA = "gt.test.lookup.prebuild_a";
        String nameB = "gt.test.lookup.prebuild_b";
        try {
            var mapA = new RecipeMap(RecipeMapSpec.builder(nameA, "TestA", "textures/gui/test")
                    .items(4, 4, 0)
                    .fluids(4, 4, 0)
                    .build());
            var mapB = new RecipeMap(RecipeMapSpec.builder(nameB, "TestB", "textures/gui/test")
                    .items(4, 4, 0)
                    .fluids(4, 4, 0)
                    .build());

            var rowA = new Recipe(
                    new ItemStack[] {new ItemStack(Items.IRON_INGOT, 1)},
                    new ItemStack[] {new ItemStack(Items.STONE, 1)},
                    null,
                    new FluidAmount[] {FluidAmount.of(Fluids.WATER, 100)},
                    NO_FLUIDS,
                    20,
                    16,
                    0);
            var pureFluidRow = new Recipe(
                    NO_ITEMS,
                    new ItemStack[] {new ItemStack(Items.CLAY_BALL, 1)},
                    null,
                    new FluidAmount[] {FluidAmount.of(Fluids.LAVA, 250)},
                    NO_FLUIDS,
                    20,
                    16,
                    0);
            var groupedRow = new Recipe(
                            new ItemStack[] {new ItemStack(Items.COAL, 1)},
                            new ItemStack[] {new ItemStack(Items.CHARCOAL, 1)},
                            null,
                            NO_FLUIDS,
                            NO_FLUIDS,
                            20,
                            16,
                            0)
                    .withItemChoices(0, new AddonRecipes.InputChoices<>(Set.of(Items.COAL, Items.CHARCOAL), Set.of()));
            var damagedStack = new ItemStack(Items.IRON_PICKAXE, 1);
            damagedStack.setDamageValue(5);
            var nonPlainRow = new Recipe(
                    new ItemStack[] {damagedStack},
                    new ItemStack[] {new ItemStack(Items.DIAMOND, 1)},
                    null,
                    NO_FLUIDS,
                    NO_FLUIDS,
                    20,
                    16,
                    0);

            assertSame(rowA, mapA.addRecipe(rowA));
            assertSame(pureFluidRow, mapA.addRecipe(pureFluidRow));
            assertSame(groupedRow, mapB.addRecipe(groupedRow));
            assertSame(nonPlainRow, mapB.addRecipe(nonPlainRow));

            // Before prebuild, unbuilt lookup tables conservatively report true.
            assertTrue(mapA.hasLiveItemPredicates());
            assertTrue(mapB.hasLiveItemPredicates());

            RecipeMap.prebuildLookupIndexes();

            // Immediately after prebuild (before any findRecipe call), both tables must already be materialized.
            assertFalse(mapA.hasLiveItemPredicates());
            assertFalse(mapB.hasLiveItemPredicates());

            assertSame(
                    rowA,
                    mapA.findRecipe(
                            List.of(new ItemStack(Items.IRON_INGOT, 1)),
                            List.of(FluidAmount.of(Fluids.WATER, 100)),
                            false,
                            4,
                            4));
            assertSame(
                    pureFluidRow, mapA.findRecipe(List.of(), List.of(FluidAmount.of(Fluids.LAVA, 250)), false, 4, 4));
            assertSame(groupedRow, mapB.findRecipe(List.of(new ItemStack(Items.CHARCOAL, 1)), List.of(), false, 4, 4));
            assertSame(nonPlainRow, mapB.findRecipe(List.of(damagedStack.copy()), List.of(), false, 4, 4));
            assertEquals(List.of(rowA), mapA.admissionCandidates(new ItemStack(Items.IRON_INGOT, 1)));
            assertEquals(List.of(pureFluidRow), mapA.fluidInputCandidates(FluidAmount.of(Fluids.LAVA, 250)));
            assertEquals(100L, mapA.minTankSize("minecraft:water"));
            assertEquals(250L, mapA.minTankSize("minecraft:lava"));
        } finally {
            RecipeMap.unregister(nameA);
            RecipeMap.unregister(nameB);
        }
    }
}
