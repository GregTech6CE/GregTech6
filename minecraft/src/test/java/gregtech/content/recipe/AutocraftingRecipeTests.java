package gregtech.content.recipe;

import java.util.Arrays;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
//? if >=1.21.1 {
/*import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class AutocraftingRecipeTests {
    private AutocraftingRecipeTests() {}

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void prioritySurvivesOtherBlueprintsAndRecipeReplacement(GameTestHelper helper) {
        var manager = isolatedManager(helper);
        var firstId = id("overlapping_first");
        var secondId = id("overlapping_second");
        var first = overlappingRecipe(firstId, Items.HEART_OF_THE_SEA, Items.REDSTONE);
        var second = overlappingRecipe(secondId, Items.ECHO_SHARD, Items.DIAMOND);
//? if >=1.21.1 {
        /*var firstEntry = new RecipeHolder<>(firstId, first);
        var secondEntry = new RecipeHolder<>(secondId, second);
        manager.replaceRecipes(List.of(firstEntry, secondEntry));
        var preferred = manager.getAllRecipesFor(RecipeType.CRAFTING).get(0).value();
*///?} else {
        var firstEntry = first;
        var secondEntry = second;
        manager.replaceRecipes(List.of(firstEntry, secondEntry));
        var preferred = manager.getAllRecipesFor(RecipeType.CRAFTING).get(0);
//?}
        var expected = preferred == first ? Items.REDSTONE : Items.DIAMOND;
        var unique = preferred == first ? Items.ECHO_SHARD : Items.HEART_OF_THE_SEA;
        var other = preferred == first ? Items.DIAMOND : Items.REDSTONE;
        helper.assertTrue(outputIs(helper, manager, unique, other), "unique blueprint should select the lower priority recipe");
        helper.assertTrue(outputIs(helper, manager, Items.NETHER_STAR, expected),
                "overlapping match should retain the recipe manager's priority");
        manager.replaceRecipes(List.of(preferred == first ? secondEntry : firstEntry));
        helper.assertTrue(outputIs(helper, manager, Items.NETHER_STAR, other),
                "replacing recipes on the same manager should invalidate its old priority and candidates");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "crafting_issue_smoke", timeoutTicks = 600)
    public static void retainedToolDoesNotAlsoBecomeAnOutput(GameTestHelper helper) {
        var manager = isolatedManager(helper);
        var id = id("returned_infinite_tip");
        var tip = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "robot_arm_saw_tip"));
        var ingredients = NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.PAPER), Ingredient.of(tip));
        var recipe = new GTShapelessCraftingRecipe(id, "", CraftingBookCategory.MISC, new ItemStack(Items.DIAMOND), ingredients) {
            @Override
            protected NonNullList<ItemStack> onGetRemainingItems(CraftingGridView input) {
                var remains = super.onGetRemainingItems(input);
                for (int slot = 0; slot < input.size(); slot++) {
                    var stack = input.getItem(slot);
                    if (stack.is(tip)) remains.set(slot, stack.copyWithCount(1));
                }
                return remains;
            }
        };
//? if >=1.21.1 {
        /*manager.replaceRecipes(List.of(new RecipeHolder<>(id, recipe)));
*///?} else {
        manager.replaceRecipes(List.of(recipe));
//?}
        var plan = AutocraftingRecipes.plan(helper.getLevel(), manager, blueprint(Items.PAPER, tip));
        helper.assertTrue(plan != null && plan.itemOutputs.length == 1 && plan.itemOutputs[0].is(Items.DIAMOND),
                "the retained tip should not be produced as a second output");
        helper.assertTrue(plan.itemInputs[1].is(tip) && plan.isCatalystInput(1), "the tip should remain a required catalyst");
        helper.succeed();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("gt6ce", "test/autocrafting/" + path);
    }

    private static RecipeManager isolatedManager(GameTestHelper helper) {
//? if >=1.21.1 {
        /*return new RecipeManager(helper.getLevel().registryAccess());
*///?} else {
        return new RecipeManager();
//?}
    }

    private static CraftingRecipe overlappingRecipe(ResourceLocation id, Item unique, Item output) {
        var ingredients = NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.NETHER_STAR, unique));
        return new GTShapelessCraftingRecipe(id, "", CraftingBookCategory.MISC, new ItemStack(output), ingredients) {};
    }

    private static boolean outputIs(GameTestHelper helper, RecipeManager manager, Item input, Item output) {
        var plan = AutocraftingRecipes.plan(helper.getLevel(), manager, blueprint(input));
        return plan != null && plan.itemOutputs.length == 1 && plan.itemOutputs[0].is(output);
    }

    private static ItemStack[] blueprint(Item... inputs) {
        var pattern = new ItemStack[AutocraftingRules.CELLS];
        Arrays.fill(pattern, ItemStack.EMPTY);
        for (int slot = 0; slot < inputs.length; slot++) pattern[slot] = new ItemStack(inputs[slot]);
        return pattern;
    }
}
