package gregtech.content.recipe;

import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.Materials;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.bridge.platform.Mc;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapelessRecipe;
//? if >=1.21.1 {
/*import net.minecraft.world.item.crafting.CraftingInput;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class CraftingAlternativeTests {
    private CraftingAlternativeTests() {}

    private static ShapelessRecipe nuggets(Item... items) {
        var inputs = NonNullList.withSize(1, Ingredient.of(items));
        var output = new ItemStack(Items.IRON_NUGGET, 9);
//? if >=1.21.1 {
        /*return new ShapelessRecipe("", CraftingBookCategory.MISC, output, inputs);
*///?} else {
        return new ShapelessRecipe(Mc.id("example", "nuggets"), "", CraftingBookCategory.MISC, output, inputs);
//?}
    }

    @GameTest(template = "test_empty", batch = "material_tag_convergence")
    public static void conversionReplacementChecksEveryCandidate(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        var iron = Items.IRON_INGOT;
        var dust = GTItems.getStack(MaterialPrefix.dust, Materials.Iron).getItem();
        helper.assertTrue(CraftingMaterialForms.replaces(nuggets(iron), access), "plain iron unpacking is replaced");
        for (var other : List.of(dust, Items.COPPER_INGOT, Items.STICK)) {
            for (var mixed : List.of(nuggets(iron, other), nuggets(other, iron))) {
                helper.assertTrue(matches(helper, mixed, new ItemStack(other)), "the extra input crafts the native row");
                helper.assertFalse(CraftingMaterialForms.replaces(mixed, access), "mixed unpacking must survive " + other);
            }
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_tag_convergence")
    public static void clayConversionShowsExactlyTheCraftableForms(GameTestHelper helper) {
        var conversion = crafting(helper, "form_conversion");
        helper.assertTrue(conversion instanceof FormConversionCraftingRecipe, "dynamic form_conversion recipe is loaded");
        var clayDust = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get("Clay"));
        var clayEntry = FormConversionRules.entriesForInput(clayDust).stream()
                .filter(entry -> entry.conversion().output().equals("dustTiny"))
                .findFirst()
                .orElseThrow();
        var slot = FormConversionRules.inputIngredient(clayEntry);
        var display = FormConversionRules.displayRecipe(clayEntry, slot);
        helper.assertTrue(
                display instanceof net.minecraft.world.item.crafting.ShapedRecipe shaped
                        && shaped.getWidth() == 3
                        && shaped.getHeight() == 3
                        && shaped.getIngredients().get(0) == slot,
                "positioned viewers use the real conversion ingredient at offset 0");
        var clayTiny = GTItems.getStack(MaterialPrefix.dustTiny, GTMaterialRegistry.get("Clay")).getItem();
        for (String name : List.of("Clay", "ClayBrown", "ClayRed", "Bentonite", "Palygorskite", "Kaolinite")) {
            var mat = GTMaterialRegistry.get(name);
            var dust = GTItems.getStack(MaterialPrefix.dust, mat);
            var ownTiny = GTItems.getStack(MaterialPrefix.dustTiny, mat).getItem();
            boolean isClay = name.equals("Clay");
            helper.assertTrue(!dust.isEmpty() && slot.test(dust) == isClay, name + " conversion candidates");
            for (int position = 0; position < 9; position++) {
                var items = new ArrayList<>(Collections.nCopies(9, ItemStack.EMPTY));
                items.set(position, dust);
                var result = assemble(helper, conversion, items.toArray(ItemStack[]::new));
                if (position % 2 == 0) {
                    helper.assertTrue(
                            result.is(ownTiny) && result.getCount() == 9 && (result.is(clayTiny) == isClay),
                            name + " even-slot conversion at slot " + position + " got " + result);
                } else {
                    var ownSmall = GTItems.getStack(MaterialPrefix.dustSmall, mat).getItem();
                    helper.assertTrue(
                            result.is(ownSmall) && result.getCount() == 4,
                            name + " odd-slot conversion at slot " + position + " got " + result);
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_tag_convergence")
    public static void longRodMoldRequiresOneMaterialFamily(GameTestHelper helper) {
        var pair = crafting(helper, "clay_molds/imprint_222_anyiron");
        var mold = new ItemStack(Mc.item(Mc.gregtechId("clay_mold")));
        var iron = GTItems.getStack(MaterialPrefix.stick, Materials.Iron);
        var steel = GTItems.getStack(MaterialPrefix.stick, Materials.Steel);
        var copper = GTItems.getStack(MaterialPrefix.stick, Materials.Copper);
        helper.assertTrue(matches(helper, pair, mold, iron, steel) && !matches(helper, pair, mold, iron, copper),
                "two short rods still require one family");
        helper.succeed();
    }

    private static CraftingRecipe crafting(GameTestHelper helper, String path) {
        var entry = helper.getLevel().getRecipeManager().byKey(Mc.gregtechId(path));
//? if >=1.21.1 {
        /*return entry.isEmpty() ? null : (CraftingRecipe) entry.get().value();
*///?} else {
        return (CraftingRecipe) entry.orElse(null);
//?}
    }

    private static boolean matches(GameTestHelper helper, CraftingRecipe recipe, ItemStack... items) {
        int width = Math.min(items.length, 3);
        int height = items.length / width;
//? if >=1.21.1 {
        /*var grid = CraftingInput.ofPositioned(width, height, List.of(items)).input();
*///?} else {
        var grid = new TransientCraftingContainer(new AbstractContainerMenu(null, -1) {
            @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
            @Override public boolean stillValid(Player player) { return true; }
        }, width, height);
        for (int i = 0; i < items.length; i++) grid.setItem(i, items[i]);
//?}
        return recipe.matches(grid, helper.getLevel());
    }

    private static ItemStack assemble(GameTestHelper helper, CraftingRecipe recipe, ItemStack... items) {
        int width = Math.min(items.length, 3);
        int height = items.length / width;
//? if >=1.21.1 {
        /*var grid = CraftingInput.ofPositioned(width, height, List.of(items)).input();
*///?} else {
        var grid = new TransientCraftingContainer(new AbstractContainerMenu(null, -1) {
            @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
            @Override public boolean stillValid(Player player) { return true; }
        }, width, height);
        for (int i = 0; i < items.length; i++) grid.setItem(i, items[i]);
//?}
        return recipe.matches(grid, helper.getLevel())
                ? recipe.assemble(grid, helper.getLevel().registryAccess())
                : ItemStack.EMPTY;
    }
}
