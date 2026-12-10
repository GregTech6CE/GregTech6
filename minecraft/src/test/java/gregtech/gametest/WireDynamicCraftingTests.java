package gregtech.gametest;

import gregtech.content.data.CraftingBlueprintData;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.recipe.AutocraftingRecipes;
import gregtech.content.recipe.WireMergeCraftingRecipe;
import gregtech.content.recipe.WireSizeRules;
import gregtech.content.recipe.WireSplitCraftingRecipe;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeType;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** End-to-end GameTests for dynamic bare-wire merge/split recipes and single-tag crafting ingredients. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class WireDynamicCraftingTests {
    private static final String BATCH = "wire_dynamic_crafting";

    private WireDynamicCraftingTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void dynamicWireRecipesReplaceStaticWireSizes(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();

        WireMergeCraftingRecipe merge = null;
        WireSplitCraftingRecipe split = null;
        int staticWireSizes = 0;

        for (var entry : manager.getAllRecipesFor(RecipeType.CRAFTING)) {
//? if >=1.21.1 {
            /*ResourceLocation id = entry.id();
            CraftingRecipe recipe = entry.value();
*///?} else {
            ResourceLocation id = entry.getId();
            CraftingRecipe recipe = entry;
//?}
            if ("gt6ce".equals(id.getNamespace()) && id.getPath().startsWith("wire_sizes/")) {
                staticWireSizes++;
            }
            if (recipe instanceof WireMergeCraftingRecipe m) merge = m;
            if (recipe instanceof WireSplitCraftingRecipe s) split = s;
        }

        helper.assertTrue(staticWireSizes == 0, "no static gt6ce:wire_sizes/* recipes remain (found " + staticWireSizes + ")");
        helper.assertTrue(merge != null, "gt6ce:wires/merge dynamic recipe is loaded");
        helper.assertTrue(split != null, "gt6ce:wires/split dynamic recipe is loaded");
        helper.assertFalse(merge.isAutocraftableByGT(), "wire merge remains non-autocraftable by GT autocrafter");
        helper.assertFalse(split.isAutocraftableByGT(), "wire split remains non-autocraftable by GT autocrafter");

        // Arbitrary same-family bare wire merges <= 16x succeed in both 3x3 and 2x2 grids.
        assertCraft(helper, grid(3, 3, stack("wire_01_copper"), stack("wire_02_copper")), "wire_03_copper", 1);
        assertCraft(
                helper,
                grid(3, 3, stack("wire_01_copper"), stack("wire_02_copper"), stack("wire_02_copper"), stack("wire_03_copper")),
                "wire_08_copper",
                1);
        assertCraft(helper, grid(2, 2, stack("wire_01_copper"), stack("wire_15_copper")), "wire_16_copper", 1);
        assertCraft(
                helper,
                grid(
                        3,
                        3,
                        stack("wire_01_tin"),
                        stack("wire_01_tin"),
                        stack("wire_01_tin"),
                        stack("wire_01_tin"),
                        stack("wire_01_tin"),
                        stack("wire_01_tin"),
                        stack("wire_01_tin"),
                        stack("wire_01_tin"),
                        stack("wire_01_tin")),
                "wire_09_tin",
                1);

        // Over 16x, >9 slots, mixed families, insulated cables, or mixed non-wire items do not merge.
        assertNoCraft(helper, grid(3, 3, stack("wire_08_copper"), stack("wire_09_copper")), "sum > 16x");
        helper.assertTrue(
                WireSizeRules.matchMerge(Collections.nCopies(10, stack("wire_01_copper"))).isEmpty(),
                "10 slots exceed 9-slot wire merge limit");
        assertNoCraft(helper, grid(3, 3, stack("wire_01_copper"), stack("wire_01_tin")), "mixed wire families");
        assertNoCraft(helper, grid(3, 3, stack("cable_01_copper"), stack("cable_01_copper")), "insulated cables");
        assertNoCraft(helper, grid(3, 3, stack("wire_01_copper"), new ItemStack(Items.STICK)), "wire plus non-wire");

        // Any >1x bare wire splits to exact count of 1x bare wire regardless of grid slot position.
        for (int size : new int[] {2, 3, 8, 12, 16}) {
            String wireId = String.format("wire_%02d_aluminium", size);
            for (int slot : new int[] {0, 4, 8}) {
                var splitGrid = gridAtSlot(3, 3, slot, stack(wireId));
                assertCraft(helper, splitGrid, "wire_01_aluminium", size);
            }
        }
        assertNoCraft(helper, grid(3, 3, stack("wire_01_aluminium")), "1x wire cannot split");
        assertNoCraft(helper, grid(3, 3, stack("cable_04_copper")), "insulated cable cannot split");

        // Machine automation recipes (Loom / Unboxinator) stay registered.
        helper.assertFalse(MachineRecipeMaps.Loom.recipeRows.isEmpty(), "Loom recipes remain registered");
        helper.assertFalse(MachineRecipeMaps.Unboxinator.recipeRows.isEmpty(), "Unboxinator recipes remain registered");

        // End-to-end GT autocrafter lookup rejects both wire merge and wire split blueprints.
        ItemStack mergeBlueprint = blueprint(level, stack("wire_01_copper"), stack("wire_02_copper"));
        helper.assertTrue(
                AutocraftingRecipes.blueprint(level, null, mergeBlueprint).length == 9,
                "wire merge blueprint parses cleanly");
        helper.assertTrue(
                AutocraftingRecipes.find(
                                level,
                                null,
                                mergeBlueprint,
                                List.of(stack("wire_01_copper"), stack("wire_02_copper")),
                                List.of())
                        == null,
                "GT autocrafter rejects wire merge recipe");

        ItemStack splitBlueprint = blueprint(level, stack("wire_04_aluminium"));
        helper.assertTrue(
                AutocraftingRecipes.blueprint(level, null, splitBlueprint).length == 9,
                "wire split blueprint parses cleanly");
        helper.assertTrue(
                AutocraftingRecipes.find(level, null, splitBlueprint, List.of(stack("wire_04_aluminium")), List.of())
                        == null,
                "GT autocrafter rejects wire split recipe");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void formConversionAndHandRecipesEmitSingleTagWithoutDuplicateItems(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        int checked = 0;

        for (var entry : manager.getAllRecipesFor(RecipeType.CRAFTING)) {
//? if >=1.21.1 {
            /*ResourceLocation id = entry.id();
            CraftingRecipe recipe = entry.value();
*///?} else {
            ResourceLocation id = entry.getId();
            CraftingRecipe recipe = entry;
//?}
            if (!"gt6ce".equals(id.getNamespace())) continue;
            String path = id.getPath();
            if (!path.startsWith("form_conversion/")
                    && !path.startsWith("hand_material/")
                    && !path.startsWith("hand/axle/")) {
                continue;
            }
            for (Ingredient ingredient : recipe.getIngredients()) {
                if (ingredient.isEmpty()) continue;
                var seen = new HashSet<Item>();
                for (ItemStack candidate : ingredient.getItems()) {
                    if (candidate.isEmpty()) continue;
                    helper.assertTrue(
                            seen.add(candidate.getItem()),
                            "duplicate candidate " + BuiltInRegistries.ITEM.getKey(candidate.getItem()) + " in " + id);
                }
            }
            checked++;
        }
        helper.assertTrue(checked > 50, "checked form_conversion/hand_material/axle recipes (found " + checked + ")");
        helper.succeed();
    }

    private static void assertCraft(
            GameTestHelper helper, TransientCraftingContainer grid, String expectedPath, int expectedCount) {
        var level = helper.getLevel();
        var access = level.registryAccess();
        Item expected = item(expectedPath);
//? if >=1.21.1 {
        /*var matched = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid.asCraftInput(), level);
        helper.assertTrue(matched.isPresent(), "expected match for " + expectedPath + " x" + expectedCount);
        ItemStack result = matched.get().value().assemble(grid.asCraftInput(), access);
*///?} else {
        var matched = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level);
        helper.assertTrue(matched.isPresent(), "expected match for " + expectedPath + " x" + expectedCount);
        ItemStack result = matched.get().assemble(grid, access);
//?}
        helper.assertTrue(
                result.is(expected) && result.getCount() == expectedCount,
                "expected " + expectedPath + " x" + expectedCount + ", got " + result);
    }

    private static void assertNoCraft(GameTestHelper helper, TransientCraftingContainer grid, String label) {
        var level = helper.getLevel();
//? if >=1.21.1 {
        /*var matched = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid.asCraftInput(), level);
*///?} else {
        var matched = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level);
//?}
        helper.assertTrue(matched.isEmpty(), "expected no crafting match for: " + label);
    }

    private static Item item(String path) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", path));
    }

    private static ItemStack stack(String path) {
        return new ItemStack(item(path));
    }

    private static ItemStack blueprint(net.minecraft.world.level.Level level, ItemStack... items) {
        ItemStack stack = new ItemStack(item("blueprint"));
        ItemStack[] pattern = new ItemStack[9];
        Arrays.fill(pattern, ItemStack.EMPTY);
        System.arraycopy(items, 0, pattern, 0, Math.min(items.length, pattern.length));
        CraftingBlueprintData.writeItem(level, stack, pattern);
        return stack;
    }

    private static TransientCraftingContainer grid(int width, int height, ItemStack... items) {
        var container = newContainer(width, height);
        for (int i = 0; i < items.length; i++) container.setItem(i, items[i]);
        return container;
    }

    private static TransientCraftingContainer gridAtSlot(int width, int height, int slot, ItemStack stack) {
        var container = newContainer(width, height);
        container.setItem(slot, stack);
        return container;
    }

    private static TransientCraftingContainer newContainer(int width, int height) {
        var menu = new AbstractContainerMenu(null, 0) {
            @Override
            public boolean stillValid(Player player) {
                return true;
            }

            @Override
            public ItemStack quickMoveStack(Player player, int slot) {
                return ItemStack.EMPTY;
            }
        };
        return new TransientCraftingContainer(menu, width, height);
    }
}
