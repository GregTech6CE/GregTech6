package gregtech.content.recipe;

import gregtech.engine.material.FormIdentity;
import gregtech.content.data.MachineRecipeIngredients;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.content.material.Materials;
import gregtech.content.block.OreBlock;
import gregtech.content.block.OreHostStone;
import gregtech.bridge.stack.BlockStateData;
import net.minecraft.core.registries.BuiltInRegistries;
import gregtech.content.item.GTToolItem;
import gregtech.content.registry.GTToolItems;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.bridge.stack.StackData;
import gregtech.engine.tool.GTToolType;
import gregtech.testcompat.TestRecipeCompat;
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
import net.minecraft.world.item.crafting.ShapelessRecipe;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** Regression coverage for non-JSON crafting tool/material ingredient building and decode parity. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class CraftingToolExpansionTests {
    private static final String BATCH = "crafting_tool_expansion";

    private CraftingToolExpansionTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void machineTagsSurviveThePackAndNetwork(GameTestHelper helper) {
        var iron = MachineRecipeIngredients.resolve("mat:stick@Iron", Materials.Iron, 1);
        var clay = MachineRecipeIngredients.resolve("mat:dust@Clay", Materials.Iron, 1);
        var explicit = Map.of("item", "minecraft:apple");
        var rod = decode(iron);
        var union = decode(List.of(iron, explicit));
        var dusts = decode(clay);
        var id = ResourceLocation.parse("gt6ce:material_form_transfer");
        var source = new ToolShapelessRecipe(shapeless(id,
                NonNullList.of(Ingredient.EMPTY, rod, union, dusts), new ItemStack(Items.IRON_NUGGET)));
        var decoded = roundTripShapeless(helper, id, source);
        var nativeRod = GTItems.getStack(MaterialPrefix.stick, Materials.Iron);
        var redClay = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get("ClayRed"));
        for (var recipe : List.of(source, decoded)) {
            var inputs = recipe.getIngredients();
            helper.assertTrue(inputs.get(0).test(nativeRod) && inputs.get(0).test(new ItemStack(Items.STICK)),
                    "ordinary machine crafting accepts every iron rod tag member");
            helper.assertTrue(inputs.get(1).test(nativeRod) && inputs.get(1).test(new ItemStack(Items.APPLE))
                    && inputs.get(1).test(new ItemStack(Items.STICK)), "unions preserve their explicit branches");
            helper.assertTrue(inputs.get(2).test(redClay) && !inputs.get(2).test(nativeRod),
                    "the declared clay family accepts other full clay dusts only");
        }
        for (int slot = 0; slot < source.getIngredients().size(); slot++) {
            helper.assertTrue(ingredientItems(source.getIngredients().get(slot)).equals(ingredientItems(decoded.getIngredients().get(slot))),
                    "the wire carries the server's exact candidates, slot " + slot);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void nativeOreSurvivesJsonAndNetworkWithoutLosingHostChecks(GameTestHelper helper) {
        var sample = OreBlock.stackFor(Materials.Iron, OreHostStone.STONE);
        var valid = OreBlock.stackFor(Materials.Iron, OreHostStone.BASALT);
        var invalid = sample.copy();
        BlockStateData.with(invalid, "stone", "unknown_host");
        var id = BuiltInRegistries.ITEM.getKey(sample.getItem());
        var type = NativeOreIngredient.TYPE.id().toString();
        var ore = decode(Map.of("type", type, "item", id.toString()));
        var source = new ToolShapelessRecipe(shapeless(id, NonNullList.of(Ingredient.EMPTY, ore), new ItemStack(Items.IRON_INGOT)));
        var decoded = roundTripShapeless(helper, id, source);
        for (var slot : List.of(ore, decoded.getIngredients().get(0))) {
            helper.assertTrue(!slot.isEmpty() && !slot.isSimple() && slot.getItems().length == 1
                            && slot.test(slot.getItems()[0]) && slot.test(sample) && slot.test(valid)
                            && !slot.test(ItemStack.EMPTY) && !slot.test(invalid) && !slot.test(new ItemStack(Items.IRON_ORE)),
                    "one native ore is required with a valid host");
        }
        for (String item : List.of("gt6ce:missing_ore", "minecraft:air", "minecraft:iron_ore")) {
            boolean rejected = false;
            try {
                decode(Map.of("type", type, "item", item));
            } catch (RuntimeException expected) {
                rejected = true;
            }
            helper.assertTrue(rejected, "reject invalid native ore: " + item);
        }
        helper.succeed();
    }

    private static Ingredient decode(Object ingredient) {
        var json = new com.google.gson.Gson().toJsonTree(ingredient);
//? if >=1.21.1 {
        /*return Ingredient.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, json).getOrThrow();
*///?} else {
        return Ingredient.fromJson(json);
//?}
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void craftingMaterialFormsBuildsCombinedTagAndItemIngredientWithoutJson(GameTestHelper helper) {
        var ironForm = ItemMaterialForms.usableFormOf(new ItemStack(Items.IRON_INGOT));
        helper.assertTrue(ironForm != null, "iron ingot resolves to a material form");

        // Explicit item alternatives preserve OR even when that item has no form binding.
        Map<FormIdentity.Key, List<Item>> customAliases =
                Map.of(ironForm.key(), List.of(Items.IRON_INGOT, Items.APPLE, Items.AIR));
        var combined = CraftingMaterialForms.ingredient(new CraftingMaterialForms.IngredientChoice(
                ResourceLocation.parse("gt6ce:crafting_inputs/ingots/iron"),
                List.of(ResourceLocation.parse("minecraft:apple"), ResourceLocation.parse("minecraft:air"))));
        helper.assertTrue(
                combined.test(new ItemStack(Items.IRON_INGOT)) && combined.test(new ItemStack(Items.APPLE)),
                "combined TagValue + ItemValue ingredient must match both canonical tag members and uncovered aliases");
        helper.assertFalse(combined.test(ItemStack.EMPTY), "air entries must be filtered out of combined ingredients");

        var filtered = CraftingMaterialForms.conversionIngredient(
                new ItemStack(Items.IRON_INGOT), customAliases, ironForm.key());
        helper.assertTrue(
                filtered.test(new ItemStack(Items.IRON_INGOT)) && !filtered.test(new ItemStack(Items.APPLE)),
                "conversionIngredient must still enforce material-form filtering");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void craftingToolsExpandsWithoutJsonAndGuardsToolCache(GameTestHelper helper) {
        helper.assertTrue(CraftingTools.expand(null) == null, "null ingredient passes through");
        helper.assertTrue(
                CraftingTools.expand(Ingredient.EMPTY) == Ingredient.EMPTY,
                "EMPTY ingredient passes through unchanged");

        var hammerTag = Ingredient.of(ItemTags.create(ResourceLocation.parse("forge:tools/hammer")));
        var expandedTag1 = CraftingTools.expand(hammerTag);
        var expandedTag2 = CraftingTools.expand(hammerTag);
        helper.assertTrue(expandedTag1 == expandedTag2, "forge:tools/hammer expansion must reuse cached Ingredient");
        helper.assertTrue(expandedTag1.getItems().length > 0, "forge:tools/hammer expansion must not be empty");
        for (var stack : expandedTag1.getItems()) {
            var key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
            helper.assertTrue(
                    key != null && "gt6ce".equals(key.getNamespace()),
                    "forge tool tag expansion must keep GT items only");
        }

        var hammerItem = GTToolItems.get(GTToolType.HARD_HAMMER);
        var callerStack = new ItemStack(hammerItem);
        var expandedBare1 = CraftingTools.expand(Ingredient.of(callerStack));
        callerStack.setDamageValue(1);
        var expandedBare2 = CraftingTools.expand(Ingredient.of(new ItemStack(hammerItem)));
        helper.assertTrue(expandedBare1 == expandedBare2, "bare GTToolItem expansion must reuse cached Ingredient");
        helper.assertTrue(
                expandedBare1.getItems().length > 1,
                "bare GTToolItem expansion must include crafting-only / alternate hammer tools");

        // Data-bearing, damaged, count > 1, and multi-value tool ingredients must not poison the bare-tool cache.
        var taggedHammer = new ItemStack(hammerItem);
        StackData.putInt(taggedHammer, "gt.test", 42);
        var expandedTagged = CraftingTools.expand(Ingredient.of(taggedHammer));
        helper.assertTrue(
                expandedTagged != expandedBare1, "data-bearing tool stack must bypass bare-tool cache");

        var damagedHammer = new ItemStack(hammerItem);
        damagedHammer.setDamageValue(1);
        var expandedDamaged = CraftingTools.expand(Ingredient.of(damagedHammer));
        helper.assertTrue(
                expandedDamaged != expandedBare1, "damaged tool stack must bypass bare-tool cache");

        var countTwoHammer = new ItemStack(hammerItem, 2);
        var expandedCountTwo = CraftingTools.expand(Ingredient.of(countTwoHammer));
        helper.assertTrue(
                expandedCountTwo != expandedBare1, "count > 1 tool stack must bypass bare-tool cache");

        var multiValue = Ingredient.of(hammerItem, GTToolItems.get(GTToolType.WRENCH));
        var expandedMulti = CraftingTools.expand(multiValue);
        helper.assertTrue(
                expandedMulti != expandedBare1, "multi-value tool ingredient must bypass bare-tool cache");

        var expandedBareAfter = CraftingTools.expand(Ingredient.of(new ItemStack(hammerItem)));
        helper.assertTrue(
                expandedBareAfter == expandedBare1, "bare-tool cache must remain clean after edge-case calls");
        for (var stack : expandedBareAfter.getItems()) {
            helper.assertTrue(
                    !StackData.hasAnyData(stack) && !stack.isDamaged() && stack.getCount() == 1,
                    "cached bare-tool expansion must only contain clean count-1 stacks");
        }

        var customBlockTag = customBlockTagIngredient();
        helper.assertTrue(
                CraftingTools.expand(customBlockTag) == customBlockTag,
                "custom ingredient must pass through CraftingTools.expand unchanged");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void toolShapelessNetworkRoundTripPreservesAuthoritativeToolCandidates(GameTestHelper helper) {
        // 1. A forge:tools/* tag expands on the server to GT tag members only. Network decode must NOT re-expand
        // the wire-serialized ItemValue list into extra electric/pocket tools not accepted by the server.
        var tagRecipe = new ToolShapelessRecipe(
                shapeless(
                        ResourceLocation.fromNamespaceAndPath("test", "tag_tool_shapeless"),
                        NonNullList.of(
                                Ingredient.EMPTY,
                                Ingredient.of(ItemTags.create(ResourceLocation.parse("forge:tools/wrench"))),
                                Ingredient.of(Items.IRON_INGOT)),
                        new ItemStack(Items.IRON_NUGGET)));
        var decodedTagRecipe = roundTripShapeless(
                helper, ResourceLocation.fromNamespaceAndPath("test", "tag_tool_shapeless"), tagRecipe);
        helper.assertTrue(
                ingredientItems(tagRecipe.getIngredients().get(0))
                        .equals(ingredientItems(decodedTagRecipe.getIngredients().get(0))),
                "network-decoded ToolShapelessRecipe must preserve exact server forge-tool tag candidates");

        // 2. A bare gt6ce:tool_* placeholder expands on the server and stays identical across network round-trip.
        var hammerItem = GTToolItems.get(GTToolType.HARD_HAMMER);
        var toolItemRecipe = new ToolShapelessRecipe(
                shapeless(
                        ResourceLocation.fromNamespaceAndPath("test", "item_tool_shapeless"),
                        NonNullList.of(
                                Ingredient.EMPTY,
                                Ingredient.of(hammerItem),
                                Ingredient.of(Items.IRON_INGOT)),
                        new ItemStack(Items.IRON_NUGGET)));
        var decodedToolItemRecipe = roundTripShapeless(
                helper, ResourceLocation.fromNamespaceAndPath("test", "item_tool_shapeless"), toolItemRecipe);
        helper.assertTrue(
                toolItemRecipe.getIngredients().get(0).getItems().length > 1,
                "server-side ToolShapelessRecipe must expand gt6ce:tool_hammer");
        helper.assertTrue(
                ingredientItems(toolItemRecipe.getIngredients().get(0))
                        .equals(ingredientItems(decodedToolItemRecipe.getIngredients().get(0))),
                "network-decoded ToolShapelessRecipe must preserve exact expanded tool item candidates");

        // 3. withExpandedTools skips expansion when the caller guarantees slots are already authoritative.
        var unexpanded = ToolShapelessRecipe.withExpandedTools(
                shapeless(
                        ResourceLocation.fromNamespaceAndPath("test", "pre_expanded_shapeless"),
                        NonNullList.of(Ingredient.EMPTY, Ingredient.of(hammerItem)),
                        new ItemStack(Items.IRON_NUGGET)),
                FormConversionSelector.NONE,
                "",
                "",
                false,
                FormConversionPlacement.FIXED);
        helper.assertTrue(
                ingredientItems(unexpanded.getIngredients().get(0)).equals(List.of(hammerItem)),
                "withExpandedTools must not re-run CraftingTools.expand");

        // 4. Every published ToolShapelessRecipe with tool candidates must keep identical per-slot candidates
        // before and after network round-trip (regression lock for client-side re-expansion divergence).
        var manager = helper.getLevel().getRecipeManager();
        int checked = 0;
        for (var entry : RecipeLookupCompat.entries(manager)) {
            var id = entry.id();
            var value = entry.recipe();
            if (!(value instanceof ToolShapelessRecipe published)) continue;
            if (!containsToolCandidate(published)) continue;
            var decoded = roundTripShapeless(helper, id, published);
            var serverSlots = published.getIngredients();
            var clientSlots = decoded.getIngredients();
            helper.assertTrue(
                    serverSlots.size() == clientSlots.size(),
                    "slot count mismatch after round-trip for " + id);
            for (int i = 0; i < serverSlots.size(); i++) {
                helper.assertTrue(
                        ingredientItems(serverSlots.get(i)).equals(ingredientItems(clientSlots.get(i))),
                        "tool candidates diverged after network round-trip for " + id + " slot " + i);
            }
            checked++;
        }
        helper.assertTrue(checked > 0, "expected published ToolShapelessRecipe rows containing tool candidates");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void tagGenerationTransitionAndClearCacheInvalidateToolCache(GameTestHelper helper) {
        var hammerTag = Ingredient.of(ItemTags.create(ResourceLocation.parse("forge:tools/hammer")));
        var hammerItem = Ingredient.of(GTToolItems.get(GTToolType.HARD_HAMMER));

        var beforeTag = CraftingTools.expand(hammerTag);
        var beforeItem = CraftingTools.expand(hammerItem);

        try (var generation = gregtech.engine.material.MaterialGeneration.begin()) {
            var duringTag = CraftingTools.expand(hammerTag);
            var duringItem = CraftingTools.expand(hammerItem);
            helper.assertTrue(duringTag != beforeTag, "forge tool tag cache must invalidate on new tag generation");
            helper.assertTrue(duringItem != beforeItem, "single tool item cache must invalidate on new tag generation");
        }

        var beforeClearTag = CraftingTools.expand(hammerTag);
        var beforeClearItem = CraftingTools.expand(hammerItem);
        CraftingTools.clearCache();
        helper.assertTrue(
                CraftingTools.expand(hammerTag) != beforeClearTag,
                "CraftingTools.clearCache must invalidate forge tool tag cache");
        helper.assertTrue(
                CraftingTools.expand(hammerItem) != beforeClearItem,
                "CraftingTools.clearCache must invalidate single tool item cache");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void unifiedCraftingCandidatesStayUniqueAfterSync(GameTestHelper helper) {
        var level = helper.getLevel();
        var fuels = Map.of("charcoal/gem", Items.CHARCOAL, "coal/gem", Items.COAL, "blaze/dusttiny", Items.BLAZE_POWDER);
        fuels.forEach((fuel, item) -> {
            var id = ResourceLocation.fromNamespaceAndPath("gt6ce", "vanilla/torch/" + fuel);
            var recipe = (ToolShapedRecipe) RecipeLookupCompat.byKey(level.getRecipeManager(), id);
            var synced = TestRecipeCompat.roundTripNetwork(ToolShapedRecipe.SERIALIZER, id, recipe, level.registryAccess());
            assertCandidate(helper, id, recipe, synced, 0, item);
        });
        for (int index : List.of(1, 2)) {
            var id = ResourceLocation.fromNamespaceAndPath("gt6ce", "tools/rolling_pin_" + index);
            var recipe = (GTToolPatternRecipe) RecipeLookupCompat.byKey(level.getRecipeManager(), id);
            var synced = TestRecipeCompat.roundTripNetwork(
                    GTToolRecipeSerializers.CRAFTING, id, recipe, level.registryAccess());
            for (int slot : List.of(2, 6)) assertCandidate(helper, id, recipe, synced, slot, Items.STICK);
        }
        helper.succeed();
    }

    private static void assertCandidate(
            GameTestHelper helper, ResourceLocation id, ToolShapedRecipe recipe, ToolShapedRecipe synced, int slot, Item item) {
        var items = ingredientItems(recipe.getIngredients().get(slot));
        helper.assertTrue(!items.isEmpty() && items.get(0) == item && java.util.Collections.frequency(items, item) == 1,
                id + " slot " + slot + " must start with a single " + item + ": " + items);
        helper.assertTrue(items.equals(ingredientItems(synced.getIngredients().get(slot))),
                id + " slot " + slot + " changed during recipe sync");
    }

    private static boolean containsToolCandidate(ToolShapelessRecipe recipe) {
        for (var ingredient : recipe.getIngredients()) {
            for (var stack : ingredient.getItems()) {
                if (stack.getItem() instanceof GTToolItem) return true;
            }
        }
        return false;
    }

    private static List<Item> ingredientItems(Ingredient ingredient) {
        var stacks = ingredient.getItems();
        var items = new ArrayList<Item>(stacks.length);
        for (var stack : stacks) items.add(stack.getItem());
        return items;
    }

    private static Ingredient customBlockTagIngredient() {
        return new BlockTagCraftingIngredient(BlockTags.LOGS).asIngredient();
    }

    private static ShapelessRecipe shapeless(
            ResourceLocation id, NonNullList<Ingredient> ingredients, ItemStack output) {
        return RecipeLookupCompat.shapeless(id, "", CraftingBookCategory.MISC, output, ingredients);
    }

    private static ToolShapelessRecipe roundTripShapeless(
            GameTestHelper helper, ResourceLocation id, ToolShapelessRecipe recipe) {
        return TestRecipeCompat.roundTripNetwork(
                ToolShapelessRecipe.SERIALIZER, id, recipe, helper.getLevel().registryAccess());
    }
}
