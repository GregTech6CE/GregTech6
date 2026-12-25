package gregtech.gametest;

import gregtech.content.block.misc.AdvancedCraftingTableBlockEntity;
import gregtech.content.data.CraftingBlueprintData;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.item.GTToolItem;
import gregtech.content.material.Materials;
import gregtech.content.recipe.AdvancedCraftingRecipeReload;
import gregtech.content.recipe.AutocraftingRecipes;
import gregtech.content.recipe.ToolShapelessRecipe;
import gregtech.content.recipe.WireMergeCraftingRecipe;
import gregtech.content.recipe.WireSizeRules;
import gregtech.content.recipe.WireSplitCraftingRecipe;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTTechnological;
import gregtech.engine.tool.GTToolType;
import gregtech.bridge.platform.Mc;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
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
import net.minecraft.world.level.Level;
//? if >=1.21.1 {
/*import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** End-to-end GameTests for dynamic bare-wire merge/split recipes. */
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
            if (WireSizeRules.MERGE_RECIPE_ID.equals(id) && recipe instanceof WireMergeCraftingRecipe wireMerge) {
                merge = wireMerge;
            }
            if (WireSizeRules.SPLIT_RECIPE_ID.equals(id) && recipe instanceof WireSplitCraftingRecipe wireSplit) {
                split = wireSplit;
            }
        }

        helper.assertTrue(
                staticWireSizes == 0, "no static gt6ce:wire_sizes/* recipes remain (found " + staticWireSizes + ")");
        helper.assertTrue(merge != null, "gt6ce:wires/merge dynamic recipe is loaded");
        helper.assertTrue(split != null, "gt6ce:wires/split dynamic recipe is loaded");

        // Arbitrary same-family bare wire merges <= 16x succeed in 3x3, 2x2, and 9-slot grids.
        assertCraft(
                helper,
                grid(
                        3,
                        3,
                        stack("wire_01_copper"),
                        stack("wire_02_copper"),
                        stack("wire_02_copper"),
                        stack("wire_03_copper")),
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

        // End-to-end GT autocrafter lookup supports both wire merge and wire split blueprints.
        ItemStack mergeBlueprint = blueprint(level, stack("wire_01_copper"), stack("wire_02_copper"));
        ItemStack[] mergePattern = AutocraftingRecipes.blueprint(level, null, mergeBlueprint);
        helper.assertTrue(
                mergePattern.length == 9
                        && mergePattern[0].is(item("wire_01_copper"))
                        && mergePattern[1].is(item("wire_02_copper"))
                        && mergePattern[2].isEmpty(),
                "wire merge blueprint preserves exact input slots");
        var mergeAuto = AutocraftingRecipes.find(
                level,
                null,
                mergeBlueprint,
                List.of(stack("wire_01_copper"), stack("wire_02_copper")),
                List.of());
        helper.assertTrue(
                mergeAuto != null
                        && mergeAuto.getOutput(0).is(item("wire_03_copper"))
                        && mergeAuto.getOutput(0).getCount() == 1,
                "GT autocrafter produces 1x wire_03_copper from wire merge blueprint");

        ItemStack splitBlueprint = blueprint(level, stack("wire_04_aluminium"));
        ItemStack[] splitPattern = AutocraftingRecipes.blueprint(level, null, splitBlueprint);
        helper.assertTrue(
                splitPattern.length == 9
                        && splitPattern[0].is(item("wire_04_aluminium"))
                        && splitPattern[1].isEmpty(),
                "wire split blueprint preserves exact input slot");
        var splitAuto = AutocraftingRecipes.find(
                level, null, splitBlueprint, List.of(stack("wire_04_aluminium")), List.of());
        helper.assertTrue(
                splitAuto != null
                        && splitAuto.getOutput(0).is(item("wire_01_aluminium"))
                        && splitAuto.getOutput(0).getCount() == 4,
                "GT autocrafter produces 4x wire_01_aluminium from wire split blueprint");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void shapelessWireAlternativesMatchInAnySlot(GameTestHelper helper) {
        var recipe = new ToolShapelessRecipe(shapeless(
                Mc.gregtechId("test/wire_and_redstone"),
                new ItemStack(Items.REPEATER),
                Ingredient.of(item("wire_01_tin"), item("wire_01_copper")),
                Ingredient.of(Items.REDSTONE)));
        var redstone = new ItemStack(Items.REDSTONE);
        var copper = stack("wire_01_copper");
        var reversed = grid(2, 2, ItemStack.EMPTY, redstone, copper);
        var noRedstone = grid(2, 2, stack("wire_01_tin"), copper);
        var noWire = grid(2, 2, redstone, redstone.copy());
        Predicate<TransientCraftingContainer> matches =
//? if >=1.21.1 {
                /*input -> recipe.matches(input.asCraftInput(), helper.getLevel());
*///?} else {
                input -> recipe.matches(input, helper.getLevel());
//?}
        helper.assertTrue(matches.test(reversed), "second wire alternative matches after redstone and an empty slot");
        helper.assertFalse(matches.test(noRedstone), "two wire alternatives cannot replace the required redstone");
        helper.assertFalse(matches.test(noWire), "redstone alone cannot supply the wire");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void autocrafterSupportsFormConversionsAndToolTipRecipes(GameTestHelper helper) {
        var level = helper.getLevel();

        // 1ToY form conversion respects exact blueprint slot position (slot 0 -> 9 nuggets, slot 1 -> 4 chunks).
        ItemStack ingotSlot0 = blueprintAt(level, 0, new ItemStack(Items.IRON_INGOT));
        var nuggetAuto =
                AutocraftingRecipes.find(level, null, ingotSlot0, List.of(new ItemStack(Items.IRON_INGOT)), List.of());
        helper.assertTrue(
                nuggetAuto != null
                        && nuggetAuto.getOutput(0).is(Items.IRON_NUGGET)
                        && nuggetAuto.getOutput(0).getCount() == 9,
                "GT autocrafter unpacks slot-0 iron ingot to 9 iron nuggets");

        ItemStack ingotSlot1 = blueprintAt(level, 1, new ItemStack(Items.IRON_INGOT));
        ItemStack ironChunk = GTItems.getStack(MaterialPrefix.chunkGt, Materials.Iron, 1);
        var chunkAuto =
                AutocraftingRecipes.find(level, null, ingotSlot1, List.of(new ItemStack(Items.IRON_INGOT)), List.of());
        helper.assertTrue(
                chunkAuto != null
                        && chunkAuto.getOutput(0).is(ironChunk.getItem())
                        && chunkAuto.getOutput(0).getCount() == 4,
                "GT autocrafter unpacks slot-1 iron ingot to 4 iron chunks");

        // XToY form conversion works in GT autocrafter.
        ItemStack nineNuggets = blueprint(
                level,
                new ItemStack(Items.IRON_NUGGET),
                new ItemStack(Items.IRON_NUGGET),
                new ItemStack(Items.IRON_NUGGET),
                new ItemStack(Items.IRON_NUGGET),
                new ItemStack(Items.IRON_NUGGET),
                new ItemStack(Items.IRON_NUGGET),
                new ItemStack(Items.IRON_NUGGET),
                new ItemStack(Items.IRON_NUGGET),
                new ItemStack(Items.IRON_NUGGET));
        var ingotAuto = AutocraftingRecipes.find(
                level, null, nineNuggets, List.of(new ItemStack(Items.IRON_NUGGET, 9)), List.of());
        helper.assertTrue(
                ingotAuto != null
                        && ingotAuto.getOutput(0).is(Items.IRON_INGOT)
                        && ingotAuto.getOutput(0).getCount() == 1,
                "GT autocrafter compacts 9 iron nuggets to 1 iron ingot");

        // Food slicing accepts robot arm blade tip (catalyst) and single-use blade (consumed), while still rejecting hand knives.
        ItemStack bladeTip = stack("robot_arm_blade_tip");
        ItemStack tomato = stack("tomato");
        ItemStack sliceTipBlueprint = blueprint(level, bladeTip, tomato);
        var sliceAuto = AutocraftingRecipes.find(
                level, null, sliceTipBlueprint, List.of(bladeTip.copy(), tomato.copy()), List.of());
        helper.assertTrue(
                sliceAuto != null
                        && sliceAuto.getOutput(0).is(item("tomato_slice"))
                        && sliceAuto.getOutput(0).getCount() == 4,
                "GT autocrafter slices tomato with robot arm blade tip");
        helper.assertTrue(
                hasCatalyst(sliceAuto, item("robot_arm_blade_tip")),
                "robot arm blade tip remains an infinite catalyst in autocrafter");

        ItemStack singleUseBlade = stack("single_use_blade");
        ItemStack sliceSingleUseBlueprint = blueprint(level, singleUseBlade, tomato);
        var sliceSingleUseAuto = AutocraftingRecipes.find(
                level, null, sliceSingleUseBlueprint, List.of(singleUseBlade.copy(), tomato.copy()), List.of());
        helper.assertTrue(
                sliceSingleUseAuto != null
                        && sliceSingleUseAuto.getOutput(0).is(item("tomato_slice"))
                        && sliceSingleUseAuto.getOutput(0).getCount() == 4,
                "GT autocrafter slices tomato with single-use blade");
        helper.assertTrue(
                !hasCatalyst(sliceSingleUseAuto, item("single_use_blade")),
                "single-use blade is consumed rather than treated as an infinite catalyst");

        ItemStack handKnife = GTToolItem.create(GTToolType.KNIFE, Materials.Steel, Materials.Steel);
        ItemStack sliceHandBlueprint = blueprint(level, handKnife, tomato);
        helper.assertTrue(
                AutocraftingRecipes.find(
                                level, null, sliceHandBlueprint, List.of(handKnife.copy(), tomato.copy()), List.of())
                        == null,
                "GT autocrafter still rejects hand tools in blueprints");

        // Hazmat armor accepts robot arm tool tips as catalysts.
        ItemStack rubberPlate = GTItems.getStack(MaterialPrefix.plate, Materials.Rubber, 1);
        ItemStack fileTip = stack("robot_arm_file_tip");
        ItemStack cutterTip = stack("robot_arm_cutter_tip");
        ItemStack bootsBlueprint = blueprint(
                level,
                rubberPlate,
                fileTip,
                rubberPlate,
                rubberPlate,
                cutterTip,
                rubberPlate);
        var bootsAuto = AutocraftingRecipes.find(
                level,
                null,
                bootsBlueprint,
                List.of(rubberPlate.copyWithCount(4), fileTip.copy(), cutterTip.copy()),
                List.of());
        helper.assertTrue(
                bootsAuto != null
                        && bootsAuto.getOutput(0).is(item("biochemgas_suit_boots"))
                        && bootsAuto.getOutput(0).getCount() == 1,
                "GT autocrafter crafts biochemgas suit boots with robot arm tool tips");
        helper.assertTrue(
                hasCatalyst(bootsAuto, item("robot_arm_file_tip"))
                        && hasCatalyst(bootsAuto, item("robot_arm_cutter_tip")),
                "robot arm file and cutter tips remain infinite catalysts in autocrafter");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void autocrafterPreservesRecipeManagerOrderAcrossMachines(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();

        // Dynamic form_conversion serves irreducible XToY rows while gcd > 1 integer multiples stay pruned.
        helper.assertTrue(
                gregtech.content.recipe.FormConversionRules.isActive(manager),
                "dynamic gt6ce:form_conversion recipe is loaded");
        helper.assertTrue(
                gregtech.content.recipe.FormConversionRules.entriesForInput(new ItemStack(Items.COPPER_INGOT)).stream()
                        .anyMatch(e -> e.conversion().inputCount() == 2 && e.conversion().output().equals("billet")),
                "irreducible 2 copper ingot -> 3 billet conversion remains active");
        helper.assertTrue(
                gregtech.content.recipe.FormConversionRules.entriesForInput(
                                GTItems.getStack(MaterialPrefix.dustSmall, Materials.Iron, 1))
                        .stream()
                        .anyMatch(e -> e.conversion().inputCount() == 4 && e.conversion().output().equals("dust")),
                "irreducible 4 iron small dust -> 1 dust conversion remains active");
        helper.assertTrue(
                gregtech.content.recipe.FormConversionRules.entriesForInput(new ItemStack(Items.COPPER_INGOT)).stream()
                        .noneMatch(e -> e.conversion().inputCount() == 3 || e.conversion().inputCount() == 6),
                "gcd > 1 integer-multiple form conversions are pruned");

//? if >=1.21.1 {
        /*// Irreducible 2-copper-ingot conversion stays active, while pruned 3/6-ingot multiples
        // no longer exist to compete with minecraft:lightning_rod or minecraft:copper_door.
        ItemStack copperIngot = new ItemStack(Items.COPPER_INGOT);
        ItemStack copperBillet = GTItems.getStack(MaterialPrefix.billet, Materials.Copper, 1);
        ItemStack pairCopper = blueprintGrid(
                level,
                copperIngot,
                ItemStack.EMPTY,
                ItemStack.EMPTY,
                ItemStack.EMPTY,
                copperIngot,
                ItemStack.EMPTY,
                ItemStack.EMPTY,
                ItemStack.EMPTY,
                ItemStack.EMPTY);
        var pairAuto = AutocraftingRecipes.find(
                level, null, pairCopper, List.of(new ItemStack(Items.COPPER_INGOT, 2)), List.of());
        helper.assertTrue(
                pairAuto != null
                        && pairAuto.getOutput(0).is(copperBillet.getItem())
                        && pairAuto.getOutput(0).getCount() == 3,
                "2 copper ingots convert to 3 copper billets, got "
                        + (pairAuto == null ? "null" : pairAuto.getOutput(0)));

        ItemStack diagonalCopper = blueprintGrid(
                level,
                copperIngot,
                ItemStack.EMPTY,
                ItemStack.EMPTY,
                ItemStack.EMPTY,
                copperIngot,
                ItemStack.EMPTY,
                ItemStack.EMPTY,
                ItemStack.EMPTY,
                copperIngot);
        var nuggetAuto = AutocraftingRecipes.find(
                level, null, diagonalCopper, List.of(new ItemStack(Items.COPPER_INGOT, 3)), List.of());
        helper.assertTrue(
                nuggetAuto == null,
                "pruned 3 copper ingots -> 27 nuggets conversion must not match, got "
                        + (nuggetAuto == null ? "null" : nuggetAuto.getOutput(0)));

        ItemStack columnCopper = blueprintGrid(
                level,
                copperIngot,
                ItemStack.EMPTY,
                ItemStack.EMPTY,
                copperIngot,
                ItemStack.EMPTY,
                ItemStack.EMPTY,
                copperIngot,
                ItemStack.EMPTY,
                ItemStack.EMPTY);
        var rodAuto = AutocraftingRecipes.find(
                level, null, columnCopper, List.of(new ItemStack(Items.COPPER_INGOT, 3)), List.of());
        helper.assertTrue(
                rodAuto != null
                        && rodAuto.getOutput(0).is(Items.LIGHTNING_ROD)
                        && rodAuto.getOutput(0).getCount() == 1,
                "3 copper ingots in lightning rod layout must still craft 1 lightning rod, got "
                        + (rodAuto == null ? "null" : rodAuto.getOutput(0)));

        ItemStack billetCopper = blueprintGrid(
                level,
                copperIngot,
                copperIngot,
                copperIngot,
                copperIngot,
                ItemStack.EMPTY,
                ItemStack.EMPTY,
                copperIngot,
                ItemStack.EMPTY,
                copperIngot);
        var billetAuto = AutocraftingRecipes.find(
                level, null, billetCopper, List.of(new ItemStack(Items.COPPER_INGOT, 6)), List.of());
        helper.assertTrue(
                billetAuto == null,
                "pruned 6 copper ingots -> 9 billets conversion must not match, got "
                        + (billetAuto == null ? "null" : billetAuto.getOutput(0)));

        ItemStack doorCopper = blueprintGrid(
                level,
                copperIngot,
                copperIngot,
                ItemStack.EMPTY,
                copperIngot,
                copperIngot,
                ItemStack.EMPTY,
                copperIngot,
                copperIngot,
                ItemStack.EMPTY);
        var doorAuto = AutocraftingRecipes.find(
                level, null, doorCopper, List.of(new ItemStack(Items.COPPER_INGOT, 6)), List.of());
        // AutocraftingRules.optimize reduces 6 ingots -> 3 copper doors by GCD 3 to 2 ingots -> 1 door.
        helper.assertTrue(
                doorAuto != null
                        && doorAuto.getOutput(0).is(Items.COPPER_DOOR)
                        && doorAuto.getOutput(0).getCount() == 1,
                "6 copper ingots in copper door layout must still craft copper door (GCD-reduced 1), got "
                        + (doorAuto == null ? "null" : doorAuto.getOutput(0)));
*///?}

        // On both 1.20.1 HashMap and 1.21.1 ImmutableMultimap, replace the head crafting recipe key
        // with a custom lead wire merge so it deterministically precedes gt6ce:wires/merge.
        ResourceLocation headId = null;
        for (var entry : manager.getAllRecipesFor(RecipeType.CRAFTING)) {
//? if >=1.21.1 {
            /*ResourceLocation id = entry.id();
*///?} else {
            ResourceLocation id = entry.getId();
//?}
            if (WireSizeRules.MERGE_RECIPE_ID.equals(id) || WireSizeRules.SPLIT_RECIPE_ID.equals(id)) {
                continue;
            }
            headId = id;
            break;
        }
        helper.assertTrue(headId != null, "found head crafting recipe slot for priority check");
        ShapelessRecipe customLead = shapeless(
                headId,
                new ItemStack(item("wire_03_lead"), 2),
                Ingredient.of(item("wire_01_lead")),
                Ingredient.of(item("wire_02_lead")));
//? if >=1.21.1 {
        /*List<RecipeHolder<?>> original = List.copyOf(manager.getRecipes());
        var updated = new ArrayList<RecipeHolder<?>>(original.size());
        updated.add(new RecipeHolder<>(headId, customLead));
        for (var holder : original) {
            if (!headId.equals(holder.id())) updated.add(holder);
        }
*///?} else {
        List<Recipe<?>> original = List.copyOf(manager.getRecipes());
        var updated = new ArrayList<Recipe<?>>(original.size());
        for (var existing : original) {
            updated.add(headId.equals(existing.getId()) ? customLead : existing);
        }
//?}
        manager.replaceRecipes(updated);
        try {
            ItemStack copperBlueprint = blueprint(level, stack("wire_01_copper"), stack("wire_02_copper"));
            var copperAuto = AutocraftingRecipes.find(
                    level,
                    null,
                    copperBlueprint,
                    List.of(stack("wire_01_copper"), stack("wire_02_copper")),
                    List.of());
            helper.assertTrue(
                    copperAuto != null
                            && copperAuto.getOutput(0).is(item("wire_03_copper"))
                            && copperAuto.getOutput(0).getCount() == 1,
                    "copper wire merge produces 1x wire_03_copper");

            ItemStack leadBlueprint = blueprint(level, stack("wire_01_lead"), stack("wire_02_lead"));
            var leadAuto = AutocraftingRecipes.find(
                    level, null, leadBlueprint, List.of(stack("wire_01_lead"), stack("wire_02_lead")), List.of());
            helper.assertTrue(
                    leadAuto != null
                            && leadAuto.getOutput(0).is(item("wire_03_lead"))
                            && leadAuto.getOutput(0).getCount() == 2,
                    "autocrafter lead merge must preserve head-priority recipe (expected 2x wire_03_lead, got "
                            + (leadAuto == null ? "null" : leadAuto.getOutput(0))
                            + ")");
        } finally {
            manager.replaceRecipes(original);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void advancedCraftingTableDoesNotStickSpecialWireRecipeAcrossSwitches(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId("advanced_crafting_table")).defaultBlockState());
        var table = (AdvancedCraftingTableBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(table != null, "advanced crafting table placed");

        // Place an explicit recipe ahead of gt6ce:wires/merge to verify AdvancedCraftingTable does not
        // cache isSpecial() wire recipes as lastRecipeId across material switches.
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
            table.items().setStackInSlot(21, stack("wire_01_copper"));
            table.items().setStackInSlot(22, stack("wire_02_copper"));
            ItemStack copperOut = table.craftOutput();
            helper.assertTrue(
                    copperOut.is(item("wire_03_copper")) && copperOut.getCount() == 1,
                    "copper merge produces 1x 3x copper wire, got " + copperOut);

            // Switch to 1x + 2x lead; must not reuse cached gt6ce:wires/merge if lead recipe wins in manager order.
            table.items().setStackInSlot(21, stack("wire_01_lead"));
            table.items().setStackInSlot(22, stack("wire_02_lead"));
            var leadGrid = grid(3, 3, stack("wire_01_lead"), stack("wire_02_lead"));
//? if >=1.21.1 {
            /*ItemStack expectedLead = manager.getRecipeFor(RecipeType.CRAFTING, leadGrid.asCraftInput(), level)
                    .map(h -> h.value().assemble(leadGrid.asCraftInput(), level.registryAccess()))
                    .orElse(ItemStack.EMPTY);
*///?} else {
            ItemStack expectedLead = manager.getRecipeFor(RecipeType.CRAFTING, leadGrid, level)
                    .map(r -> r.assemble(leadGrid, level.registryAccess()))
                    .orElse(ItemStack.EMPTY);
//?}
            ItemStack tableLeadOut = table.craftOutput();
            helper.assertTrue(
                    ItemStack.matches(expectedLead, tableLeadOut),
                    "table output matches fresh RecipeManager lookup (expected "
                            + expectedLead
                            + ", got "
                            + tableLeadOut
                            + ")");
        } finally {
            manager.replaceRecipes(original);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void dynamicWireMatchesPerformZeroSecondaryRecipeScans(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId("advanced_crafting_table")).defaultBlockState());
        var table = (AdvancedCraftingTableBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(table != null, "advanced crafting table placed");

        var probeCalls = new AtomicInteger();
        // Replace the very first ordinary crafting recipe in RecipeManager's current iteration
        // order with a counting probe under the same key so every full scan from the head hits
        // probeCalls on both 1.20.1 HashMap and 1.21.1 ImmutableMultimap orderings.
        ResourceLocation fireworkId = ResourceLocation.fromNamespaceAndPath("minecraft", "firework_rocket");
        ResourceLocation probeId = null;
        for (var entry : manager.getAllRecipesFor(RecipeType.CRAFTING)) {
//? if >=1.21.1 {
            /*ResourceLocation id = entry.id();
*///?} else {
            ResourceLocation id = entry.getId();
//?}
            if (WireSizeRules.MERGE_RECIPE_ID.equals(id)
                    || WireSizeRules.SPLIT_RECIPE_ID.equals(id)
                    || fireworkId.equals(id)) {
                continue;
            }
            probeId = id;
            break;
        }
        helper.assertTrue(probeId != null, "found head crafting recipe slot for counting probe");
        ShapelessRecipe probe = countingShapeless(
                probeId,
                probeCalls,
                new ItemStack(Items.STICK),
                Ingredient.of(Items.STICK),
                Ingredient.of(Items.IRON_INGOT));

//? if >=1.21.1 {
        /*List<RecipeHolder<?>> original = List.copyOf(manager.getRecipes());
        var updated = new ArrayList<RecipeHolder<?>>(original.size());
        updated.add(new RecipeHolder<>(probeId, probe));
        for (var holder : original) {
            if (!probeId.equals(holder.id())) updated.add(holder);
        }
*///?} else {
        List<Recipe<?>> original = List.copyOf(manager.getRecipes());
        var updated = new ArrayList<Recipe<?>>(original.size());
        for (var existing : original) {
            updated.add(probeId.equals(existing.getId()) ? probe : existing);
        }
//?}
        manager.replaceRecipes(updated);
        try {
            WireMergeCraftingRecipe wireMerge = null;
            WireSplitCraftingRecipe wireSplit = null;
            for (var entry : manager.getAllRecipesFor(RecipeType.CRAFTING)) {
//? if >=1.21.1 {
                /*if (entry.value() instanceof WireMergeCraftingRecipe wm) wireMerge = wm;
                if (entry.value() instanceof WireSplitCraftingRecipe ws) wireSplit = ws;
*///?} else {
                if (entry instanceof WireMergeCraftingRecipe wm) wireMerge = wm;
                if (entry instanceof WireSplitCraftingRecipe ws) wireSplit = ws;
//?}
            }
            helper.assertTrue(wireMerge != null && wireSplit != null, "dynamic wire recipes loaded");

            probeCalls.set(0);
            var mergeGrid = grid(3, 3, stack("wire_01_copper"), stack("wire_01_copper"));
            var splitGrid = grid(3, 3, stack("wire_04_copper"));
            for (int i = 0; i < 8; i++) {
//? if >=1.21.1 {
                /*helper.assertTrue(wireMerge.matches(mergeGrid.asCraftInput(), level), "merge matches");
                helper.assertTrue(wireSplit.matches(splitGrid.asCraftInput(), level), "split matches");
*///?} else {
                helper.assertTrue(wireMerge.matches(mergeGrid, level), "merge matches");
                helper.assertTrue(wireSplit.matches(splitGrid, level), "split matches");
//?}
            }
            helper.assertTrue(
                    probeCalls.get() == 0,
                    "dynamic wire matches must never scan other recipes (got " + probeCalls.get() + " probe calls)");

            // Batch-craft 16x copper 1x+1x -> 2x in AdvancedCraftingTable; repeated crafts with the
            // same pattern must reuse lastRecipeId instead of rescanning from the start each craft.
            var player = mockPlayer(helper);
            table.items().setStackInSlot(21, new ItemStack(item("wire_01_copper"), 32));
            table.items().setStackInSlot(22, new ItemStack(item("wire_01_copper"), 32));
            probeCalls.set(0);
            for (int i = 0; i < 16; i++) {
                ItemStack preview = table.craftOutput();
                helper.assertTrue(
                        preview.is(item("wire_02_copper")) && preview.getCount() == 1,
                        "batch copper preview #" + i + " expected 1x wire_02_copper, got " + preview);
                ItemStack crafted = table.craftOne(player);
                helper.assertTrue(
                        crafted.is(item("wire_02_copper")) && crafted.getCount() == 1,
                        "batch copper craft #" + i + " expected 1x wire_02_copper, got " + crafted);
            }
            helper.assertTrue(
                    probeCalls.get() == 1,
                    "fixed-pattern wire batch craft must rescan at most once (got " + probeCalls.get() + ")");

            // Moving a slot invalidates special-recipe lastRecipeId and triggers a fresh lookup.
            table.items().setStackInSlot(22, ItemStack.EMPTY);
            table.items().setStackInSlot(23, new ItemStack(item("wire_01_copper"), 16));
            probeCalls.set(0);
            ItemStack movedOut = table.craftOutput();
            helper.assertTrue(
                    movedOut.is(item("wire_02_copper")) && movedOut.getCount() == 1,
                    "moved-slot copper merge expected 1x wire_02_copper, got " + movedOut);
            helper.assertTrue(
                    probeCalls.get() == 1,
                    "changing slot position must invalidate special lastRecipeId (got " + probeCalls.get() + ")");

            // Changing item components/NBT invalidates special-recipe lastRecipeId.
            ItemStack renamedWire = new ItemStack(item("wire_01_copper"), 8);
            Mc.setCustomName(renamedWire, Component.literal("tagged-wire"));
            table.items().setStackInSlot(23, renamedWire);
            probeCalls.set(0);
            ItemStack renamedOut = table.craftOutput();
            helper.assertTrue(
                    renamedOut.is(item("wire_02_copper")) && renamedOut.getCount() == 1,
                    "renamed copper merge expected 1x wire_02_copper, got " + renamedOut);
            helper.assertTrue(
                    probeCalls.get() == 1,
                    "changing item components must invalidate special lastRecipeId (got " + probeCalls.get() + ")");

            // Recipe reload invalidates cached lastRecipeId even when the pattern is unchanged.
            AdvancedCraftingRecipeReload.invalidate();
            probeCalls.set(0);
            ItemStack reloadedOut = table.craftOutput();
            helper.assertTrue(
                    reloadedOut.is(item("wire_02_copper")) && reloadedOut.getCount() == 1,
                    "reloaded copper merge expected 1x wire_02_copper, got " + reloadedOut);
            helper.assertTrue(
                    probeCalls.get() == 1,
                    "recipe reload must invalidate special lastRecipeId (got " + probeCalls.get() + ")");

            // Vanilla special recipe (firework rocket) also stays O(1) across repeated batch crafts.
            table.items().setStackInSlot(21, new ItemStack(Items.PAPER, 32));
            table.items().setStackInSlot(22, new ItemStack(Items.GUNPOWDER, 32));
            table.items().setStackInSlot(23, ItemStack.EMPTY);
            probeCalls.set(0);
            for (int i = 0; i < 16; i++) {
                ItemStack preview = table.craftOutput();
                helper.assertTrue(
                        preview.is(Items.FIREWORK_ROCKET) && preview.getCount() == 3,
                        "batch firework preview #" + i + " expected 3x firework_rocket, got " + preview);
                ItemStack crafted = table.craftOne(player);
                helper.assertTrue(
                        crafted.is(Items.FIREWORK_ROCKET) && crafted.getCount() == 3,
                        "batch firework craft #" + i + " expected 3x firework_rocket, got " + crafted);
            }
            helper.assertTrue(
                    probeCalls.get() == 1,
                    "fixed-pattern vanilla special batch craft must rescan at most once (got "
                            + probeCalls.get()
                            + ")");
        } finally {
            manager.replaceRecipes(original);
        }
        helper.succeed();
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

    private static ShapelessRecipe countingShapeless(
            ResourceLocation id, AtomicInteger counter, ItemStack result, Ingredient... inputs) {
        NonNullList<Ingredient> list = NonNullList.create();
        Collections.addAll(list, inputs);
//? if >=1.21.1 {
        /*return new ShapelessRecipe("", CraftingBookCategory.MISC, result, list) {
            @Override
            public boolean matches(CraftingInput input, Level level) {
                counter.incrementAndGet();
                return false;
            }
        };
*///?} else {
        return new ShapelessRecipe(id, "", CraftingBookCategory.MISC, result, list) {
            @Override
            public boolean matches(CraftingContainer input, Level level) {
                counter.incrementAndGet();
                return false;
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

    private static ItemStack blueprint(Level level, ItemStack... items) {
        ItemStack stack = new ItemStack(item("blueprint"));
        ItemStack[] pattern = new ItemStack[9];
        Arrays.fill(pattern, ItemStack.EMPTY);
        System.arraycopy(items, 0, pattern, 0, Math.min(items.length, pattern.length));
        CraftingBlueprintData.writeItem(level, stack, pattern);
        return stack;
    }

    private static ItemStack blueprintGrid(Level level, ItemStack... slots) {
        ItemStack stack = new ItemStack(item("blueprint"));
        ItemStack[] pattern = new ItemStack[9];
        Arrays.fill(pattern, ItemStack.EMPTY);
        for (int i = 0; i < Math.min(slots.length, pattern.length); i++) {
            pattern[i] = slots[i].copy();
        }
        CraftingBlueprintData.writeItem(level, stack, pattern);
        return stack;
    }

    private static ItemStack blueprintAt(Level level, int slot, ItemStack entry) {
        ItemStack stack = new ItemStack(item("blueprint"));
        ItemStack[] pattern = new ItemStack[9];
        Arrays.fill(pattern, ItemStack.EMPTY);
        pattern[slot] = entry;
        CraftingBlueprintData.writeItem(level, stack, pattern);
        return stack;
    }

    private static boolean hasCatalyst(gregtech.engine.recipe.Recipe recipe, Item target) {
        for (int i = 0; i < recipe.itemInputs.length; i++) {
            if (recipe.itemInputs[i].is(target) && recipe.isCatalystInput(i)) return true;
        }
        return false;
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

    private static Player mockPlayer(GameTestHelper helper) {
//? if >=1.21.1 {
        /*return helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
*///?} else {
        return helper.makeMockPlayer();
//?}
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
