package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import gregtech.api.addon.platform.AddonRecipes.InputChoices;
import gregtech.api.addon.recipe.MachineRecipeDocuments;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.GTCustomIngredient;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.bridge.stack.StackData;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.material.MaterialPublication;
import gregtech.engine.material.PackFormOverrides;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeBuilder;
import gregtech.engine.recipe.RecipeMap;
import gregtech.testcompat.TestRecipeCompat;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class MachineRecipeOverlayFurnaceTest {
    private static final PackFormOverrides EMPTY_OVERRIDES = new PackFormOverrides(Map.of());
    private static RegistryAccess access;

    @BeforeAll
    static void bootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
        access = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    @Test
    void vanillaFurnaceUsesTheOvenWinnerRatherThanOutputNameOrBucketOrder() {
        var furnace = newFurnaceMap("test.overlay.furnace.selection");
        var overlay = isolatedOverlay(furnace);
        try {
            var level = mock(Level.class);
            when(level.registryAccess()).thenReturn(access);
            var manager = CraftingRecipeCompat.newScratchRecipeManager(access);
            assertNotNull(furnace.addRecipe(ovenRow(Items.FLINT, Items.EMERALD, 20, 0)));
            assertNotNull(furnace.addRecipe(ovenRow(Items.FLINT, Items.DIAMOND, 40, 0)));
            assertNotNull(furnace.addRecipe(ovenRow(Items.NAUTILUS_SHELL, Items.DIAMOND, 20, 0)));
            assertNotNull(furnace.addRecipe(ovenRow(Items.NAUTILUS_SHELL, Items.EMERALD, 40, 10)));
            // A wet row must not seed a new vanilla input from another row's alternatives.
            assertNotNull(furnace.addRecipe(ovenRow(Items.BONE, Items.BRICK, 10, 0)
                    .withItemChoices(0, new InputChoices<>(Set.of(Items.BONE, Items.FEATHER), Set.of()))));
            assertNotNull(furnace.register(RecipeBuilder.of(16, 20)
                    .itemInputs(new ItemStack(Items.FEATHER))
                    .fluidInputs(FluidAmount.of(Fluids.WATER, 50))
                    .itemOutputs(new ItemStack(Items.EMERALD))));
            overlay.publishFurnaceOverlay(manager, access);
            assertFalse(TestRecipeCompat.hasCookingRecipe(
                    manager, RecipeType.SMELTING, new ItemStack(Items.FEATHER), level));

            // Publication breaks the tie for flint; explicit priority reverses it for the shell.
            for (var item : List.of(Items.FLINT, Items.NAUTILUS_SHELL)) {
                var input = new ItemStack(item);
                var gt = furnace.findRecipe(List.of(input), List.of(), false, 1, 0);
                assertNotNull(gt);
                assertTrue(gt.getOutput(0).is(Items.EMERALD));
                var vanilla = TestRecipeCompat.assembleCooking(manager, RecipeType.SMELTING, input, level);
                assertTrue(vanilla.is(Items.EMERALD), "unexpected vanilla smelting result for " + item);
            }
        } finally {
            overlay.clearOverlay();
            RecipeMap.unregister(furnace);
        }
    }

    @Test
    void displayOnlyFluidAndGuardedRowsCannotSupplyPlainVanillaSmelting() {
        var furnace = newFurnaceMap("test.overlay.furnace.not_exportable");
        var overlay = isolatedOverlay(furnace);
        try {
            var level = mock(Level.class);
            when(level.registryAccess()).thenReturn(access);
            var manager = CraftingRecipeCompat.newScratchRecipeManager(access);
            var item = Items.HEART_OF_THE_SEA;
            assertNotNull(furnace.addRecipe(ovenRow(item, Items.DIAMOND, 20, 30), RecipeMap.Registration.DISPLAY));
            assertNotNull(furnace.addRecipe(
                    ovenRow(item, Items.EMERALD, 20, 20).withItemInputGuard(0, StackData::hasAnyData)));
            assertNotNull(furnace.register(RecipeBuilder.of(16, 20)
                    .itemInputs(new ItemStack(item))
                    .fluidInputs(FluidAmount.of(Fluids.WATER, 50))
                    .itemOutputs(new ItemStack(Items.BRICK))));

            overlay.publishFurnaceOverlay(manager, access);
            assertFalse(TestRecipeCompat.hasCookingRecipe(manager, RecipeType.SMELTING, new ItemStack(item), level));
            assertTrue(OvenRecipeBridge.addedToVanillaFurnace().isEmpty());
        } finally {
            overlay.clearOverlay();
            RecipeMap.unregister(furnace);
        }
    }

    private static Recipe ovenRow(Item input, Item output, int ticks, int priority) {
        return new Recipe(
                        new ItemStack[] {new ItemStack(input)},
                        new ItemStack[] {new ItemStack(output)},
                        null,
                        null,
                        null,
                        ticks,
                        16,
                        0)
                .withPriority(priority);
    }

    @Test
    void datapackMarkersReplaceImportedVanillaRowIdempotentlyAndRestoreWhenRemoved() {
        var furnace = newFurnaceMap("test.overlay.furnace.markers");
        var overlay = isolatedOverlay(furnace);
        try {
            var vanilla = vanillaGlassManager();
            var working = CraftingRecipeCompat.newScratchRecipeManager(access);
            working.replaceRecipes(vanilla.getRecipes());

            overlay.publishFurnaceOverlay(working, access);
            assertEquals(1, outputsFor(furnace, Items.RED_SAND, Items.GLASS));
            assertEquals(1, outputsFor(furnace, Items.SAND, Items.GLASS));
            assertEquals(0, outputsFor(furnace, Items.RED_SAND, Items.GOLD_NUGGET));

            var batch = withRedSandReplacement(vanilla, furnace);
            for (int pass = 0; pass < 2; pass++) {
                batch.replaceUnique(working);
                overlay.publishFurnaceOverlay(working, access);
                assertEquals(
                        0,
                        outputsFor(furnace, Items.RED_SAND, Items.GLASS),
                        "pass " + pass + ": removal marker must drop the imported vanilla glass row");
                assertEquals(
                        1,
                        outputsFor(furnace, Items.SAND, Items.GLASS),
                        "pass " + pass + ": sibling sand glass row must remain intact");
                assertEquals(
                        1,
                        outputsFor(furnace, Items.RED_SAND, Items.GOLD_NUGGET),
                        "pass " + pass + ": exactly one datapack replacement must survive repeated publication");
            }

            working.replaceRecipes(vanilla.getRecipes());
            overlay.publishFurnaceOverlay(working, access);
            assertEquals(1, outputsFor(furnace, Items.RED_SAND, Items.GLASS));
            assertEquals(0, outputsFor(furnace, Items.RED_SAND, Items.GOLD_NUGGET));
        } finally {
            overlay.clearOverlay();
            RecipeMap.unregister(furnace);
        }
    }

    @Test
    void failedOverlaySkipsFurnaceMarkersWhileClearingPriorMarkerAdditions() {
        var furnace = newFurnaceMap("test.overlay.furnace.failed_skip");
        var overlay = isolatedOverlay(furnace);
        try {
            var vanilla = vanillaGlassManager();
            assertFalse(overlay.applyOverlay(vanilla, access).failed());
            var marked = CraftingRecipeCompat.newScratchRecipeManager(access);
            withRedSandReplacement(vanilla, furnace).replaceUnique(marked);

            overlay.publishFurnaceOverlay(marked, access);
            assertEquals(0, outputsFor(furnace, Items.RED_SAND, Items.GLASS));
            assertEquals(1, outputsFor(furnace, Items.RED_SAND, Items.GOLD_NUGGET));

            var broken = CraftingRecipeCompat.newScratchRecipeManager(access);
            var brokenId = ResourceLocation.fromNamespaceAndPath("gt6ce", "test/broken_furnace_marker");
            RecipeLookupCompat.replaceUnique(
                    broken,
                    List.of(RecipeLookupCompat.entry(brokenId, MachineDatapackRecipe.addition(brokenId, null))));
            assertTrue(overlay.applyOverlay(broken, access).failed());

            withRedSandReplacement(vanilla, furnace).replaceUnique(marked);
            overlay.publishFurnaceOverlay(marked, access);
            assertEquals(
                    1,
                    outputsFor(furnace, Items.RED_SAND, Items.GLASS),
                    "failed overlay must still mirror vanilla rows without applying furnace removal markers");
            assertEquals(
                    0,
                    outputsFor(furnace, Items.RED_SAND, Items.GOLD_NUGGET),
                    "failed overlay must skip furnace addition markers and clear stale additions");
        } finally {
            overlay.clearOverlay();
            RecipeMap.unregister(furnace);
        }
    }

    @Test
    void furnaceMirrorFailureRollsBackImportedRowsAndClearsVanillaExportReport() {
        var furnace = newFurnaceMap("test.overlay.furnace.rollback");
        furnace.register(RecipeBuilder.of(16, 16)
                .itemInputs(new ItemStack(Items.FLINT))
                .itemOutputs(new ItemStack(Items.BRICK)));
        var overlay = isolatedOverlay(furnace);
        try {
            var vanilla = vanillaGlassManager();
            var working = CraftingRecipeCompat.newScratchRecipeManager(access);
            working.replaceRecipes(vanilla.getRecipes());

            assertFalse(overlay.applyOverlay(working, access).failed());
            overlay.publishFurnaceOverlay(working, access);
            assertEquals(1, outputsFor(furnace, Items.RED_SAND, Items.GLASS));
            assertEquals(1, outputsFor(furnace, Items.FLINT, Items.BRICK));
            assertTrue(
                    OvenRecipeBridge.addedToVanillaFurnace().stream().anyMatch(stack -> stack.is(Items.FLINT)),
                    "baseline GT furnace row should export to the vanilla report before failure");

            var abort = new IllegalStateException("broken blasting input");
            var brokenBatch = RecipeLookupCompat.MutableBatch.fromManager(vanilla);
            var blastingId = ResourceLocation.fromNamespaceAndPath("gt6ce", "test/broken_blasting");
            brokenBatch.add(
                    blastingId,
                    RecipeLookupCompat.blasting(
                            blastingId,
                            "",
                            CookingBookCategory.MISC,
                            failingBlastingIngredient(abort),
                            new ItemStack(Items.STONE),
                            0,
                            100));
            brokenBatch.replaceUnique(working);

            var thrown =
                    assertThrows(IllegalStateException.class, () -> overlay.publishFurnaceOverlay(working, access));
            assertSame(abort, thrown);
            assertEquals(
                    0,
                    outputsFor(furnace, Items.RED_SAND, Items.GLASS),
                    "aborted mirror must roll back imported vanilla rows");
            assertEquals(
                    1,
                    outputsFor(furnace, Items.FLINT, Items.BRICK),
                    "aborted mirror must preserve baseline GT furnace rows");
            assertTrue(
                    OvenRecipeBridge.addedToVanillaFurnace().isEmpty(),
                    "aborted mirror must clear the vanilla furnace export report");

            working.replaceRecipes(vanilla.getRecipes());
            overlay.publishFurnaceOverlay(working, access);
            assertEquals(1, outputsFor(furnace, Items.RED_SAND, Items.GLASS));
            assertTrue(OvenRecipeBridge.addedToVanillaFurnace().stream().anyMatch(stack -> stack.is(Items.FLINT)));
        } finally {
            overlay.clearOverlay();
            RecipeMap.unregister(furnace);
        }
    }

    private static RecipeMap newFurnaceMap(String key) {
        return new RecipeMap(RecipeMapSpec.builder(key, "Test Furnace", "textures/gui/test")
                .items(1, 1, 1)
                .fluids(1, 1, 0)
                .build());
    }

    private static MachineRecipeOverlay isolatedOverlay(RecipeMap furnace) {
        var initialStamp = new MaterialPublication.Stamp(1, 1, 0, 0);
        MachineRecipeOverlay.MaterialScope noopScope = new MachineRecipeOverlay.MaterialScope() {
            @Override
            public void degrade() {}

            @Override
            public void publish() {}

            @Override
            public void close() {}
        };
        return MachineRecipeOverlay.isolated(new MachineRecipeOverlay.Hooks(
                () -> List.of(furnace),
                () -> furnace,
                List::of,
                ignored -> noopScope,
                () -> EMPTY_OVERRIDES,
                () -> {},
                (manager, registries) -> {},
                Set::of,
                () -> {},
                (manager, registries) -> {},
                () -> {},
                () -> {},
                () -> {},
                () -> initialStamp,
                current -> new MaterialPublication.Stamp(current + 1, 1, 0, current),
                stamp -> {},
                (manager, registries) -> OvenRecipeBridge.mirror(manager, registries, furnace, false),
                () -> {}));
    }

    private static RecipeManager vanillaGlassManager() {
        var manager = CraftingRecipeCompat.newScratchRecipeManager(access);
        var id = ResourceLocation.withDefaultNamespace("glass");
        var recipe = RecipeLookupCompat.smelting(
                id,
                "",
                CookingBookCategory.BLOCKS,
                Ingredient.of(Items.SAND, Items.RED_SAND),
                new ItemStack(Items.GLASS),
                0.1F,
                200);
        RecipeLookupCompat.replaceUnique(manager, List.of(RecipeLookupCompat.entry(id, recipe)));
        return manager;
    }

    private static RecipeLookupCompat.MutableBatch withRedSandReplacement(RecipeManager base, RecipeMap furnace) {
        var removal = MachineRecipeDocuments.removal(Map.of(
                "map",
                furnace.internalName,
                "item_inputs",
                List.of(Map.of("item", "minecraft:red_sand")),
                "item_outputs",
                List.of(Map.of("item", "minecraft:glass"))));
        var addition = MachineRecipeDocuments.addition(Map.of(
                "map",
                furnace.internalName,
                "item_inputs",
                List.of(Map.of("item", "minecraft:red_sand")),
                "item_outputs",
                List.of(Map.of("item", "minecraft:gold_nugget")),
                "eu_per_tick",
                16,
                "duration",
                32));
        var addId = ResourceLocation.fromNamespaceAndPath("gt6ce", "test/furnace_add");
        var removeId = ResourceLocation.fromNamespaceAndPath("gt6ce", "test/furnace_remove");
        var batch = RecipeLookupCompat.MutableBatch.fromManager(base);
        batch.add(addId, MachineDatapackRecipe.addition(addId, addition));
        batch.add(removeId, MachineDatapackRecipe.removal(removeId, removal));
        return batch;
    }

    private static Ingredient failingBlastingIngredient(RuntimeException abort) {
        return new GTCustomIngredient() {
            @Override
            protected Type<? extends GTCustomIngredient> ingredientType() {
                throw new AssertionError("not serialized");
            }

            @Override
            public boolean test(ItemStack stack) {
                return false;
            }

            @Override
            protected Stream<ItemStack> displayItems() {
                throw abort;
            }
        }.asIngredient();
    }

    private static long outputsFor(RecipeMap furnace, Item input, Item output) {
        return furnace.recipeRows.stream()
                .filter(row -> row.enabled
                        && !row.fakeRecipe
                        && row.itemInputs.length == 1
                        && row.itemInputs[0].is(input)
                        && row.itemOutputs.length == 1
                        && row.itemOutputs[0].is(output))
                .count();
    }
}
