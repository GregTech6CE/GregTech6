package gregtech.compat.emi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockStatic;

import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.recipe.EmiPlayerInventory;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiStack;
import gregtech.api.addon.platform.AddonRecipes.InputChoices;
import gregtech.api.addon.recipe.MaterialUnitIngredient;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.StackData;
import gregtech.compat.dynamic.CycleSpec;
import gregtech.compat.dynamic.machine.MachineDisplaySpec;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeInputs;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

/** Requires the optional EMI runtime (-PemiRuntime=true), not just its compile-only API. */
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

    @Test
    void duplicateItemsCollapseWithoutLosingDataAmountsOrUnitSearchKeys() {
        WithEmi.checkItemCandidates();
    }

    @Test
    void synchronizedWidgetExposesTheLiveStackEvenForRepeatedFrames() {
        WithEmi.checkLiveStack();
    }

    @Test
    void unifiedMachinePageMatchesOrdinaryInputCandidatesAndSyncsVariableCatalysts() {
        WithEmi.checkUnifiedMachinePageCandidatesAndCatalysts();
    }

    @Test
    void unifiedMachinePageRetainsAllSingleFluidTagCandidatesAcrossVaryingAmounts() {
        WithEmi.checkVaryingSingleFluidTagCandidates();
    }

    // JUnit verifies the outer class before evaluating @EnabledIf, even without EMI installed.
    private static final class WithEmi {
        private static final MachineIngredientResolver RESOLVER =
                new MachineIngredientResolver(new EmiItemCandidates(), Map.of());

        static void checkItemCandidates() {
            var iron = new ItemStack(Items.IRON_INGOT);
            var marked = iron.copy();
            StackData.putString(marked, "sample", "marked");
            var first = EmiStack.of(iron);
            var single = EmiSlots.candidates(List.of(EmiStack.EMPTY, first, first.copy()), 3);
            assertInstanceOf(EmiStack.class, single);
            assertEquals(3, single.getAmount());
            assertEquals(1, first.getAmount());

            var tagged = EmiStack.of(marked);
            var pair = first.copy().setAmount(2);
            var multiple = EmiSlots.candidates(List.of(first, tagged, first.copy(), pair, tagged.copy()), 1);
            var stacks = assertInstanceOf(MachineEmiIngredient.class, multiple).getEmiStacks();
            assertEquals(3, stacks.size());
            assertSame(first, stacks.get(0));
            assertSame(tagged, stacks.get(1));
            assertSame(pair, stacks.get(2));
            assertInstanceOf(EmiStack.class, EmiSlots.of(multiple, 0, 0).getStack());

            var display = new Recipe(new ItemStack[] {iron.copyWithCount(4)}, null, null, null, null, 20, 16, 0)
                    .withViewerInputAlternatives(0, List.of(iron.copyWithCount(4), marked.copyWithCount(4)));
            var slot = RESOLVER.ingredient(MachineRecipeMaps.Mixer, display, 0);
            assertEquals(4, slot.getAmount());
            assertEquals(
                    List.of(4L, 4L),
                    slot.getEmiStacks().stream().map(EmiStack::getAmount).toList());
            display.withViewerInputAlternatives(0, List.of(iron, iron.copyWithCount(4)));
            var mixed = RESOLVER.ingredient(MachineRecipeMaps.Mixer, display, 0);
            assertEquals(
                    List.of(1L, 4L),
                    mixed.getEmiStacks().stream().map(EmiStack::getAmount).toList());

            var recipe = new Recipe(new ItemStack[] {iron}, null, null, null, null, 20, 16, 0)
                    .withMaterialInputDisplay(
                            0,
                            1,
                            List.of(iron.copy(), marked, marked.copy()),
                            MaterialUnitIngredient.Rounding.EXACT_RATIO);
            var unit = RESOLVER.ingredient(MachineRecipeMaps.Extruder, recipe, 0);
            assertInstanceOf(MaterialUnitEmiIngredient.class, unit);
            assertEquals(2, unit.getEmiStacks().size());
            assertTrue(ItemStack.matches(iron, unit.getEmiStacks().get(0).getItemStack()));
            assertTrue(ItemStack.matches(marked, unit.getEmiStacks().get(1).getItemStack()));
        }

        static void checkLiveStack() {
            var step = new AtomicLong();
            var iron = EmiStack.of(Items.IRON_INGOT);
            var repeat = iron.copy();
            var copper = EmiStack.of(Items.COPPER_INGOT);
            var slot = new SyncedCycleSlotWidget(
                    new CycleSpec.FixedCount(3), 0, List.of(iron, repeat, copper), true, 0, 0, step::get);
            for (var frame : List.of(iron, repeat, copper, iron)) {
                assertSame(frame, slot.getStack());
                step.incrementAndGet();
            }
        }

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

        static void checkUnifiedMachinePageCandidatesAndCatalysts() {
            var category = new EmiRecipeCategory(Mc.gregtechId("test_machine"), EmiStack.of(Items.CRAFTING_TABLE));

            // 1) Aggregated page must expose the same item-choice candidates as ordinary MachineEmiRecipe.
            var allowed = new LinkedHashSet<Item>();
            allowed.add(Items.IRON_INGOT);
            allowed.add(Items.GOLD_INGOT);
            var choiceRecipe = new Recipe(
                            new ItemStack[] {new ItemStack(Items.IRON_INGOT, 2)},
                            new ItemStack[] {new ItemStack(Items.IRON_BLOCK)},
                            null,
                            null,
                            null,
                            20,
                            16,
                            0)
                    .withItemChoices(0, new InputChoices<>(allowed, Set.of()));
            var ordinary = new MachineEmiRecipe(category, MachineRecipeMaps.Mixer, choiceRecipe, null, RESOLVER);
            var choiceSpec = new MachineDisplaySpec(
                    Mc.gregtechId("/test/choice_template"),
                    "test_machine",
                    MachineRecipeMaps.Mixer,
                    List.of(choiceRecipe));
            var aggregated = new UnifiedMachineEmiRecipe(category, choiceSpec, RESOLVER);

            assertEquals(1, ordinary.getInputs().size());
            assertEquals(1, aggregated.getInputs().size());
            var ordinaryStacks = ordinary.getInputs().get(0).getEmiStacks();
            var aggregatedStacks = aggregated.getInputs().get(0).getEmiStacks();
            assertEquals(2, ordinaryStacks.size());
            assertEquals(2, aggregatedStacks.size());
            assertEquals(
                    ordinaryStacks.stream().map(EmiStack::getKey).toList(),
                    aggregatedStacks.stream().map(EmiStack::getKey).toList());
            assertEquals(
                    ordinaryStacks.stream().map(EmiStack::getAmount).toList(),
                    aggregatedStacks.stream().map(EmiStack::getAmount).toList());

            // 2) Variable catalyst slots across variants must both index every frame's catalyst and
            // cycle strictly in lockstep with the paired output frame.
            var ironCatalystRecipe = new Recipe(
                            new ItemStack[] {new ItemStack(Items.IRON_INGOT)},
                            new ItemStack[] {new ItemStack(Items.IRON_BLOCK)},
                            null,
                            null,
                            null,
                            20,
                            16,
                            0)
                    .withCatalystInputs(0);
            var goldCatalystRecipe = new Recipe(
                            new ItemStack[] {new ItemStack(Items.GOLD_INGOT)},
                            new ItemStack[] {new ItemStack(Items.GOLD_BLOCK)},
                            null,
                            null,
                            null,
                            20,
                            16,
                            0)
                    .withCatalystInputs(0);
            var catalystSpec = new MachineDisplaySpec(
                    Mc.gregtechId("/test/variable_catalyst"),
                    "test_machine",
                    MachineRecipeMaps.Mixer,
                    List.of(ironCatalystRecipe, goldCatalystRecipe));
            var step = new AtomicLong(0L);
            var catalystPage = new UnifiedMachineEmiRecipe(category, catalystSpec, RESOLVER, step::get);

            assertTrue(catalystPage.getInputs().isEmpty());
            assertEquals(1, catalystPage.getCatalysts().size());
            assertEquals(
                    List.of(Items.IRON_INGOT, Items.GOLD_INGOT),
                    catalystPage.getCatalysts().get(0).getEmiStacks().stream()
                            .map(EmiStack::getKey)
                            .toList());
            assertEquals(
                    List.of(Items.IRON_BLOCK, Items.GOLD_BLOCK),
                    catalystPage.getOutputs().stream().map(EmiStack::getKey).toList());

            var catalystSlot =
                    assertInstanceOf(SyncedCycleSlotWidget.class, catalystPage.createItemInputSlot(0, 0, 0, 1f, 0f));
            var outputSlot = assertInstanceOf(
                    SyncedCycleSlotWidget.class, catalystPage.createItemOutputSlot(0, false, 0, 0, 1f, 0f));

            step.set(0L);
            assertEquals(
                    Items.IRON_INGOT,
                    catalystSlot.getStack().getEmiStacks().get(0).getKey());
            assertEquals(
                    Items.IRON_BLOCK,
                    outputSlot.getStack().getEmiStacks().get(0).getKey());

            step.set(1L);
            assertEquals(
                    Items.GOLD_INGOT,
                    catalystSlot.getStack().getEmiStacks().get(0).getKey());
            assertEquals(
                    Items.GOLD_BLOCK,
                    outputSlot.getStack().getEmiStacks().get(0).getKey());

            step.set(2L);
            assertEquals(
                    Items.IRON_INGOT,
                    catalystSlot.getStack().getEmiStacks().get(0).getKey());
            assertEquals(
                    Items.IRON_BLOCK,
                    outputSlot.getStack().getEmiStacks().get(0).getKey());
        }

        static void checkVaryingSingleFluidTagCandidates() {
            var category = new EmiRecipeCategory(Mc.gregtechId("test_machine"), EmiStack.of(Items.CRAFTING_TABLE));
            var fluidTag = TagKey.create(Registries.FLUID, Mc.gregtechId("test_varying_single_fluid_tag"));
            var previousTags = new HashMap<TagKey<Fluid>, List<Holder<Fluid>>>();
            BuiltInRegistries.FLUID.getTags().forEach(pair -> {
                var holders = new ArrayList<Holder<Fluid>>();
                pair.getSecond().forEach(holders::add);
                previousTags.put(pair.getFirst(), List.copyOf(holders));
            });

            var boundTags = new HashMap<>(previousTags);
            boundTags.put(
                    fluidTag,
                    List.of(
                            BuiltInRegistries.FLUID.wrapAsHolder(Fluids.WATER),
                            BuiltInRegistries.FLUID.wrapAsHolder(Fluids.LAVA)));
            BuiltInRegistries.FLUID.bindTags(boundTags);
            try {
                var resolver = new MachineIngredientResolver(new EmiItemCandidates(), Map.of());
                var r20 = new Recipe(
                                new ItemStack[] {new ItemStack(Items.IRON_INGOT, 2)},
                                new ItemStack[] {new ItemStack(Items.IRON_BLOCK)},
                                null,
                                new FluidAmount[] {FluidAmount.of(Fluids.WATER, 20)},
                                null,
                                20,
                                16,
                                0)
                        .withFluidTagInput(0, fluidTag.location());
                var r30 = new Recipe(
                                new ItemStack[] {new ItemStack(Items.IRON_INGOT, 3)},
                                new ItemStack[] {new ItemStack(Items.GOLD_BLOCK)},
                                null,
                                new FluidAmount[] {FluidAmount.of(Fluids.WATER, 30)},
                                null,
                                20,
                                16,
                                0)
                        .withFluidTagInput(0, fluidTag.location());

                assertFalse(r20.hasFluidAlternatives(0));
                assertEquals(fluidTag, r20.fluidTag(0));
                assertFalse(r30.hasFluidAlternatives(0));
                assertEquals(fluidTag, r30.fluidTag(0));

                var ordinary20 = new MachineEmiRecipe(category, MachineRecipeMaps.ArcWelder, r20, null, resolver);
                var ordinary30 = new MachineEmiRecipe(category, MachineRecipeMaps.ArcWelder, r30, null, resolver);
                var spec = new MachineDisplaySpec(
                        Mc.gregtechId("/test/varying_fluid_tag"),
                        "test_machine",
                        MachineRecipeMaps.ArcWelder,
                        List.of(r20, r30));
                var aggregated = new UnifiedMachineEmiRecipe(category, spec, resolver);

                assertEquals(2, ordinary20.getInputs().size());
                assertEquals(2, ordinary30.getInputs().size());
                assertEquals(2, aggregated.getInputs().size());

                var expectedUnion = new ArrayList<Map.Entry<Object, Long>>();
                for (var stack : ordinary20.getInputs().get(1).getEmiStacks()) {
                    expectedUnion.add(Map.entry(stack.getKey(), stack.getAmount()));
                }
                for (var stack : ordinary30.getInputs().get(1).getEmiStacks()) {
                    expectedUnion.add(Map.entry(stack.getKey(), stack.getAmount()));
                }
                var actualFluids = aggregated.getInputs().get(1).getEmiStacks().stream()
                        .map(stack -> Map.entry(stack.getKey(), stack.getAmount()))
                        .toList();
                assertEquals(
                        List.of(
                                Map.entry((Object) Fluids.WATER, 20L),
                                Map.entry((Object) Fluids.LAVA, 20L),
                                Map.entry((Object) Fluids.WATER, 30L),
                                Map.entry((Object) Fluids.LAVA, 30L)),
                        expectedUnion);
                assertEquals(expectedUnion, actualFluids);

                var expectedContainers = new LinkedHashSet<Object>();
                ordinary20.getCatalysts().stream()
                        .flatMap(ing -> ing.getEmiStacks().stream())
                        .map(EmiStack::getKey)
                        .forEach(expectedContainers::add);
                ordinary30.getCatalysts().stream()
                        .flatMap(ing -> ing.getEmiStacks().stream())
                        .map(EmiStack::getKey)
                        .forEach(expectedContainers::add);
                var actualContainers = new LinkedHashSet<Object>();
                aggregated.getCatalysts().stream()
                        .flatMap(ing -> ing.getEmiStacks().stream())
                        .map(EmiStack::getKey)
                        .forEach(actualContainers::add);
                assertTrue(expectedContainers.contains(Items.WATER_BUCKET));
                assertTrue(expectedContainers.contains(Items.LAVA_BUCKET));
                assertEquals(expectedContainers, actualContainers);
            } finally {
                if (previousTags.isEmpty()) {
                    BuiltInRegistries.FLUID.resetTags();
                } else {
                    BuiltInRegistries.FLUID.bindTags(previousTags);
                }
            }
        }
    }
}
