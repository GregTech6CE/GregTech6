package gregtech.compat.jei;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import gregtech.bridge.platform.Mc;
import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.CycleSpec;
import gregtech.compat.common.dynamic.DynamicLookupRegistry;
import gregtech.compat.common.dynamic.DynamicRecipeFamily;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.compat.common.dynamic.GridShape;
import gregtech.compat.common.dynamic.SlotSpec;
import gregtech.compat.common.dynamic.TransferPolicy;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IIngredientConsumer;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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

        var fillOnlySpec = new CraftingDisplaySpec(
                Mc.gregtechId("test/fill_only_shapeless"),
                "test",
                GridShape.shapeless(2),
                List.of(SlotSpec.Exact.of(iron), SlotSpec.Exact.of(stick)),
                copper,
                List.of(copper),
                TransferPolicy.FILL_ONLY_NO_BOM,
                false,
                true,
                null,
                null);

        var cycle = new CycleSpec.CorrelatedFrames(
                CycleSpec.Mode.SEQUENTIAL,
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

        registry.registerFamily(new DynamicRecipeFamily() {
            @Override
            public String familyId() {
                return "test";
            }

            @Override
            public Tier tier() {
                return Tier.TIER_2_FOCUS_EXACT;
            }

            @Override
            public List<CraftingDisplaySpec> staticEmiSpecs(@Nullable RecipeManager manager) {
                return List.of();
            }

            @Override
            public LookupResult lookup(FocusQuery query, @Nullable RecipeManager manager) {
                if (query.isOutput() && query.isItem() && query.item().is(Items.IRON_SWORD)) {
                    return LookupResult.exact(List.of(shapedSpec, fillOnlySpec, summarySpec, shapedSpec));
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

        assertTrue(lookup.isHandledOutput(swordFocus));
        var entries = lookup.getRecipesForOutput(swordFocus);
        assertEquals(3, entries.size());
        assertInstanceOf(ShapedRecipe.class, entries.get(0).recipe());
        assertInstanceOf(ShapelessRecipe.class, entries.get(1).recipe());
        var summary = assertInstanceOf(DynamicSummaryJeiRecipe.class, entries.get(2).recipe());
        assertEquals(summarySpec.id(), summary.specId());
        assertFalse(summary.onMatches(null, null));
        assertTrue(summary.onAssemble(null, null).isEmpty());
        assertTrue(summary.canCraftInDimensions(2, 2));
        assertFalse(summary.canCraftInDimensions(1, 1));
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
                CycleSpec.Mode.SEQUENTIAL,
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

        UnifiedCraftingJeiExtension.applyDisplayOverrides(spec, slots, 0L);
        assertEquals(Items.IRON_INGOT, capturedOverrides.get(0).get(0).getItem());
        assertEquals(Items.REDSTONE, capturedOverrides.get(1).get(0).getItem());
        for (int i = 2; i < 9; i++) {
            assertTrue(capturedOverrides.get(i).isEmpty(), "Unused slot " + i + " must remain empty");
        }
        assertEquals(Items.IRON_SWORD, outputCaptured.get(0).getItem());

        UnifiedCraftingJeiExtension.applyDisplayOverrides(spec, slots, 1L);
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
            return consumer;
        });
        return slot;
    }
}
