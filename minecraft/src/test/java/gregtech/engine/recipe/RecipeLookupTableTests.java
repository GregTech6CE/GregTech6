package gregtech.engine.recipe;

import gregtech.api.addon.platform.AddonFluidStack;
import gregtech.api.addon.platform.AddonRecipes;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.Materials;
import gregtech.content.recipe.RecipeInputGroups;
import gregtech.content.recipe.RecipeMapSpec;
import gregtech.content.registry.GTItems;
import gregtech.engine.fluid.FluidAmount;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackData;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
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
    private static final FluidAmount[] NO_FLUIDS = new FluidAmount[0];

    private RecipeLookupTableTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void exactAndFluidLookupUsesIndexAndTracksFlags(GameTestHelper helper) {
        String name = "gt.test.lookup.exact_fluid";
        var map = map(helper, name);
        try {
            var singleItem = row(new ItemStack[] {stack(Items.IRON_INGOT, 1)}, NO_FLUIDS);
            var pairItem = row(new ItemStack[] {stack(Items.COPPER_INGOT, 1), stack(Items.COAL, 1)}, NO_FLUIDS);
            var pureFluid = row(NO_ITEMS, new FluidAmount[] {fluid(Fluids.WATER, 100)});
            var presenceFluid = row(NO_ITEMS, new FluidAmount[] {fluid(Fluids.LAVA, 1)}).withPresenceFluidInputs(0);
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
            var waterTagRow = row(NO_ITEMS, new FluidAmount[] {fluid(Fluids.WATER, 50)})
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
    public static void privateInputsMatchAndConsumeOneIdentityPerSlot(GameTestHelper helper) {
        String name = "gt.test.lookup.private_inputs";
        var map = map(helper, name);
        try {
            var items = new AddonRecipes.InputChoices<>(Set.of(Items.FEATHER), Set.of(ItemTags.PLANKS));
            var fluids = RecipeInputGroups.privateFluids("MnWtr", "Water");
            var recipe = row(new ItemStack[] {stack(Items.FEATHER, 2)}, new FluidAmount[] {fluids.stack(100)})
                    .withItemChoices(0, items);
            fluids.apply(recipe, 0);
            helper.assertTrue(map.addRecipe(recipe) == recipe, "private inputs registered");

            var birch = stack(Items.BIRCH_PLANKS, 2);
            var water = fluid(Fluids.WATER, 100);
            helper.assertTrue(map.containsInput(birch) && map.admissionCandidates(birch).contains(recipe),
                    "the local union admits members of its public planks tag");
            helper.assertTrue(map.containsInput(water) && map.fluidInputCandidates(water).contains(recipe)
                            && map.recipesForFluid(water).contains(recipe) && map.minTankSize("minecraft:water") == 100,
                    "non-representative fluid has a candidate and a tank size");
            helper.assertTrue(map.findRecipe(List.of(birch), List.of(water), false, 9, 9) == recipe,
                    "two non-representative inputs reach the same indexed row");
            var line = AddonRecipes.map(name).find(
                    List.of(birch), List.of(AddonFluidStack.of(water.fluid(), water.amountInt())), false, 9, 9);
            helper.assertTrue(line != null && line.itemTags().isEmpty() && line.fluidTags().isEmpty()
                            && line.itemChoices().equals(recipe.itemChoices()) && line.fluidChoices().equals(recipe.fluidChoices()),
                    "addon lookup preserves private inputs without reporting synthetic tags");

            var splitItems = List.of(birch.copyWithCount(1), birch.copyWithCount(1));
            var splitTanks = List.of(fluid(Fluids.WATER, 50), fluid(Fluids.WATER, 50));
            var remaining = RecipeInputs.consume(recipe, splitItems, splitTanks, 1);
            helper.assertTrue(remaining != null && remaining.items().stream().allMatch(ItemStack::isEmpty)
                            && remaining.fluids().stream().allMatch(FluidAmount::isEmpty),
                    "the same identity may be consumed across stacks and tanks");
            helper.assertTrue(RecipeInputs.consume(recipe, List.of(birch.copyWithCount(1), stack(Items.FEATHER, 1)),
                            splitTanks, 1) == null, "two members cannot jointly supply one item slot");
            helper.assertTrue(RecipeInputs.consume(recipe, splitItems,
                            List.of(fluids.stack(50), fluid(Fluids.WATER, 50)), 1) == null,
                    "two fluids cannot jointly supply one tank demand");

            var covered = row(new ItemStack[] {birch}, new FluidAmount[] {water});
            helper.assertTrue(map.findCollision(covered) == null, "a concrete input can mix stack data and outlive tag changes");
            helper.assertTrue(map.findCollision(covered.withItemChoices(0, items)) == recipe,
                    "the same item domain and a non-representative fluid are fully covered");
            var wider = RecipeInputGroups.privateItems(List.of(birch, stack(Items.COAL, 2)));
            helper.assertTrue(map.findCollision(wider.apply(covered, 0)) == null,
                    "one overlapping member cannot reject an entire alternative set");
            helper.assertTrue(map.unlink(recipe) && !map.containsInput(birch) && !map.containsInput(water)
                            && map.minTankSize("minecraft:water") == 0,
                    "unlinking clears admission and tank sizing for every alternative");

            var placeholder = row(new ItemStack[] {stack(Items.FEATHER, 2)}, NO_FLUIDS)
                    .withItemChoices(0, new AddonRecipes.InputChoices<>(Set.of(Items.FLINT, Items.COAL), Set.of()));
            helper.assertTrue(map.addRecipe(placeholder) == placeholder, "row with a quantity-only placeholder registered");
            helper.assertFalse(map.removeRecipesByInput(stack(Items.FEATHER, 2)), "the placeholder cannot remove a row");
            helper.assertTrue(map.removeRecipesByInput(stack(Items.FLINT, 2)), "an actual member removes the row");
        } finally {
            RecipeMap.unregister(name);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void groupedCollisionsKeepStackDataVariants(GameTestHelper helper) {
        String name = "gt.test.lookup.grouped_data";
        var map = map(helper, name);
        try {
            var plainWater = row(NO_ITEMS, new FluidAmount[] {fluid(Fluids.WATER, 100)});
            var allWater = row(NO_ITEMS, new FluidAmount[] {fluid(Fluids.WATER, 100)})
                    .withFluidChoices(0, new AddonRecipes.InputChoices<>(Set.of(Fluids.WATER), Set.of()));
            helper.assertTrue(map.addRecipe(plainWater) == plainWater && map.addRecipe(allWater) == allWater,
                    "a concrete fluid must leave the other data variants available");
            var tag = new CompoundTag();
            tag.putString("FluidName", "minecraft:water");
            tag.putInt("Amount", 100);
            var data = new CompoundTag();
            data.putBoolean("marked", true);
            tag.put("Tag", data);
            var markedWater = NbtCompat.readFluid(tag, helper.getLevel().registryAccess());
            helper.assertTrue(map.findRecipe(List.of(), List.of(markedWater), false, 9, 9) == allWater,
                    "only the group accepts water with custom data");

            var plainItem = row(new ItemStack[] {stack(Items.FEATHER, 1)}, NO_FLUIDS);
            var allItems = row(new ItemStack[] {stack(Items.FEATHER, 1)}, NO_FLUIDS)
                    .withItemChoices(0, new AddonRecipes.InputChoices<>(Set.of(Items.FEATHER), Set.of()));
            helper.assertTrue(RecipeTagInputs.covers(plainItem, allItems), "a plain item accepts custom data");
            plainItem.exactItemInputs = true;
            allItems.exactItemInputs = true;
            helper.assertTrue(map.addRecipe(plainItem) == plainItem && map.addRecipe(allItems) == allItems,
                    "an exact item must leave the other data variants available");
            var markedItem = stack(Items.FEATHER, 1);
            StackData.putBoolean(markedItem, "marked", true);
            helper.assertTrue(map.findRecipe(List.of(markedItem), List.of(), false, 9, 9) == allItems,
                    "only the group accepts the marked item");
        } finally {
            RecipeMap.unregister(name);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void groupedCollisionsKeepMixedStacksAndMaterialAliases(GameTestHelper helper) {
        String name = "gt.test.lookup.grouped_coverage";
        var map = map(helper, name);
        try {
            var group = row(new ItemStack[] {stack(Items.FEATHER, 2)}, NO_FLUIDS)
                    .withItemChoices(0, new AddonRecipes.InputChoices<>(Set.of(Items.FEATHER, Items.COAL), Set.of()));
            var plain = row(new ItemStack[] {stack(Items.FEATHER, 2)}, NO_FLUIDS);
            var marked = stack(Items.FEATHER, 1);
            StackData.putBoolean(marked, "marked", true);
            var split = List.of(stack(Items.FEATHER, 1), marked);
            helper.assertTrue(RecipeInputs.consume(group, split, List.of(), 1) == null
                            && RecipeInputs.consume(plain, split, List.of(), 1) != null,
                    "only the concrete wildcard can consume both data variants together");
            helper.assertTrue(map.addRecipe(group) == group && map.findCollision(plain) == null
                            && map.addRecipe(plain) == plain
                            && map.findRecipe(split, List.of(), false, 2, 1) == plain,
                    "registration retains the only row that matches the split inventory");
            helper.assertTrue(RecipeTagInputs.covers(group, row(new ItemStack[] {marked.copyWithCount(2)}, NO_FLUIDS)),
                    "a data-specific requirement already guarantees homogeneous stacks");

            var steel = GTItems.getStack(MaterialPrefix.stick, Materials.Steel);
            var external = new ItemStack(BuiltInRegistries.ITEM.get(
                    ResourceLocation.fromNamespaceAndPath("gt6ce_tag_probe", "ext_steel_rod_c")));
            var rods = row(new ItemStack[] {steel}, NO_FLUIDS)
                    .withItemChoices(0, new AddonRecipes.InputChoices<>(Set.of(steel.getItem()), Set.of()));
            var material = row(new ItemStack[] {steel}, NO_FLUIDS);
            helper.assertTrue(!external.isEmpty() && !rods.matchesItemInput(0, external)
                            && material.matchesItemInput(0, external), "the common-tag rod is a material alias only");
            helper.assertTrue(map.addRecipes(List.of(rods, material)).equals(List.of(rods, material))
                            && map.findRecipe(List.of(external), List.of(), false, 1, 1) == material,
                    "bulk registration retains the only row that accepts the external material");
            material.withPriority(50);
            var exact = row(new ItemStack[] {external}, NO_FLUIDS);
            exact.exactItemInputs = true;
            helper.assertTrue(map.addRecipe(exact) == exact
                            && map.findRecipe(List.of(external), List.of(), false, 1, 1) == exact
                            && map.findStaticRecipe(List.of(external), List.of(), row -> row != exact) == material,
                    "a concrete rod wins before the higher priority alias unless the device rejects it");
        } finally {
            RecipeMap.unregister(name);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void groupedCollisionsMatchDistinctSlotsOnce(GameTestHelper helper) {
        var inputs = new ItemStack[12];
        Arrays.setAll(inputs, i -> stack(Items.COAL, 1));
        var candidate = row(inputs, NO_FLUIDS);
        var existing = new Recipe(inputs.clone(), NO_ITEMS, null, NO_FLUIDS, NO_FLUIDS, 20, 16, 0) {
            int comparisons;

            @Override public boolean matchesItemInput(int index, ItemStack available) {
                helper.assertTrue(++comparisons <= inputs.length * inputs.length, "each slot pair is tested once");
                return super.matchesItemInput(index, available);
            }
        };
        var group = new AddonRecipes.InputChoices<>(Set.of(Items.COAL, Items.FLINT), Set.of());
        for (int i = 0; i < inputs.length - 1; i++) existing.withItemChoices(i, group);
        existing.itemInputs[inputs.length - 1] = stack(Items.FEATHER, 1);
        helper.assertFalse(RecipeTagInputs.covers(existing, candidate), "the last slot still requires a feather");

        var narrow = row(new ItemStack[] {stack(Items.COAL, 1), stack(Items.COAL, 1)}, NO_FLUIDS)
                .withItemChoices(0, group);
        var pair = row(new ItemStack[] {stack(Items.COAL, 1), stack(Items.FLINT, 1)}, NO_FLUIDS);
        narrow.exactItemInputs = pair.exactItemInputs = true;
        helper.assertTrue(RecipeTagInputs.covers(narrow, pair), "the group can move to flint to free the coal slot");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void unboundTagsDoNotCollapsePrivateInputs(GameTestHelper helper) {
        var pending = ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "pending");
        var item = stack(Items.FEATHER, 1);
        var fluid = fluid(Fluids.WATER, 100);
        var itemRow = row(new ItemStack[] {item}, NO_FLUIDS);
        var fluidRow = row(NO_ITEMS, new FluidAmount[] {fluid});
        var itemGroup = row(new ItemStack[] {item}, NO_FLUIDS).withItemChoices(0,
                new AddonRecipes.InputChoices<>(Set.of(Items.FEATHER), Set.of(ItemTags.create(pending))));
        var fluidGroup = row(NO_ITEMS, new FluidAmount[] {fluid}).withFluidChoices(0,
                new AddonRecipes.InputChoices<>(Set.of(Fluids.WATER), Set.of(TagKey.create(Registries.FLUID, pending))));
        helper.assertFalse(RecipeTagInputs.covers(itemRow, itemGroup), "the unbound item tag can add members");
        helper.assertFalse(RecipeTagInputs.covers(fluidRow, fluidGroup), "the unbound fluid tag can add members");
        helper.assertTrue(RecipeTagInputs.covers(itemGroup, itemRow) && RecipeTagInputs.covers(fluidGroup, fluidRow),
                "direct members are available before tag binding");
        var planks = row(new ItemStack[] {item}, NO_FLUIDS).withItemTagInput(0, ItemTags.PLANKS.location());
        var birch = row(new ItemStack[] {item}, NO_FLUIDS).withItemChoices(0,
                new AddonRecipes.InputChoices<>(Set.of(Items.BIRCH_PLANKS), Set.of()));
        helper.assertFalse(RecipeTagInputs.covers(planks, birch),
                "a direct member must survive its removal from a tag on reload");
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

    private static Recipe row(ItemStack[] inputs, FluidAmount[] fluidInputs) {
        return new Recipe(inputs, new ItemStack[] {stack(Items.GOLD_INGOT, 1)}, null,
                fluidInputs, NO_FLUIDS, 20, 16, 0);
    }

    private static ItemStack stack(Item item, int count) {
        return new ItemStack(item, count);
    }

    private static FluidAmount fluid(Fluid fluid, int amount) {
        return FluidAmount.of(fluid, amount);
    }
}
