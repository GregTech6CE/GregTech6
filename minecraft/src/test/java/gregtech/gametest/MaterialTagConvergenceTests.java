package gregtech.gametest;

import com.google.gson.JsonElement;
import gregtech.api.material.GTValues;
import gregtech.compat.common.MaterialUnitSources;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.compat.common.dynamic.SlotSpec;
import gregtech.compat.common.dynamic.SyntheticRecipeFactory;
import gregtech.compat.common.dynamic.families.HandMaterialRecipeFamily;
import gregtech.content.block.DenseOreBlock;
import gregtech.content.block.MaterialBlockLike;
import gregtech.content.block.misc.AdvancedCraftingTableBlockEntity;
import gregtech.content.data.BlockHarvestPolicy;
import gregtech.content.data.MachineRecipeIngredients;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.item.behavior.AxeColumnHarvest;
import gregtech.content.material.Materials;
import gregtech.content.recipe.CraftingMaterialForms;
import gregtech.content.recipe.FormConversionRules;
import gregtech.content.recipe.HandMaterialRules;
import gregtech.content.recipe.RecoveryRecipePublisherTests;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTItems;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.MaterialTagNames;
import gregtech.engine.recipe.RecipeInputs;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.testcompat.TestGameCompat;
import gregtech.testcompat.TestRecipeCompat;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.material.Fluids;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** End-to-end live-registry GameTests for single-tag consumer convergence and alias isolation. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class MaterialTagConvergenceTests {
    private static final String BATCH = "material_tag_convergence";

    private MaterialTagConvergenceTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void phaseBindingsAndRecipeInputsDoNotPublishAccidentalParents(GameTestHelper helper) {
        for (var registry : List.of(BuiltInRegistries.ITEM, BuiltInRegistries.FLUID)) {
            var unwanted = registry.getTagNames().map(tag -> tag.location().toString())
                    .filter(id -> id.equals("gt6ce:fluid") || id.startsWith("gt6ce:fluid/")
                            || id.equals("gt6ce:special_process") || id.equals("gt6ce_form_test:alias_probe")
                            || id.equals("gt6ce:technology") || id.equals("gt6ce:ammunition")).toList();
            helper.assertTrue(unwanted.isEmpty(), "unexpected tag families " + unwanted);
        }
        for (var entry : Map.of("GenGas_Astatine", "astatine", "GenMolten_Astatine", "molten_astatine").entrySet()) {
            var fluid = GTFluids.stillFluid(entry.getKey());
            helper.assertTrue(fluid != null && Mc.gregtechId(entry.getValue()).equals(BuiltInRegistries.FLUID.getKey(fluid)),
                    entry.getKey() + " retains its fluid identity");
        }
        helper.assertTrue(new ItemStack(Items.STICK).is(ItemTags.create(Mc.gregtechId("ammunition/sticks_wood")))
                        && new ItemStack(Items.REDSTONE).is(ItemTags.create(Mc.gregtechId("technology/redstone"))),
                "crafting ingredients retain their individual tags");
        helper.assertTrue(new ItemStack(Items.IRON_INGOT).is(ItemTags.create(Mc.gregtechId("ingot")))
                        && new ItemStack(Items.IRON_BLOCK).is(ItemTags.create(ResourceLocation.parse("c:storage_blocks"))),
                "material forms and common storage blocks keep their aggregate tags");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void woodenRodsConvertToSticksOnlyInOneDirection(GameTestHelper helper) {
        var rods = ItemTags.create(Mc.gregtechId("convertible_wooden_rods"));
        var vanilla = new ItemStack(Items.STICK);
        helper.assertFalse(vanilla.is(rods), "vanilla sticks cannot match the conversion input");
        helper.assertFalse(tryCraftViaRecipeManager(helper, grid(1, 1, vanilla)).is(Items.STICK),
                "a stick must not craft itself");
        for (String path : List.of("stick_wood", "stick_oak", "stick_woodtreated")) {
            var rod = stack(path);
            helper.assertTrue(rod.is(rods), path + " keeps its registered identity in the conversion");
            var output = craftViaRecipeManager(helper, grid(1, 1, rod));
            helper.assertTrue(output.is(Items.STICK) && output.getCount() == 1, path + " converts into one stick");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void vanillaPrismarineHasNoDerivedForms(GameTestHelper helper) {
        helper.assertTrue(ItemMaterialForms.matches("dust", "Prismarine", new ItemStack(Items.PRISMARINE_SHARD))
                        && ItemMaterialForms.matches("gem", "Prismarine", new ItemStack(Items.PRISMARINE_CRYSTALS)),
                "vanilla prismarine pieces supply the two unit forms");
        for (String path : List.of("gem_prismarine", "dust_prismarine", "dust_tiny_prismarine", "block_gem_prismarine")) {
            helper.assertFalse(BuiltInRegistries.ITEM.containsKey(Mc.gregtechId(path)), "unexpected GT form: " + path);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void commonStorageBlocksKeepOneReversibleFormPerMaterial(GameTestHelper helper) {
        for (String namespace : List.of("c", "forge")) {
            var selected = new HashMap<String, String>();
            for (var block : Mc.blocks()) {
                if (!(block instanceof MaterialBlockLike form)) continue;
                String prefix = form.prefix().getName();
                if (!prefix.equals("blockDust") && !prefix.equals("blockIngot") && !prefix.equals("blockGem")) continue;
                String material = MaterialTagNames.materialName(form.material());
                var tag = ResourceLocation.fromNamespaceAndPath(namespace, "storage_blocks/" + material);
                if (!block.defaultBlockState().is(BlockTags.create(tag))) continue;
                String previous = selected.putIfAbsent(material, prefix);
                helper.assertTrue(previous == null || previous.equals(prefix), tag + " mixes " + previous + " and " + prefix);
            }
            helper.assertTrue("blockIngot".equals(selected.get("iron")), "legacy iron ingot blocks stay recognized");
            helper.assertTrue("blockGem".equals(selected.get("coal")), "vanilla coal uses the gem form");
            helper.assertTrue("blockDust".equals(selected.get("redstone")), "redstone follows the vanilla dust target");
            for (var entry : Map.of(
                    "iron", Items.IRON_BLOCK, "coal", Items.COAL_BLOCK, "redstone", Items.REDSTONE_BLOCK,
                    "tantalum", item("block_ingot_tantalum"), "charcoal", item("block_gem_charcoal"),
                    "magnetite", item("block_dust_magnetite"), "raw_iron", item("block_raw_iron"),
                    "wheat", Items.HAY_BLOCK).entrySet()) {
                var tag = ResourceLocation.fromNamespaceAndPath(namespace, "storage_blocks/" + entry.getKey());
                var item = entry.getValue();
                helper.assertTrue(new ItemStack(item).is(ItemTags.create(tag))
                                && ((BlockItem) item).getBlock().defaultBlockState().is(BlockTags.create(tag)),
                        tag + " includes the preferred item and block");
            }
            var all = ResourceLocation.fromNamespaceAndPath(namespace, "storage_blocks");
            for (var excluded : List.of(item("block_dust_iron"), item("block_ingot_coal"), item("block_gem_tantalum"),
                    item("block_ingot_charcoal"), item("sand_magnetite"), item("block_dust_wheat"),
                    Items.GRAVEL, Items.SAND, Items.SOUL_SAND)) {
                helper.assertFalse(new ItemStack(excluded).is(ItemTags.create(all))
                                || ((BlockItem) excluded).getBlock().defaultBlockState().is(BlockTags.create(all)),
                        excluded + " must not enter " + all);
            }
        }
        helper.assertTrue(stack("block_dust_iron").is(ItemTags.create(Mc.gregtechId("block_dust/iron")))
                        && stack("sand_magnetite").is(ItemTags.create(Mc.gregtechId("block_dust/magnetite"))),
                "GT recipes retain their specific dust block inputs");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void gtToolLevelsRemainIndependentOfVanillaHarvestTags(GameTestHelper helper) {
        var checked = new HashSet<BlockHarvestPolicy.Tool>();
        for (var block : Mc.blocks()) {
            var id = Mc.blockId(block);
            if (id == null || !id.getNamespace().equals("gt6ce")) continue;
            var tool = BlockHarvestPolicy.tool(block);
            int level = BlockHarvestPolicy.level(block);
            if (level <= 0) continue;
            var state = block.defaultBlockState();
            boolean vanilla = tool == BlockHarvestPolicy.Tool.PICKAXE || tool == BlockHarvestPolicy.Tool.AXE
                    || tool == BlockHarvestPolicy.Tool.SHOVEL;
            int published = state.is(BlockTags.NEEDS_DIAMOND_TOOL) ? 3
                    : state.is(BlockTags.NEEDS_IRON_TOOL) ? 2 : state.is(BlockTags.NEEDS_STONE_TOOL) ? 1 : 0;
            helper.assertTrue(published == (vanilla ? Math.min(3, level) : 0), id + " unexpected vanilla tier " + published);
            if (tool == BlockHarvestPolicy.Tool.WRENCH || tool == BlockHarvestPolicy.Tool.CUTTER) {
                helper.assertTrue(state.is(BlockTags.create(ResourceLocation.parse(BlockHarvestPolicy.tag(tool))))
                                && GTToolHelper.requiredHarvestLevel(state) == level,
                        id + " keeps its GT tool and required quality");
            }
            checked.add(tool);
        }
        helper.assertTrue(checked.containsAll(List.of(BlockHarvestPolicy.Tool.WRENCH, BlockHarvestPolicy.Tool.CUTTER,
                BlockHarvestPolicy.Tool.PICKAXE)), "checked positive levels for both GT and vanilla tools");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void formConversionAndHandRecipesUseExactSubsetsOrSingleTagsWithoutDuplicates(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var fixedPacks = new HashSet<String>();
        int checked = 0;
        CraftingRecipe smallSteelAxle = null;

        for (var entry : RecipeLookupCompat.craftingEntries(manager)) {
            ResourceLocation id = entry.id();
            CraftingRecipe recipe = entry.recipe();
            if (!"gt6ce".equals(id.getNamespace())) continue;
            String path = id.getPath();
            if (path.startsWith("machines/")) {
                for (var ingredient : recipe.getIngredients()) {
                    if (CraftingRecipeCompat.inspectPlainIngredient(ingredient, key -> false)
                            instanceof CraftingRecipeCompat.PlainIngredientKind.SingleTag tag
                            && tag.tagId().toString().startsWith("gt6ce:crafting_inputs/")) {
                        fixedPacks.add(path.split("/")[1]);
                        break;
                    }
                }
            }
            if (path.equals("hand/axle/axle_steel_1")) smallSteelAxle = recipe;
            if (!path.startsWith("hand/axle/")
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
                    helper.assertTrue(!candidate.is(Items.BARRIER), "unbound barrier placeholder in " + id);
                    helper.assertTrue(
                            seen.add(candidate.getItem()),
                            "duplicate candidate " + BuiltInRegistries.ITEM.getKey(candidate.getItem()) + " in " + id);
                }
            }
            checked++;
        }
        helper.assertTrue(fixedPacks.containsAll(List.of("basic", "multiblock", "sensors")),
                "ordinary machine packs preserve material tags: " + fixedPacks);
        helper.assertTrue(checked > 50, "checked hand/axle/storage/basic recipes (found " + checked + ")");
        helper.assertTrue(
                gregtech.content.recipe.HandMaterialRules.isActive(manager),
                "found dynamic gt6ce:hand_material crafting recipe");
        helper.assertTrue(
                gregtech.content.recipe.OriginalHandCraftingRules.isAnyActive(manager),
                "found dynamic gt6ce:original_hand_crafting/* crafting recipes");
        var originalHandFamily = new gregtech.compat.common.dynamic.families.OriginalHandCraftingRecipeFamily();
        var steelChestSpecs = originalHandFamily
                .lookup(
                        gregtech.compat.common.dynamic.FocusQuery.outputItem(stack("chest_steel")),
                        manager)
                .specs();
        helper.assertTrue(!steelChestSpecs.isEmpty(), "resolved dynamic original_hand_crafting storage/chest_steel");
        CraftingRecipe steelChest =
                gregtech.compat.common.dynamic.SyntheticRecipeFactory.create(steelChestSpecs.get(0));
        helper.assertTrue(steelChest != null, "synthesized transient recipe for chest_steel");
        assertRecipeHasSingleTagIngredient(
                helper, steelChest, "gt6ce:crafting_inputs/plates/steel", stack("plate_steel"));
        var handMaterialFamily = new gregtech.compat.common.dynamic.families.HandMaterialRecipeFamily();
        var copperPlateTinySpecs = handMaterialFamily
                .lookup(FocusQuery.outputItem(stack("plate_tiny_copper")), manager)
                .specs();
        helper.assertTrue(!copperPlateTinySpecs.isEmpty(), "resolved dynamic hand_material craft/plate_tiny/copper");
        CraftingRecipe copperPlateTiny = SyntheticRecipeFactory.create(copperPlateTinySpecs.get(0));
        helper.assertTrue(copperPlateTiny != null, "synthesized transient recipe for plate_tiny_copper");
        helper.assertTrue(smallSteelAxle != null, "found gt6ce:hand/axle/axle_steel_1");

        assertRecipeHasSingleTagIngredient(
                helper, copperPlateTiny, "gt6ce:crafting_inputs/plates/copper", stack("plate_copper"));
        assertRecipeHasSingleTagIngredient(
                helper, smallSteelAxle, "gt6ce:crafting_inputs/rods/steel", stack("stick_steel"));

        var copperTag = ItemTags.create(ResourceLocation.fromNamespaceAndPath("gt6ce", "crafting_inputs/plates/copper"));
        var steelTag = ItemTags.create(ResourceLocation.fromNamespaceAndPath("gt6ce", "crafting_inputs/rods/steel"));
        helper.assertTrue(
                stack("plate_copper").is(copperTag), "plate_copper is bound in gt6ce:crafting_inputs/plates/copper");
        helper.assertTrue(
                stack("stick_steel").is(steelTag), "stick_steel is bound in gt6ce:crafting_inputs/rods/steel");

        // Export-only broad groups stay narrow for GT recipes while still exporting to #forge: for external mods.
        helper.assertTrue(
                Map.of("tag", "gt6ce:crafting_inputs/plates/iron")
                        .equals(MachineRecipeIngredients.resolve("mat:plate@Iron", Materials.Iron, 1)),
                "Iron plate machine ingredient uses its consumer tag");
        helper.assertTrue(
                Map.of("tag", "gt6ce:ore_raw/iron")
                        .equals(MachineRecipeIngredients.resolve("mat:oreRaw@Iron", Materials.Iron, 1)),
                "Iron oreRaw machine ingredient stays on the narrow oreRaw form");
        var gtOreRawIron = ItemTags.create(ResourceLocation.fromNamespaceAndPath("gt6ce", "ore_raw/iron"));
        var forgeRawIron = ItemTags.create(ResourceLocation.fromNamespaceAndPath("forge", "raw_materials/iron"));
        helper.assertTrue(stack("ore_raw_iron").is(gtOreRawIron), "GT ore_raw_iron is in gt6ce:ore_raw/iron");
        helper.assertTrue(stack("ore_raw_iron").is(forgeRawIron), "GT ore_raw_iron exports to forge:raw_materials/iron");
        helper.assertFalse(
                new ItemStack(Items.RAW_IRON).is(gtOreRawIron),
                "vanilla raw_iron must not enter narrow gt6ce:ore_raw/iron");

        var copperSawGrid = grid(
                2, 2, GTToolHelper.displayTool(GTToolType.SAW), ItemStack.EMPTY, ItemStack.EMPTY, stack("plate_copper"));
        ItemStack copperOut = craftViaRecipeManager(helper, copperSawGrid);
        helper.assertTrue(
                copperOut.is(item("plate_tiny_copper")) && copperOut.getCount() == 8,
                "plate_copper + saw crafts 8 tiny copper plates via RecipeManager, got " + copperOut);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void addonMaterialCollidingWithSpellingAliasMatchesBidirectionallyWithoutCrossMatching(
            GameTestHelper helper) {
        var level = helper.getLevel();
        var builtinAluminium = Materials.Aluminium;
        var addonAluminum = GTMaterialRegistry.get(RecoveryRecipePublisherTests.ExistingFormAddon.ALIAS_METAL);

        ItemStack builtinPlate = GTItems.getStack(MaterialPrefix.plate, builtinAluminium, 1);
        ItemStack builtinTiny = GTItems.getStack(MaterialPrefix.plateTiny, builtinAluminium, 1);
        ItemStack addonPlate = GTItems.getStack(MaterialPrefix.plate, addonAluminum, 1);
        ItemStack addonTiny = GTItems.getStack(MaterialPrefix.plateTiny, addonAluminum, 1);
        helper.assertTrue(
                !builtinPlate.isEmpty() && !builtinTiny.isEmpty() && !addonPlate.isEmpty() && !addonTiny.isEmpty(),
                "both built-in Aluminium and addon Aluminum plates/tiny plates exist");

        var builtinConsumer =
                ItemTags.create(ResourceLocation.fromNamespaceAndPath("gt6ce", "crafting_inputs/plates/aluminium"));
        var addonConsumer =
                ItemTags.create(ResourceLocation.fromNamespaceAndPath("gt6ce", "crafting_inputs/plates/aluminum"));
        var builtinForge = ItemTags.create(ResourceLocation.fromNamespaceAndPath("forge", "plates/aluminium"));
        var addonForge = ItemTags.create(ResourceLocation.fromNamespaceAndPath("forge", "plates/aluminum"));
        var builtinCommon = ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "plates/aluminium"));
        var addonCommon = ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "plates/aluminum"));

        helper.assertTrue(builtinPlate.is(builtinConsumer), "built-in plate in built-in consumer tag");
        helper.assertFalse(addonPlate.is(builtinConsumer), "addon plate must not enter built-in consumer tag");
        helper.assertTrue(addonPlate.is(addonConsumer), "addon plate in addon consumer tag");
        helper.assertFalse(builtinPlate.is(addonConsumer), "built-in plate must not enter addon consumer tag");

        helper.assertTrue(builtinPlate.is(builtinForge), "built-in plate in forge:plates/aluminium");
        helper.assertFalse(addonPlate.is(builtinForge), "addon plate must not enter forge:plates/aluminium");
        helper.assertTrue(addonPlate.is(addonForge), "addon plate in forge:plates/aluminum");
        helper.assertFalse(builtinPlate.is(addonForge), "built-in plate must not enter forge:plates/aluminum");
        helper.assertFalse(addonPlate.is(builtinCommon), "addon plate must not enter c:plates/aluminium");
        helper.assertFalse(builtinPlate.is(addonCommon), "built-in plate must not enter c:plates/aluminum");

        // Bidirectional crafting through real RecipeManager.getRecipeFor(): each plate produces its own tiny plate.
        var saw = GTToolHelper.displayTool(GTToolType.SAW);
        ItemStack builtinResult = craftViaRecipeManager(
                helper, grid(2, 2, saw.copy(), ItemStack.EMPTY, ItemStack.EMPTY, builtinPlate.copy()));
        helper.assertTrue(
                builtinResult.is(builtinTiny.getItem()) && builtinResult.getCount() == 8,
                "RecipeManager: built-in Aluminium plate -> 8 built-in tiny plates, got " + builtinResult);

        ItemStack addonResult = craftViaRecipeManager(
                helper, grid(2, 2, saw.copy(), ItemStack.EMPTY, ItemStack.EMPTY, addonPlate.copy()));
        helper.assertTrue(
                addonResult.is(addonTiny.getItem()) && addonResult.getCount() == 8,
                "RecipeManager: addon Aluminum plate -> 8 addon tiny plates, got " + addonResult);

        // Bidirectional crafting through real AdvancedCraftingTableBlockEntity.
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId("advanced_crafting_table")).defaultBlockState());
        var table = (AdvancedCraftingTableBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(table != null, "advanced crafting table placed");

        table.items().setStackInSlot(21, saw.copy());
        table.items().setStackInSlot(25, builtinPlate.copy());
        ItemStack tableBuiltin = table.craftOutput();
        helper.assertTrue(
                tableBuiltin.is(builtinTiny.getItem()) && tableBuiltin.getCount() == 8,
                "AdvancedCraftingTable: built-in Aluminium plate -> 8 built-in tiny plates, got " + tableBuiltin);

        table.items().setStackInSlot(25, addonPlate.copy());
        ItemStack tableAddon = table.craftOutput();
        helper.assertTrue(
                tableAddon.is(addonTiny.getItem()) && tableAddon.getCount() == 8,
                "AdvancedCraftingTable: addon Aluminum plate -> 8 addon tiny plates, got " + tableAddon);

        // Non-colliding spelling aliases (tungsten_steel -> tungstensteel) remain intact.
        var tungstenSteelPlate = GTItems.getStack(MaterialPrefix.plate, Materials.Tungstensteel, 1);
        helper.assertTrue(!tungstenSteelPlate.isEmpty(), "Tungstensteel plate exists");
        var tungstenSteelConsumer =
                ItemTags.create(ResourceLocation.fromNamespaceAndPath("gt6ce", "crafting_inputs/plates/tungsten_steel"));
        var tungstensteelForge = ItemTags.create(ResourceLocation.fromNamespaceAndPath("forge", "plates/tungstensteel"));
        var tungstensteelCommon = ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "plates/tungstensteel"));
        helper.assertTrue(tungstenSteelPlate.is(tungstenSteelConsumer), "tungsten_steel plate in consumer tag");
        helper.assertTrue(tungstenSteelPlate.is(tungstensteelForge), "tungsten_steel exports to forge:plates/tungstensteel");
        helper.assertTrue(tungstenSteelPlate.is(tungstensteelCommon), "tungsten_steel exports to c:plates/tungstensteel");

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void machineProcessingRespectsAliasIsolationAndExportOnlyRules(GameTestHelper helper) {
        var builtinAluminium = Materials.Aluminium;
        var addonAluminum = GTMaterialRegistry.get(RecoveryRecipePublisherTests.ExistingFormAddon.ALIAS_METAL);
        ItemStack builtinStick = GTItems.getStack(MaterialPrefix.stick, builtinAluminium, 1);
        ItemStack addonStick = GTItems.getStack(MaterialPrefix.stick, addonAluminum, 1);
        helper.assertTrue(!builtinStick.isEmpty() && !addonStick.isEmpty(), "both Aluminium and Aluminum sticks exist");

        // External item tagged only with #c:long_rods/aluminum must cut into addon Aluminum sticks,
        // never cross-matching built-in Aluminium in the Cutter.
        ItemStack extAluminumLongRod = MaterialTagProbeFixture.stack(MaterialTagProbeFixture.EXT_ALUMINUM_LONG_ROD);
        var water = FluidAmount.of(Fluids.WATER, 1000);
        var cutterMatch = MachineRecipeMaps.Cutter.findRecipe(List.of(extAluminumLongRod), List.of(water), false, 1, 1);
        helper.assertTrue(cutterMatch != null, "Cutter matches #c:long_rods/aluminum for addon Aluminum");
        helper.assertTrue(
                cutterMatch.itemOutputs.length >= 1
                        && cutterMatch.itemOutputs[0].is(addonStick.getItem())
                        && cutterMatch.itemOutputs[0].getCount() == 2,
                "Cutter outputs 2x addon Aluminum stick, got "
                        + (cutterMatch.itemOutputs.length == 0 ? "none" : cutterMatch.itemOutputs[0]));
        boolean crossMatchedBuiltin = MachineRecipeMaps.Cutter.recipeRows.stream()
                .anyMatch(row -> row.itemInputs.length >= 1
                        && row.itemOutputs.length >= 1
                        && row.itemOutputs[0].is(builtinStick.getItem())
                        && row.matchesItemInput(0, extAluminumLongRod));
        helper.assertFalse(
                crossMatchedBuiltin,
                "#c:long_rods/aluminum must not match built-in Aluminium Cutter recipes when Aluminum is registered");

        // Export-only broad group raw_materials: #c:raw_materials/coal must not substitute for gt6ce:ore_raw_coal in CokeOven.
        ItemStack gtOreRawCoal = stack("ore_raw_coal");
        var baselineCoke = MachineRecipeMaps.CokeOven.findRecipe(List.of(gtOreRawCoal), List.of(), false, 1, 1);
        helper.assertTrue(
                baselineCoke != null && baselineCoke.itemOutputs.length >= 1 && baselineCoke.itemOutputs[0].getCount() == 2,
                "baseline gt6ce:ore_raw_coal matches 2x Coal Coke recipe in CokeOven");

        ItemStack extCoalRaw = MaterialTagProbeFixture.stack(MaterialTagProbeFixture.EXT_COAL_RAW);
        var extCoalCoke = MachineRecipeMaps.CokeOven.findRecipe(List.of(extCoalRaw), List.of(), false, 1, 1);
        helper.assertTrue(
                extCoalCoke == null && ItemMaterialForms.formOf(extCoalRaw) == null,
                "#c:raw_materials/coal external item must not substitute for gt6ce:ore_raw_coal in CokeOven");

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void realTagLoaderResolvesExternalPacksAndCyclesWithoutLeakingPublicTags(GameTestHelper helper) {
        assertExternalTagLoaderInvariants(helper);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void ieTreatedWoodInteropBridgesPlanksSlabsAndRodsBidirectionally(GameTestHelper helper) {
        var gtPlank = stack("planks_treated");
        var gtSlab = stack("slab_treated");
        var gtStick = stack("stick_woodtreated");

        // Export GT treated wood planks, slabs, and sticks to IE / common tags (items & blocks).
        for (var tagId : List.of(
                ResourceLocation.fromNamespaceAndPath("immersiveengineering", "treated_wood"),
                ResourceLocation.fromNamespaceAndPath("forge", "treated_wood"))) {
            helper.assertTrue(gtPlank.is(ItemTags.create(tagId)), "gt6ce:planks_treated in item tag " + tagId);
            helper.assertTrue(
                    ((BlockItem) gtPlank.getItem()).getBlock().defaultBlockState().is(BlockTags.create(tagId)),
                    "gt6ce:planks_treated in block tag " + tagId);
        }
        for (var tagId : List.of(
                ResourceLocation.fromNamespaceAndPath("immersiveengineering", "treated_wood_slab"),
                ResourceLocation.fromNamespaceAndPath("forge", "treated_wood_slab"))) {
            helper.assertTrue(gtSlab.is(ItemTags.create(tagId)), "gt6ce:slab_treated in item tag " + tagId);
            helper.assertTrue(
                    ((BlockItem) gtSlab.getItem()).getBlock().defaultBlockState().is(BlockTags.create(tagId)),
                    "gt6ce:slab_treated in block tag " + tagId);
        }
        helper.assertTrue(
                gtStick.is(ItemTags.create(ResourceLocation.fromNamespaceAndPath("forge", "rods/treated_wood"))),
                "gt6ce:stick_woodtreated exports to forge:rods/treated_wood");
        helper.assertTrue(
                gtStick.is(ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "rods/treated_wood"))),
                "gt6ce:stick_woodtreated exports to c:rods/treated_wood");

        // Import IE treated wood planks (both 1.21.1 immersiveengineering:* and 1.20.1 forge:*) and sticks into GT.
        var treatedPlateCommon = ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "plates/wood_treated"));
        var treatedPlateForge = ItemTags.create(ResourceLocation.fromNamespaceAndPath("forge", "plates/wood_treated"));
        var treatedPlateConsumer =
                ItemTags.create(ResourceLocation.fromNamespaceAndPath("gt6ce", "crafting_inputs/plates/wood_treated"));
        var treatedRodConsumer =
                ItemTags.create(ResourceLocation.fromNamespaceAndPath("gt6ce", "crafting_inputs/rods/wood_treated"));

        var saw = GTToolHelper.displayTool(GTToolType.SAW);
        var hammer = GTToolHelper.displayTool(GTToolType.HARD_HAMMER);
        var leadPlate = stack("plate_lead");
        for (var extPlankId : List.of(
                MaterialTagProbeFixture.EXT_IE_TREATED_PLANK, MaterialTagProbeFixture.EXT_IE_FORGE_TREATED_PLANK)) {
            var extPlank = MaterialTagProbeFixture.stack(extPlankId);
            helper.assertTrue(extPlank.is(treatedPlateCommon), extPlankId + " enters c:plates/wood_treated");
            helper.assertTrue(extPlank.is(treatedPlateForge), extPlankId + " enters forge:plates/wood_treated");
            helper.assertTrue(
                    extPlank.is(treatedPlateConsumer), extPlankId + " enters gt6ce:crafting_inputs/plates/wood_treated");

            ItemStack slabOut = craftViaRecipeManager(helper, grid(2, 1, saw.copy(), extPlank.copy()));
            helper.assertTrue(
                    slabOut.is(item("slab_treated")) && slabOut.getCount() == 2,
                    extPlankId + " + saw crafts 2x gt6ce:slab_treated, got " + slabOut);

            ItemStack wallOut = craftViaRecipeManager(
                    helper,
                    grid(
                            3,
                            3,
                            extPlank.copy(),
                            ItemStack.EMPTY,
                            extPlank.copy(),
                            saw.copy(),
                            leadPlate.copy(),
                            hammer.copy(),
                            extPlank.copy(),
                            ItemStack.EMPTY,
                            extPlank.copy()));
            helper.assertTrue(
                    wallOut.is(item("wood_wall")) && wallOut.getCount() == 1,
                    extPlankId + " crafts gt6ce:wood_wall, got " + wallOut);
        }

        var extStick = MaterialTagProbeFixture.stack(MaterialTagProbeFixture.EXT_IE_TREATED_STICK);
        helper.assertTrue(
                extStick.is(treatedRodConsumer),
                "external #c:rods/treated_wood enters gt6ce:crafting_inputs/rods/wood_treated");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void siliconOneWayExportDoesNotBackflowIntoGtMaterialForms(GameTestHelper helper) {
        var plateSilicon = GTItems.getStack(MaterialPrefix.plate, Materials.Silicon, 1);
        var plateGemSilicon = GTItems.getStack(MaterialPrefix.plateGem, Materials.Silicon, 1);
        helper.assertTrue(!plateSilicon.isEmpty() && !plateGemSilicon.isEmpty(), "Silicon plate & plateGem exist");

        var commonSilicon = ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "silicon"));
        var forgeSilicon = ItemTags.create(ResourceLocation.fromNamespaceAndPath("forge", "silicon"));
        helper.assertTrue(plateSilicon.is(commonSilicon), "plate/Silicon exports to c:silicon");
        helper.assertTrue(plateSilicon.is(forgeSilicon), "plate/Silicon exports to forge:silicon");
        helper.assertTrue(plateGemSilicon.is(commonSilicon), "plateGem/Silicon exports to c:silicon");
        helper.assertTrue(plateGemSilicon.is(forgeSilicon), "plateGem/Silicon exports to forge:silicon");

        // External #c:silicon / #forge:silicon item must NOT flow back into GT plate/plateGem/ingot Silicon forms.
        var extSilicon = MaterialTagProbeFixture.stack(MaterialTagProbeFixture.EXT_AE2_SILICON);
        helper.assertTrue(extSilicon.is(commonSilicon) && extSilicon.is(forgeSilicon), "probe item has silicon tags");
        for (String tag : List.of(
                "gt6ce:plate/silicon",
                "gt6ce:plate_gem/silicon",
                "gt6ce:ingot/silicon",
                "gt6ce:crafting_inputs/plates/silicon",
                "gt6ce:crafting_inputs/ingots/silicon",
                "forge:plates/silicon",
                "c:plates/silicon",
                "forge:ingots/silicon",
                "c:ingots/silicon")) {
            helper.assertFalse(
                    extSilicon.is(ItemTags.create(ResourceLocation.parse(tag))),
                    "external #c:silicon must not backflow into " + tag);
        }
        helper.assertTrue(
                ItemMaterialForms.usableFormOf(extSilicon) == null,
                "external #c:silicon must not be inferred as a GT material form");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void axeColumnHarvestSkipsDynamicTreesBranches(GameTestHelper helper) {
        var player = TestGameCompat.mockPlayer(helper);
        var axe = GTToolHelper.displayTool(GTToolType.AXE);
        var oakLog = net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState();
        var dtBranch = BuiltInRegistries.BLOCK.get(MaterialTagProbeFixture.EXT_DT_BRANCH_BLOCK).defaultBlockState();
        var dtStripped =
                BuiltInRegistries.BLOCK.get(MaterialTagProbeFixture.EXT_DT_STRIPPED_BRANCH_BLOCK).defaultBlockState();

        helper.assertTrue(oakLog.is(BlockTags.LOGS), "oak_log is in minecraft:logs");
        helper.assertTrue(dtBranch.is(BlockTags.LOGS), "probe DT branch is in minecraft:logs");
        helper.assertTrue(dtStripped.is(BlockTags.LOGS), "probe DT stripped branch is in minecraft:logs");

        helper.assertTrue(AxeColumnHarvest.eligible(player, axe, oakLog), "normal oak log stays eligible");
        helper.assertFalse(
                AxeColumnHarvest.eligible(player, axe, dtBranch),
                "dynamictrees:branches block is skipped by AxeColumnHarvest");
        helper.assertFalse(
                AxeColumnHarvest.eligible(player, axe, dtStripped),
                "dynamictrees:stripped_branches block is skipped by AxeColumnHarvest");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "marble_rock_reload", timeoutTicks = 6000)
    public static void marbleCobbleIgnoresRockTagOrderAcrossReload(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var packs = List.copyOf(server.getPackRepository().getSelectedIds());
        var tag = ItemTags.create(Mc.gregtechId("rock_gt/marble"));
        var gt = Mc.gregtechId("rock_gt_marble");
        var external = MaterialTagProbeFixture.EXT_MARBLE_ROCK;
        try {
            for (var order : List.of(List.of(gt, external), List.of(external, gt))) {
                MaterialTagProbeFixture.setMarbleRocks(order);
                server.reloadResources(packs).join();
                var loaded = new java.util.ArrayList<ResourceLocation>();
                for (var holder : BuiltInRegistries.ITEM.getTagOrEmpty(tag)) {
                    loaded.add(BuiltInRegistries.ITEM.getKey(holder.value()));
                }
                helper.assertTrue(loaded.equals(order), "expected marble tag " + order + ", got " + loaded);
                helper.assertTrue(
                        HandMaterialRules.entryByPath("rocks/marble") == null
                                && server.getRecipeManager().byKey(Mc.gregtechId("hand_material/rocks/marble")).isEmpty(),
                        "duplicate marble recipe survived with " + order);
                helper.assertTrue(ItemMaterialForms.matches("rockGt", "Marble", MaterialTagProbeFixture.stack(external)),
                        "a declared external rock participates in the current form generation");
                assertMarbleCobble(helper, order, gt, gt);
                assertMarbleCobble(helper, order, external, external);
                assertMarbleCobble(helper, order, gt, external);
            }
        } finally {
            MaterialTagProbeFixture.setMarbleRocks(List.of());
            server.reloadResources(packs).join();
        }
        helper.assertFalse(MaterialTagProbeFixture.stack(external).is(tag), "marble tag override was removed");
        helper.assertTrue(ItemMaterialForms.usableFormOf(MaterialTagProbeFixture.stack(external)) == null,
                "removing the explicit rock declaration must not leave a stale form");
        helper.succeed();
    }

    private static void assertMarbleCobble(
            GameTestHelper helper, List<ResourceLocation> order, ResourceLocation first, ResourceLocation second) {
        var a = MaterialTagProbeFixture.stack(first);
        var b = MaterialTagProbeFixture.stack(second);
        var input = grid(2, 2, a, b, b.copy(), a.copy());
        var level = helper.getLevel();
        var ids = TestRecipeCompat.matchingCraftingIds(level.getRecipeManager(), input, level);
        String context = "marble tag " + order + " with " + first + " and " + second;
        helper.assertTrue(ids.equals(List.of(Mc.gregtechId("stone/stone_marble/rocks_to_cobble"))),
                context + " matched " + ids);
        var output = craftViaRecipeManager(helper, input);
        helper.assertTrue(output.is(item("stone_marble_cobble")) && output.getCount() == 1,
                context + " crafted " + output);
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 6000)
    public static void explicitOreDeclarationsAndExclusionsFollowReload(GameTestHelper helper) {
        ItemStack extIronOre = MaterialTagProbeFixture.stack(MaterialTagProbeFixture.EXT_IRON_ORE);
        ItemStack toggleOre = MaterialTagProbeFixture.stack(MaterialTagProbeFixture.EXT_IRON_ORE_RELOAD_TOGGLE);
        Item oreRawIron = item("ore_raw_iron");
        Item denseOreItem = BuiltInRegistries.ITEM.stream()
                .filter(candidate -> candidate instanceof BlockItem bi
                        && bi.getBlock() instanceof DenseOreBlock dense
                        && dense.material().isValid()
                        && !GTItems.getStack(MaterialPrefix.oreRaw, dense.material().resolve(), 1).isEmpty())
                .findFirst()
                .orElse(Items.AIR);
        helper.assertTrue(denseOreItem != Items.AIR, "found a DenseOreBlock with oreRaw output");
        var denseMaterial = ((DenseOreBlock) ((BlockItem) denseOreItem).getBlock()).material().resolve();
        ItemStack denseOreStack = new ItemStack(denseOreItem);
        Item denseOreRaw = GTItems.getStack(MaterialPrefix.oreRaw, denseMaterial, 1).getItem();
        var handFamily = new HandMaterialRecipeFamily();

        // No external ore has a declaration on first load.
        assertReloadState(
                helper, handFamily, extIronOre, toggleOre, oreRawIron, denseOreStack, denseOreRaw, false, "first load");
        assertExternalTagLoaderInvariants(helper);

        // Add the explicit ore declarations without changing the broad tag.
        var server = helper.getLevel().getServer();
        var packs = List.copyOf(server.getPackRepository().getSelectedIds());
        MaterialTagProbeFixture.setIncludeReloadMembers(true);
        runReload(helper, server, packs, () -> {
            assertReloadState(
                    helper, handFamily, extIronOre, toggleOre, oreRawIron, denseOreStack, denseOreRaw, true, "after enable reload");
            assertExternalTagLoaderInvariants(helper);

            // Removing the declarations must also remove both GT conversion routes.
            MaterialTagProbeFixture.setIncludeReloadMembers(false);
            runReload(helper, server, packs, () -> {
                assertReloadState(
                        helper,
                        handFamily,
                        extIronOre,
                        toggleOre,
                        oreRawIron,
                        denseOreStack,
                        denseOreRaw,
                        false,
                        "after disable reload");
                assertExternalTagLoaderInvariants(helper);
                helper.succeed();
            });
        });
    }

    private static void runReload(
            GameTestHelper helper,
            net.minecraft.server.MinecraftServer server,
            List<String> packs,
            Runnable onComplete) {
        var done = new AtomicBoolean();
        var failure = new AtomicReference<Throwable>();
        server.reloadResources(packs).whenComplete((ignored, error) -> {
            failure.set(error);
            done.set(true);
        });
        awaitReload(helper, done, failure, onComplete);
    }

    private static void awaitReload(
            GameTestHelper helper, AtomicBoolean done, AtomicReference<Throwable> failure, Runnable onComplete) {
        if (!done.get()) {
            helper.runAfterDelay(1, () -> awaitReload(helper, done, failure, onComplete));
            return;
        }
        if (failure.get() != null) {
            MaterialTagProbeFixture.setIncludeReloadMembers(false);
            helper.fail("resource reload failed: " + failure.get());
            return;
        }
        try {
            onComplete.run();
        } catch (RuntimeException error) {
            MaterialTagProbeFixture.setIncludeReloadMembers(false);
            throw error;
        }
    }

    private static void assertStorageBlock(GameTestHelper helper, ResourceLocation id, int units, String phase) {
        var block = MaterialTagProbeFixture.stack(id);
        helper.assertTrue(ItemMaterialForms.formOf(block) == null,
                phase + ": packing proves a quantity, not a storage block identity for " + id);
        var data = ItemMaterialRegistry.get(block);
        var recipe = MachineRecipeMaps.Smelter.findRecipe(List.of(block), List.of(), false, 1, 0);
        if (units == 0) {
            helper.assertTrue(data.isEmpty() && recipe == null,
                    phase + ": conflicting packing and unpacking must remove composition and recovery for " + id);
            return;
        }
        helper.assertTrue(data.isPresent() && data.get().components().size() == 1
                        && data.get().material() == Materials.Iron && data.get().amount() == units * GTValues.U,
                phase + ": expected " + units + "U of iron for " + id + ", got " + data);
        helper.assertTrue(recipe != null && recipe.fluidOutputs.length == 1
                        && recipe.fluidOutputs[0].amount() == units * 144,
                phase + ": smelting " + id + " must return " + units * 144 + " mB");
    }

    private static void assertSteelChestConsumer(GameTestHelper helper, boolean added, String phase) {
        var member = new ItemStack(Items.PHANTOM_MEMBRANE);
        var plate = stack("plate_steel");
        var ring = stack("ring_steel");
        var manager = helper.getLevel().getRecipeManager();
        var family = new gregtech.compat.common.dynamic.families.OriginalHandCraftingRecipeFamily();
        var spec = family.lookup(FocusQuery.outputItem(stack("chest_steel")), manager).specs().get(0);
        var backing = SyntheticRecipeFactory.create(spec);
        helper.assertTrue(backing != null, phase + ": steel chest remains transferable");
        assertRecipeHasSingleTagIngredient(helper, backing, "gt6ce:crafting_inputs/plates/steel", plate);
        helper.assertTrue(backing.getIngredients().stream().filter(slot -> slot.test(member)).count() == (added ? 4 : 0),
                phase + ": all four steel plate slots track the consumer independently");
        var result = tryCraftViaRecipeManager(helper, grid(3, 3, GTToolHelper.displayTool(GTToolType.SAW), member,
                GTToolHelper.displayTool(GTToolType.WRENCH), ring, stack("stick_steel"), ring.copy(),
                plate, plate.copy(), plate.copy()));
        helper.assertTrue(result.is(item("chest_steel")) == added, phase + ": storage template follows tag changes: " + result);
    }

    private static void assertCopperPlateConsumer(GameTestHelper helper, boolean added, String phase) {
        var manager = helper.getLevel().getRecipeManager();
        var family = new HandMaterialRecipeFamily();
        var spec = family.lookup(FocusQuery.outputItem(stack("plate_tiny_copper")), manager).specs().get(0);
        var consumer = ItemTags.create(Mc.gregtechId("crafting_inputs/plates/copper"));
        var preview = spec.inputs().stream().filter(slot -> slot instanceof SlotSpec.Tag tag && tag.tag().equals(consumer))
                .map(slot -> ((SlotSpec.Tag) slot).previewStacks()).findFirst().orElseThrow();
        var backing = SyntheticRecipeFactory.create(spec);
        helper.assertTrue(backing != null, phase + ": copper plate recipe remains transferable");
        var ingredient = backing.getIngredients().stream().filter(slot -> slot.test(stack("plate_copper")))
                .findFirst().orElseThrow();
        var external = MaterialTagProbeFixture.stack(MaterialTagProbeFixture.EXT_COPPER_PLATE_GT_ONLY);
        for (var input : List.of(external, new ItemStack(Items.DISC_FRAGMENT_5), stack("match"), new ItemStack(Items.WOODEN_HOE))) {
            boolean accepted = added || input.is(external.getItem());
            int expected = accepted ? 1 : 0;
            helper.assertTrue(input.is(consumer) == accepted && ingredient.test(input) == accepted,
                    phase + ": consumer membership and transfer match for " + input);
            helper.assertTrue(preview.stream().filter(s -> s.is(input.getItem())).count() == expected
                            && java.util.Arrays.stream(ingredient.getItems()).filter(s -> s.is(input.getItem())).count() == expected,
                    phase + ": preview and ingredient expose each member once for " + input);
            boolean found = family.lookup(FocusQuery.inputItem(input), manager).specs().stream()
                    .anyMatch(hit -> hit.id().equals(spec.id()));
            helper.assertTrue(found == accepted, phase + ": usage lookup follows the consumer for " + input);
            var result = tryCraftViaRecipeManager(helper, grid(
                    2, 2, GTToolHelper.displayTool(GTToolType.SAW), ItemStack.EMPTY, ItemStack.EMPTY, input.copy()));
            helper.assertTrue((result.is(item("plate_tiny_copper")) && result.getCount() == 8) == accepted,
                    phase + ": server crafting follows the consumer for " + input);
        }
    }

    private static void assertReloadState(
            GameTestHelper helper,
            HandMaterialRecipeFamily handFamily,
            ItemStack extIronOre,
            ItemStack toggleOre,
            Item oreRawIron,
            ItemStack denseOreStack,
            Item denseOreRaw,
            boolean toggleExpected,
            String phase) {
        assertStorageBlock(helper, MaterialTagProbeFixture.EXT_IRON_BLOCK, toggleExpected ? 9 : 4, phase);
        assertStorageBlock(helper, MaterialTagProbeFixture.EXT_UNPACKABLE_BLOCK, toggleExpected ? 0 : 9, phase);
        assertIngotOverrides(helper, toggleExpected, phase);
        assertSteelPlateInputs(helper, toggleExpected, phase);
        assertHandRodArbitration(helper, handFamily, toggleExpected, phase);
        assertCopperPlateConsumer(helper, toggleExpected, phase);
        assertSteelChestConsumer(helper, toggleExpected, phase);
        var bamboo = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get("Bamboo"));
        var commonDust = MaterialTagProbeFixture.stack(MaterialTagProbeFixture.EXT_BAMBOO_DUST_C);
        helper.assertTrue(commonDust.is(ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "dusts/bamboo"))) == toggleExpected,
                phase + ": the common dust follows the test pack");
        helper.assertFalse(commonDust.is(ItemTags.create(ResourceLocation.fromNamespaceAndPath("forge", "dusts/bamboo"))),
                phase + ": the common dust must stay outside the Forge tag");
        helper.assertTrue(RecipeInputs.matches(bamboo, commonDust) == toggleExpected,
                phase + ": the concrete input follows the common bamboo dust tag");
        var water = FluidAmount.of(Fluids.WATER, 125);
        var bath = MachineRecipeMaps.Bath;
        var paper = bath.findRecipe(List.of(bamboo), List.of(water), false, 9, 9);
        helper.assertTrue(paper != null && paper.hasItemAlternatives(0) && paper.itemOutputs[0].is(Items.PAPER),
                phase + ": paper uses the local dust group");
        var ambiguous = MaterialTagProbeFixture.stack(MaterialTagProbeFixture.EXT_AMBIGUOUS_DUST);
        helper.assertTrue(ambiguous.is(ItemTags.create(ResourceLocation.parse("c:dusts/bamboo"))) == toggleExpected
                        && ambiguous.is(ItemTags.create(ResourceLocation.parse("c:ingots/iron"))) == toggleExpected,
                phase + ": the conflicting tags follow the test pack");
        helper.assertTrue(ItemMaterialForms.conflicts(ambiguous.getItem()).size() == (toggleExpected ? 2 : 0),
                phase + ": the current generation diagnoses the conflicting simple forms only");
        var drill = gregtech.content.tool.ElectricToolAssembly.MINING_DRILL;
        helper.assertTrue(!drill.headIngredient(gregtech.content.material.Materials.Steel).test(ambiguous)
                        && Ingredient.of(ItemTags.create(Mc.gregtechId("tool_head_drill/steel"))).test(ambiguous) == toggleExpected,
                phase + ": only a plain tag ingredient accepts the unbound drill head");
        helper.assertTrue(ItemMaterialForms.usableFormOf(ambiguous) == null && !RecipeInputs.matches(bamboo, ambiguous)
                        && !paper.matchesItemInput(0, ambiguous)
                        && paper.viewerInputAlternatives(0).stream().noneMatch(s -> s.is(ambiguous.getItem())),
                phase + ": ambiguous tags cannot bypass arbitration through a private recipe group");
        var gtOnly = MaterialTagProbeFixture.stack(MaterialTagProbeFixture.EXT_BAMBOO_DUST);
        helper.assertTrue(gtOnly.is(ItemTags.create(Mc.gregtechId("dust/bamboo"))) == toggleExpected
                        && ItemMaterialForms.formOf(gtOnly) == null && !RecipeInputs.matches(bamboo, gtOnly),
                phase + ": a GT-only tag names an ingredient, not an external form");
        for (var dust : List.of(gtOnly, commonDust)) {
            boolean accepted = toggleExpected && dust == commonDust;
            helper.assertTrue((bath.findRecipe(List.of(dust), List.of(water), false, 9, 9) == paper) == accepted,
                    phase + ": the bath lookup follows current forms for " + dust);
            helper.assertTrue(paper.viewerInputAlternatives(0).stream().anyMatch(s -> s.is(dust.getItem())) == accepted,
                    phase + ": the viewer follows current forms for " + dust);
        }

        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var commonOre = ItemTags.create(ResourceLocation.parse("c:ores/iron"));
        var externalGrid = grid(1, 1, extIronOre.copy());
        var ids = TestRecipeCompat.matchingCraftingIds(manager, externalGrid, level);
        helper.assertTrue(extIronOre.is(commonOre) && ItemMaterialForms.formOf(extIronOre) == null
                        && ids.equals(List.of(MaterialTagProbeFixture.EXT_IRON_ORE_PLAIN_RECIPE)),
                phase + ": a broad ore tag must preserve the third-party recipe as the only match, got " + ids);
        var gtOreIronTag = ItemTags.create(ResourceLocation.fromNamespaceAndPath("gt6ce", "ore/iron"));
        helper.assertFalse(extIronOre.is(gtOreIronTag), phase + ": external ore must not leak into narrow gt6ce:ore/iron");

        ItemStack denseOut = craftViaRecipeManager(helper, grid(1, 1, denseOreStack.copy()));
        helper.assertTrue(
                denseOut.is(denseOreRaw) && denseOut.getCount() == 2,
                phase + ": dense ore keeps 2x oreRaw output, got " + denseOut);

        var dense = MaterialTagProbeFixture.stack(MaterialTagProbeFixture.EXT_DENSE_IRON_ORE);
        for (var ore : List.of(toggleOre, dense)) {
            var grid = grid(1, 1, ore.copy());
            var matches = TestRecipeCompat.matchingCraftingIds(manager, grid, level);
            var expected = toggleExpected ? List.of(FormConversionRules.RECIPE_ID) : List.<ResourceLocation>of();
            helper.assertTrue(ore.is(commonOre) && matches.equals(expected),
                    phase + ": only explicit ore declarations enable GT conversion of " + ore + ", got " + matches);
            if (!toggleExpected) {
                helper.assertTrue(ItemMaterialForms.formOf(ore) == null, phase + ": stale form for " + ore);
                continue;
            }
            var form = ItemMaterialForms.usableFormOf(ore);
            helper.assertTrue(form != null && (ore == dense ? form.name().equals("oreDense")
                            : form.name().equals("ore") && "stone".equals(form.hostId())),
                    phase + ": explicit ore kind and host must survive publication");
            var output = craftViaRecipeManager(helper, grid);
            helper.assertTrue(output.is(oreRawIron) && output.getCount() == (ore == dense ? 2 : 1),
                    phase + ": the explicit ore kind determines yield, got " + output);
        }
    }

    private static void assertIngotOverrides(GameTestHelper helper, boolean blocked, String phase) {
        var tag = ItemTags.create(ResourceLocation.parse("c:ingots/iron"));
        for (var id : List.of(MaterialTagProbeFixture.EXT_EXCLUDED_INGOT, MaterialTagProbeFixture.EXT_INVALID_INGOT)) {
            var stack = MaterialTagProbeFixture.stack(id);
            helper.assertTrue(Ingredient.of(tag).test(stack), phase + ": an override cannot edit a public ingredient");
            boolean listed = gregtech.content.recipe.MaterialDataViewerRecipes.scans().stream()
                    .flatMap(row -> row.viewerInputAlternatives(0).stream())
                    .anyMatch(candidate -> candidate.is(stack.getItem()));
            helper.assertTrue(listed == !blocked, phase + ": scanner alternatives follow live ingot bindings for " + id);
            if (blocked) {
                helper.assertTrue(ItemMaterialForms.formOf(stack) == null && ItemMaterialRegistry.get(stack).isEmpty(),
                        phase + ": neither an exclusion nor a bad explicit binding may fall back to tag discovery for " + id);
            } else {
                helper.assertTrue(ItemMaterialForms.matches("ingot", "Iron", stack)
                                && RecipeInputs.matches(new ItemStack(Items.IRON_INGOT), stack),
                        phase + ": tag discovery applies when the per-item declaration is absent for " + id);
            }
        }
    }

    private static void assertHandRodArbitration(
            GameTestHelper helper, HandMaterialRecipeFamily family, boolean conflict, String phase) {
        var level = helper.getLevel();
        var wire = MaterialTagProbeFixture.stack(MaterialTagProbeFixture.EXT_COPPER_WIRE);
        helper.assertTrue(ItemMaterialForms.matches("wireGt01", "Copper", wire)
                        && ItemMaterialRegistry.get(wire).isEmpty()
                        && Ingredient.of(ItemTags.create(Mc.gregtechId("crafting_inputs/wires/copper"))).test(wire),
                phase + ": a common single-wire tag can declare a crafting role without granting native behavior");
        var rod = MaterialTagProbeFixture.stack(MaterialTagProbeFixture.EXT_IRON_ROD);
        var direct = ItemTags.create(Mc.gregtechId("stick/iron"));
        var consumer = ItemTags.create(Mc.gregtechId("crafting_inputs/rods/iron"));
        helper.assertTrue(rod.is(direct) && rod.is(consumer)
                        && ItemMaterialForms.conflicts(rod.getItem()).size() == (conflict ? 2 : 0),
                phase + ": raw rod tag membership persists when an ingot tag conflicts");
        var manager = level.getRecipeManager();
        var recipe = (CraftingRecipe) RecipeLookupCompat.byKey(manager, HandMaterialRules.RECIPE_ID);
        helper.assertTrue(recipe != null, phase + ": found the dynamic hand-material recipe");
        var saw = GTToolHelper.displayTool(GTToolType.SAW);
        var bolts = GTItems.getStack(MaterialPrefix.bolt, Materials.Iron, 2);
        helper.assertTrue(ItemMaterialForms.matches("stick", "Iron", rod) == !conflict,
                phase + ": conflicts prevent automatic iron rod processing");
        var wooden = new ItemStack(Items.STICK);
        var specs = family.lookup(FocusQuery.outputItem(bolts), manager).specs();
        helper.assertTrue(specs.size() == 1 && ItemStack.matches(specs.get(0).output(), bolts),
                phase + ": the dynamic viewer exposes the iron bolt recipe");
        var spec = specs.get(0);
        helper.assertTrue(spec.inputs().stream().anyMatch(s -> s instanceof SlotSpec.Tag tag && tag.tag().equals(consumer)),
                phase + ": rod slot preserves the consumer tag");
        var display = SyntheticRecipeFactory.create(spec);
        helper.assertTrue(display != null, phase + ": synthesized the iron bolt recipe for transfer");
        var slot = display.getIngredients().get(3);
        for (var member : List.of(rod, wooden)) {
            var grid = grid(2, 2, saw.copy(), ItemStack.EMPTY, ItemStack.EMPTY, member.copy());
            helper.assertTrue(member.is(consumer) && slot.test(member), phase + ": tag and backing accept " + member);
            helper.assertTrue(TestRecipeCompat.matches(recipe, grid, level), phase + ": hand saw accepts " + member);
            // A wooden stick also matches the wood-bolt recipe. RecipeManager tie order is loader-specific.
            var ids = TestRecipeCompat.matchingCraftingIds(manager, grid, level);
            var result = TestRecipeCompat.assemble(recipe, grid, level.registryAccess());
            helper.assertTrue(ids.contains(HandMaterialRules.RECIPE_ID) && ItemStack.matches(result, bolts),
                    phase + ": hand sawing " + member + " got " + result + " from " + ids);
            if (member.is(rod.getItem())) {
                helper.assertTrue(ItemStack.matches(tryCraftViaRecipeManager(helper, grid), bolts),
                        phase + ": external rod crafts two iron bolts via RecipeManager");
            }
            helper.assertTrue(family.lookup(FocusQuery.inputItem(member), manager).specs().stream()
                            .anyMatch(s -> s.id().equals(spec.id())),
                    phase + ": reverse lookup follows rod tag membership " + member);
        }
        var exactRod = CraftingMaterialForms.conversionIngredient(
                GTItems.getStack(MaterialPrefix.stick, Materials.Iron), ItemMaterialForms.aliases(),
                new gregtech.engine.material.FormIdentity.Key("stick", "Iron"));
        helper.assertTrue(ItemMaterialForms.matches("stick", "Wood", wooden) && !exactRod.test(wooden)
                        && exactRod.test(rod) == !conflict,
                phase + ": consumer membership cannot grant an iron form for conversion");
        var gemPlate = ItemTags.create(Mc.gregtechId("plate_gem/glass"));
        var exactPlate = CraftingMaterialForms.conversionIngredient(
                new ItemStack(Items.GLASS_PANE), ItemMaterialForms.aliases(),
                new gregtech.engine.material.FormIdentity.Key("plateGem", "Glass"));
        helper.assertTrue(new ItemStack(Items.PAPER).is(gemPlate) && Ingredient.of(gemPlate).test(new ItemStack(Items.PAPER))
                        && !exactPlate.test(new ItemStack(Items.PAPER)) && exactPlate.test(new ItemStack(Items.GLASS_PANE)),
                phase + ": GT's exact gem plate slot preserves real aliases but not unrelated tag members");
        helper.assertTrue(slot.test(GTItems.getStack(MaterialPrefix.stick, Materials.Iron))
                        && java.util.Arrays.stream(slot.getItems()).anyMatch(s -> s.is(rod.getItem()))
                        && Ingredient.of(direct).test(rod) && Ingredient.of(consumer).test(rod),
                phase + ": ordinary tag ingredients do not arbitrate material-form conflicts");
        var union = Ingredient.fromValues(java.util.stream.Stream.of(
                new Ingredient.TagValue(consumer), new Ingredient.ItemValue(rod)));
        helper.assertTrue(union.test(rod)
                        && Ingredient.of(ItemTags.create(ResourceLocation.parse("c:ingots/iron"))).test(rod) == conflict,
                phase + ": explicit alternatives and ordinary third-party tag predicates are unaffected");
        var mixed = Ingredient.fromValues(java.util.stream.Stream.of(
                new Ingredient.ItemValue(new ItemStack(Items.APPLE)), new Ingredient.TagValue(ItemTags.PLANKS),
                new Ingredient.TagValue(consumer), new Ingredient.TagValue(gemPlate)));
        helper.assertTrue(mixed.test(new ItemStack(Items.APPLE)) && mixed.test(new ItemStack(Items.OAK_PLANKS))
                        && mixed.test(rod) && mixed.test(new ItemStack(Items.GLASS_PANE)) && mixed.test(wooden) && mixed.test(new ItemStack(Items.PAPER)),
                phase + ": all branches of vanilla ingredient unions preserve their own membership");
    }

    private static void assertSteelPlateInputs(GameTestHelper helper, boolean toggleExpected, String phase) {
        var mold = stack("extruder_shape_plate");
        var page = MaterialUnitSources.entries().stream()
                .filter(entry -> entry.unit().is(item("unit_steel"))
                        && entry.molds().stream().anyMatch(stack -> stack.is(mold.getItem())))
                .findFirst().orElseThrow();
        for (var id : List.of(MaterialTagProbeFixture.EXT_STEEL_ROD_C, MaterialTagProbeFixture.EXT_STEEL_ROD_FORGE,
                MaterialTagProbeFixture.EXT_STEEL_ROD_TOGGLE)) {
            var rods = MaterialTagProbeFixture.stack(id).copyWithCount(2);
            boolean expected = !id.equals(MaterialTagProbeFixture.EXT_STEEL_ROD_TOGGLE) || toggleExpected;
            var row = MachineRecipeMaps.Extruder.findRecipe(List.of(rods, mold), List.of(), false, 2, 3);
            helper.assertTrue(expected ? row != null && row.getOutput(0).is(item("plate_steel")) : row == null,
                    phase + " extruder input " + id);
            long shown = page.members().stream().filter(stack -> stack.is(rods.getItem())).count();
            helper.assertTrue(shown == (expected ? 1 : 0), phase + " steel plate viewer input " + id);
        }
    }

    private static void assertExternalTagLoaderInvariants(GameTestHelper helper) {
        ItemStack gtOnlyCopperPlate = MaterialTagProbeFixture.stack(MaterialTagProbeFixture.EXT_COPPER_PLATE_GT_ONLY);
        var copperConsumer =
                ItemTags.create(ResourceLocation.fromNamespaceAndPath("gt6ce", "crafting_inputs/plates/copper"));
        var copperForge = ItemTags.create(ResourceLocation.fromNamespaceAndPath("forge", "plates/copper"));
        helper.assertTrue(
                gtOnlyCopperPlate.is(copperConsumer),
                "external item in #gt6ce:plate/copper enters gt6ce:crafting_inputs/plates/copper");
        helper.assertTrue(ItemMaterialForms.formOf(gtOnlyCopperPlate) == null,
                "neither a GT leaf nor its consumer tag declares an external item form");
        helper.assertFalse(
                gtOnlyCopperPlate.is(copperForge),
                "external item in #gt6ce:plate/copper must not leak to forge:plates/copper");

        // Real TagLoader cycle stress: forge:rods/steel requires #gt6ce:stick/steel and c:rods/steel requires #forge:rods/steel,
        // while MaterialTagPack emits optional #c:rods/steel on forge:rods/steel.
        var steelConsumer =
                ItemTags.create(ResourceLocation.fromNamespaceAndPath("gt6ce", "crafting_inputs/rods/steel"));
        helper.assertTrue(
                stack("stick_steel").is(steelConsumer),
                "native stick_steel survives external forge/c required-cycle pack");
        helper.assertTrue(
                MaterialTagProbeFixture.stack(MaterialTagProbeFixture.EXT_STEEL_ROD_FORGE).is(steelConsumer),
                "external #forge:rods/steel member enters gt6ce:crafting_inputs/rods/steel");
        helper.assertTrue(
                MaterialTagProbeFixture.stack(MaterialTagProbeFixture.EXT_STEEL_ROD_C).is(steelConsumer),
                "external #c:rods/steel member enters gt6ce:crafting_inputs/rods/steel");

        ItemStack extTungstensteel = MaterialTagProbeFixture.stack(MaterialTagProbeFixture.EXT_TUNGSTENSTEEL_PLATE);
        var tungstenConsumer =
                ItemTags.create(ResourceLocation.fromNamespaceAndPath("gt6ce", "crafting_inputs/plates/tungsten_steel"));
        var tungstenForge = ItemTags.create(ResourceLocation.fromNamespaceAndPath("forge", "plates/tungsten_steel"));
        helper.assertTrue(
                extTungstensteel.is(tungstenConsumer),
                "external #forge:plates/tungstensteel enters gt6ce:crafting_inputs/plates/tungsten_steel");
        helper.assertFalse(
                extTungstensteel.is(tungstenForge),
                "external #forge:plates/tungstensteel must not leak into forge:plates/tungsten_steel");
    }

    private static ItemStack tryCraftViaRecipeManager(GameTestHelper helper, CraftingContainer craftGrid) {
        var level = helper.getLevel();
        var query = RecipeLookupCompat.craftingQuery(craftGrid);
        var match = query.find(level.getRecipeManager(), level);
        return match == null ? ItemStack.EMPTY : query.assemble(match, level.registryAccess());
    }

    private static ItemStack craftViaRecipeManager(GameTestHelper helper, CraftingContainer craftGrid) {
        var level = helper.getLevel();
        var query = RecipeLookupCompat.craftingQuery(craftGrid);
        var match = query.find(level.getRecipeManager(), level);
        helper.assertTrue(match != null, "RecipeManager matched crafting grid");
        return query.assemble(match, level.registryAccess());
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
                matchedTag, "expected single-tag ingredient #" + expectedTag + " matching " + expectedMember);
    }

    private static JsonElement serializeIngredient(Ingredient ingredient) {
        return CraftingRecipeCompat.ingredientToJson(ingredient);
    }

    private static CraftingContainer grid(int width, int height, ItemStack... items) {
        var menu = new AbstractContainerMenu(null, -1) {
            @Override
            public ItemStack quickMoveStack(Player player, int index) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player player) {
                return true;
            }
        };
        var container = new TransientCraftingContainer(menu, width, height);
        for (int i = 0; i < items.length && i < width * height; i++) {
            container.setItem(i, items[i]);
        }
        return container;
    }

    private static Item item(String path) {
        return Mc.item(Mc.gregtechId(path));
    }

    private static ItemStack stack(String path) {
        return new ItemStack(item(path));
    }
}
