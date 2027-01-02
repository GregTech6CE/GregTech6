package gregtech.compat.dynamic.crafting.families;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.bridge.stack.StackData;
import gregtech.compat.common.MaterialAtlas;
import gregtech.compat.common.MaterialAtlasTestFixtures;
import gregtech.compat.dynamic.FocusQuery;
import gregtech.compat.dynamic.crafting.CraftingDisplaySpec;
import gregtech.compat.dynamic.crafting.SlotSpec;
import gregtech.compat.dynamic.crafting.SyntheticRecipeFactory;
import gregtech.compat.dynamic.crafting.TransferPolicy;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.item.GTToolItem;
import gregtech.content.material.Materials;
import gregtech.content.recipe.OriginalHandCraftingRecipe;
import gregtech.content.recipe.OriginalHandCraftingRules;
import gregtech.content.recipe.WireSizeRules;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTElectricItems;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTToolItems;
import gregtech.content.tool.ElectricToolAssembly;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.crafting.Ingredient;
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
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.ShapedRecipe;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/**
 * GameTests for dynamic {@link OriginalHandCraftingRecipe}, {@link OriginalHandCraftingRules}, and
 * {@link OriginalHandCraftingFamily} under live registries and tags.
 */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class OriginalHandCraftingFamilyTests {
    private static final String BATCH = "dynamic_recipe_families";

    private OriginalHandCraftingFamilyTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void backendDynamicCraftingMatchesAllEightFamiliesAndAppliesWear(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var access = level.registryAccess();

        // Per-template dynamic gt6ce:original_hand_crafting/* ShapedRecipes replace ~5,150 static rows.
        var activeTemplates = OriginalHandCraftingRules.activeTemplates(manager);
        helper.assertTrue(
                activeTemplates.size() >= 30 && activeTemplates.size() <= 45,
                "expected ~36 dynamic original_hand_crafting template recipes, got " + activeTemplates.size());
        for (var entry : activeTemplates.entrySet()) {
            var recipe = entry.getValue();
            helper.assertTrue(
                    recipe.isSpecial() && !recipe.isIncomplete() && recipe.getResultItem(access).isEmpty(),
                    "template recipe is special, complete, and has empty base result: " + entry.getKey());
        }
        long leakedStaticCount = RecipeLookupCompat.craftingEntries(manager).stream()
                .filter(e -> "gt6ce".equals(e.id().getNamespace()))
                .filter(e -> {
                    String path = e.id().getPath();
                    return path.startsWith("hand/raw_tool_heads/")
                            || path.startsWith("hand/machine_casing/")
                            || path.startsWith("hand/rod/")
                            || path.startsWith("hand/buzzsaw/")
                            || path.startsWith("hand/tool_head/")
                            || path.startsWith("hand/wire/")
                            || path.startsWith("hand/anvil/")
                            || path.startsWith("hand/storage/chest_")
                            || path.startsWith("hand/storage/advanced_crafting_table_")
                            || path.startsWith("hand/storage/charging_crafting_table_")
                            || path.startsWith("hand/storage/drawer_quad_")
                            || path.startsWith("hand/storage/safe_")
                            || path.startsWith("hand/storage/key_safe_")
                            || path.startsWith("hand/storage/reinforced_wood_chest_")
                            || path.startsWith("hand/storage/mass_storage_")
                            || path.startsWith("hand/storage/logistics_mass_storage_");
                })
                .count();
        helper.assertTrue(
                leakedStaticCount == 0,
                "expected 0 static dynamicized original hand recipes in RecipeManager, got " + leakedStaticCount);

        var allEntries = OriginalHandCraftingRules.allEntries();
        helper.assertTrue(
                allEntries.size() > 4500,
                "OriginalHandCraftingRules compiles full material-templated catalog, got " + allEntries.size());
        var seenIds = new HashSet<ResourceLocation>(allEntries.size());
        for (var entry : allEntries) {
            helper.assertTrue(seenIds.add(entry.id()), "duplicate OriginalHandCraftingRules id: " + entry.id());
        }

        // 1) Raw tool head finishing: raw copper axe head + file -> copper axe head, unmirrored, bare tool rejected.
        var file = GTToolHelper.displayTool(GTToolType.FILE);
        var rawAxeCopper = GTItems.getStack(MaterialPrefix.toolHeadRawAxe, Materials.Copper, 1);
        var axeHeadCopper = GTItems.getStack(MaterialPrefix.toolHeadAxe, Materials.Copper, 1);
        var rawGrid = grid(2, 2, rawAxeCopper, ItemStack.EMPTY, ItemStack.EMPTY, file);
        var rawQuery = RecipeLookupCompat.craftingQuery(rawGrid);
        var rawMatch = rawQuery.find(manager, level);
        var rawTemplateId = OriginalHandCraftingRules.templateRecipeId("raw_tool_heads/tool_head_raw_axe");
        helper.assertTrue(
                rawMatch != null
                        && rawTemplateId.equals(rawMatch.id())
                        && rawQuery.assemble(rawMatch, access).is(axeHeadCopper.getItem()),
                "raw copper axe head + file finishes into copper axe head");
        var rawRemains = rawQuery.positionedRemainingItems(rawMatch);
        helper.assertTrue(
                rawRemains.get(3).is(file.getItem())
                        && rawRemains.get(3).getDamageValue() == GTToolHelper.craftDamage(file),
                "file returns worn with GT craftDamage");
        var mirroredRaw = grid(2, 2, ItemStack.EMPTY, rawAxeCopper, file, ItemStack.EMPTY);
        var mirroredMatch = RecipeLookupCompat.craftingQuery(mirroredRaw).find(manager, level);
        helper.assertTrue(
                mirroredMatch == null || !OriginalHandCraftingRules.isTemplateRecipe(manager, mirroredMatch.id()),
                "mirrored raw tool head finishing must not match");
        var bareFile = new ItemStack(GTToolItems.get(GTToolType.FILE));
        var bareRaw = grid(2, 2, rawAxeCopper, ItemStack.EMPTY, ItemStack.EMPTY, bareFile);
        var bareRawMatch = RecipeLookupCompat.craftingQuery(bareRaw).find(manager, level);
        helper.assertTrue(
                bareRawMatch == null || !OriginalHandCraftingRules.isTemplateRecipe(manager, bareRawMatch.id()),
                "bare uninitialized file must not craft original_hand_crafting");

        // 2) Circular saw blade (4 plates + wrench, hammer, file, wire cutter); coated SteelGalvanized excluded.
        var wrench = GTToolHelper.displayTool(GTToolType.WRENCH);
        var hammer = GTToolHelper.displayTool(GTToolType.HARD_HAMMER);
        var wireCutter = GTToolHelper.displayTool(GTToolType.WIRE_CUTTER);
        var copperPlate = GTItems.getStack(MaterialPrefix.plate, Materials.Copper, 1);
        var steelPlate = GTItems.getStack(MaterialPrefix.plate, Materials.Steel, 1);
        var steelBuzzsaw = GTItems.getStack(MaterialPrefix.toolHeadBuzzSaw, Materials.Steel, 1);
        helper.assertFalse(steelBuzzsaw.isEmpty(), "steel buzzsaw blade must be registered");
        var buzzGrid = grid(
                3,
                3,
                wrench,
                steelPlate,
                hammer,
                steelPlate,
                ItemStack.EMPTY,
                steelPlate,
                file,
                steelPlate,
                wireCutter);
        var buzzQuery = RecipeLookupCompat.craftingQuery(buzzGrid);
        var buzzMatch = buzzQuery.find(manager, level);
        var buzzTemplateId = OriginalHandCraftingRules.templateRecipeId("buzzsaw/plate");
        helper.assertTrue(
                buzzMatch != null
                        && buzzTemplateId.equals(buzzMatch.id())
                        && buzzQuery.assemble(buzzMatch, access).is(steelBuzzsaw.getItem()),
                "4x steel plate + 4 tools crafts steel buzzsaw blade");
        var galvPlate = GTItems.getStack(MaterialPrefix.plate, Materials.SteelGalvanized, 1);
        var galvBuzzGrid = grid(
                3,
                3,
                wrench,
                galvPlate,
                hammer,
                galvPlate,
                ItemStack.EMPTY,
                galvPlate,
                file,
                galvPlate,
                wireCutter);
        var galvBuzzMatch = RecipeLookupCompat.craftingQuery(galvBuzzGrid).find(manager, level);
        helper.assertTrue(
                galvBuzzMatch == null || !OriginalHandCraftingRules.isTemplateRecipe(manager, galvBuzzMatch.id()),
                "coated SteelGalvanized is excluded from buzzsaw crafting");

        // 3) Electric tool head: chainsaw head (steel plates + steel rings + bronze chain + hammer).
        var steelRing = GTItems.getStack(MaterialPrefix.ring, Materials.Steel, 1);
        var bronzeChain = GTItems.getStack(MaterialPrefix.chain, Materials.Bronze, 1);
        var bronzeChainsawHead = GTItems.getStack(MaterialPrefix.toolHeadChainsaw, Materials.Bronze, 1);
        if (!bronzeChain.isEmpty() && !bronzeChainsawHead.isEmpty()) {
            var chainGrid = grid(
                    3,
                    3,
                    steelPlate,
                    steelRing,
                    steelPlate,
                    bronzeChain,
                    hammer,
                    bronzeChain,
                    steelPlate,
                    steelRing,
                    steelPlate);
            var chainQuery = RecipeLookupCompat.craftingQuery(chainGrid);
            var chainMatch = chainQuery.find(manager, level);
            helper.assertTrue(
                    chainMatch != null
                            && OriginalHandCraftingRules.templateRecipeId("tool_head/chainsaw").equals(chainMatch.id())
                            && chainQuery.assemble(chainMatch, access).is(bronzeChainsawHead.getItem()),
                    "bronze chainsaw head crafts via gt6ce:original_hand_crafting/tool_head/chainsaw");
        }

        // 4) 1x Wire (2x1 shaped: copper plate + wire cutter -> 1x copper wire; mirrored rejected).
        Item copperWire1x = WireSizeRules.wireItem("copper", 1);
        var wireGrid = grid(2, 2, copperPlate, wireCutter, ItemStack.EMPTY, ItemStack.EMPTY);
        var wireQuery = RecipeLookupCompat.craftingQuery(wireGrid);
        var wireMatch = wireQuery.find(manager, level);
        var wireTemplateId = OriginalHandCraftingRules.templateRecipeId("wire");
        helper.assertTrue(
                wireMatch != null
                        && wireTemplateId.equals(wireMatch.id())
                        && wireQuery.assemble(wireMatch, access).is(copperWire1x),
                "copper plate + wire cutter crafts 1x copper wire");
        var mirroredWire = grid(2, 2, wireCutter, copperPlate, ItemStack.EMPTY, ItemStack.EMPTY);
        var mirroredWireMatch = RecipeLookupCompat.craftingQuery(mirroredWire).find(manager, level);
        helper.assertTrue(
                mirroredWireMatch == null || !OriginalHandCraftingRules.isTemplateRecipe(manager, mirroredWireMatch.id()),
                "mirrored wire cutting must not match");

        // 5) Material anvil: 7x iron ingot + hammer -> iron anvil.
        Item ironAnvil = BuiltInRegistries.ITEM.get(Mc.gregtechId("anvil_iron"));
        if (ironAnvil != Items.AIR) {
            var ironIngot = new ItemStack(Items.IRON_INGOT);
            var anvilGrid = grid(
                    3,
                    3,
                    ironIngot,
                    ironIngot,
                    ironIngot,
                    hammer,
                    ironIngot,
                    ItemStack.EMPTY,
                    ironIngot,
                    ironIngot,
                    ironIngot);
            var anvilQuery = RecipeLookupCompat.craftingQuery(anvilGrid);
            var anvilMatch = anvilQuery.find(manager, level);
            helper.assertTrue(
                    anvilMatch != null
                            && OriginalHandCraftingRules.templateRecipeId("anvil").equals(anvilMatch.id())
                            && anvilQuery.assemble(anvilMatch, access).is(ironAnvil),
                    "iron anvil crafts via gt6ce:original_hand_crafting/anvil");
        }

        // 6) Metal storage: steel chest (3x3 with saw + wrench) and steel bottle crate (3x2 with screwdriver).
        var saw = GTToolHelper.displayTool(GTToolType.SAW);
        var screwdriver = GTToolHelper.displayTool(GTToolType.SCREWDRIVER);
        var steelStick = GTItems.getStack(MaterialPrefix.stick, Materials.Steel, 1);
        Item steelChest = BuiltInRegistries.ITEM.get(Mc.gregtechId("chest_steel"));
        var chestGrid = grid(
                3, 3, saw, steelPlate, wrench, steelRing, steelStick, steelRing, steelPlate, steelPlate, steelPlate);
        var chestQuery = RecipeLookupCompat.craftingQuery(chestGrid);
        var chestMatch = chestQuery.find(manager, level);
        helper.assertTrue(
                chestMatch != null
                        && OriginalHandCraftingRules.templateRecipeId("storage/chest").equals(chestMatch.id())
                        && chestQuery.assemble(chestMatch, access).is(steelChest),
                "steel chest crafts via gt6ce:original_hand_crafting/storage/chest");

        var steelSmallCasing = GTItems.getStack(MaterialPrefix.itemCasing, Materials.Steel, 1);
        var steelScrew = GTItems.getStack(MaterialPrefix.screw, Materials.Steel, 1);
        Item steelCrate = BuiltInRegistries.ITEM.get(Mc.gregtechId("bottle_crate_steel"));
        var crateGrid = grid(
                3,
                3,
                steelSmallCasing,
                screwdriver,
                steelSmallCasing,
                steelScrew,
                steelSmallCasing,
                steelScrew,
                ItemStack.EMPTY,
                ItemStack.EMPTY,
                ItemStack.EMPTY);
        var crateQuery = RecipeLookupCompat.craftingQuery(crateGrid);
        var crateMatch = crateQuery.find(manager, level);
        helper.assertTrue(
                crateMatch != null
                        && OriginalHandCraftingRules.templateRecipeId("storage/bottle_crate").equals(crateMatch.id())
                        && crateQuery.assemble(crateMatch, access).is(steelCrate),
                "steel bottle crate crafts via gt6ce:original_hand_crafting/storage/bottle_crate");

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void viewerFamilyProvidesCompactSummariesExactLookupsAndPinnedToolMaterials(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var access = level.registryAccess();
        var family = new OriginalHandCraftingFamily();

        var wireTemplateId = OriginalHandCraftingRules.templateRecipeId("wire");
        helper.assertTrue(
                family.hidesNativeRecipe(wireTemplateId, manager)
                        && family.hidesNativeRecipeInJei(wireTemplateId, manager),
                "OriginalHandCraftingFamily hides native template recipes in EMI and JEI");

        // Compact EMI static summaries (~36 templates instead of ~5,700 static rows).
        var statics = family.staticEmiSpecs(manager, access);
        helper.assertTrue(
                statics.size() >= 30 && statics.size() <= 45,
                "expected ~36 compact static EMI summaries, got " + statics.size());
        var staticIds = new HashSet<ResourceLocation>(statics.size());
        for (CraftingDisplaySpec summary : statics) {
            helper.assertTrue(staticIds.add(summary.id()), "duplicate static summary id: " + summary.id());
            helper.assertTrue(
                    summary.transferPolicy() == TransferPolicy.DISPLAY_ONLY && !summary.effectiveSupportsRecipeTree(),
                    "static summary must be DISPLAY_ONLY without BoM: " + summary.id());
        }

        // Exact R lookups across representative families.
        var copperAxeHead = GTItems.getStack(MaterialPrefix.toolHeadAxe, Materials.Copper, 1);
        var axeHeadR = family.lookup(FocusQuery.outputItem(copperAxeHead), manager, access);
        helper.assertTrue(
                axeHeadR.replaceStaticSummaries() && axeHeadR.specs().size() == 1,
                "copper axe head R returns 1 exact finishing spec");
        var axeHeadSpec = axeHeadR.specs().get(0);
        helper.assertTrue(
                axeHeadSpec.transferPolicy() == TransferPolicy.FULL_CRAFTING_AND_PATTERN
                        && axeHeadSpec.hasRemainderSlots()
                        && axeHeadSpec.remainder() != null
                        && axeHeadSpec.requiredStaticSummaryId() != null
                        && staticIds.contains(axeHeadSpec.requiredStaticSummaryId()),
                "copper axe head exact spec has FULL_CRAFTING_AND_PATTERN, remainder, and valid summary id");
        helper.assertTrue(
                SyntheticRecipeFactory.create(axeHeadSpec) instanceof ShapedRecipe shaped
                        && shaped.getWidth() == 2
                        && shaped.getHeight() == 2,
                "copper axe head synthesizes 2x2 ShapedRecipe");

        var steelCasing = GTBlocks.getStack(BlockMaterialPrefix.casingMachine, Materials.Steel);
        var casingR = family.lookup(FocusQuery.outputItem(steelCasing), manager, access);
        helper.assertTrue(
                casingR.specs().size() == 1
                        && SyntheticRecipeFactory.create(casingR.specs().get(0)) instanceof ShapedRecipe,
                "steel machine casing R synthesizes exact 3x3 ShapedRecipe");

        Item copperWire1x = WireSizeRules.wireItem("copper", 1);
        var wireR = family.lookup(FocusQuery.outputItem(new ItemStack(copperWire1x)), manager, access);
        helper.assertTrue(
                wireR.specs().size() == 1
                        && SyntheticRecipeFactory.create(wireR.specs().get(0)) instanceof ShapedRecipe wireShaped
                        && wireShaped.getWidth() == 2
                        && wireShaped.getHeight() == 1,
                "1x copper wire R synthesizes exact 2x1 ShapedRecipe");

        // Exact U lookup on concrete raw tool head -> 1 craftable spec.
        var rawAxeCopper = GTItems.getStack(MaterialPrefix.toolHeadRawAxe, Materials.Copper, 1);
        var rawU = family.lookup(FocusQuery.inputItem(rawAxeCopper), manager, access);
        helper.assertTrue(
                rawU.specs().size() == 1
                        && rawU.specs().get(0).transferPolicy() == TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                "raw copper axe head U resolves 1 exact craftable spec");

        // Shared tool U lookup on a damaged Copper file pins Copper material at damage 0 across compact summaries.
        var copperFile = GTToolItem.create(GTToolType.FILE, Materials.Copper, GTMaterialRegistry.get("Wood"));
        helper.assertFalse(copperFile.isEmpty(), "copper file must be creatable");
        copperFile.setDamageValue(Math.min(100, Math.max(1, copperFile.getMaxDamage() - 1)));
        var fileU = family.lookup(FocusQuery.inputItem(copperFile), manager, access);
        helper.assertTrue(
                !fileU.isEmpty() && fileU.specs().size() < 25,
                "copper file U resolves compact summaries (<25), got " + fileU.specs().size());
        for (CraftingDisplaySpec spec : fileU.specs()) {
            helper.assertTrue(
                    spec.transferPolicy() == TransferPolicy.DISPLAY_ONLY
                            && spec.requiredStaticSummaryId() != null
                            && staticIds.contains(spec.requiredStaticSummaryId()),
                    "copper file summary is DISPLAY_ONLY with valid summary ID: " + spec.id());
            boolean hasPinnedCopperFile = spec.inputs().stream()
                    .anyMatch(slot -> slot instanceof SlotSpec.Exact exact
                            && exact.stack().is(copperFile.getItem())
                            && GTToolHelper.getHead(exact.stack()) == Materials.Copper
                            && exact.stack().getDamageValue() == 0);
            helper.assertTrue(
                    hasPinnedCopperFile,
                    "copper file U must pin queried Copper file at full durability: " + spec.id());
        }

        // Shared tool U lookup on a damaged Copper saw pins Copper material on metal storage summaries.
        var copperSaw = GTToolItem.create(GTToolType.SAW, Materials.Copper, GTMaterialRegistry.get("Wood"));
        copperSaw.setDamageValue(Math.min(100, Math.max(1, copperSaw.getMaxDamage() - 1)));
        var sawU = family.lookup(FocusQuery.inputItem(copperSaw), manager, access);
        helper.assertTrue(sawU.specs().size() == 2, "copper saw U resolves chest + reinforced_wood_chest summaries");
        for (CraftingDisplaySpec spec : sawU.specs()) {
            boolean hasPinnedCopperSaw = spec.inputs().stream()
                    .anyMatch(slot -> slot instanceof SlotSpec.Exact exact
                            && exact.stack().is(copperSaw.getItem())
                            && GTToolHelper.getHead(exact.stack()) == Materials.Copper
                            && exact.stack().getDamageValue() == 0);
            helper.assertTrue(hasPinnedCopperSaw, "copper saw U pins Copper material: " + spec.id());
        }

        // Unpowered empty electric chassis returns empty.
        var emptyChainsaw = GTElectricItems.get(ElectricToolAssembly.CHAINSAW.id).emptyChassis();
        helper.assertTrue(
                family.lookup(FocusQuery.inputItem(emptyChainsaw), manager, access).isEmpty(),
                "unpowered empty electric chassis returns empty on original_hand_crafting U");

        // Inactive RecipeManager suppresses all static and dynamic specs.
        var emptyManager = CraftingRecipeCompat.newScratchRecipeManager(access);
        emptyManager.replaceRecipes(List.of());
        helper.assertTrue(
                family.staticEmiSpecs(emptyManager, access).isEmpty()
                        && family.lookup(FocusQuery.outputItem(copperAxeHead), emptyManager, access)
                                .isEmpty()
                        && family.lookup(FocusQuery.inputItem(rawAxeCopper), emptyManager, access)
                                .isEmpty(),
                "inactive RecipeManager suppresses all original_hand_crafting viewer specs");

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void ae2ShapedSubstitutionsExposeToolFamiliesSharedSlotsAndRejectWrongMaterials(
            GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var access = level.registryAccess();

        // 1) Wire template (2x1 ShapedRecipe): slot 1 exposes regular, pocket, and electric wire cutters.
        var wireRecipe = OriginalHandCraftingRules.activeRecipe(manager, "wire");
        helper.assertTrue(
                wireRecipe != null && wireRecipe.getWidth() == 2 && wireRecipe.getHeight() == 1,
                "wire template is registered as a 2x1 ShapedRecipe");
        var wireIngredients = wireRecipe.getIngredients();
        helper.assertTrue(wireIngredients.size() == 2, "wire template exposes 2 shaped ingredient slots");
        Item regularCutter = GTToolItems.get(GTToolType.WIRE_CUTTER);
        Item pocketCutter = GTToolItems.get(GTToolType.POCKET_WIRE_CUTTER);
        helper.assertTrue(pocketCutter != null && pocketCutter != Items.AIR, "pocket wire cutter must be registered");
        var toolCandidates = wireIngredients.get(1).getItems();
        helper.assertTrue(
                Arrays.stream(toolCandidates).anyMatch(s -> s.is(regularCutter))
                        && Arrays.stream(toolCandidates).anyMatch(s -> s.is(pocketCutter)),
                "wire template slot 1 exposes both regular and pocket wire cutters for AE2 substitution");

        // Substituting pocket wire cutter in the 2x1 grid crafts 1x copper wire and returns worn pocket tool.
        var copperPlate = GTItems.getStack(MaterialPrefix.plate, Materials.Copper, 1);
        var pocketStack = GTToolItem.create(GTToolType.POCKET_WIRE_CUTTER, Materials.Steel, Materials.Steel);
        helper.assertFalse(pocketStack.isEmpty(), "pocket wire cutter must be creatable");
        var pocketGrid = grid(2, 1, copperPlate, pocketStack);
        var pocketQuery = RecipeLookupCompat.craftingQuery(pocketGrid);
        var pocketMatch = pocketQuery.find(manager, level);
        Item copperWire1x = WireSizeRules.wireItem("copper", 1);
        helper.assertTrue(
                pocketMatch != null
                        && OriginalHandCraftingRules.templateRecipeId("wire").equals(pocketMatch.id())
                        && pocketQuery.assemble(pocketMatch, access).is(copperWire1x),
                "pocket wire cutter substitutes in wire template to craft 1x copper wire");
        var pocketRemains = pocketQuery.positionedRemainingItems(pocketMatch);
        helper.assertTrue(
                pocketRemains.get(1).is(pocketCutter)
                        && pocketRemains.get(1).getDamageValue() == GTToolHelper.craftDamage(pocketStack),
                "pocket wire cutter returns worn remainder");

        // Wrong-material substitution produces a different output so AE2 isItemValid rejects it.
        var ironPlate = GTItems.getStack(MaterialPrefix.plate, Materials.Iron, 1);
        var wrongGrid = grid(2, 1, ironPlate, pocketStack);
        var wrongQuery = RecipeLookupCompat.craftingQuery(wrongGrid);
        var wrongMatch = wrongQuery.find(manager, level);
        helper.assertTrue(
                wrongMatch == null || !wrongQuery.assemble(wrongMatch, access).is(copperWire1x),
                "iron plate must not assemble into 1x copper wire");

        // 2) Reinforced wooden chest template (3x3): center slot exposes wooden chests tag, corners expose tools.
        var reinforcedRecipe = OriginalHandCraftingRules.activeRecipe(manager, "storage/reinforced_wood_chest");
        helper.assertTrue(
                reinforcedRecipe != null
                        && reinforcedRecipe.getWidth() == 3
                        && reinforcedRecipe.getHeight() == 3,
                "reinforced_wood_chest template is a 3x3 ShapedRecipe");
        var reinforcedIngredients = reinforcedRecipe.getIngredients();
        helper.assertTrue(
                reinforcedIngredients.size() == 9
                        && reinforcedIngredients.get(4).test(new ItemStack(Items.CHEST))
                        && reinforcedIngredients.get(0).getItems().length >= 2
                        && reinforcedIngredients.get(2).getItems().length >= 2,
                "reinforced_wood_chest exposes wooden chest tag and expanded saw/wrench tools");

        // 3) Electric chainsaw head template (3x3): steel plate slots expose ANY.Steel variants.
        var chainsawRecipe = OriginalHandCraftingRules.activeRecipe(manager, "tool_head/chainsaw");
        helper.assertTrue(chainsawRecipe != null, "tool_head/chainsaw template is active");
        var steelPlateIngredient = chainsawRecipe.getIngredients().get(0);
        helper.assertTrue(
                steelPlateIngredient.test(GTItems.getStack(MaterialPrefix.plate, Materials.Steel, 1))
                        && steelPlateIngredient.test(
                                GTItems.getStack(MaterialPrefix.plate, Materials.SteelMagnetic, 1)),
                "tool_head/chainsaw exposes ANY.Steel plate variants for AE2 substitution");

        // 4) Every active template keeps all occupied pattern slots non-empty so EMI shaped
        // remainder scanning preserves exact width x height without cropping or OOB errors,
        // and native getIngredients() accepts representative enabled material entries per template.
        helper.assertTrue(
                wireRecipe != null && wireRecipe.getIngredients().get(0).test(copperPlate),
                "wire template native slot 0 ingredient must accept copper plate");
        var displayToolCache = new HashMap<OriginalHandCraftingRules.SlotMatcher.Tool, Ingredient>();
        var displayTagCache = new HashMap<TagKey<Item>, Ingredient>();
        var keyMaterials = java.util.Set.of(
                Materials.Copper.resolve(),
                Materials.Iron.resolve(),
                Materials.Steel.resolve(),
                Materials.Bronze.resolve());
        for (var templateEntry : OriginalHandCraftingRules.activeTemplates(manager).entrySet()) {
            var recipe = templateEntry.getValue();
            var ingredients = recipe.getIngredients();
            int expectedSize = recipe.getWidth() * recipe.getHeight();
            helper.assertTrue(
                    ingredients.size() == expectedSize,
                    "template ingredients size matches width*height for " + templateEntry.getKey());
            var templateEntries = OriginalHandCraftingRules.entriesForTemplate(templateEntry.getKey());
            var sampleEntry = templateEntries.get(0);
            var sampleItems = new ItemStack[expectedSize];
            for (int i = 0; i < expectedSize; i++) {
                boolean occupied = !(sampleEntry.slots().get(i) instanceof OriginalHandCraftingRules.SlotMatcher.Empty);
                var items = ingredients.get(i).getItems();
                if (occupied) {
                    helper.assertTrue(
                            items.length > 0,
                            "occupied slot " + i + " must have non-empty ingredient for " + templateEntry.getKey());
                    sampleItems[i] = items[0].copy();
                } else {
                    sampleItems[i] = ItemStack.EMPTY;
                }
            }
            var sampleGrid = grid(recipe.getWidth(), recipe.getHeight(), sampleItems);
            for (int i = 0; i < expectedSize; i++) {
                CraftingRecipeCompat.remainingItemAt(recipe, sampleGrid, i);
            }
            boolean hasEnabledEntry = false;
            boolean checkedSlot = false;
            for (int idx = 0; idx < templateEntries.size(); idx++) {
                var entry = templateEntries.get(idx);
                if (recipe.isMaterialDisabled(entry.material())) continue;
                hasEnabledEntry = true;
                // Keep looking for a usable first sample if the first entry was disabled or had no display.
                if (checkedSlot && idx != templateEntries.size() - 1 && !keyMaterials.contains(entry.material().resolve())) {
                    continue;
                }
                var display = OriginalHandCraftingRules.displayRecipe(entry, displayToolCache, displayTagCache);
                if (display == null) continue;
                var concrete = display.getIngredients();
                for (int i = 0; i < expectedSize; i++) {
                    if (entry.slots().get(i) instanceof OriginalHandCraftingRules.SlotMatcher.Empty) continue;
                    var choices = concrete.get(i).getItems();
                    if (choices.length == 0) continue;
                    helper.assertTrue(
                            ingredients.get(i).test(choices[0]),
                            "template " + templateEntry.getKey() + " slot " + i + " must accept "
                                    + choices[0] + " for entry " + entry.path());
                    checkedSlot = true;
                }
            }
            helper.assertTrue(
                    !hasEnabledEntry || checkedSlot,
                    "no occupied slot verified for enabled template " + templateEntry.getKey());
        }

        // 5) Transient viewer recipe for reinforced wooden chest uses CraftingToolIngredient on its
        // electric-capable tool slots so AE2 '+' encoding skips 0-EU electric wrenches.
        var family = new OriginalHandCraftingFamily();
        Item reinforcedSteel = BuiltInRegistries.ITEM.get(Mc.gregtechId("reinforced_wood_chest_steel"));
        var reinforcedSpec = family.lookup(FocusQuery.outputItem(new ItemStack(reinforcedSteel)), manager, access)
                .specs()
                .get(0);
        var transientReinforced = SyntheticRecipeFactory.create(reinforcedSpec);
        helper.assertTrue(transientReinforced instanceof ShapedRecipe, "transient reinforced chest is ShapedRecipe");
        var wrenchAssembly = ElectricToolAssembly.WRENCH;
        var zeroEuWrench = wrenchAssembly.item().assembled(Materials.Steel, wrenchAssembly.defaultBattery(), 0L);
        var chargedWrench = wrenchAssembly.item().assembledCharged(Materials.Steel, wrenchAssembly.defaultBattery());
        var wrenchSlotIngredient = transientReinforced.getIngredients().get(2);
        helper.assertFalse(
                wrenchSlotIngredient.test(zeroEuWrench),
                "transient reinforced chest wrench slot must reject 0-EU electric wrench for AE2 encoding");
        helper.assertTrue(
                wrenchSlotIngredient.test(chargedWrench),
                "transient reinforced chest wrench slot accepts charged electric wrench");

        // 6) Uninitialized headless/single-piece GT tools (wire cutter, pocket wire cutter, wrench)
        // are rejected consistently by server recipes, native template ingredients, and viewer transient recipes.
        var bareWireCutter = new ItemStack(GTToolItems.get(GTToolType.WIRE_CUTTER));
        var barePocketCutter = new ItemStack(pocketCutter);
        var bareWrench = new ItemStack(GTToolItems.get(GTToolType.WRENCH));
        var wireSpec = family.lookup(FocusQuery.outputItem(new ItemStack(copperWire1x)), manager, access)
                .specs()
                .get(0);
        var transientWire = SyntheticRecipeFactory.create(wireSpec);
        helper.assertTrue(transientWire instanceof ShapedRecipe, "transient 1x copper wire is ShapedRecipe");
        helper.assertTrue(
                RecipeLookupCompat.craftingQuery(grid(2, 1, copperPlate, bareWireCutter)).find(manager, level) == null
                        && RecipeLookupCompat.craftingQuery(grid(2, 1, copperPlate, barePocketCutter))
                                        .find(manager, level)
                                == null,
                "server wire template rejects uninitialized bare wire cutter and pocket wire cutter");
        helper.assertFalse(
                wireRecipe.getIngredients().get(1).test(bareWireCutter)
                        || wireRecipe.getIngredients().get(1).test(barePocketCutter),
                "native wire template tool ingredient rejects uninitialized bare wire cutters");
        helper.assertFalse(
                transientWire.getIngredients().get(1).test(bareWireCutter)
                        || transientWire.getIngredients().get(1).test(barePocketCutter),
                "viewer transient wire recipe rejects uninitialized bare wire cutters");
        helper.assertTrue(
                transientWire.getIngredients().get(1).test(GTToolHelper.displayTool(GTToolType.WIRE_CUTTER))
                        && transientWire.getIngredients().get(1).test(pocketStack),
                "viewer transient wire recipe accepts initialized wire cutter and pocket wire cutter");
        helper.assertFalse(
                reinforcedRecipe.getIngredients().get(2).test(bareWrench)
                        || wrenchSlotIngredient.test(bareWrench),
                "native and viewer transient wrench slots reject uninitialized bare wrench");
        helper.assertTrue(
                wrenchSlotIngredient.test(GTToolHelper.displayTool(GTToolType.WRENCH)),
                "viewer transient wrench slot accepts initialized wrench");

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void materialAtlasRestoresOriginalHandAndHandMaterialPreviews(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var access = level.registryAccess();
        var originalFamily = new OriginalHandCraftingFamily();
        var handMaterialFamily = new HandMaterialCraftingFamily();
        var atlas = MaterialAtlasTestFixtures.sharedReadOnlyAtlas(level);
        var pages = atlas.pages(MaterialAtlas.Kind.MATERIAL);
        var aluminiumEntry = pages.stream()
                .map(MaterialAtlas.Page::entry)
                .filter(e -> e.material.resolve() == Materials.Aluminium.resolve())
                .findFirst()
                .orElse(null);
        var steelEntry = pages.stream()
                .map(MaterialAtlas.Page::entry)
                .filter(e -> e.material.resolve() == Materials.Steel.resolve())
                .findFirst()
                .orElse(null);
        var copperEntry = pages.stream()
                .map(MaterialAtlas.Page::entry)
                .filter(e -> e.material.resolve() == Materials.Copper.resolve())
                .findFirst()
                .orElse(null);

        // Aluminium machine casing (OriginalHandCraftingRules) regains preview and matches exact viewer ID.
        var aluminiumCasing = GTBlocks.getStack(BlockMaterialPrefix.casingMachine, Materials.Aluminium);
        helper.assertFalse(aluminiumCasing.isEmpty(), "casing_machine_aluminium is registered");
        helper.assertTrue(aluminiumEntry != null, "MaterialAtlas has Aluminium entry");
        var casingPreview = aluminiumEntry.preview(aluminiumCasing);
        var casingLookupIds = originalFamily.lookup(FocusQuery.outputItem(aluminiumCasing), manager, access).specs()
                .stream()
                .map(CraftingDisplaySpec::id)
                .toList();
        helper.assertTrue(
                casingPreview instanceof MaterialAtlas.Assembly casingAssembly
                        && casingLookupIds.contains(casingAssembly.id())
                        && casingAssembly.grid().stream().anyMatch(s -> !s.isEmpty()),
                "MaterialAtlas restores aluminium casing preview with exact OriginalHandCrafting viewer ID");

        // Steel buzzsaw blade (OriginalHandCraftingRules) and copper screw (HandMaterialRules) match exact viewer IDs.
        var steelBuzzsaw = GTItems.getStack(MaterialPrefix.toolHeadBuzzSaw, Materials.Steel, 1);
        var buzzsawLookupIds = originalFamily.lookup(FocusQuery.outputItem(steelBuzzsaw), manager, access).specs()
                .stream()
                .map(CraftingDisplaySpec::id)
                .toList();
        helper.assertTrue(
                steelEntry != null
                        && steelEntry.preview(steelBuzzsaw) instanceof MaterialAtlas.Assembly buzzsawAssembly
                        && buzzsawLookupIds.contains(buzzsawAssembly.id()),
                "MaterialAtlas restores steel buzzsaw preview with exact OriginalHandCrafting viewer ID");

        var copperScrew = GTItems.getStack(MaterialPrefix.screw, Materials.Copper, 1);
        var screwLookupIds = handMaterialFamily.lookup(FocusQuery.outputItem(copperScrew), manager, access).specs()
                .stream()
                .map(CraftingDisplaySpec::id)
                .toList();
        helper.assertTrue(
                copperEntry != null
                        && copperEntry.preview(copperScrew) instanceof MaterialAtlas.Assembly screwAssembly
                        && screwLookupIds.contains(screwAssembly.id())
                        && screwAssembly.grid().stream()
                                .filter(s -> s.getItem() instanceof GTToolItem)
                                .allMatch(GTToolHelper::isUsable),
                "MaterialAtlas restores copper screw preview with exact HandMaterial viewer ID and usable catalytic tool");

        // Direct manual tool head preview keeps directHead priority over raw tool head finishing.
        var copperAxeHead = GTItems.getStack(MaterialPrefix.toolHeadAxe, Materials.Copper, 1);
        var axeHeadPreview = copperEntry.preview(copperAxeHead);
        helper.assertTrue(
                axeHeadPreview instanceof MaterialAtlas.Assembly axeAssembly
                        && axeAssembly.tool() != null
                        && axeAssembly.tool().producesHead(),
                "MaterialAtlas preserves direct manual tool head preview priority");

        // Modular electric screwdriver preview keeps its headless, unpowered empty chassis in slot 0.
        var modularScrewdriverDisplay = ElectricToolAssembly.SCREWDRIVER.modularDisplayRecipe(Materials.Steel);
        helper.assertTrue(modularScrewdriverDisplay != null, "modular screwdriver display recipe exists");
        var modularAssembly = new MaterialAtlas.Assembly(
                modularScrewdriverDisplay.getResultItem(access),
                Mc.gregtechId("/" + ElectricToolAssembly.SCREWDRIVER.modularSummaryRecipeId().getPath()),
                null,
                modularScrewdriverDisplay,
                List.of());
        var modularChassisSlot = modularAssembly.grid().get(0);
        helper.assertTrue(
                modularChassisSlot.getItem() instanceof ElectricToolItem electric
                        && !electric.hasHead(modularChassisSlot)
                        && !electric.hasBattery(modularChassisSlot),
                "MaterialAtlas modular electric screwdriver preview preserves headless unpowered chassis in slot 0");

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void electricWrenchMonkeyModeAndSyncedDisabledHeadMaterialsAreEnforced(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var access = level.registryAccess();
        var family = new OriginalHandCraftingFamily();

        // 1) Matching original GT6, charged electric wrenches in both normal and monkey-wrench modes
        // satisfy wrench crafting slots and hit the 4 metal storage templates, while 0-EU returns empty.
        var wrenchAssembly = ElectricToolAssembly.WRENCH;
        var normalWrench = wrenchAssembly.item().assembledCharged(Materials.Steel, wrenchAssembly.defaultBattery());
        var monkeyWrench = normalWrench.copy();
        StackData.putBoolean(monkeyWrench, "gt.monkey_wrench", true);
        var zeroEuMonkey = wrenchAssembly.item().assembled(Materials.Steel, wrenchAssembly.defaultBattery(), 0L);
        StackData.putBoolean(zeroEuMonkey, "gt.monkey_wrench", true);

        var normalHits = family.lookup(FocusQuery.inputItem(normalWrench), manager, access).specs();
        var monkeyHits = family.lookup(FocusQuery.inputItem(monkeyWrench), manager, access).specs();
        var storageSummaryIds = List.of(
                OriginalHandCraftingFamily.summaryId("storage/reinforced_wood_chest"),
                OriginalHandCraftingFamily.summaryId("storage/chest"),
                OriginalHandCraftingFamily.summaryId("storage/mass_storage"),
                OriginalHandCraftingFamily.summaryId("storage/logistics_mass_storage"));
        for (ResourceLocation id : storageSummaryIds) {
            helper.assertTrue(
                    normalHits.stream().anyMatch(s -> id.equals(s.id())),
                    "normal electric wrench U hits " + id);
            helper.assertTrue(
                    monkeyHits.stream().anyMatch(s -> id.equals(s.id())),
                    "monkey-wrench mode electric wrench U also hits " + id + " per original GT6 crafting parity");
        }
        helper.assertTrue(
                family.lookup(FocusQuery.inputItem(zeroEuMonkey), manager, access).isEmpty(),
                "0-EU monkey-wrench mode electric wrench returns empty on U");

        // Backend crafting also accepts charged monkey-wrench mode electric wrench for metal storage.
        var steelPlate = GTItems.getStack(MaterialPrefix.plate, Materials.Steel, 1);
        var steelRing = GTItems.getStack(MaterialPrefix.ring, Materials.Steel, 1);
        var steelStick = GTItems.getStack(MaterialPrefix.stick, Materials.Steel, 1);
        var saw = GTToolHelper.displayTool(GTToolType.SAW);
        Item steelChest = BuiltInRegistries.ITEM.get(Mc.gregtechId("chest_steel"));
        var monkeyChestGrid = grid(
                3,
                3,
                saw,
                steelPlate,
                monkeyWrench,
                steelRing,
                steelStick,
                steelRing,
                steelPlate,
                steelPlate,
                steelPlate);
        var monkeyChestQuery = RecipeLookupCompat.craftingQuery(monkeyChestGrid);
        var monkeyChestMatch = monkeyChestQuery.find(manager, level);
        helper.assertTrue(
                monkeyChestMatch != null
                        && OriginalHandCraftingRules.templateRecipeId("storage/chest").equals(monkeyChestMatch.id())
                        && monkeyChestQuery.assemble(monkeyChestMatch, access).is(steelChest),
                "charged monkey-wrench mode electric wrench crafts steel chest");

        // 2) Server-synced disabledHeadMaterials on tool_head/chainsaw filters backend and viewer.
        var chainsawId = OriginalHandCraftingRules.templateRecipeId("tool_head/chainsaw");
        var restrictedRecipe = new OriginalHandCraftingRecipe(
                chainsawId, CraftingBookCategory.MISC, "tool_head/chainsaw", 3, 3, List.of("Bronze"));
        var customManager = CraftingRecipeCompat.newScratchRecipeManager(access);
        var batch = RecipeLookupCompat.MutableBatch.empty();
        batch.add(chainsawId, restrictedRecipe);
        batch.replaceDeduped(customManager, null, ignored -> {});

        var hammer = GTToolHelper.displayTool(GTToolType.HARD_HAMMER);
        var bronzeChain = GTItems.getStack(MaterialPrefix.chain, Materials.Bronze, 1);
        var steelChain = GTItems.getStack(MaterialPrefix.chain, Materials.Steel, 1);
        var bronzeHead = GTItems.getStack(MaterialPrefix.toolHeadChainsaw, Materials.Bronze, 1);
        var steelHead = GTItems.getStack(MaterialPrefix.toolHeadChainsaw, Materials.Steel, 1);

        var bronzeGrid = grid(
                3,
                3,
                steelPlate,
                steelRing,
                steelPlate,
                bronzeChain,
                hammer,
                bronzeChain,
                steelPlate,
                steelRing,
                steelPlate);
        var steelGrid = grid(
                3,
                3,
                steelPlate,
                steelRing,
                steelPlate,
                steelChain,
                hammer,
                steelChain,
                steelPlate,
                steelRing,
                steelPlate);
        helper.assertTrue(
                RecipeLookupCompat.craftingQuery(bronzeGrid).find(customManager, level) == null,
                "synced disabledHeadMaterials=[Bronze] rejects Bronze chainsaw head crafting");
        var steelQuery = RecipeLookupCompat.craftingQuery(steelGrid);
        var steelMatch = steelQuery.find(customManager, level);
        helper.assertTrue(
                steelMatch != null && steelQuery.assemble(steelMatch, access).is(steelHead.getItem()),
                "synced disabledHeadMaterials=[Bronze] still crafts Steel chainsaw head");

        helper.assertTrue(
                family.lookup(FocusQuery.outputItem(bronzeHead), customManager, access).isEmpty(),
                "viewer hides Bronze chainsaw head when disabled by server-synced recipe");
        helper.assertTrue(
                family.lookup(FocusQuery.outputItem(steelHead), customManager, access)
                                .specs()
                                .size()
                        == 1,
                "viewer still serves Steel chainsaw head when only Bronze is disabled");

        helper.succeed();
    }

    private static TransientCraftingContainer grid(int width, int height, ItemStack... items) {
        var container = new TransientCraftingContainer(
                new AbstractContainerMenu(null, -1) {
                    @Override
                    public ItemStack quickMoveStack(Player player, int index) {
                        return ItemStack.EMPTY;
                    }

                    @Override
                    public boolean stillValid(Player player) {
                        return true;
                    }
                },
                width,
                height);
        for (int i = 0; i < items.length; i++) {
            if (items[i] != null && !items[i].isEmpty()) {
                container.setItem(i, items[i].copy());
            }
        }
        return container;
    }
}
