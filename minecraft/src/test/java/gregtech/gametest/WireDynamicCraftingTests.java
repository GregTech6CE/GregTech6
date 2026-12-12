package gregtech.gametest;

import com.google.gson.JsonElement;
import gregtech.content.block.misc.AdvancedCraftingTableBlockEntity;
import gregtech.content.data.CraftingBlueprintData;
import gregtech.content.data.MachineRecipeIngredients;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.material.Materials;
import gregtech.content.recipe.AutocraftingRecipes;
import gregtech.content.recipe.CraftingMaterialForms;
import gregtech.content.recipe.WireMergeCraftingRecipe;
import gregtech.content.recipe.WireSizeRules;
import gregtech.content.recipe.WireSplitCraftingRecipe;
import gregtech.content.registry.GTTechnological;
import gregtech.platform.Mc;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapelessRecipe;
//? if >=1.21.1 {
/*import com.mojang.serialization.JsonOps;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.crafting.Recipe;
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
        var access = level.registryAccess();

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
            if (WireSizeRules.isActiveBareWireMerge(id, recipe)) merge = (WireMergeCraftingRecipe) recipe;
            if (WireSizeRules.isActiveBareWireSplit(id, recipe)) split = (WireSplitCraftingRecipe) recipe;
        }

        helper.assertTrue(staticWireSizes == 0, "no static gt6ce:wire_sizes/* recipes remain (found " + staticWireSizes + ")");
        helper.assertTrue(merge != null, "gt6ce:wires/merge dynamic recipe is loaded");
        helper.assertTrue(split != null, "gt6ce:wires/split dynamic recipe is loaded");
        helper.assertFalse(merge.isAutocraftableByGT(), "wire merge remains non-autocraftable by GT autocrafter");
        helper.assertFalse(split.isAutocraftableByGT(), "wire split remains non-autocraftable by GT autocrafter");

        // Arbitrary same-family bare wire merges <= 16x succeed in 3x3, 2x2, and 9-slot grids.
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

        // Over 16x, >9 slots, mixed families, insulated cables, or wire + non-wire do not merge.
        assertNoCraft(helper, grid(3, 3, stack("wire_08_copper"), stack("wire_09_copper")), "sum > 16x");
        helper.assertTrue(
                WireSizeRules.matchMerge(Collections.nCopies(10, stack("wire_01_copper"))).isEmpty(),
                "10 slots exceed 9-slot wire merge limit");
        assertNoCraft(helper, grid(3, 3, stack("wire_01_copper"), stack("wire_01_tin")), "mixed wire families");
        assertNoCraft(helper, grid(3, 3, stack("cable_01_copper"), stack("cable_01_copper")), "insulated cables");
        assertNoCraft(helper, grid(3, 3, stack("wire_01_copper"), new ItemStack(Items.STICK)), "wire plus non-wire");

        // Any >1x bare wire splits to exact count of 1x bare wire regardless of grid slot position.
        assertCraft(helper, gridAtSlot(3, 3, 0, stack("wire_08_aluminium")), "wire_01_aluminium", 8);
        assertCraft(helper, gridAtSlot(3, 3, 8, stack("wire_08_aluminium")), "wire_01_aluminium", 8);
        assertCraft(helper, gridAtSlot(3, 3, 4, stack("wire_16_aluminium")), "wire_01_aluminium", 16);
        assertNoCraft(helper, grid(3, 3, stack("wire_01_aluminium")), "1x wire cannot split");
        assertNoCraft(helper, grid(3, 3, stack("cable_04_copper")), "insulated cable cannot split");

        // Third-party bare-wire recipe replacement deletes only recipes completely covered by dynamic rules.
        var coveredMerge = shapeless(
                stack("wire_03_copper"), Ingredient.of(item("wire_01_copper")), Ingredient.of(item("wire_02_copper")));
        var coveredSplit = shapeless(new ItemStack(item("wire_01_copper"), 4), Ingredient.of(item("wire_04_copper")));
        var mergeDisabled = new WireSizeRules.ActiveDynamicRecipes(false, true);
        var splitDisabled = new WireSizeRules.ActiveDynamicRecipes(true, false);
        helper.assertTrue(
                CraftingMaterialForms.replaces(coveredMerge, access),
                "exact covered merge recipe is replaced");
        helper.assertFalse(
                CraftingMaterialForms.replaces(coveredMerge, access, false, mergeDisabled),
                "third-party merge recipe is preserved when dynamic merge is disabled");
        helper.assertTrue(
                CraftingMaterialForms.replaces(coveredMerge, access, false, splitDisabled),
                "third-party merge recipe is still replaced when only dynamic split is disabled");
        helper.assertFalse(
                CraftingMaterialForms.replaces(
                        shapelessWithKeptInput(
                                stack("wire_03_aluminium"),
                                Ingredient.of(item("wire_01_aluminium")),
                                Ingredient.of(item("wire_02_aluminium"))),
                        access),
                "custom shapeless subclass with kept-ingredient leftovers is preserved");
        helper.assertFalse(
                CraftingMaterialForms.replaces(
                        shapeless(
                                new ItemStack(item("wire_03_copper"), 2),
                                Ingredient.of(item("wire_01_copper")),
                                Ingredient.of(item("wire_02_copper"))),
                        access),
                "third-party merge recipe with count > 1 is preserved");
        helper.assertFalse(
                CraftingMaterialForms.replaces(
                        shapeless(
                                stack("wire_03_copper"),
                                Ingredient.of(item("wire_01_copper"), item("wire_01_annealed_copper")),
                                Ingredient.of(item("wire_02_copper"))),
                        access),
                "third-party merge recipe with mixed-family candidates is preserved");
        helper.assertTrue(
                CraftingMaterialForms.replaces(coveredSplit, access),
                "exact covered split recipe is replaced");
        helper.assertFalse(
                CraftingMaterialForms.replaces(coveredSplit, access, false, splitDisabled),
                "third-party split recipe is preserved when dynamic split is disabled");
        helper.assertTrue(
                CraftingMaterialForms.replaces(coveredSplit, access, false, mergeDisabled),
                "third-party split recipe is still replaced when only dynamic merge is disabled");
        helper.assertFalse(
                WireSizeRules.isActiveBareWireMerge(WireSizeRules.MERGE_RECIPE_ID, coveredMerge),
                "plain recipe overriding gt6ce:wires/merge does not count as active dynamic merge");
        helper.assertFalse(
                WireSizeRules.isActiveBareWireSplit(WireSizeRules.SPLIT_RECIPE_ID, coveredSplit),
                "plain recipe overriding gt6ce:wires/split does not count as active dynamic split");
        helper.assertTrue(
                java.util.Map.of("tag", "gt6ce:crafting_inputs/plates/iron")
                        .equals(MachineRecipeIngredients.resolve("mat:plate@Iron", Materials.Iron, 1)),
                "machine ingredient uses #gt6ce:crafting_inputs/ for 1:1 equivalent material forms");
        helper.assertTrue(
                java.util.Map.of("tag", "gt6ce:ore_raw/iron")
                        .equals(MachineRecipeIngredients.resolve("mat:oreRaw@Iron", Materials.Iron, 1)),
                "machine ingredient stays on #gt6ce: for export-only broad groups");
        helper.assertFalse(
                CraftingMaterialForms.replaces(
                        shapeless(new ItemStack(item("wire_01_copper"), 8), Ingredient.of(item("wire_04_copper"))),
                        access),
                "third-party split recipe with mismatched count is preserved");
        helper.assertFalse(
                CraftingMaterialForms.replaces(
                        shapeless(new ItemStack(item("wire_02_copper"), 2), Ingredient.of(item("wire_04_copper"))),
                        access),
                "third-party non-1x split recipe is preserved");

        // Machine automation recipes (Loom / Unboxinator) retain concrete bare-wire rows.
        var loomWire = MachineRecipeMaps.Loom.findRecipe(
                List.of(new ItemStack(item("wire_01_copper"), 4), new ItemStack(GTTechnological.selectorTag(4))),
                List.of(),
                false,
                2,
                1);
        helper.assertTrue(
                loomWire != null && loomWire.getOutput(0).is(item("wire_04_copper")),
                "Loom retains copper wire bundling recipe");
        var unboxWire = MachineRecipeMaps.Unboxinator.findRecipe(
                List.of(stack("wire_04_copper")), List.of(), false, 1, 1);
        helper.assertTrue(
                unboxWire != null
                        && unboxWire.getOutput(0).is(item("wire_01_copper"))
                        && unboxWire.getOutput(0).getCount() == 4,
                "Unboxinator retains copper wire unbundling recipe");

        // End-to-end GT autocrafter lookup rejects both wire merge and wire split blueprints.
        ItemStack mergeBlueprint = blueprint(level, stack("wire_01_copper"), stack("wire_02_copper"));
        ItemStack[] mergePattern = AutocraftingRecipes.blueprint(level, null, mergeBlueprint);
        helper.assertTrue(
                mergePattern.length == 9
                        && mergePattern[0].is(item("wire_01_copper"))
                        && mergePattern[1].is(item("wire_02_copper"))
                        && mergePattern[2].isEmpty(),
                "wire merge blueprint preserves exact input slots");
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
        ItemStack[] splitPattern = AutocraftingRecipes.blueprint(level, null, splitBlueprint);
        helper.assertTrue(
                splitPattern.length == 9
                        && splitPattern[0].is(item("wire_04_aluminium"))
                        && splitPattern[1].isEmpty(),
                "wire split blueprint preserves exact input slot");
        helper.assertTrue(
                AutocraftingRecipes.find(level, null, splitBlueprint, List.of(stack("wire_04_aluminium")), List.of())
                        == null,
                "GT autocrafter rejects wire split recipe");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void advancedCraftingTableKeepsCustomWirePriorityAcrossMaterialSwitches(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId("advanced_crafting_table")).defaultBlockState());
        var table = (AdvancedCraftingTableBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(table != null, "advanced crafting table placed");

        ResourceLocation customId = ResourceLocation.fromNamespaceAndPath("testpack", "lead_join");
        ShapelessRecipe customLead = shapeless(
                customId,
                new ItemStack(item("wire_03_lead"), 2),
                Ingredient.of(item("wire_01_lead")),
                Ingredient.of(item("wire_02_lead")));
//? if >=1.21.1 {
        /*List<RecipeHolder<?>> original = List.copyOf(manager.getRecipes());
        var updated = new ArrayList<RecipeHolder<?>>(original.size() + 1);
        updated.add(new RecipeHolder<>(customId, customLead));
        updated.addAll(original);
*///?} else {
        List<Recipe<?>> original = List.copyOf(manager.getRecipes());
        var updated = new ArrayList<Recipe<?>>(original.size() + 1);
        updated.add(customLead);
        updated.addAll(original);
//?}
        manager.replaceRecipes(updated);
        try {
            table.items().setStackInSlot(21, stack("wire_01_lead"));
            table.items().setStackInSlot(22, stack("wire_02_lead"));
            ItemStack firstLeadPreview = table.preview();
            ItemStack firstLeadOut = table.craftOutput();
            helper.assertTrue(
                    firstLeadPreview.is(item("wire_03_lead"))
                            && firstLeadPreview.getCount() == 2
                            && firstLeadOut.is(item("wire_03_lead"))
                            && firstLeadOut.getCount() == 2,
                    "initial custom lead recipe produces 2x 3x lead wire, got " + firstLeadPreview + " / " + firstLeadOut);

            table.items().setStackInSlot(21, stack("wire_01_copper"));
            table.items().setStackInSlot(22, stack("wire_02_copper"));
            ItemStack copperPreview = table.preview();
            ItemStack copperOut = table.craftOutput();
            helper.assertTrue(
                    copperPreview.is(item("wire_03_copper"))
                            && copperPreview.getCount() == 1
                            && copperOut.is(item("wire_03_copper"))
                            && copperOut.getCount() == 1,
                    "copper merge produces 1x 3x copper wire, got " + copperPreview + " / " + copperOut);

            table.items().setStackInSlot(21, stack("wire_01_lead"));
            table.items().setStackInSlot(22, stack("wire_02_lead"));
            ItemStack secondLeadPreview = table.preview();
            ItemStack secondLeadOut = table.craftOutput();
            helper.assertTrue(
                    secondLeadPreview.is(item("wire_03_lead"))
                            && secondLeadPreview.getCount() == 2
                            && secondLeadOut.is(item("wire_03_lead"))
                            && secondLeadOut.getCount() == 2,
                    "returning to custom lead recipe still produces 2x 3x lead wire (not preempted by cached gt6ce:wires/merge), got "
                            + secondLeadPreview + " / " + secondLeadOut);
        } finally {
            manager.replaceRecipes(original);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void formConversionAndHandRecipesEmitSingleTagWithoutDuplicateItems(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        int checked = 0;
        CraftingRecipe copperPlateTiny = null;
        CraftingRecipe smallSteelAxle = null;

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
            if (path.equals("hand_material/craft/plate_tiny/copper")) copperPlateTiny = recipe;
            if (path.equals("hand/axle/axle_steel_1")) smallSteelAxle = recipe;
            if (!path.startsWith("form_conversion/")
                    && !path.startsWith("hand_material/")
                    && !path.startsWith("hand/axle/")
                    && !path.startsWith("hand/storage/")
                    && !path.startsWith("hand/cell/")
                    && !path.startsWith("machines/basic/")) {
                continue;
            }
            for (Ingredient ingredient : recipe.getIngredients()) {
                if (ingredient.isEmpty()) continue;
                ItemStack[] candidates = ingredient.getItems();
                helper.assertTrue(candidates.length > 0, "non-empty bound candidates in " + id);
                var seen = new HashSet<Item>();
                for (ItemStack candidate : candidates) {
                    if (candidate.isEmpty()) continue;
                    helper.assertTrue(
                            seen.add(candidate.getItem()),
                            "duplicate candidate " + BuiltInRegistries.ITEM.getKey(candidate.getItem()) + " in " + id);
                }
            }
            checked++;
        }
        helper.assertTrue(checked > 50, "checked form_conversion/hand_material/axle recipes (found " + checked + ")");
        helper.assertTrue(copperPlateTiny != null, "found gt6ce:hand_material/craft/plate_tiny/copper");
        helper.assertTrue(smallSteelAxle != null, "found gt6ce:hand/axle/axle_steel_1");

        // Verify representative recipes serialize to the single acyclic consumer tag and match native forms.
        assertRecipeHasSingleTagIngredient(
                helper, copperPlateTiny, "gt6ce:crafting_inputs/plates/copper", stack("plate_copper"));
        assertRecipeHasSingleTagIngredient(
                helper, smallSteelAxle, "gt6ce:crafting_inputs/rods/steel", stack("stick_steel"));

        // Verify the consumer tags are bound live in the registry and include GT's native items.
        var copperTag = ItemTags.create(ResourceLocation.fromNamespaceAndPath("gt6ce", "crafting_inputs/plates/copper"));
        var steelTag = ItemTags.create(ResourceLocation.fromNamespaceAndPath("gt6ce", "crafting_inputs/rods/steel"));
        helper.assertTrue(stack("plate_copper").is(copperTag), "plate_copper is bound in gt6ce:crafting_inputs/plates/copper");
        helper.assertTrue(stack("stick_steel").is(steelTag), "stick_steel is bound in gt6ce:crafting_inputs/rods/steel");
        helper.succeed();
    }

    private static void assertRecipeHasSingleTagIngredient(
            GameTestHelper helper, CraftingRecipe recipe, String expectedTag, ItemStack expectedMember) {
        boolean matchedTag = false;
        for (Ingredient ingredient : recipe.getIngredients()) {
            if (ingredient.isEmpty() || !ingredient.test(expectedMember)) continue;
            JsonElement json = serializeIngredient(ingredient);
            if (json.isJsonObject()
                    && json.getAsJsonObject().has("tag")
                    && expectedTag.equals(json.getAsJsonObject().get("tag").getAsString())) {
                matchedTag = true;
                break;
            }
        }
        helper.assertTrue(
                matchedTag,
                "expected single-tag ingredient #" + expectedTag + " matching " + expectedMember);
    }

    private static JsonElement serializeIngredient(Ingredient ingredient) {
//? if >=1.21.1 {
        /*return Ingredient.CODEC.encodeStart(JsonOps.INSTANCE, ingredient).getOrThrow();
*///?} else {
        return ingredient.toJson();
//?}
    }

    private static ShapelessRecipe shapeless(ItemStack result, Ingredient... inputs) {
        return shapeless(ResourceLocation.fromNamespaceAndPath("testpack", "wire_test"), result, inputs);
    }

    private static ShapelessRecipe shapeless(ResourceLocation id, ItemStack result, Ingredient... inputs) {
        NonNullList<Ingredient> list = NonNullList.create();
        Collections.addAll(list, inputs);
//? if >=1.21.1 {
        /*return new ShapelessRecipe("", CraftingBookCategory.MISC, result, list);
*///?} else {
        return new ShapelessRecipe(id, "", CraftingBookCategory.MISC, result, list);
//?}
    }

    /** Custom ShapelessRecipe subclass simulating KubeJS keepIngredient leftovers. */
    private static ShapelessRecipe shapelessWithKeptInput(ItemStack result, Ingredient... inputs) {
        NonNullList<Ingredient> list = NonNullList.create();
        Collections.addAll(list, inputs);
//? if >=1.21.1 {
        /*return new ShapelessRecipe("", CraftingBookCategory.MISC, result, list) {
            @Override
            public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
                var remaining = NonNullList.withSize(input.size(), ItemStack.EMPTY);
                if (input.size() > 0) remaining.set(0, input.getItem(0).copyWithCount(1));
                return remaining;
            }
        };
*///?} else {
        return new ShapelessRecipe(
                ResourceLocation.fromNamespaceAndPath("testpack", "wire_keep"),
                "",
                CraftingBookCategory.MISC,
                result,
                list) {
            @Override
            public NonNullList<ItemStack> getRemainingItems(CraftingContainer input) {
                var remaining = NonNullList.withSize(input.getContainerSize(), ItemStack.EMPTY);
                if (input.getContainerSize() > 0) remaining.set(0, input.getItem(0).copyWithCount(1));
                return remaining;
            }
        };
//?}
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
