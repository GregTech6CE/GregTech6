package gregtech.engine.recipe;

import gregtech.content.recipe.RecipeMapSpec;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/**
 * Lookup index and admission contracts of {@link RecipeLookupTable} and {@link RecipeMap}.
 * Each test uses an isolated scratch map and unregisters it on exit.
 */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class RecipeLookupTableTests {
    private static final String BATCH = "recipe_lookup_table";
    private static final ItemStack[] NO_ITEMS = new ItemStack[0];
    private static final FluidStack[] NO_FLUIDS = new FluidStack[0];

    private RecipeLookupTableTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void exactAndFluidLookupUsesIndexAndTracksFlags(GameTestHelper helper) {
        String name = "gt.test.lookup.exact_fluid";
        var map = map(helper, name);
        try {
            var singleItem = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)}, NO_FLUIDS);
            var pairItem = row(new ItemStack[] {stack(Items.COPPER_INGOT, 1), stack(Items.COAL, 1)}, NO_FLUIDS);
            var pureFluid = row(NO_ITEMS, new FluidStack[] {fluid(Fluids.WATER, 100)});
            var presenceFluid = row(NO_ITEMS, new FluidStack[] {fluid(Fluids.LAVA, 1)}).withPresenceFluidInputs(0);
            var emptyOutput = row(new ItemStack[] {stack(Items.DIAMOND, 1)}, NO_FLUIDS);
            emptyOutput.needsEmptyOutput = true;

            helper.assertTrue(map.addRecipe(singleItem) == singleItem, "single-item row registered");
            helper.assertTrue(map.addRecipe(pairItem) == pairItem, "pair-item row registered");
            helper.assertTrue(map.addRecipe(pureFluid) == pureFluid, "pure-fluid row registered");
            helper.assertTrue(map.addRecipe(presenceFluid) == presenceFluid, "presence-fluid row registered");
            helper.assertTrue(map.addRecipe(emptyOutput) == emptyOutput, "empty-output row registered");

            helper.assertTrue(map.hasLiveItemPredicates(), "unbuilt map reports conservative live-predicate flag");
            helper.assertTrue(map.hasEmptyOutputRows(), "unbuilt map reports conservative empty-output flag");

            var waterCandidates = map.fluidInputCandidates(fluid(Fluids.WATER, 100));
            helper.assertTrue(
                    waterCandidates != null && waterCandidates.contains(pureFluid) && waterCandidates.size() == 1,
                    "fluidInputCandidates lazily builds the index and finds pure-fluid rows: " + waterCandidates);
            var lavaCandidates = map.fluidInputCandidates(fluid(Fluids.LAVA, 100));
            helper.assertTrue(
                    lavaCandidates != null && lavaCandidates.contains(presenceFluid) && lavaCandidates.size() == 1,
                    "fluidInputCandidates includes presence-only fluid rows: " + lavaCandidates);

            helper.assertFalse(map.hasLiveItemPredicates(), "built map with no guards/predicates reports false");
            helper.assertTrue(map.hasEmptyOutputRows(), "built map with needsEmptyOutput row reports true");

            helper.assertTrue(
                    map.findRecipe(List.of(stack(Items.IRON_INGOT, 1)), List.of(), false, 9, 9) == singleItem,
                    "single-item row matches");
            helper.assertTrue(
                    map.findRecipe(List.of(stack(Items.COAL, 1), stack(Items.COPPER_INGOT, 1)), List.of(), false, 9, 9)
                            == pairItem,
                    "multi-input row matches regardless of slot order");
            helper.assertTrue(
                    map.findRecipe(List.of(), List.of(fluid(Fluids.WATER, 100)), false, 9, 9) == pureFluid,
                    "pure-fluid row matches");
            helper.assertTrue(
                    map.findRecipe(List.of(stack(Items.STICK, 1)), List.of(), false, 9, 9) == null,
                    "unrelated input returns null");

            helper.assertTrue(map.unlink(emptyOutput), "empty-output row unlinked");
            helper.assertTrue(map.hasEmptyOutputRows(), "invalidation resets flag conservatively until next build");
            helper.assertTrue(
                    map.findRecipe(List.of(stack(Items.IRON_INGOT, 1)), List.of(), false, 9, 9) == singleItem,
                    "lookup rebuilds index after unlink");
            helper.assertFalse(map.hasEmptyOutputRows(), "rebuilt map clears empty-output flag after removal");
        } finally {
            RecipeMap.unregister(name);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void taggedAdmissionAndLookupWorkImmediatelyWithoutPrebuild(GameTestHelper helper) {
        String name = "gt.test.lookup.tagged_admission";
        var map = map(helper, name);
        try {
            var planksRow = row(new ItemStack[] {stack(Items.OAK_PLANKS, 1)}, NO_FLUIDS)
                    .withItemTagInput(0, ResourceLocation.withDefaultNamespace("planks"));
            var waterTagRow = row(NO_ITEMS, new FluidStack[] {fluid(Fluids.WATER, 50)})
                    .withFluidTagInput(0, ResourceLocation.withDefaultNamespace("water"));

            helper.assertTrue(map.addRecipe(planksRow) == planksRow, "tagged item row registered");
            helper.assertTrue(map.addRecipe(waterTagRow) == waterTagRow, "tagged fluid row registered");

            // Verify second-stage indexed admission works immediately after addRecipe (no prebuildLookupIndexes).
            helper.assertTrue(
                    map.containsInput(stack(Items.BIRCH_PLANKS, 1)),
                    "containsInput admits non-representative tag member without prebuild");
            helper.assertTrue(
                    map.containsInput(stack(Items.OAK_PLANKS, 1)),
                    "containsInput admits representative tag member");
            helper.assertFalse(
                    map.containsInput(stack(Items.STONE, 1)),
                    "containsInput rejects item outside the tag");

            var candidates = map.admissionCandidates(stack(Items.BIRCH_PLANKS, 1));
            helper.assertTrue(
                    candidates != null && candidates.contains(planksRow),
                    "admissionCandidates returns non-null narrowed rows for tag member");

            helper.assertTrue(
                    map.findRecipe(List.of(stack(Items.BIRCH_PLANKS, 1)), List.of(), false, 9, 9) == planksRow,
                    "tagged exact lookup matches non-representative tag member");
            var fluidCandidates = map.fluidInputCandidates(fluid(Fluids.WATER, 50));
            helper.assertTrue(
                    fluidCandidates != null && fluidCandidates.contains(waterTagRow),
                    "fluidInputCandidates indexes tagged fluid members");

            helper.assertTrue(map.unlink(planksRow), "tagged item row unlinked");
            helper.assertFalse(
                    map.containsInput(stack(Items.BIRCH_PLANKS, 1)),
                    "unlinking a tagged row immediately revokes admission");
            helper.assertTrue(
                    map.findRecipe(List.of(stack(Items.BIRCH_PLANKS, 1)), List.of(), false, 9, 9) == null,
                    "unlinking a tagged row immediately revokes lookup");
        } finally {
            RecipeMap.unregister(name);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void containsInputEnforcesGuardsPredicatesFlagsAndDynamicAdmission(GameTestHelper helper) {
        String name = "gt.test.lookup.admission_contract";
        var map = map(helper, name);
        try {
            var guarded = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)}, NO_FLUIDS)
                    .withItemInputGuard(0, offered -> offered.getCount() >= 2);
            var predicated = row(new ItemStack[] {stack(Items.GOLD_INGOT, 1)}, NO_FLUIDS)
                    .withSameItemInputPredicate(0, offered -> offered.getCount() == 3);
            var disabled = row(new ItemStack[] {stack(Items.COPPER_INGOT, 1)}, NO_FLUIDS);
            disabled.enabled = false;
            var display = row(new ItemStack[] {stack(Items.BRICK, 1)}, NO_FLUIDS);

            helper.assertTrue(map.addRecipe(guarded) == guarded, "guarded row registered");
            helper.assertTrue(map.addRecipe(predicated) == predicated, "predicate row registered");
            helper.assertTrue(map.addRecipe(disabled) == disabled, "disabled row registered");
            helper.assertTrue(map.addRecipe(display, RecipeMap.Registration.DISPLAY) == display, "display row registered");

            helper.assertFalse(map.containsInput((ItemStack) null), "null stack is rejected");
            helper.assertFalse(map.containsInput(ItemStack.EMPTY), "empty stack is rejected");
            helper.assertFalse(map.containsInput(stack(Items.IRON_INGOT, 1)), "guard rejects count 1");
            helper.assertTrue(map.containsInput(stack(Items.IRON_INGOT, 2)), "guard admits count 2");
            helper.assertFalse(map.containsInput(stack(Items.GOLD_INGOT, 1)), "same-item predicate rejects count 1");
            helper.assertTrue(map.containsInput(stack(Items.GOLD_INGOT, 3)), "same-item predicate admits count 3");
            helper.assertFalse(map.containsInput(stack(Items.COPPER_INGOT, 1)), "disabled row is rejected");
            helper.assertFalse(map.containsInput(stack(Items.BRICK, 1)), "fake/display row is rejected");
            helper.assertTrue(map.hasLiveItemPredicates(), "built index preserves live-predicate flag");

            map.dynamicInputAdmission(offered -> offered.is(Items.DIAMOND));
            helper.assertTrue(map.containsInput(stack(Items.DIAMOND, 1)), "dynamic admission predicate admits match");
            helper.assertFalse(map.containsInput(stack(Items.EMERALD, 1)), "dynamic admission predicate rejects non-match");

            map.invalidateLookup();
            helper.assertTrue(
                    map.admissionCandidates(stack(Items.IRON_INGOT, 2)).contains(guarded),
                    "admissionCandidates rebuilds lazily after invalidateLookup");
        } finally {
            RecipeMap.unregister(name);
        }
        helper.succeed();
    }

    private static RecipeMap map(GameTestHelper helper, String name) {
        helper.assertTrue(RecipeMap.RECIPE_MAPS.get(name) == null, "scratch map name is free: " + name);
        return new RecipeMap(RecipeMapSpec.builder(name, "Test", "textures/gui/test")
                .items(9, 9, 0)
                .fluids(9, 9, 0)
                .build());
    }

    private static Recipe row(ItemStack[] inputs, FluidStack[] fluidInputs) {
        return new Recipe(inputs, new ItemStack[] {stack(Items.GOLD_INGOT, 1)}, null,
                fluidInputs, NO_FLUIDS, 20, 16, 0);
    }

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count);
    }

    private static FluidStack fluid(Fluid fluid, int amount) {
        return new FluidStack(fluid, amount);
    }
}
