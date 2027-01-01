package gregtech.compat.jei;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.CycleSpec;
import gregtech.compat.common.dynamic.DynamicLookupRegistry;
import gregtech.compat.common.dynamic.DynamicRecipeFamily;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.compat.common.dynamic.GridShape;
import gregtech.compat.common.dynamic.SlotSpec;
import gregtech.compat.common.dynamic.TransferPolicy;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.engine.material.MaterialUnification;
import gregtech.engine.recipe.Recipe;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IIngredientConsumer;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.transfer.IRecipeTransferContext;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.api.recipe.transfer.RecipeTransferResult;
import net.minecraft.SharedConstants;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.common.util.flag.FeatureFlagLoader;
*///?} else {
import net.minecraftforge.network.NetworkHooks;
//?}

final class UnifiedDynamicJeiAdapterTest {
    private static volatile boolean bootstrapped;

    @BeforeAll
    static void initBootstrap() {
        if (bootstrapped) {
            return;
        }
        synchronized (UnifiedDynamicJeiAdapterTest.class) {
            if (bootstrapped) {
                return;
            }
            SharedConstants.tryDetectVersion();
//? if >=1.21.1 {
            /*try (var ignored = mockStatic(FeatureFlagLoader.class)) {
                Bootstrap.bootStrap();
            }
*///?} else {
            try (var ignored = mockStatic(NetworkHooks.class)) {
                Bootstrap.bootStrap();
            }
//?}
            bootstrapped = true;
        }
    }

    @Test
    void lookupMaterializesTransferPoliciesAndHandlesEmptyFocusSafely() {
        var registry = new DynamicLookupRegistry();
        var iron = new ItemStack(Items.IRON_INGOT);
        var stick = new ItemStack(Items.STICK);
        var sword = new ItemStack(Items.IRON_SWORD);
        var copper = new ItemStack(Items.COPPER_INGOT);

        var shapedSpec = new CraftingDisplaySpec(
                Mc.gregtechId("test/full_shaped"),
                "test",
                GridShape.shaped(1, 2),
                GridShape.toNineGrid(1, 2, List.of(SlotSpec.Exact.of(iron), SlotSpec.Exact.of(stick)), SlotSpec.EMPTY),
                sword,
                List.of(sword),
                TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                false,
                true,
                null,
                null);

        var shapelessSpec = new CraftingDisplaySpec(
                Mc.gregtechId("test/full_shapeless"),
                "test",
                GridShape.shapeless(2),
                List.of(SlotSpec.Exact.of(iron), SlotSpec.Exact.of(stick)),
                copper,
                List.of(copper),
                TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                false,
                true,
                null,
                null);

        var cycle = new CycleSpec.CorrelatedFrames(
                List.of(
                        new CycleSpec.CorrelatedFrames.Frame(List.of(iron, stick), sword),
                        new CycleSpec.CorrelatedFrames.Frame(List.of(copper, stick), new ItemStack(Items.GOLD_INGOT))));
        var summarySpec = new CraftingDisplaySpec(
                Mc.gregtechId("test/display_only_summary"),
                "test",
                GridShape.shapeless(2),
                List.of(new SlotSpec.Cycled(0, List.of(iron, copper), false), new SlotSpec.Cycled(1, List.of(stick), false)),
                sword,
                List.of(sword),
                TransferPolicy.DISPLAY_ONLY,
                false,
                true,
                cycle,
                null);

        var lookupCalls = new AtomicInteger();
        registry.registerFamily(new DynamicRecipeFamily() {
            @Override
            public String familyId() {
                return "test";
            }

            @Override
            public List<CraftingDisplaySpec> staticEmiSpecs(@Nullable RecipeManager manager) {
                return List.of();
            }

            @Override
            public LookupResult lookup(FocusQuery query, @Nullable RecipeManager manager) {
                lookupCalls.incrementAndGet();
                if (query.isOutput() && query.isItem() && query.item().is(Items.IRON_SWORD)) {
                    return LookupResult.exact(List.of(shapedSpec, shapelessSpec, summarySpec, shapedSpec));
                }
                return LookupResult.EMPTY;
            }
        });

        var lookup = new UnifiedDynamicJeiPlugin.Lookup(registry, () -> null);
        assertTrue(lookup.getAllRecipes().isEmpty());
        assertFalse(lookup.isHandledInput(null));
        assertFalse(lookup.isHandledOutput(null));
        assertTrue(UnifiedDynamicJeiPlugin.lookup(registry, FocusQuery.empty(FocusQuery.Role.OUTPUT), null).isEmpty());

        @SuppressWarnings("unchecked")
        ITypedIngredient<ItemStack> swordFocus = mock(ITypedIngredient.class);
        when(swordFocus.getIngredient(VanillaTypes.ITEM_STACK)).thenReturn(Optional.of(sword));

        lookupCalls.set(0);
        assertTrue(lookup.isHandledOutput(swordFocus));
        var entries = lookup.getRecipesForOutput(swordFocus);
        assertEquals(1, lookupCalls.get(), "isHandledOutput + getRecipesForOutput must not expand twice");
        assertEquals(3, entries.size());
        assertInstanceOf(ShapedRecipe.class, entries.get(0).recipe());
        assertInstanceOf(ShapelessRecipe.class, entries.get(1).recipe());
        var summary = assertInstanceOf(DynamicSummaryJeiRecipe.class, entries.get(2).recipe());
        assertEquals(summarySpec.id(), summary.specId());
        assertFalse(summary.onMatches(null, null));
        assertTrue(summary.onAssemble(null, null).isEmpty());
        assertFalse(summary.canCraftInDimensions(3, 3), "display-only summary must not fit any crafting grid");
        assertFalse(summary.canCraftInDimensions(2, 2));

        // Cache invalidation forces a fresh lookup on the next query.
        registry.invalidateCaches();
        lookup.getRecipesForOutput(swordFocus);
        assertEquals(2, lookupCalls.get());

        // DynamicCraftingTransferGuard rejects DynamicSummaryJeiRecipe before delegating to crafting transfer.
        var helper = mock(IRecipeTransferHandlerHelper.class);
        var internalError = mock(IRecipeTransferError.class);
        when(helper.createInternalError()).thenReturn(internalError);
        @SuppressWarnings("unchecked")
        IRecipeTransferHandler<CraftingMenu, Object> delegate = mock(IRecipeTransferHandler.class);
        var guard = new UnifiedDynamicJeiPlugin.DynamicCraftingTransferGuard<>(helper, delegate);
        var slotsView = mock(IRecipeSlotsView.class);
        assertEquals(
                internalError,
                guard.transferRecipe(mock(CraftingMenu.class), summary, slotsView, null, false, true));
    }

    @Test
    @SuppressWarnings("unchecked")
    void displayOnlyShapelessLayoutKeepsRealInputsEmptyAndCyclesCorrelatedSlotsInLockstep() {
        var iron = new ItemStack(Items.IRON_INGOT);
        var gold = new ItemStack(Items.GOLD_INGOT);
        var redstone = new ItemStack(Items.REDSTONE);
        var glowstone = new ItemStack(Items.GLOWSTONE_DUST);
        var ironSword = new ItemStack(Items.IRON_SWORD);
        var goldSword = new ItemStack(Items.GOLDEN_SWORD);

        var cycle = new CycleSpec.CorrelatedFrames(
                List.of(
                        new CycleSpec.CorrelatedFrames.Frame(List.of(iron, redstone), ironSword),
                        new CycleSpec.CorrelatedFrames.Frame(List.of(gold, glowstone), goldSword)));

        var spec = new CraftingDisplaySpec(
                Mc.gregtechId("test/cycled_2slot"),
                "test",
                GridShape.shapeless(2),
                List.of(
                        new SlotSpec.Cycled(0, List.of(iron, gold), false),
                        new SlotSpec.Cycled(1, List.of(redstone, glowstone), false)),
                ironSword,
                List.of(ironSword, goldSword),
                TransferPolicy.DISPLAY_ONLY,
                false,
                true,
                cycle,
                null);
        var recipe = new DynamicSummaryJeiRecipe(spec);

        assertEquals(0, UnifiedCraftingJeiExtension.width(recipe));
        assertEquals(0, UnifiedCraftingJeiExtension.height(recipe));

        var builder = mock(IRecipeLayoutBuilder.class);
        var grid = mock(ICraftingGridHelper.class);
        var focuses = mock(IFocusGroup.class);
        UnifiedCraftingJeiExtension.layout(recipe, builder, grid, focuses);

        verify(builder).setShapeless();
        ArgumentCaptor<List<List<ItemStack>>> inputsCaptor = ArgumentCaptor.forClass(List.class);
        verify(grid).createAndSetInputs(any(), inputsCaptor.capture(), eq(0), eq(0));
        assertEquals(2, inputsCaptor.getValue().size());
        assertTrue(inputsCaptor.getValue().get(0).isEmpty());
        assertTrue(inputsCaptor.getValue().get(1).isEmpty());

        var slots = new ArrayList<IRecipeSlotDrawable>(10);
        var capturedOverrides = new ArrayList<List<ItemStack>>(10);
        for (int i = 0; i < 9; i++) {
            var list = new ArrayList<ItemStack>();
            capturedOverrides.add(list);
            slots.add(mockSlot(RecipeIngredientRole.INPUT, list));
        }
        var outputCaptured = new ArrayList<ItemStack>();
        capturedOverrides.add(outputCaptured);
        slots.add(mockSlot(RecipeIngredientRole.OUTPUT, outputCaptured));

        int seed = spec.id().hashCode();
        long step0 = Math.floorMod(-Integer.toUnsignedLong(seed), 2L);
        UnifiedCraftingJeiExtension.applyDisplayOverrides(spec, slots, step0);
        assertEquals(Items.IRON_INGOT, capturedOverrides.get(0).get(0).getItem());
        assertEquals(Items.REDSTONE, capturedOverrides.get(1).get(0).getItem());
        for (int i = 2; i < 9; i++) {
            assertTrue(capturedOverrides.get(i).isEmpty(), "Unused slot " + i + " must remain empty");
        }
        assertEquals(Items.IRON_SWORD, outputCaptured.get(0).getItem());

        UnifiedCraftingJeiExtension.applyDisplayOverrides(spec, slots, step0 + 1L);
        assertEquals(Items.GOLD_INGOT, capturedOverrides.get(0).get(0).getItem());
        assertEquals(Items.GLOWSTONE_DUST, capturedOverrides.get(1).get(0).getItem());
        assertEquals(Items.GOLDEN_SWORD, outputCaptured.get(0).getItem());
    }

    @Test
    void shapedLayoutDimensionsAndGridIndicesRespectGridShape() {
        var iron = new ItemStack(Items.IRON_INGOT);
        var stick = new ItemStack(Items.STICK);
        var sword = new ItemStack(Items.IRON_SWORD);

        var compact1x2 = new CraftingDisplaySpec(
                Mc.gregtechId("test/shaped_1x2"),
                "test",
                GridShape.shaped(1, 2),
                GridShape.toNineGrid(1, 2, List.of(SlotSpec.Exact.of(iron), SlotSpec.Exact.of(stick)), SlotSpec.EMPTY),
                sword,
                List.of(sword),
                TransferPolicy.DISPLAY_ONLY,
                false,
                true,
                null,
                null);
        var compactRecipe = new DynamicSummaryJeiRecipe(compact1x2);
        assertEquals(1, UnifiedCraftingJeiExtension.width(compactRecipe));
        assertEquals(2, UnifiedCraftingJeiExtension.height(compactRecipe));
        assertEquals(1, UnifiedCraftingJeiExtension.displayGridIndex(compact1x2, 0));
        assertEquals(4, UnifiedCraftingJeiExtension.displayGridIndex(compact1x2, 3));

        var fullGrid = new CraftingDisplaySpec(
                Mc.gregtechId("test/shaped_full"),
                "test",
                GridShape.shapedFullGrid(),
                GridShape.toNineGrid(1, 1, List.of(SlotSpec.Exact.of(iron)), SlotSpec.EMPTY),
                sword,
                List.of(sword),
                TransferPolicy.DISPLAY_ONLY,
                false,
                true,
                null,
                null);
        var fullRecipe = new DynamicSummaryJeiRecipe(fullGrid);
        assertEquals(3, UnifiedCraftingJeiExtension.width(fullRecipe));
        assertEquals(3, UnifiedCraftingJeiExtension.height(fullRecipe));
        assertEquals(0, UnifiedCraftingJeiExtension.displayGridIndex(fullGrid, 0));

        // 1-slot shapeless centers at slot 4 (matching JEI CraftingGridHelper).
        var singleShapeless = new CraftingDisplaySpec(
                Mc.gregtechId("test/shapeless_1"),
                "test",
                GridShape.shapeless(1),
                List.of(SlotSpec.Exact.of(iron)),
                sword,
                List.of(sword),
                TransferPolicy.DISPLAY_ONLY,
                false,
                true,
                null,
                null);
        assertEquals(4, UnifiedCraftingJeiExtension.displayGridIndex(singleShapeless, 0));

        // 3x2 shaped shifts down one row to slots 3..8 (matching JEI CraftingGridHelper).
        var shaped3x2 = new CraftingDisplaySpec(
                Mc.gregtechId("test/shaped_3x2"),
                "test",
                GridShape.shaped(3, 2),
                GridShape.toNineGrid(
                        3,
                        2,
                        List.of(
                                SlotSpec.Exact.of(iron),
                                SlotSpec.Exact.of(iron),
                                SlotSpec.Exact.of(iron),
                                SlotSpec.Exact.of(stick),
                                SlotSpec.Exact.of(stick),
                                SlotSpec.Exact.of(stick)),
                        SlotSpec.EMPTY),
                sword,
                List.of(sword),
                TransferPolicy.DISPLAY_ONLY,
                false,
                true,
                null,
                null);
        assertEquals(3, UnifiedCraftingJeiExtension.displayGridIndex(shaped3x2, 0));
        assertEquals(5, UnifiedCraftingJeiExtension.displayGridIndex(shaped3x2, 2));
        assertEquals(6, UnifiedCraftingJeiExtension.displayGridIndex(shaped3x2, 3));
        assertEquals(8, UnifiedCraftingJeiExtension.displayGridIndex(shaped3x2, 5));
        assertEquals(-1, UnifiedCraftingJeiExtension.displayGridIndex(shaped3x2, 6));

        // Exhaustive check of craftingGridIndex against JEI's CraftingGridHelper geometry.
        assertEquals(4, UnifiedCraftingJeiExtension.craftingGridIndex(0, 1, 1));
        assertEquals(1, UnifiedCraftingJeiExtension.craftingGridIndex(0, 1, 2));
        assertEquals(4, UnifiedCraftingJeiExtension.craftingGridIndex(1, 1, 2));
        assertEquals(1, UnifiedCraftingJeiExtension.craftingGridIndex(0, 1, 3));
        assertEquals(7, UnifiedCraftingJeiExtension.craftingGridIndex(2, 1, 3));
        assertEquals(3, UnifiedCraftingJeiExtension.craftingGridIndex(0, 2, 1));
        assertEquals(4, UnifiedCraftingJeiExtension.craftingGridIndex(1, 2, 1));
        assertEquals(0, UnifiedCraftingJeiExtension.craftingGridIndex(0, 2, 2));
        assertEquals(4, UnifiedCraftingJeiExtension.craftingGridIndex(3, 2, 2));
        assertEquals(3, UnifiedCraftingJeiExtension.craftingGridIndex(0, 3, 1));
        assertEquals(5, UnifiedCraftingJeiExtension.craftingGridIndex(2, 3, 1));
        assertEquals(0, UnifiedCraftingJeiExtension.craftingGridIndex(0, 2, 3));
        assertEquals(4, UnifiedCraftingJeiExtension.craftingGridIndex(3, 2, 3));
        assertEquals(7, UnifiedCraftingJeiExtension.craftingGridIndex(5, 2, 3));
        assertEquals(0, UnifiedCraftingJeiExtension.craftingGridIndex(0, 3, 3));
        assertEquals(8, UnifiedCraftingJeiExtension.craftingGridIndex(8, 3, 3));
    }

    @Test
    void machineSlotShowsAnAlreadyPresentPreferredStackOnlyOnce() {
        var preferred = new ItemStack(Items.IRON_INGOT, 2);
        var alias = new ItemStack(Items.GOLD_INGOT, 2);
        var recipe = new Recipe(new ItemStack[] {alias}, null, null, null, null, 20, 16, 0)
                .withViewerInputAlternatives(0, List.of(alias, preferred));
        var category = new RecipeMapCategory(mock(IGuiHelper.class), MachineRecipeMaps.Centrifuge, preferred);
        var builder = mock(IRecipeLayoutBuilder.class);
        var slot = mock(IRecipeSlotBuilder.class);
        when(builder.addSlot(RecipeIngredientRole.INPUT, 0, 0)).thenReturn(slot);
        try (var unification = mockStatic(MaterialUnification.class)) {
            unification.when(() -> MaterialUnification.canonical(any(ItemStack.class))).thenReturn(preferred);
            category.indexRecipes(() -> category.setRecipe(builder, recipe, mock(IFocusGroup.class)));
        }
        verify(slot).addItemStacks(argThat(items -> items.size() == 2
                && ItemStack.matches(items.get(0), preferred) && ItemStack.matches(items.get(1), alias)));
    }

    @Test
    void displayOverridesPreserveFullCandidatesAndTagListsAndMonotonicLayoutSteps() {
        var iron = new ItemStack(Items.IRON_INGOT);
        var gold = new ItemStack(Items.GOLD_INGOT);
        var hammerA = new ItemStack(Items.IRON_PICKAXE);
        var hammerB = new ItemStack(Items.GOLDEN_PICKAXE);
        var oakPlanks = new ItemStack(Items.OAK_PLANKS);
        var sprucePlanks = new ItemStack(Items.SPRUCE_PLANKS);
        var ironSword = new ItemStack(Items.IRON_SWORD);
        var goldSword = new ItemStack(Items.GOLDEN_SWORD);

        var cycle = new CycleSpec.CorrelatedFrames(List.of(
                new CycleSpec.CorrelatedFrames.Frame(List.of(iron), ironSword),
                new CycleSpec.CorrelatedFrames.Frame(List.of(gold), goldSword)));
        var spec = new CraftingDisplaySpec(
                Mc.gregtechId("test/mixed_candidates_tag_and_cycled"),
                "test",
                GridShape.shapeless(3),
                List.of(
                        new SlotSpec.Cycled(0, List.of(iron, gold), false),
                        new SlotSpec.Candidates(List.of(hammerA, hammerB, hammerA.copy()), true),
                        new SlotSpec.Tag(
                                net.minecraft.tags.ItemTags.PLANKS, List.of(oakPlanks, oakPlanks.copy(), sprucePlanks), false)),
                ironSword,
                List.of(ironSword, goldSword),
                TransferPolicy.DISPLAY_ONLY,
                false,
                true,
                cycle,
                null);

        var slots = new ArrayList<IRecipeSlotDrawable>(10);
        var captured = new ArrayList<List<ItemStack>>(10);
        for (int i = 0; i < 9; i++) {
            var sink = new ArrayList<ItemStack>();
            captured.add(sink);
            slots.add(mockSlot(RecipeIngredientRole.INPUT, sink));
        }
        var outputSink = new ArrayList<ItemStack>();
        captured.add(outputSink);
        slots.add(mockSlot(RecipeIngredientRole.OUTPUT, outputSink));

        int seed = spec.id().hashCode();
        long step0 = Math.floorMod(-Integer.toUnsignedLong(seed), 2L);
        UnifiedCraftingJeiExtension.applyDisplayOverrides(spec, slots, step0);

        // Correlated slot receives the single synchronized frame; uncorrelated Candidates and Tag
        // slots receive all candidates so JEI keeps native multi-option badges, tooltips, and Shift-pause.
        assertEquals(1, captured.get(0).size());
        assertEquals(Items.IRON_INGOT, captured.get(0).get(0).getItem());
        assertEquals(2, captured.get(1).size());
        assertEquals(Items.IRON_PICKAXE, captured.get(1).get(0).getItem());
        assertEquals(Items.GOLDEN_PICKAXE, captured.get(1).get(1).getItem());
        assertEquals(2, captured.get(3).size());
        assertEquals(Items.OAK_PLANKS, captured.get(3).get(0).getItem());
        assertEquals(Items.SPRUCE_PLANKS, captured.get(3).get(1).getItem());
        assertEquals(Items.IRON_SWORD, outputSink.get(0).getItem());

        // Empty slot list returns initialStep directly without caching.
        assertEquals(77L, UnifiedCraftingJeiExtension.nextLayoutStep(List.of(), 77L, 0L));

        // Monotonic step progression debounces rapid redraws (< 500ms) and advances +1 per ticker.
        long baseNanos = 1_000_000_000L;
        assertEquals(10L, UnifiedCraftingJeiExtension.nextLayoutStep(slots, 10L, baseNanos));
        assertEquals(10L, UnifiedCraftingJeiExtension.nextLayoutStep(slots, 99L, baseNanos + 100_000_000L));
        assertEquals(11L, UnifiedCraftingJeiExtension.nextLayoutStep(slots, 99L, baseNanos + 950_000_000L));
        // Even after a 5-second Shift pause, resuming advances cleanly by +1 instead of jumping.
        assertEquals(12L, UnifiedCraftingJeiExtension.nextLayoutStep(slots, 99L, baseNanos + 6_000_000_000L));
    }

    @Test
    void chargedFallbackUsesMatchesChargedIngredientsAndSkipsHiddenNativeRecipes() {
        var matchedId = Mc.gregtechId("test/uses_iron_sword");
        var hiddenId = Mc.gregtechId("test/hidden_uses_iron_sword");
        var unrelatedId = Mc.gregtechId("test/uses_stick_only");

        var sword = new ItemStack(Items.IRON_SWORD);
        var stick = new ItemStack(Items.STICK);
        var swordIngs = NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.IRON_SWORD), Ingredient.of(Items.STICK));
        var stickIngs = NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.STICK));

        var matched = new RecipeLookupCompat.CraftingEntry(
                matchedId,
                RecipeLookupCompat.shapeless(matchedId, "", CraftingBookCategory.MISC, stick, swordIngs));
        var hidden = new RecipeLookupCompat.CraftingEntry(
                hiddenId,
                RecipeLookupCompat.shapeless(hiddenId, "", CraftingBookCategory.MISC, stick, swordIngs));
        var unrelated = new RecipeLookupCompat.CraftingEntry(
                unrelatedId,
                RecipeLookupCompat.shapeless(unrelatedId, "", CraftingBookCategory.MISC, sword, stickIngs));

        var registry = new DynamicLookupRegistry();
        registry.registerFamily(new DynamicRecipeFamily() {
            @Override
            public String familyId() {
                return "test";
            }

            @Override
            public boolean hidesNativeRecipe(ResourceLocation id, @Nullable RecipeManager manager) {
                return hiddenId.equals(id);
            }

            @Override
            public List<CraftingDisplaySpec> staticEmiSpecs(@Nullable RecipeManager manager) {
                return List.of();
            }

            @Override
            public LookupResult lookup(FocusQuery query, @Nullable RecipeManager manager) {
                return LookupResult.EMPTY;
            }
        });

        var uses = UnifiedDynamicJeiPlugin.chargedFallbackUses(
                registry, sword, List.of(matched, hidden, unrelated), null);
        assertEquals(1, uses.size());
        assertEquals(matchedId, uses.get(0).id());
    }

    @Test
    @SuppressWarnings({"unchecked", "removal"})
    void playerCraftingTransferGuardBlocksDynamicSummaryAndPreservesValid2x2Transfers() {
        var helper = mock(IRecipeTransferHandlerHelper.class);
        var internalError = mock(IRecipeTransferError.class);
        var userError = mock(IRecipeTransferError.class);
        when(helper.createInternalError()).thenReturn(internalError);
        when(helper.createUserErrorWithTooltip(any(Component.class))).thenReturn(userError);
        when(helper.recipeTransferHasServerSupport()).thenReturn(true);
        when(helper.createRecipeSlotsView(any())).thenAnswer(inv -> {
            List<IRecipeSlotView> filtered = inv.getArgument(0);
            var view = mock(IRecipeSlotsView.class);
            when(view.getSlotViews()).thenReturn(filtered);
            when(view.getSlotViews(RecipeIngredientRole.INPUT)).thenReturn(filtered);
            return view;
        });

        var capturedFiltered = new AtomicReference<List<IRecipeSlotView>>();
        var delegateCalls = new AtomicInteger();
        IRecipeTransferHandler<InventoryMenu, Object> delegate = mock(IRecipeTransferHandler.class);
        when(delegate.getRecipeType()).thenReturn((mezz.jei.api.recipe.RecipeType) RecipeTypes.CRAFTING);
        when(delegate.transferRecipe(any(IRecipeTransferContext.class), eq(true))).thenAnswer(inv -> {
            IRecipeTransferContext<Object, InventoryMenu> ctx = inv.getArgument(0);
            capturedFiltered.set(ctx.getRecipeSlots().getSlotViews(RecipeIngredientRole.INPUT));
            ctx.completeRecipeTransfer(RecipeTransferResult.SUCCESS);
            delegateCalls.incrementAndGet();
            return null;
        });

        var guard = new UnifiedDynamicJeiPlugin.PlayerCraftingTransferGuard<>(helper, delegate);
        var summarySpec = new CraftingDisplaySpec(
                Mc.gregtechId("/tool_repair/bronze_pickaxe"),
                "tool_repair",
                GridShape.shapeless(2),
                List.of(
                        SlotSpec.Exact.of(new ItemStack(Items.IRON_PICKAXE)),
                        SlotSpec.Exact.of(new ItemStack(Items.IRON_PICKAXE))),
                new ItemStack(Items.IRON_PICKAXE),
                List.of(),
                TransferPolicy.DISPLAY_ONLY,
                false,
                true,
                null,
                null);
        var summaryRecipe = new DynamicSummaryJeiRecipe(summarySpec);

        // 1) DISPLAY_ONLY summary with empty real 9-slot view is rejected before reaching player grid delegate.
        var emptyNineSlots = nineInputSlotViews();
        var summaryCtx = mockContext(summaryRecipe, emptyNineSlots, new AtomicReference<>());
        assertEquals(internalError, guard.transferRecipe(summaryCtx, false));
        assertEquals(
                internalError,
                guard.transferRecipe(mock(InventoryMenu.class), summaryRecipe, emptyNineSlots, null, false, false));
        assertEquals(0, delegateCalls.get());

        // 2) Normal 2x2 recipe (only indexes 0, 1, 3, 4 populated) filters to 4 slots and preserves completion.
        var valid2x2Slots = nineInputSlotViews(0, 4);
        var completed = new AtomicReference<RecipeTransferResult>();
        var plain2x2 = RecipeLookupCompat.shapeless(
                Mc.gregtechId("test/valid_2x2"),
                "",
                CraftingBookCategory.MISC,
                new ItemStack(Items.STICK),
                NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.OAK_PLANKS), Ingredient.of(Items.OAK_PLANKS)));
        var validCtx = mockContext(plain2x2, valid2x2Slots, completed);
        assertEquals(null, guard.transferRecipe(validCtx, true));
        assertEquals(1, delegateCalls.get());
        assertEquals(4, capturedFiltered.get().size());
        assertFalse(capturedFiltered.get().get(0).isEmpty());
        assertTrue(capturedFiltered.get().get(1).isEmpty());
        assertTrue(capturedFiltered.get().get(2).isEmpty());
        assertFalse(capturedFiltered.get().get(3).isEmpty());
        assertEquals(RecipeTransferResult.SUCCESS, completed.get());

        // 3) 3x3 recipe with an ingredient outside {0, 1, 3, 4} (slot 2) fails with too-large user error.
        var tooLargeSlots = nineInputSlotViews(0, 2);
        var largeCtx = mockContext(plain2x2, tooLargeSlots, new AtomicReference<>());
        assertEquals(userError, guard.transferRecipe(largeCtx, false));
        assertEquals(1, delegateCalls.get());
    }

    private static IRecipeSlotsView nineInputSlotViews(int... populatedIndices) {
        var populated = new java.util.HashSet<Integer>();
        for (int idx : populatedIndices) populated.add(idx);
        var slots = new ArrayList<IRecipeSlotView>(9);
        for (int i = 0; i < 9; i++) {
            var slot = mock(IRecipeSlotView.class);
            when(slot.isEmpty()).thenReturn(!populated.contains(i));
            slots.add(slot);
        }
        var view = mock(IRecipeSlotsView.class);
        when(view.getSlotViews(RecipeIngredientRole.INPUT)).thenReturn(slots);
        when(view.getSlotViews()).thenReturn(slots);
        return view;
    }

    @SuppressWarnings("unchecked")
    private static IRecipeTransferContext<Object, InventoryMenu> mockContext(
            Object recipe, IRecipeSlotsView slotsView, AtomicReference<RecipeTransferResult> completed) {
        IRecipeTransferContext<Object, InventoryMenu> ctx = mock(IRecipeTransferContext.class);
        when(ctx.getRecipe()).thenReturn(recipe);
        when(ctx.getRecipeSlots()).thenReturn(slotsView);
        when(ctx.getRecipeType()).thenReturn((mezz.jei.api.recipe.RecipeType) RecipeTypes.CRAFTING);
        doAnswer(inv -> {
                    completed.set(inv.getArgument(0));
                    return null;
                })
                .when(ctx)
                .completeRecipeTransfer(any(RecipeTransferResult.class));
        return ctx;
    }

    private static IRecipeSlotDrawable mockSlot(RecipeIngredientRole role, List<ItemStack> sink) {
        var slot = mock(IRecipeSlotDrawable.class);
        when(slot.getRole()).thenReturn(role);
        doAnswer(inv -> {
                    sink.clear();
                    return null;
                })
                .when(slot)
                .clearDisplayOverrides();
        when(slot.createDisplayOverrides()).thenAnswer(inv -> {
            var consumer = mock(IIngredientConsumer.class);
            when(consumer.addItemStack(any(ItemStack.class))).thenAnswer(addInv -> {
                sink.add(addInv.getArgument(0));
                return consumer;
            });
            when(consumer.addItemStacks(any())).thenAnswer(addInv -> {
                List<ItemStack> stacks = addInv.getArgument(0);
                sink.addAll(stacks);
                return consumer;
            });
            return consumer;
        });
        return slot;
    }
}
