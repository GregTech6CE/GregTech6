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
import gregtech.content.recipe.DecodedIngredientPool;
import gregtech.content.recipe.ToolShapelessRecipe;
import gregtech.content.registry.GTChemicalBatteries;
import gregtech.content.registry.GTElectricItems;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTToolItems;
import gregtech.content.tool.ElectricToolAssembly;
import gregtech.content.tool.ElectricToolWear;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.MaterialDisplayBinding;
import gregtech.engine.material.MaterialIngredientCandidates;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.stack.StackData;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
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

        // Expanding a data-bearing display tool must never poison the bare tool item cache.
        CraftingTools.clearCache();
        var displayHammer = Ingredient.of(GTToolHelper.displayTool(GTToolType.HARD_HAMMER));
        var expandedDisplayHammer = CraftingTools.expand(displayHammer);
        var bareHammer = Ingredient.of(new ItemStack(GTToolItems.get(GTToolType.HARD_HAMMER)));
        var expandedBareHammer1 = CraftingTools.expand(bareHammer);
        var expandedBareHammer2 = CraftingTools.expand(bareHammer);
        helper.assertTrue(
                expandedDisplayHammer != expandedBareHammer1,
                "display tool expansion must not pollute bare tool cache");
        helper.assertTrue(
                expandedBareHammer1 == expandedBareHammer2, "bare tool expansions still share cached Ingredient");
        for (var stack : expandedBareHammer1.getItems()) {
            helper.assertTrue(
                    !StackData.hasAnyData(stack),
                    "bare tool expansion must never contain data-bearing/enchanted stacks");
        }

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

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void materialUnitAliasesMatchPerStackExpansionAcrossSubsets(GameTestHelper helper) {
        var formAliases = ItemMaterialForms.aliases();
        var ironIngot = new ItemStack(Items.IRON_INGOT);
        var ironPlate = GTItems.getStack(MaterialPrefix.plate, Materials.Iron, 1);
        var ironStick = GTItems.getStack(MaterialPrefix.stick, Materials.Iron, 1);
        var ironRing = GTItems.getStack(MaterialPrefix.ring, Materials.Iron, 1);
        helper.assertTrue(
                !ironPlate.isEmpty() && !ironStick.isEmpty() && !ironRing.isEmpty(),
                "iron material forms exist");

        var subsetA = List.of(ironIngot, ironPlate, ironStick);
        var subsetB = List.of(ironPlate, ironRing, ironIngot);
        for (var subset : List.of(subsetA, subsetB)) {
            var pooled = MaterialUnitAliases.physicalAlternatives(subset, formAliases);
            var expected = new ArrayList<ItemStack>();
            var seen = Collections.newSetFromMap(new IdentityHashMap<net.minecraft.world.item.Item, Boolean>());
            for (var stack : subset) {
                for (var expanded : MaterialUnitAliases.plainItemAlternatives(stack.getItem(), formAliases)) {
                    if (seen.add(expanded.getItem())) expected.add(expanded);
                }
            }
            helper.assertTrue(
                    pooled.size() == expected.size(),
                    "subset alias count must match per-stack expansion (" + pooled.size() + " vs " + expected.size()
                            + ")");
            for (int i = 0; i < expected.size(); i++) {
                helper.assertTrue(
                        ItemStack.matches(pooled.get(i), expected.get(i)),
                        "subset alias at index " + i + " must match per-stack expansion");
            }
        }
        var pooledA = MaterialUnitAliases.physicalAlternatives(subsetA, formAliases);
        helper.assertTrue(
                pooledA.stream().noneMatch(stack -> stack.is(ironRing.getItem())),
                "subsetA must not leak excluded ring form from subsetB");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void decodedIngredientPoolInternsOnlyPlainUnitItemIngredients(GameTestHelper helper) {
        var plainA = Ingredient.of(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.GOLD_INGOT));
        var plainB = Ingredient.of(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.GOLD_INGOT));
        helper.assertTrue(plainA != plainB, "distinct Ingredient instances before interning");
        var internedA = DecodedIngredientPool.intern(plainA);
        var internedB = DecodedIngredientPool.intern(plainB);
        helper.assertTrue(internedA == internedB, "plain item-only ingredients with identical items must share ref");

        var singleA = Ingredient.of(new ItemStack(Items.COPPER_INGOT));
        var singleB = Ingredient.of(new ItemStack(Items.COPPER_INGOT));
        helper.assertTrue(
                DecodedIngredientPool.intern(singleA) == DecodedIngredientPool.intern(singleB),
                "single plain item ingredients must share ref");

        var taggedStackA = new ItemStack(Items.IRON_INGOT);
        StackData.putInt(taggedStackA, "gt.test", 1);
        var taggedStackB = new ItemStack(Items.IRON_INGOT);
        StackData.putInt(taggedStackB, "gt.test", 1);
        var customA = Ingredient.of(taggedStackA);
        var customB = Ingredient.of(taggedStackB);
        helper.assertTrue(
                DecodedIngredientPool.intern(customA) == customA && DecodedIngredientPool.intern(customB) == customB,
                "custom-data ingredients must not be pooled");
        helper.assertTrue(
                DecodedIngredientPool.intern(customA) != DecodedIngredientPool.intern(customB),
                "custom-data ingredients must stay distinct");

        var countTwoA = Ingredient.of(new ItemStack(Items.IRON_INGOT, 2));
        var countTwoB = Ingredient.of(new ItemStack(Items.IRON_INGOT, 2));
        helper.assertTrue(
                DecodedIngredientPool.intern(countTwoA) == countTwoA
                        && DecodedIngredientPool.intern(countTwoB) == countTwoB
                        && DecodedIngredientPool.intern(countTwoA) != DecodedIngredientPool.intern(countTwoB),
                "count>1 ingredients must not be pooled");

        var tagIngredient = Ingredient.of(ItemTags.PLANKS);
        helper.assertTrue(
                DecodedIngredientPool.intern(tagIngredient) == tagIngredient,
                "tag ingredients must pass through unchanged");

        var lvBatteries = GTChemicalBatteries.all().stream()
                .map(entry -> entry.get().asItem())
                .filter(item -> ElectricToolAssembly.DRILL.acceptsBattery(new ItemStack(item)))
                .limit(2)
                .toList();
        helper.assertTrue(lvBatteries.size() == 2, "expected at least two LV batteries for electric drill");
        var drillA = ElectricToolAssembly.DRILL.decodedRecipe(Materials.Steel, lvBatteries.get(0));
        var drillB = ElectricToolAssembly.DRILL.decodedRecipe(Materials.Steel, lvBatteries.get(1));
        helper.assertTrue(drillA != null && drillB != null, "decoded electric tool recipes built");
        helper.assertTrue(
                drillA.getIngredients().get(0) == drillB.getIngredients().get(0),
                "decoded electric tool recipes share expanded non-battery slot references");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void materialIngredientCandidatesFastPathsUniqueAndDeduplicates(GameTestHelper helper) {
        ItemStack[] smallUnique = {
            new ItemStack(Items.IRON_INGOT), new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.COPPER_INGOT)
        };
        helper.assertTrue(
                MaterialIngredientCandidates.unique(smallUnique) == smallUnique,
                "small array without duplicate items must return original array reference");

        ItemStack[] largeUnique = {
            new ItemStack(Items.IRON_INGOT),
            new ItemStack(Items.GOLD_INGOT),
            new ItemStack(Items.COPPER_INGOT),
            new ItemStack(Items.DIAMOND),
            new ItemStack(Items.EMERALD),
            new ItemStack(Items.COAL),
            new ItemStack(Items.CHARCOAL),
            new ItemStack(Items.REDSTONE),
            new ItemStack(Items.LAPIS_LAZULI),
            new ItemStack(Items.QUARTZ),
            new ItemStack(Items.AMETHYST_SHARD),
            new ItemStack(Items.NETHERITE_INGOT),
            new ItemStack(Items.IRON_NUGGET),
            new ItemStack(Items.GOLD_NUGGET),
            new ItemStack(Items.RAW_IRON),
            new ItemStack(Items.RAW_GOLD),
            new ItemStack(Items.RAW_COPPER),
            new ItemStack(Items.CLAY_BALL),
            new ItemStack(Items.BRICK),
            new ItemStack(Items.FLINT)
        };
        helper.assertTrue(
                MaterialIngredientCandidates.unique(largeUnique) == largeUnique,
                "large array (>16) without duplicate items must return original array reference");

        ItemStack[] duplicated = {
            new ItemStack(Items.IRON_INGOT), new ItemStack(Items.IRON_INGOT), new ItemStack(Items.GOLD_INGOT)
        };
        var deduped = MaterialIngredientCandidates.unique(duplicated);
        helper.assertTrue(deduped != duplicated, "duplicated material candidates must return deduplicated array");
        helper.assertTrue(deduped.length == 2, "duplicated iron ingot collapses to 2 candidates");
        helper.assertTrue(
                deduped[0].is(Items.IRON_INGOT) && deduped[1].is(Items.GOLD_INGOT),
                "deduplicated array preserves first-seen order");
        helper.succeed();
    }
}
