package gregtech.content.recipe;

import gregtech.content.registry.GTToolItems;
import gregtech.engine.material.ItemMaterialForm;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.stack.StackData;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
//? if >=1.21.1 {
/*import java.util.Optional;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.connection.ConnectionType;
*///?} else {
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** Regression coverage for crafting ingredient pooling, non-JSON tool expansion, and decode interning. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class CraftingIngredientPoolingTests {
    private static final String BATCH = "crafting_ingredient_pooling";

    private CraftingIngredientPoolingTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void craftingMaterialFormsPoolsAndBuildsCombinedIngredients(GameTestHelper helper) {
        var firstIngot = CraftingMaterialForms.ingredient(new ItemStack(Items.IRON_INGOT));
        var secondIngot = CraftingMaterialForms.ingredient(new ItemStack(Items.IRON_INGOT));
        helper.assertTrue(firstIngot == secondIngot, "same material form must reuse pooled Ingredient reference");

        // An alias map with an explicit item outside the canonical tag builds TagValue + ItemValue directly.
        var ironForm = ItemMaterialForms.plainForm(new ItemStack(Items.IRON_INGOT));
        helper.assertTrue(ironForm != null, "iron ingot resolves to a material form");
        Map<ItemMaterialForm, List<Item>> customAliases = Map.of(ironForm, List.of(Items.IRON_INGOT, Items.APPLE));
        var combined1 = CraftingMaterialForms.ingredient(new ItemStack(Items.IRON_INGOT), customAliases);
        var combined2 = CraftingMaterialForms.ingredient(new ItemStack(Items.IRON_INGOT), customAliases);
        helper.assertTrue(combined1 == combined2, "same custom alias map must reuse pooled combined Ingredient");
        helper.assertTrue(combined1 != firstIngot, "distinct alias map must not alias the default pool");
        helper.assertTrue(
                combined1.test(new ItemStack(Items.IRON_INGOT)) && combined1.test(new ItemStack(Items.APPLE)),
                "combined TagValue + ItemValue ingredient must match both canonical tag members and uncovered aliases");

        // Published form conversions sharing an input form must share the pooled Ingredient reference.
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

        // Plain 3x3 ingot -> block recipe using a tag ingredient must still be detected by replaces(...)
        // without forcing full tag expansion on either loader.
        var access = helper.getLevel().registryAccess();
        var grid = NonNullList.withSize(9, firstIngot);
        var plainBlockRecipe = shaped(
                ResourceLocation.fromNamespaceAndPath("test", "plain_iron_block"),
                3,
                3,
                grid,
                new ItemStack(Items.IRON_BLOCK));
        helper.assertTrue(
                CraftingMaterialForms.replaces(plainBlockRecipe, access),
                "tag-based 3x3 ingot -> block recipe must be recognized as replaceable");

        var emptyTag = Ingredient.of(ItemTags.create(ResourceLocation.fromNamespaceAndPath("gt6ce", "nonexistent_test_tag")));
        var emptyTagRecipe = shaped(
                ResourceLocation.fromNamespaceAndPath("test", "empty_tag_iron_block"),
                3,
                3,
                NonNullList.withSize(9, emptyTag),
                new ItemStack(Items.IRON_BLOCK));
        helper.assertFalse(
                CraftingMaterialForms.replaces(emptyTagRecipe, access),
                "empty-tag ingredient must not be misclassified as a replaceable material form");

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void craftingToolsExpandsWithoutJsonAndGuardsBareCache(GameTestHelper helper) {
        helper.assertTrue(CraftingTools.expand(null) == null, "null ingredient passes through");
        helper.assertTrue(
                CraftingTools.expand(Ingredient.EMPTY) == Ingredient.EMPTY,
                "expanding empty ingredient short-circuits to EMPTY");

        var ironIngot = CraftingMaterialForms.ingredient(new ItemStack(Items.IRON_INGOT));
        helper.assertTrue(
                CraftingTools.expand(ironIngot) == ironIngot,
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

        // Expanding a data-bearing display tool, a damaged tool, or a multi-count tool stack must
        // never poison the bare tool item cache.
        CraftingTools.clearCache();
        var displayHammer = Ingredient.of(GTToolHelper.displayTool(GTToolType.HARD_HAMMER));
        var expandedDisplayHammer = CraftingTools.expand(displayHammer);

        var damagedStack = new ItemStack(GTToolItems.get(GTToolType.HARD_HAMMER));
        damagedStack.setDamageValue(1);
        var expandedDamagedHammer = CraftingTools.expand(Ingredient.of(damagedStack));

        var countTwoStack = new ItemStack(GTToolItems.get(GTToolType.HARD_HAMMER), 2);
        var expandedCountTwoHammer = CraftingTools.expand(Ingredient.of(countTwoStack));

        var bareStack = new ItemStack(GTToolItems.get(GTToolType.HARD_HAMMER));
        var bareHammer = Ingredient.of(bareStack);
        var expandedBareHammer1 = CraftingTools.expand(bareHammer);
        var expandedBareHammer2 = CraftingTools.expand(bareHammer);
        // Mutating the caller-owned stack must never mutate the cached expanded Ingredient.
        bareStack.setDamageValue(1);
        helper.assertTrue(
                expandedDisplayHammer != expandedBareHammer1,
                "display tool expansion must not pollute bare tool cache");
        helper.assertTrue(
                expandedDamagedHammer != expandedBareHammer1,
                "damaged tool expansion must not pollute bare tool cache");
        helper.assertTrue(
                expandedCountTwoHammer != expandedBareHammer1,
                "multi-count tool expansion must not pollute bare tool cache");
        helper.assertTrue(
                expandedBareHammer1 == expandedBareHammer2, "bare tool expansions still share cached Ingredient");
        for (var stack : expandedBareHammer1.getItems()) {
            helper.assertTrue(
                    !StackData.hasAnyData(stack) && !stack.isDamaged() && stack.getCount() == 1,
                    "bare tool expansion must only contain clean count-1 stacks");
        }

        var customBlockTag = customBlockTagIngredient();
        helper.assertTrue(
                CraftingTools.expand(customBlockTag) == customBlockTag,
                "custom ingredient must pass through CraftingTools.expand unchanged");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void decodedIngredientPoolInternsPlainOnlyAndSharesAcrossNetworkDecode(GameTestHelper helper) {
        helper.assertTrue(DecodedIngredientPool.intern(null) == null, "null passes through");
        helper.assertTrue(
                DecodedIngredientPool.intern(Ingredient.EMPTY) == Ingredient.EMPTY,
                "EMPTY passes through unchanged");

        var singleA = Ingredient.of(Items.IRON_INGOT);
        var singleB = Ingredient.of(Items.IRON_INGOT);
        helper.assertTrue(
                DecodedIngredientPool.intern(singleA) == DecodedIngredientPool.intern(singleB),
                "single plain item ingredients must share ref");

        var multiA = Ingredient.of(Items.IRON_INGOT, Items.GOLD_INGOT);
        var multiB = Ingredient.of(Items.IRON_INGOT, Items.GOLD_INGOT);
        var multiReversed = Ingredient.of(Items.GOLD_INGOT, Items.IRON_INGOT);
        helper.assertTrue(
                DecodedIngredientPool.intern(multiA) == DecodedIngredientPool.intern(multiB),
                "identical multi-item plain ingredients must share ref");
        helper.assertTrue(
                DecodedIngredientPool.intern(multiA) != DecodedIngredientPool.intern(multiReversed),
                "different item ordering must stay distinct");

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

        var damagedA = new ItemStack(GTToolItems.get(GTToolType.WRENCH));
        damagedA.setDamageValue(1);
        var damagedB = new ItemStack(GTToolItems.get(GTToolType.WRENCH));
        damagedB.setDamageValue(1);
        var damagedIngA = Ingredient.of(damagedA);
        var damagedIngB = Ingredient.of(damagedB);
        helper.assertTrue(
                DecodedIngredientPool.intern(damagedIngA) == damagedIngA
                        && DecodedIngredientPool.intern(damagedIngB) == damagedIngB
                        && DecodedIngredientPool.intern(damagedIngA) != DecodedIngredientPool.intern(damagedIngB),
                "damaged ingredients must not be pooled");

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

        var customBlockTag = customBlockTagIngredient();
        helper.assertTrue(
                DecodedIngredientPool.intern(customBlockTag) == customBlockTag,
                "custom ingredients must pass through unchanged");

        // Network round-trip for both ToolShapedRecipe and ToolShapelessRecipe must share plain
        // decoded Ingredient references while leaving data-bearing slots unpooled.
        var dataStackA = new ItemStack(Items.GOLD_INGOT);
        StackData.putInt(dataStackA, "gt.roundtrip", 1);
        var dataStackB = new ItemStack(Items.GOLD_INGOT);
        StackData.putInt(dataStackB, "gt.roundtrip", 1);

        var shapedA = new ToolShapedRecipe(
                shaped(
                        ResourceLocation.fromNamespaceAndPath("test", "shaped_a"),
                        2,
                        1,
                        NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.IRON_INGOT), Ingredient.of(dataStackA)),
                        new ItemStack(Items.IRON_NUGGET)),
                false);
        var shapedB = new ToolShapedRecipe(
                shaped(
                        ResourceLocation.fromNamespaceAndPath("test", "shaped_b"),
                        2,
                        1,
                        NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.IRON_INGOT), Ingredient.of(dataStackB)),
                        new ItemStack(Items.IRON_NUGGET)),
                false);
        var decodedShapedA = roundTripShaped(helper, ResourceLocation.fromNamespaceAndPath("test", "shaped_a"), shapedA);
        var decodedShapedB = roundTripShaped(helper, ResourceLocation.fromNamespaceAndPath("test", "shaped_b"), shapedB);
        helper.assertTrue(
                decodedShapedA.getIngredients().get(0) == decodedShapedB.getIngredients().get(0),
                "network-decoded ToolShapedRecipe instances must share pooled plain Ingredient");
        helper.assertTrue(
                decodedShapedA.getIngredients().get(1) != decodedShapedB.getIngredients().get(1),
                "network-decoded ToolShapedRecipe data-bearing slots must stay unpooled");

        var shapelessA = ToolShapelessRecipe.withExpandedTools(
                shapeless(
                        ResourceLocation.fromNamespaceAndPath("test", "shapeless_a"),
                        NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.IRON_INGOT), Ingredient.of(dataStackA)),
                        new ItemStack(Items.IRON_NUGGET)),
                FormConversionSelector.NONE,
                "",
                "",
                false,
                FormConversionPlacement.FIXED);
        var shapelessB = ToolShapelessRecipe.withExpandedTools(
                shapeless(
                        ResourceLocation.fromNamespaceAndPath("test", "shapeless_b"),
                        NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.IRON_INGOT), Ingredient.of(dataStackB)),
                        new ItemStack(Items.IRON_NUGGET)),
                FormConversionSelector.NONE,
                "",
                "",
                false,
                FormConversionPlacement.FIXED);
        var decodedShapelessA =
                roundTripShapeless(helper, ResourceLocation.fromNamespaceAndPath("test", "shapeless_a"), shapelessA);
        var decodedShapelessB =
                roundTripShapeless(helper, ResourceLocation.fromNamespaceAndPath("test", "shapeless_b"), shapelessB);
        helper.assertTrue(
                decodedShapelessA.getIngredients().get(0) == decodedShapelessB.getIngredients().get(0),
                "network-decoded ToolShapelessRecipe instances must share pooled plain Ingredient");
        helper.assertTrue(
                decodedShapelessA.getIngredients().get(1) != decodedShapelessB.getIngredients().get(1),
                "network-decoded ToolShapelessRecipe data-bearing slots must stay unpooled");
        helper.assertTrue(
                decodedShapelessA.getIngredients().get(0) == decodedShapedA.getIngredients().get(0),
                "shaped and shapeless decoded plain slots share the same DecodedIngredientPool entry");

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void tagGenerationTransitionInvalidatesPoolsAndToolCache(GameTestHelper helper) {
        var beforeIngot = CraftingMaterialForms.ingredient(new ItemStack(Items.IRON_INGOT));
        var hammerTag = Ingredient.of(ItemTags.create(ResourceLocation.parse("forge:tools/hammer")));
        var beforeHammer = CraftingTools.expand(hammerTag);
        var beforeDecoded = DecodedIngredientPool.intern(Ingredient.of(Items.COAL));

        var checkpoint = ItemMaterialRegistry.beginTagGeneration();
        try {
            var duringIngot = CraftingMaterialForms.ingredient(new ItemStack(Items.IRON_INGOT));
            var duringHammer = CraftingTools.expand(hammerTag);
            var duringDecoded = DecodedIngredientPool.intern(Ingredient.of(Items.COAL));

            helper.assertTrue(
                    duringIngot != beforeIngot,
                    "CraftingMaterialForms pool must invalidate on new tag generation");
            helper.assertTrue(
                    duringHammer != beforeHammer,
                    "CraftingTools cache must invalidate on new tag generation");
            helper.assertTrue(
                    duringDecoded != beforeDecoded,
                    "DecodedIngredientPool must invalidate on new tag generation");
        } finally {
            ItemMaterialRegistry.restoreTagGeneration(checkpoint);
        }
        helper.succeed();
    }

    private static Ingredient customBlockTagIngredient() {
        var custom = new BlockTagCraftingIngredient(BlockTags.LOGS);
//? if >=1.21.1 {
        /*return custom.toVanilla();
*///?} else {
        return custom;
//?}
    }

    private static ShapedRecipe shaped(
            ResourceLocation id, int width, int height, NonNullList<Ingredient> ingredients, ItemStack output) {
//? if >=1.21.1 {
        /*return new ShapedRecipe(
                "",
                CraftingBookCategory.MISC,
                new ShapedRecipePattern(width, height, ingredients, Optional.empty()),
                output);
*///?} else {
        return new ShapedRecipe(id, "", CraftingBookCategory.MISC, width, height, ingredients, output);
//?}
    }

    private static ShapelessRecipe shapeless(
            ResourceLocation id, NonNullList<Ingredient> ingredients, ItemStack output) {
//? if >=1.21.1 {
        /*return new ShapelessRecipe("", CraftingBookCategory.MISC, output, ingredients);
*///?} else {
        return new ShapelessRecipe(id, "", CraftingBookCategory.MISC, output, ingredients);
//?}
    }

    private static ToolShapedRecipe roundTripShaped(
            GameTestHelper helper, ResourceLocation id, ToolShapedRecipe recipe) {
//? if >=1.21.1 {
        /*var buf = new RegistryFriendlyByteBuf(
                Unpooled.buffer(), helper.getLevel().registryAccess(), ConnectionType.NEOFORGE);
        ToolShapedRecipe.SERIALIZER.streamCodec().encode(buf, recipe);
        return ToolShapedRecipe.SERIALIZER.streamCodec().decode(buf);
*///?} else {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        ToolShapedRecipe.SERIALIZER.toNetwork(buf, recipe);
        return ToolShapedRecipe.SERIALIZER.fromNetwork(id, buf);
//?}
    }

    private static ToolShapelessRecipe roundTripShapeless(
            GameTestHelper helper, ResourceLocation id, ToolShapelessRecipe recipe) {
//? if >=1.21.1 {
        /*var buf = new RegistryFriendlyByteBuf(
                Unpooled.buffer(), helper.getLevel().registryAccess(), ConnectionType.NEOFORGE);
        ToolShapelessRecipe.SERIALIZER.streamCodec().encode(buf, recipe);
        return ToolShapelessRecipe.SERIALIZER.streamCodec().decode(buf);
*///?} else {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        ToolShapelessRecipe.SERIALIZER.toNetwork(buf, recipe);
        return ToolShapelessRecipe.SERIALIZER.fromNetwork(id, buf);
//?}
    }
}
