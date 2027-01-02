package gregtech.engine.recipe;

import gregtech.api.addon.platform.AddonFluidStack;
import gregtech.api.addon.platform.AddonRecipes;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.Materials;
import gregtech.content.recipe.RecipeInputGroups;
import gregtech.content.recipe.RecipeMapSpec;
import gregtech.content.registry.GTItems;
import gregtech.engine.fluid.FluidAmount;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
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
 * Bound-tag and mod-registry lookup contracts of {@link RecipeLookupTable} and {@link RecipeMap}.
 * Pure in-memory lookup, collision, guard, and unbound-tag cases live in {@code RecipeLookupTableTest}.
 */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class RecipeLookupTableTests {
    private static final String BATCH = "recipe_lookup_table";
    private static final ItemStack[] NO_ITEMS = new ItemStack[0];
    private static final FluidAmount[] NO_FLUIDS = new FluidAmount[0];

    private RecipeLookupTableTests() {}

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
            helper.assertTrue(birch.is(ItemTags.PLANKS), "birch planks must be bound to minecraft:planks");
            var planksOnly = row(new ItemStack[] {stack(Items.FEATHER, 1)}, NO_FLUIDS)
                    .withItemTagInput(0, ItemTags.PLANKS.location());
            var birchDirect = row(new ItemStack[] {stack(Items.FEATHER, 1)}, NO_FLUIDS)
                    .withItemChoices(0, new AddonRecipes.InputChoices<>(Set.of(Items.BIRCH_PLANKS), Set.of()));
            helper.assertFalse(
                    RecipeTagInputs.covers(planksOnly, birchDirect),
                    "a direct member must survive its removal from a bound tag on reload");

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
    public static void groupedCollisionsKeepMaterialAliases(GameTestHelper helper) {
        String name = "gt.test.lookup.grouped_aliases";
        var map = map(helper, name);
        try {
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
