package gregtech.content.recipe;

import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.recipe.generated.GeneratedRecipeResolver;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTTechnological;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.bridge.platform.Mc;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class MaterialProcessingRecipeTests {
    private MaterialProcessingRecipeTests() {}

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void nonOreMaterialsHaveNoRawOrCrushedForms(GameTestHelper helper) {
        for (String name : List.of("Brass", "Sand", "Flint", "Wood", "MeatRaw", "FishRaw")) {
            var material = GTMaterialRegistry.get(name);
            helper.assertTrue(GTItems.getStack(MaterialPrefix.oreRaw, material).isEmpty()
                            && GTItems.getStack(MaterialPrefix.crushed, material).isEmpty()
                            && GTBlocks.getStack(BlockMaterialPrefix.blockRaw, material).isEmpty(),
                    name + " must not register raw or crushed ores");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void rawSteelStillHasACrusherRecipe(GameTestHelper helper) {
        var steel = GTMaterialRegistry.get("Steel");
        var rawSteel = GTItems.getStack(MaterialPrefix.oreRaw, steel);
        helper.assertTrue(!rawSteel.isEmpty()
                        && MachineRecipeMaps.Crusher.findRecipe(List.of(rawSteel), List.of(), true, 1, 1) != null,
                "steel must keep its ore crushing route");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void mortarGrindsMeatAndFishIntoMatchingDust(GameTestHelper helper) {
        for (String family : List.of("Fish", "Meat")) {
            for (String state : List.of("Raw", "Cooked", "Rotten")) {
                var material = GTMaterialRegistry.get(family + state);
                var ingot = GTItems.getStack(MaterialPrefix.ingot, material);
                var dust = GTItems.getStack(MaterialPrefix.dust, material);
                var row = MachineRecipeMaps.Mortar.findRecipe(List.of(ingot), List.of(), true, 1, 1);
                helper.assertTrue(!ingot.isEmpty() && !dust.isEmpty() && row != null
                                && row.itemOutputs.length == 1 && row.itemOutputs[0].is(dust.getItem())
                                && row.itemOutputs[0].getCount() == 1,
                        family + state + " must grind into one dust");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void grainAndQuartzFamiliesReachMachineRecipes(GameTestHelper helper) {
        for (String name : List.of("Rye", "Wheat", "Potato")) {
            var flour = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get(name));
            for (String meat : List.of("MeatRaw", "FishRaw", "MeatRotten", "FishRotten")) {
                var material = GTMaterialRegistry.get(meat);
                var dust = GTItems.getStack(MaterialPrefix.dust, material);
                var row = MachineRecipeMaps.Mixer.findRecipe(List.of(flour, dust), List.of(), false, 9, 9);
                var expected = GTItems.getStack(MaterialPrefix.ingot, material);
                helper.assertTrue(row != null && ItemStack.matches(row.itemOutputs[0], expected),
                        name + " must bind " + meat + " dust in the mixer");
            }
        }
        var selector = new ItemStack(GTTechnological.selectorTag(1));
        var powder = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get("Gunpowder"), 4);
        for (String name : List.of("Quartzite", "NetherQuartz", "Fluix")) {
            var silica = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get(name), 4);
            var row = MachineRecipeMaps.Press.findRecipe(List.of(selector, powder, silica), List.of(), false, 9, 9);
            helper.assertTrue(row != null && row.itemOutputs[0].is(Items.TNT),
                    name + " must work as silica in the press");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void manaDiamondIsAnAlternativeForDiamondDustAndGems(GameTestHelper helper) {
        var mana = GTMaterialRegistry.get("ManaDiamond");
        var tag = TagKey.create(Registries.ITEM, Mc.gregtechId("technology/any_diamond_dust"));
        helper.assertTrue(GTItems.getStack(MaterialPrefix.dust, mana).is(tag),
                "diamond dust tag must include ManaDiamond");
        var gem = GTItems.getStack(MaterialPrefix.gem, mana);
        var molten = GeneratedRecipeResolver.byRegistryName("molten.netherite", 36);
        var row = MachineRecipeMaps.Bath.findRecipe(List.of(gem), List.of(molten), false, 9, 9);
        var result = GTItems.getStack(MaterialPrefix.gem, GTMaterialRegistry.get("NetherizedDiamond"));
        helper.assertTrue(row != null && ItemStack.matches(row.itemOutputs[0], result),
                "ManaDiamond must accept a netherite bath");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void rawMeatAndFishDustSmokeButDoNotBlast(GameTestHelper helper) {
        // Meat has an explicit same-form food recipe. Fish uses the furnace's ingot output.
        assertSmoking(helper, "Meat", MaterialPrefix.dust);
        assertSmoking(helper, "Fish", MaterialPrefix.ingot);
        helper.succeed();
    }

    private static void assertSmoking(GameTestHelper helper, String family, MaterialPrefix output) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var raw = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get(family + "Raw"));
        var cooked = GTItems.getStack(output, GTMaterialRegistry.get(family + "Cooked"));
        helper.assertTrue(!raw.isEmpty() && !cooked.isEmpty(), family + " cooking forms must exist");
//? if >=1.21.1 {
        /*var input = new net.minecraft.world.item.crafting.SingleRecipeInput(raw);
        var result = manager.getRecipeFor(RecipeType.SMOKING, input, level)
                .map(row -> row.value().assemble(input, level.registryAccess())).orElse(ItemStack.EMPTY);
*///?} else {
        var input = new net.minecraft.world.SimpleContainer(raw);
        var result = manager.getRecipeFor(RecipeType.SMOKING, input, level)
                .map(row -> row.assemble(input, level.registryAccess())).orElse(ItemStack.EMPTY);
//?}
        helper.assertTrue(ItemStack.matches(result, cooked), family + " smoking produced " + result + " instead of " + cooked);
        helper.assertTrue(manager.getRecipeFor(RecipeType.BLASTING, input, level).isEmpty(),
                family + " dust must not match a blasting recipe");
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void fireleafDefaultsToABlazeHandle(GameTestHelper helper) {
        helper.assertTrue(GTToolHelper.defaultHandle(GTMaterialRegistry.get("Fireleaf")) == GTMaterialRegistry.get("Blaze"),
                "Fireleaf tools require a blaze handle");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void woodenRollingPinRejectsLeafAlloyPlatesAndSticks(GameTestHelper helper) {
        var type = GTToolType.ROLLING_PIN;
        var patterns = GTToolRecipes.shaped(type);
        var wood = GTMaterialRegistry.get("Bamboo");
        var pattern = patterns.stream().filter(row -> GTToolRecipes.isWoodenRollingPin(type, row)).findFirst().orElseThrow();
        var recipe = new GTToolCraftingRecipe(Mc.gregtechId("test/rolling_pin"), type, patterns.indexOf(pattern));
        var sticks = GTToolPatternRecipe.specialIngredient(type, pattern, 'S');
        helper.assertTrue(recipe.acceptsMaterial(wood) && sticks.test(GTItems.getStack(MaterialPrefix.stick, wood)),
                "bamboo must work in a wooden rolling pin");
        for (String name : List.of("Steeleaf", "Fireleaf")) {
            var alloy = GTMaterialRegistry.get(name);
            var stick = GTItems.getStack(MaterialPrefix.stick, alloy);
            helper.assertTrue(!stick.isEmpty() && !GTItems.getStack(MaterialPrefix.plate, alloy).isEmpty(),
                    name + " plates and sticks must exist");
            helper.assertFalse(recipe.acceptsMaterial(alloy), name + " is not a wooden plate");
            helper.assertFalse(sticks.test(stick), name + " is not a wooden stick");
        }
        helper.succeed();
    }
}
