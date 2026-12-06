package gregtech.gametest;

import gregtech.api.addon.recipe.MaterialUnitIngredient;
import gregtech.api.material.GTValues;
import gregtech.compat.common.MaterialUnitAliases;
import gregtech.content.data.GregTechTags;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.Materials;
import gregtech.content.recipe.CraftingMaterialForms;
import gregtech.content.recipe.CraftingTools;
import gregtech.content.recipe.CreosoteAxleRecipe;
import gregtech.content.recipe.ToolShapelessRecipe;
import gregtech.content.registry.GTElectricItems;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTToolItems;
import gregtech.content.tool.ElectricToolWear;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialDisplayBinding;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.stack.StackData;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** Regression coverage for StackData read-only queries, MaterialUnit alias narrowing, and Ingredient pooling. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class ViewerAndRecipePublishRegressionTests {
    private static final String BATCH = "viewer_and_recipe_publish_regression";

    private ViewerAndRecipePublishRegressionTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void stackDataReadOnlyHelpersMatchWrites(GameTestHelper helper) {
        var plain = new ItemStack(Items.IRON_INGOT);
        helper.assertTrue(!StackData.hasCustomData(plain), "plain stack starts without custom data");
        helper.assertTrue(!StackData.contains(plain, "gt.charge"), "absent top-level key returns false");
        helper.assertTrue(!StackData.contains(plain, "GT.ToolStats", "m"), "absent nested key returns false");
        helper.assertTrue(StackData.getInt(plain, "k", 7) == 7, "absent int returns default");
        helper.assertTrue(StackData.getLong(plain, "gt.charge", 99L) == 99L, "absent long returns default");
        helper.assertTrue("fallback".equals(StackData.getString(plain, "s", "fallback")), "absent string returns default");
        helper.assertTrue(StackData.getBoolean(plain, "b", true), "absent boolean returns default");
        helper.assertTrue(!StackData.hasCustomData(plain), "read-only queries must not attach custom data");

        StackData.putInt(plain, "i", 42);
        StackData.putString(plain, "s", "steel");
        StackData.putBoolean(plain, "b", true);
        StackData.update(plain, tag -> {
            tag.putLong("gt.charge", 123456L);
            var stats = new CompoundTag();
            stats.putString("m", "Steel");
            stats.putInt("v", 3);
            stats.putLong("k", 55L);
            tag.put("GT.ToolStats", stats);
        });
        helper.assertTrue(StackData.contains(plain, "GT.ToolStats", Tag.TAG_COMPOUND), "compound section exists");
        helper.assertTrue(StackData.getInt(plain, "i", 0) == 42, "top-level int matches write");
        helper.assertTrue("steel".equals(StackData.getString(plain, "s", "")), "top-level string matches write");
        helper.assertTrue(StackData.getBoolean(plain, "b", false), "top-level boolean matches write");
        helper.assertTrue(StackData.getLong(plain, "gt.charge", 0L) == 123456L, "top-level long matches write");
        helper.assertTrue("Steel".equals(StackData.getString(plain, "GT.ToolStats", "m", "")), "nested string matches write");
        helper.assertTrue(StackData.getInt(plain, "GT.ToolStats", "v", 0) == 3, "nested int matches write");
        helper.assertTrue(StackData.getLong(plain, "GT.ToolStats", "k", 0L) == 55L, "nested long matches write");

        var wood = GTMaterialRegistry.get("Wood");
        var hammer = gregtech.content.item.GTToolItem.create(GTToolType.HARD_HAMMER, Materials.Steel, wood);
        helper.assertTrue(GTToolHelper.isTool(hammer), "assembled manual tool detected via zero-copy read");
        helper.assertTrue(GTToolHelper.getHead(hammer) == Materials.Steel, "head material matches via zero-copy read");
        helper.assertTrue(GTToolHelper.getHandle(hammer) == wood, "handle material matches via zero-copy read");
        helper.assertTrue(GTToolHelper.getMaxDurability(hammer) > 1, "max durability matches via zero-copy read");

        var drillItem = GTElectricItems.get("electric_drill");
        var drill = drillItem.assembledCharged(Materials.Steel, 80_000L);
        helper.assertTrue(drillItem.headMaterial(drill) == Materials.Steel, "electric tool head matches");
        helper.assertTrue(drillItem.getEnergyCapacity(drill, GregTechTags.Energy.EU) == 80_000L, "electric capacity matches");
        helper.assertTrue(drillItem.getEnergyStored(drill, GregTechTags.Energy.EU) == 80_000L, "electric stored matches");
        helper.assertTrue(ElectricToolWear.damage(drill) == 0L, "fresh electric tool wear is zero");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void materialUnitAliasesNarrowToAcceptedForms(GameTestHelper helper) {
        var ironUnit = GTItems.getStack(MaterialPrefix.unit, Materials.Iron, 1);
        var ironIngot = new ItemStack(Items.IRON_INGOT);
        var ironScrew = GTItems.getStack(MaterialPrefix.screw, Materials.Iron, 1);
        var ironWire = GTItems.getStack(MaterialPrefix.wireFine, Materials.Iron, 1);
        helper.assertTrue(!ironUnit.isEmpty() && !ironScrew.isEmpty() && !ironWire.isEmpty(), "iron forms exist");

        var display = new Recipe.MaterialInputDisplay(
                GTValues.U, List.of(ironIngot), MaterialUnitIngredient.Rounding.WHOLE_OUTPUTS);
        var narrowed = MaterialUnitAliases.physicalAlternatives(display);
        var broad = MaterialDisplayBinding.alternatives(ironUnit);

        helper.assertTrue(
                narrowed.stream().anyMatch(stack -> stack.is(Items.IRON_INGOT)),
                "narrowed aliases include accepted physical ingot");
        helper.assertTrue(
                narrowed.stream().noneMatch(stack -> stack.is(ironScrew.getItem())),
                "narrowed aliases exclude unaccepted screw form");
        helper.assertTrue(
                narrowed.stream().noneMatch(stack -> stack.is(ironWire.getItem())),
                "narrowed aliases exclude unaccepted fine wire form");
        helper.assertTrue(
                narrowed.size() < broad.size(),
                "narrowed aliases (" + narrowed.size() + ") must be strictly smaller than broad binding (" + broad.size() + ")");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void craftingMaterialFormsPoolsIngredientsAndPreservesHandRecipes(GameTestHelper helper) {
        var firstIngot = CraftingMaterialForms.ingredient(new ItemStack(Items.IRON_INGOT));
        var secondIngot = CraftingMaterialForms.ingredient(new ItemStack(Items.IRON_INGOT));
        helper.assertTrue(firstIngot == secondIngot, "same material form must reuse pooled Ingredient reference");

        helper.assertTrue(
                CraftingTools.expand(Ingredient.EMPTY) == Ingredient.EMPTY,
                "expanding empty ingredient short-circuits to EMPTY");
        helper.assertTrue(
                CraftingTools.expand(firstIngot) == firstIngot,
                "expanding non-tool material ingredient returns identical instance");

        var hammerTag = Ingredient.of(ItemTags.create(ResourceLocation.parse("forge:tools/hammer")));
        var expandedTag1 = CraftingTools.expand(hammerTag);
        var expandedTag2 = CraftingTools.expand(hammerTag);
        helper.assertTrue(expandedTag1 == expandedTag2, "expanded forge tool tag must reuse cached Ingredient");
        helper.assertTrue(expandedTag1.getItems().length > 0, "expanded hammer tag has GT tool candidates");

        var wrenchItem = Ingredient.of(new ItemStack(GTToolItems.get(GTToolType.WRENCH)));
        var expandedWrench1 = CraftingTools.expand(wrenchItem);
        var expandedWrench2 = CraftingTools.expand(wrenchItem);
        helper.assertTrue(expandedWrench1 == expandedWrench2, "expanded GT tool item must reuse cached Ingredient");

        var manager = helper.getLevel().getRecipeManager();
        var ironConversions = new ArrayList<Ingredient>();
        for (var entry : manager.getRecipes()) {
//? if >=1.21.1 {
            /*var id = entry.id();
            var value = entry.value();
*///?} else {
            var id = entry.getId();
            var value = entry;
//?}
            if (id.getNamespace().equals("gt6ce")
                    && id.getPath().startsWith("form_conversion/ingot_to_")
                    && id.getPath().contains("/iron_")
                    && value instanceof ToolShapelessRecipe shapeless
                    && !shapeless.getIngredients().isEmpty()) {
                ironConversions.add(shapeless.getIngredients().get(0));
            }
        }
        helper.assertTrue(ironConversions.size() >= 2, "expected multiple iron ingot form conversions");
        var shared = ironConversions.get(0);
        for (var ingredient : ironConversions) {
            helper.assertTrue(ingredient == shared, "form conversions sharing input form must share Ingredient reference");
        }

        helper.assertTrue(
                manager.byKey(ResourceLocation.fromNamespaceAndPath("gt6ce", "hand/wall/steel_wall")).isPresent(),
                "missing in-memory hand recipe steel_wall");
        helper.assertTrue(
                manager.byKey(ResourceLocation.fromNamespaceAndPath("gt6ce", "hand/rod/ingot/iron")).isPresent(),
                "missing in-memory hand recipe iron rod");
        helper.assertTrue(
                manager.byKey(ResourceLocation.fromNamespaceAndPath("gt6ce", "hand/storage/bottle_crate")).isPresent(),
                "missing in-memory hand recipe bottle_crate");
        var creosoteAxle = manager.byKey(ResourceLocation.fromNamespaceAndPath("gt6ce", "hand/axle/axle_wood_4"));
        helper.assertTrue(creosoteAxle.isPresent(), "missing in-memory creosote axle recipe");
//? if >=1.21.1 {
        /*helper.assertTrue(creosoteAxle.get().value() instanceof CreosoteAxleRecipe, "creosote axle keeps specialized recipe class");
*///?} else {
        helper.assertTrue(creosoteAxle.get() instanceof CreosoteAxleRecipe, "creosote axle keeps specialized recipe class");
//?}
        helper.succeed();
    }
}
