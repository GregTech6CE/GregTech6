package gregtech.compat.common.dynamic.families;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.compat.common.dynamic.SlotSpec;
import gregtech.compat.common.dynamic.SyntheticRecipeFactory;
import gregtech.compat.common.dynamic.TransferPolicy;
import gregtech.content.data.MaterialPrefix;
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
import java.util.HashSet;
import java.util.List;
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
 * {@link OriginalHandCraftingRecipeFamily} under live registries and tags.
 */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class OriginalHandCraftingRecipeFamilyTests {
    private static final String BATCH = "original_hand_crafting_dynamic";

    private OriginalHandCraftingRecipeFamilyTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void backendDynamicCraftingMatchesAllEightFamiliesAndAppliesWear(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var access = level.registryAccess();

        // Single dynamic gt6ce:original_hand_crafting replaces ~5,700 static runtime rows.
        helper.assertTrue(
                RecipeLookupCompat.byKey(manager, OriginalHandCraftingRules.RECIPE_ID)
                        instanceof OriginalHandCraftingRecipe,
                "gt6ce:original_hand_crafting dynamic recipe is registered");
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
        helper.assertTrue(
                rawMatch != null
                        && OriginalHandCraftingRules.RECIPE_ID.equals(rawMatch.id())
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
                mirroredMatch == null || !OriginalHandCraftingRules.RECIPE_ID.equals(mirroredMatch.id()),
                "mirrored raw tool head finishing must not match");
        var bareFile = new ItemStack(GTToolItems.get(GTToolType.FILE));
        var bareRaw = grid(2, 2, rawAxeCopper, ItemStack.EMPTY, ItemStack.EMPTY, bareFile);
        var bareRawMatch = RecipeLookupCompat.craftingQuery(bareRaw).find(manager, level);
        helper.assertTrue(
                bareRawMatch == null || !OriginalHandCraftingRules.RECIPE_ID.equals(bareRawMatch.id()),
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
        helper.assertTrue(
                buzzMatch != null
                        && OriginalHandCraftingRules.RECIPE_ID.equals(buzzMatch.id())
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
                galvBuzzMatch == null || !OriginalHandCraftingRules.RECIPE_ID.equals(galvBuzzMatch.id()),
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
                            && OriginalHandCraftingRules.RECIPE_ID.equals(chainMatch.id())
                            && chainQuery.assemble(chainMatch, access).is(bronzeChainsawHead.getItem()),
                    "bronze chainsaw head crafts via gt6ce:original_hand_crafting");
        }

        // 4) 1x Wire (2x1 shaped: copper plate + wire cutter -> 1x copper wire; mirrored rejected).
        Item copperWire1x = WireSizeRules.wireItem("copper", 1);
        var wireGrid = grid(2, 2, copperPlate, wireCutter, ItemStack.EMPTY, ItemStack.EMPTY);
        var wireQuery = RecipeLookupCompat.craftingQuery(wireGrid);
        var wireMatch = wireQuery.find(manager, level);
        helper.assertTrue(
                wireMatch != null
                        && OriginalHandCraftingRules.RECIPE_ID.equals(wireMatch.id())
                        && wireQuery.assemble(wireMatch, access).is(copperWire1x),
                "copper plate + wire cutter crafts 1x copper wire");
        var mirroredWire = grid(2, 2, wireCutter, copperPlate, ItemStack.EMPTY, ItemStack.EMPTY);
        var mirroredWireMatch = RecipeLookupCompat.craftingQuery(mirroredWire).find(manager, level);
        helper.assertTrue(
                mirroredWireMatch == null || !OriginalHandCraftingRules.RECIPE_ID.equals(mirroredWireMatch.id()),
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
                            && OriginalHandCraftingRules.RECIPE_ID.equals(anvilMatch.id())
                            && anvilQuery.assemble(anvilMatch, access).is(ironAnvil),
                    "iron anvil crafts via gt6ce:original_hand_crafting");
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
                        && OriginalHandCraftingRules.RECIPE_ID.equals(chestMatch.id())
                        && chestQuery.assemble(chestMatch, access).is(steelChest),
                "steel chest crafts via gt6ce:original_hand_crafting");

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
                        && OriginalHandCraftingRules.RECIPE_ID.equals(crateMatch.id())
                        && crateQuery.assemble(crateMatch, access).is(steelCrate),
                "steel bottle crate crafts via gt6ce:original_hand_crafting");

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void viewerFamilyProvidesCompactSummariesExactLookupsAndPinnedToolMaterials(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var access = level.registryAccess();
        var family = new OriginalHandCraftingRecipeFamily();

        helper.assertTrue(
                family.hidesNativeRecipe(OriginalHandCraftingRules.RECIPE_ID, manager)
                        && family.hidesNativeRecipeInJei(OriginalHandCraftingRules.RECIPE_ID, manager),
                "OriginalHandCraftingRecipeFamily hides native gt6ce:original_hand_crafting in EMI and JEI");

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
