package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.api.mod.ModData;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.MaterialPrefixes;
import gregtech.content.material.CraftingItemCompositionsTestAccess;
import gregtech.content.material.Materials;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemComposition;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.recipe.Recipe;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class CraftingItemCompositionsRebuildTest {
    private static final ResourceLocation BLANK_RECIPE_ID =
            ResourceLocation.fromNamespaceAndPath("gt6ce", "test/mold_blank");
    private static final ResourceLocation SHAPED_RECIPE_ID =
            ResourceLocation.fromNamespaceAndPath("gt6ce", "test/mold_shaped");
    private static final ResourceLocation CONTROL_RECIPE_ID =
            ResourceLocation.fromNamespaceAndPath("gt6ce", "test/control_mold");
    private static final ResourceLocation EXPLICIT_RECIPE_ID =
            ResourceLocation.fromNamespaceAndPath("gt6ce", "test/explicit_override");

    private static Item blankMold;
    private static Item shapedMold;
    private static Item controlItem;
    private static Item aliasedMold;
    private static Item explicitItem;

    private static Item ironDust;
    private static Item ironSmallDust;
    private static Item ironTinyDust;
    private static Item ironDiv72Dust;
    private static Item goldDust;

    @BeforeAll
    static void bootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
        try {
            ModData.bindPresence(id -> false);
        } catch (IllegalStateException alreadyBound) {
            // Another test class in this worker may already have bound loader presence.
        }
        MaterialPrefixes.bootstrap();
        GTMaterialRegistry.init();
        GTMaterialRegistry.postInit();

        blankMold = Items.BRICK;
        shapedMold = Items.FLOWER_POT;
        controlItem = Items.CLAY_BALL;
        aliasedMold = Items.PAPER;
        explicitItem = Items.BOOK;

        ironDust = Items.SUGAR;
        ironSmallDust = Items.GUNPOWDER;
        ironTinyDust = Items.GLOWSTONE_DUST;
        ironDiv72Dust = Items.REDSTONE;
        goldDust = Items.BLAZE_POWDER;
    }

    @Test
    void recipeDeleteDivisorChangeAndRestoreSynchronizeMoldCompositionsAndShredderRows() {
        var iron = Materials.Iron.resolve();
        var gold = Materials.Gold.resolve();
        var base = Map.of(
                Items.IRON_INGOT, new ItemComposition(iron, GTValues.U),
                Items.GOLD_INGOT, new ItemComposition(gold, GTValues.U));
        var tracked = Set.of(blankMold, shapedMold, controlItem);
        var working = CraftingRecipeCompat.newScratchRecipeManager(RegistryAccess.EMPTY);
        var currentEffective = new AtomicReference<Map<Item, ItemComposition>>(Map.of());

        var originalBlank = shapeless(BLANK_RECIPE_ID, new ItemStack(blankMold, 1), Items.IRON_INGOT, Items.IRON_INGOT);
        var shapedFromBlank = shapeless(SHAPED_RECIPE_ID, new ItemStack(shapedMold, 1), blankMold);
        var control = shapeless(CONTROL_RECIPE_ID, new ItemStack(controlItem, 1), Items.GOLD_INGOT);

        var batch = RecipeLookupCompat.MutableBatch.empty();
        batch.add(BLANK_RECIPE_ID, originalBlank);
        batch.add(SHAPED_RECIPE_ID, shapedFromBlank);
        batch.add(CONTROL_RECIPE_ID, control);

        Recipe restoredRow = null;
        try {
            // 1. Initial recipes present: derive 2U Iron blank -> shaped mold and publish shredder rows.
            batch.replaceUnique(working);
            var effective = rebuildAll(working, tracked, Map.of(), base, currentEffective);
            assertComposition(effective, blankMold, iron, 2 * GTValues.U);
            assertComposition(effective, shapedMold, iron, 2 * GTValues.U);
            assertComposition(effective, controlItem, gold, GTValues.U);

            var initialRow = requireCraftingRecovery(shapedMold);
            assertTrue(initialRow.explicitCatalystsOnly, "crafting recovery rows consume production molds");
            assertFalse(initialRow.isCatalystInput(0), "shredding must not treat a mold input as a catalyst");
            assertShredderOutputs(initialRow, iron, 2 * GTValues.U, ironDust, 2);
            assertPublishedInShredder(shapedMold, initialRow);
            assertTrue(
                    initialRow.matchesItemInput(0, new ItemStack(shapedMold)),
                    "initial recovery proof must accept matching shaped mold");
            assertShredderOutputs(requireCraftingRecovery(controlItem), gold, GTValues.U, goldDust, 1);

            // 2. Delete the blank recipe while keeping shaped-from-blank and the unrelated control recipe.
            batch.removeIf((id, recipe) -> id.equals(BLANK_RECIPE_ID));
            batch.replaceUnique(working);
            effective = rebuildAll(working, tracked, Map.of(), base, currentEffective);
            assertFalse(effective.containsKey(blankMold), "removed blank recipe invalidates blank composition");
            assertFalse(
                    effective.containsKey(shapedMold),
                    "removed blank recipe transitively invalidates shaped mold composition");
            assertTrue(craftingRecovery(blankMold).isEmpty(), "removed recipe withdraws blank shredder row");
            assertTrue(craftingRecovery(shapedMold).isEmpty(), "removed recipe withdraws shaped shredder row");
            assertWithdrawnFromShredder(shapedMold, initialRow);
            assertFalse(
                    initialRow.matchesItemInput(0, new ItemStack(shapedMold)),
                    "stale proof must reject shaped mold after its recipe is removed");
            assertComposition(effective, controlItem, gold, GTValues.U);
            assertShredderOutputs(requireCraftingRecovery(controlItem), gold, GTValues.U, goldDust, 1);

            // 3. Replace blank recipe with output count 2 (1 Iron -> 2 blanks => divisor 2 => U/2 each).
            var dividedBlank = shapeless(BLANK_RECIPE_ID, new ItemStack(blankMold, 2), Items.IRON_INGOT);
            batch.add(BLANK_RECIPE_ID, dividedBlank);
            batch.replaceUnique(working);
            effective = rebuildAll(working, tracked, Map.of(), base, currentEffective);
            assertComposition(effective, blankMold, iron, GTValues.U2);
            assertComposition(effective, shapedMold, iron, GTValues.U2);

            var updatedRow = requireCraftingRecovery(shapedMold);
            assertTrue(updatedRow.explicitCatalystsOnly, "updated row keeps explicit catalyst consumption semantics");
            assertFalse(updatedRow.isCatalystInput(0), "updated row consumes the mold input");
            assertShredderOutputs(updatedRow, iron, GTValues.U2, ironSmallDust, 2);
            assertPublishedInShredder(shapedMold, updatedRow);
            assertFalse(
                    MachineRecipeMaps.Shredder.recipeRows.contains(initialRow),
                    "updated rebuild must remove the old 2U row from Shredder");
            assertTrue(
                    updatedRow.matchesItemInput(0, new ItemStack(shapedMold)),
                    "updated recovery proof must accept the U/2 mold");
            assertFalse(
                    initialRow.matchesItemInput(0, new ItemStack(shapedMold)),
                    "old 2U recovery proof must reject the U/2 mold");
            assertEquals(1, craftingRecoveryCount(shapedMold), "updated rebuild must not leave stale duplicate rows");

            // 4. Restore the original blank recipe and verify both compositions and shredder rows fully recover.
            batch.removeIf((id, recipe) -> id.equals(BLANK_RECIPE_ID));
            batch.add(BLANK_RECIPE_ID, originalBlank);
            batch.replaceUnique(working);
            effective = rebuildAll(working, tracked, Map.of(), base, currentEffective);
            assertComposition(effective, blankMold, iron, 2 * GTValues.U);
            assertComposition(effective, shapedMold, iron, 2 * GTValues.U);

            restoredRow = requireCraftingRecovery(shapedMold);
            assertShredderOutputs(restoredRow, iron, 2 * GTValues.U, ironDust, 2);
            assertPublishedInShredder(shapedMold, restoredRow);
            assertFalse(
                    MachineRecipeMaps.Shredder.recipeRows.contains(updatedRow),
                    "restored rebuild must remove the temporary U/2 row from Shredder");
            assertTrue(
                    restoredRow.matchesItemInput(0, new ItemStack(shapedMold)),
                    "restored recovery proof must accept the 2U mold");
            assertFalse(
                    updatedRow.matchesItemInput(0, new ItemStack(shapedMold)),
                    "temporary U/2 proof must reject the restored 2U mold");
            assertEquals(1, craftingRecoveryCount(shapedMold), "restored rebuild must keep exactly one row");
        } finally {
            VanillaRecoveryRecipes.clearCraftingRows();
        }
        assertTrue(VanillaRecoveryRecipes.craftingRows().isEmpty(), "finally must clear crafting recovery rows");
        assertWithdrawnFromShredder(shapedMold, restoredRow);
        assertTrue(shredderIndexedRows(controlItem).isEmpty(), "finally must unlink control rows from Shredder map");
    }

    @Test
    void aliasedTrackedItemTracksSourceChangesWhileExplicitBaseTakesPrecedence() {
        var iron = Materials.Iron.resolve();
        var gold = Materials.Gold.resolve();
        var base = Map.of(
                Items.IRON_INGOT,
                new ItemComposition(iron, GTValues.U),
                explicitItem,
                new ItemComposition(gold, GTValues.U));
        var tracked = Set.of(blankMold, aliasedMold, explicitItem);
        var aliases = Map.of(aliasedMold, blankMold);
        var working = CraftingRecipeCompat.newScratchRecipeManager(RegistryAccess.EMPTY);
        var currentEffective = new AtomicReference<Map<Item, ItemComposition>>(Map.of());

        var originalBlank = shapeless(BLANK_RECIPE_ID, new ItemStack(blankMold, 1), Items.IRON_INGOT, Items.IRON_INGOT);
        var competingExplicit = shapeless(EXPLICIT_RECIPE_ID, new ItemStack(explicitItem, 1), Items.IRON_INGOT);

        var batch = RecipeLookupCompat.MutableBatch.empty();
        batch.add(BLANK_RECIPE_ID, originalBlank);
        batch.add(EXPLICIT_RECIPE_ID, competingExplicit);

        Recipe latestAliasedRow = null;
        try {
            batch.replaceUnique(working);
            var derived = CraftingItemCompositionsTestAccess.derive(
                    working, RegistryAccess.EMPTY, tracked, aliases, item -> Optional.ofNullable(base.get(item)));
            assertFalse(
                    derived.containsKey(explicitItem),
                    "items with an existing base composition must not be overridden by recipe derivation");
            var effective = publishShredder(base, derived, tracked, currentEffective);
            assertComposition(effective, aliasedMold, iron, 2 * GTValues.U);
            var initialAliasedRow = requireCraftingRecovery(aliasedMold);
            assertShredderOutputs(initialAliasedRow, iron, 2 * GTValues.U, ironDust, 2);
            assertPublishedInShredder(aliasedMold, initialAliasedRow);

            batch.removeIf((id, recipe) -> id.equals(BLANK_RECIPE_ID));
            batch.replaceUnique(working);
            effective = rebuildAll(working, tracked, aliases, base, currentEffective);
            assertFalse(effective.containsKey(aliasedMold), "deleting source recipe invalidates aliased item");
            assertTrue(craftingRecovery(aliasedMold).isEmpty(), "deleting source recipe withdraws aliased row");
            assertWithdrawnFromShredder(aliasedMold, initialAliasedRow);
            assertComposition(effective, explicitItem, gold, GTValues.U);

            batch.add(BLANK_RECIPE_ID, shapeless(BLANK_RECIPE_ID, new ItemStack(blankMold, 2), Items.IRON_INGOT));
            batch.replaceUnique(working);
            effective = rebuildAll(working, tracked, aliases, base, currentEffective);
            assertComposition(effective, aliasedMold, iron, GTValues.U2);
            latestAliasedRow = requireCraftingRecovery(aliasedMold);
            assertShredderOutputs(latestAliasedRow, iron, GTValues.U2, ironSmallDust, 2);
            assertPublishedInShredder(aliasedMold, latestAliasedRow);
        } finally {
            VanillaRecoveryRecipes.clearCraftingRows();
        }
        assertTrue(VanillaRecoveryRecipes.craftingRows().isEmpty(), "finally must clear crafting recovery rows");
        assertWithdrawnFromShredder(aliasedMold, latestAliasedRow);
    }

    private static Map<Item, ItemComposition> rebuildAll(
            RecipeManager manager,
            Set<Item> tracked,
            Map<Item, Item> aliases,
            Map<Item, ItemComposition> base,
            AtomicReference<Map<Item, ItemComposition>> currentEffective) {
        var derived = CraftingItemCompositionsTestAccess.derive(
                manager, RegistryAccess.EMPTY, tracked, aliases, item -> Optional.ofNullable(base.get(item)));
        return publishShredder(base, derived, tracked, currentEffective);
    }

    private static Map<Item, ItemComposition> publishShredder(
            Map<Item, ItemComposition> base,
            Map<Item, ItemComposition> derived,
            Set<Item> tracked,
            AtomicReference<Map<Item, ItemComposition>> currentEffective) {
        var effective = new LinkedHashMap<Item, ItemComposition>(base);
        derived.forEach(effective::putIfAbsent);
        currentEffective.set(Map.copyOf(effective));
        VanillaRecoveryRecipes.rebuildCraftingRows(
                effective.keySet(),
                tracked::contains,
                stack -> currentEffective.get().containsKey(stack.getItem())
                        ? ItemMaterialRegistry.RecoveryRejection.ELIGIBLE
                        : ItemMaterialRegistry.RecoveryRejection.NO_COMPOSITION,
                item -> Optional.ofNullable(currentEffective.get().get(item)),
                stack -> Optional.ofNullable(currentEffective.get().get(stack.getItem())),
                CraftingItemCompositionsRebuildTest::dustStack);
        return effective;
    }

    private static ItemStack dustStack(MaterialPrefix prefix, GTMaterial material) {
        var resolved = material.resolve();
        if (resolved == Materials.Iron.resolve()) {
            if (prefix == MaterialPrefix.dust) return new ItemStack(ironDust);
            if (prefix == MaterialPrefix.dustSmall) return new ItemStack(ironSmallDust);
            if (prefix == MaterialPrefix.dustTiny) return new ItemStack(ironTinyDust);
            if (prefix == MaterialPrefix.dustDiv72) return new ItemStack(ironDiv72Dust);
        }
        if (resolved == Materials.Gold.resolve() && prefix == MaterialPrefix.dust) {
            return new ItemStack(goldDust);
        }
        return ItemStack.EMPTY;
    }

    private static ShapelessRecipe shapeless(ResourceLocation id, ItemStack output, Item... inputs) {
        var ingredients = NonNullList.withSize(inputs.length, Ingredient.EMPTY);
        for (int i = 0; i < inputs.length; i++) {
            ingredients.set(i, Ingredient.of(inputs[i]));
        }
        return RecipeLookupCompat.shapeless(id, "", CraftingBookCategory.MISC, output, ingredients);
    }

    private static Optional<Recipe> craftingRecovery(Item item) {
        return VanillaRecoveryRecipes.craftingRows().stream()
                .filter(row -> row.itemInputs.length == 1 && row.itemInputs[0].is(item))
                .findFirst();
    }

    private static long craftingRecoveryCount(Item item) {
        return VanillaRecoveryRecipes.craftingRows().stream()
                .filter(row -> row.itemInputs.length == 1 && row.itemInputs[0].is(item))
                .count();
    }

    private static Recipe requireCraftingRecovery(Item item) {
        return craftingRecovery(item)
                .orElseThrow(() -> new AssertionError("Expected crafting recovery row for " + item));
    }

    private static List<Recipe> shredderIndexedRows(Item item) {
        return List.copyOf(MachineRecipeMaps.Shredder.recipesByInputItem.getOrDefault(item, List.of()));
    }

    private static void assertPublishedInShredder(Item item, Recipe expectedRow) {
        assertTrue(
                MachineRecipeMaps.Shredder.recipeRows.contains(expectedRow),
                "expected row to be stored in Shredder recipeRows for " + item);
        assertEquals(
                List.of(expectedRow),
                shredderIndexedRows(item),
                "expected Shredder recipesByInputItem to index only the current row for " + item);
    }

    private static void assertWithdrawnFromShredder(Item item, Recipe withdrawnRow) {
        if (withdrawnRow != null) {
            assertFalse(
                    MachineRecipeMaps.Shredder.recipeRows.contains(withdrawnRow),
                    "withdrawn row must be removed from Shredder recipeRows for " + item);
        }
        assertTrue(
                shredderIndexedRows(item).isEmpty(),
                "withdrawn row must be unlinked from Shredder recipesByInputItem for " + item);
    }

    private static void assertComposition(
            Map<Item, ItemComposition> compositions, Item item, GTMaterial expectedMaterial, long expectedAmount) {
        var composition = compositions.get(item);
        assertNotNull(composition, "Expected composition for " + item);
        assertEquals(expectedMaterial.resolve(), composition.material().resolve(), "material for " + item);
        assertEquals(expectedAmount, composition.amount(), "amount for " + item);
    }

    private static void assertShredderOutputs(
            Recipe row,
            GTMaterial expectedMaterial,
            long expectedTotalUnits,
            Item expectedDustItem,
            int expectedCount) {
        assertEquals(1, row.itemOutputs.length, "expected one dust pile output for " + row.itemInputs[0]);
        var output = row.itemOutputs[0];
        assertTrue(output.is(expectedDustItem), "expected dust item " + expectedDustItem + " but got " + output);
        assertEquals(expectedCount, output.getCount(), "expected dust count for " + output);

        long recoveredUnits = 0;
        for (var stack : row.itemOutputs) {
            var dustComposition = dustUnitValue(stack.getItem());
            assertEquals(expectedMaterial.resolve(), dustComposition.material().resolve(), "recovered dust material");
            recoveredUnits += dustComposition.amount() * stack.getCount();
        }
        assertEquals(expectedTotalUnits, recoveredUnits, "total recovered material units");
    }

    @Test
    void reverseOrderedChainAndAliasConvergeIdenticallyToForwardOrder() {
        var iron = Materials.Iron.resolve();
        var base = Map.of(Items.IRON_INGOT, new ItemComposition(iron, GTValues.U));
        var working = CraftingRecipeCompat.newScratchRecipeManager(RegistryAccess.EMPTY);
        var batch = RecipeLookupCompat.MutableBatch.empty();
        // Chain: iron -> blankMold -> shapedMold -> controlItem, plus alias aliasedMold -> controlItem.
        batch.add(BLANK_RECIPE_ID, shapeless(BLANK_RECIPE_ID, new ItemStack(blankMold, 1), Items.IRON_INGOT));
        batch.add(SHAPED_RECIPE_ID, shapeless(SHAPED_RECIPE_ID, new ItemStack(shapedMold, 1), blankMold, blankMold));
        batch.add(CONTROL_RECIPE_ID, shapeless(CONTROL_RECIPE_ID, new ItemStack(controlItem, 1), shapedMold));
        batch.replaceUnique(working);

        var aliases = Map.of(aliasedMold, controlItem);
        var forward = CraftingItemCompositionsTestAccess.derive(
                working,
                RegistryAccess.EMPTY,
                new java.util.LinkedHashSet<>(List.of(blankMold, shapedMold, controlItem, aliasedMold)),
                aliases,
                item -> Optional.ofNullable(base.get(item)));
        var reverse = CraftingItemCompositionsTestAccess.derive(
                working,
                RegistryAccess.EMPTY,
                new java.util.LinkedHashSet<>(List.of(aliasedMold, controlItem, shapedMold, blankMold)),
                aliases,
                item -> Optional.ofNullable(base.get(item)));

        for (var result : List.of(forward, reverse)) {
            assertComposition(result, blankMold, iron, GTValues.U);
            assertComposition(result, shapedMold, iron, 2 * GTValues.U);
            assertComposition(result, controlItem, iron, 2 * GTValues.U);
            assertComposition(result, aliasedMold, iron, 2 * GTValues.U);
        }
    }

    @Test
    void selfLoopingCycleConvergesToGreatestFixedPoint() {
        var iron = Materials.Iron.resolve();
        var base = Map.of(Items.IRON_INGOT, new ItemComposition(iron, GTValues.U));
        var working = CraftingRecipeCompat.newScratchRecipeManager(RegistryAccess.EMPTY);
        var batch = RecipeLookupCompat.MutableBatch.empty();
        // blankMold has a finite 1U iron route plus a cyclic route using [iron, blankMold] + iron (2U).
        // Greatest fixed point must settle at the minimum 1U iron without oscillating.
        batch.add(BLANK_RECIPE_ID, shapeless(BLANK_RECIPE_ID, new ItemStack(blankMold, 1), Items.IRON_INGOT));
        var cyclicId = ResourceLocation.fromNamespaceAndPath("gt6ce", "test/cyclic_mold");
        var cyclicInputs = NonNullList.of(
                Ingredient.EMPTY,
                Ingredient.of(new ItemStack(Items.IRON_INGOT), new ItemStack(blankMold)),
                Ingredient.of(Items.IRON_INGOT));
        batch.add(
                cyclicId,
                RecipeLookupCompat.shapeless(
                        cyclicId, "", CraftingBookCategory.MISC, new ItemStack(blankMold, 1), cyclicInputs));
        batch.replaceUnique(working);

        var derived = CraftingItemCompositionsTestAccess.derive(
                working,
                RegistryAccess.EMPTY,
                Set.of(blankMold),
                Map.of(),
                item -> Optional.ofNullable(base.get(item)));
        assertComposition(derived, blankMold, iron, GTValues.U);
    }

    @Test
    void emptyAlternativeShortCircuitAndCountScalingPreserveCachedBaseAmounts() {
        var iron = Materials.Iron.resolve();
        var base = Map.of(Items.IRON_INGOT, new ItemComposition(iron, GTValues.U));
        var working = CraftingRecipeCompat.newScratchRecipeManager(RegistryAccess.EMPTY);
        var batch = RecipeLookupCompat.MutableBatch.empty();
        // Slot 0 has an untracked empty-composition item (Items.STICK) alongside iron -> slot contributes 0,
        // while slot 1 contributes 2U iron via count=2 stack.
        var mixedInputs = NonNullList.of(
                Ingredient.EMPTY,
                Ingredient.of(new ItemStack(Items.STICK), new ItemStack(Items.IRON_INGOT)),
                Ingredient.of(Items.IRON_INGOT),
                Ingredient.of(Items.IRON_INGOT));
        batch.add(
                BLANK_RECIPE_ID,
                RecipeLookupCompat.shapeless(
                        BLANK_RECIPE_ID, "", CraftingBookCategory.MISC, new ItemStack(blankMold, 1), mixedInputs));
        // Second item reuses the same cached base iron entry at count=1 to verify no in-place mutation.
        batch.add(CONTROL_RECIPE_ID, shapeless(CONTROL_RECIPE_ID, new ItemStack(controlItem, 1), Items.IRON_INGOT));
        batch.replaceUnique(working);

        var derived = CraftingItemCompositionsTestAccess.derive(
                working,
                RegistryAccess.EMPTY,
                Set.of(blankMold, controlItem),
                Map.of(),
                item -> Optional.ofNullable(base.get(item)));
        assertComposition(derived, blankMold, iron, 2 * GTValues.U);
        assertComposition(derived, controlItem, iron, GTValues.U);
    }

    private static ItemComposition dustUnitValue(Item dustItem) {
        var iron = Materials.Iron.resolve();
        var gold = Materials.Gold.resolve();
        if (dustItem == ironDust) return new ItemComposition(iron, GTValues.U);
        if (dustItem == ironSmallDust) return new ItemComposition(iron, GTValues.U4);
        if (dustItem == ironTinyDust) return new ItemComposition(iron, GTValues.U9);
        if (dustItem == ironDiv72Dust) return new ItemComposition(iron, GTValues.U72);
        if (dustItem == goldDust) return new ItemComposition(gold, GTValues.U);
        throw new AssertionError("Unexpected shredder dust item: " + dustItem);
    }
}
