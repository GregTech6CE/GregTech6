package gregtech.compat.common.dynamic.families;

import gregtech.api.material.GTValues;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.compat.common.MaterialAtlas;
import gregtech.compat.common.MaterialAtlasTestFixtures;
import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.compat.common.dynamic.SlotSpec;
import gregtech.compat.common.dynamic.SyntheticRecipeFactory;
import gregtech.compat.common.dynamic.TransferPolicy;
import gregtech.content.block.stone.StoneType;
import gregtech.content.block.stone.StoneVariant;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.Materials;
import gregtech.content.recipe.CraftingToolIngredient;
import gregtech.content.recipe.HandMaterialRules;
import gregtech.content.recipe.StoneCraftingRules;
import gregtech.content.recipe.StoneShapedCraftingRecipe;
import gregtech.content.recipe.StoneShapelessCraftingRecipe;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTToolItems;
import gregtech.content.tool.ElectricToolAssembly;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemCompositionSource;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapelessRecipe;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/**
 * Runtime integration GameTests for {@link StoneCraftingRules}, {@link StoneShapedCraftingRecipe},
 * {@link StoneShapelessCraftingRecipe}, and {@link StoneCraftingRecipeFamily}.
 */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class StoneCraftingRecipeFamilyTests {
    private static final String BATCH = "stone_crafting_dynamic";

    private static final Set<String> EXPECTED_SHAPED_TEMPLATES = Set.of(
            "rocks_to_cobble",
            "stone_to_small_gear",
            "rocks_to_stairs",
            "rocks_to_cobble_slab",
            "cobble_to_slabs",
            "cobble_to_stairs",
            "cobble_to_wall",
            "slabs_to_block",
            "block_to_slab_by_saw",
            "bricks_cracked_by_chisel",
            "bricks_cracked_by_hammer",
            "bricks_redstone",
            "smooth_chiseled",
            "smooth_to_bricks",
            "smooth_to_tiles",
            "smooth_to_small_tiles",
            "smooth_to_small_bricks",
            "smooth_to_windmill_tiles");

    private static final Set<String> EXPECTED_SHAPELESS_TEMPLATES = Set.of("tile_variant_cycle", "mossy_from_vine");

    private StoneCraftingRecipeFamilyTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void backendDynamicTemplatesMatchMirrorWearAndShapeless(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var access = level.registryAccess();

        var expectedAll = new LinkedHashSet<String>(EXPECTED_SHAPED_TEMPLATES);
        expectedAll.addAll(EXPECTED_SHAPELESS_TEMPLATES);

        var activeTemplates = StoneCraftingRules.activeTemplates(manager);
        helper.assertTrue(
                activeTemplates.keySet().equals(expectedAll),
                "active stone crafting templates match independent expected catalog: " + activeTemplates.keySet());
        for (String shapedId : EXPECTED_SHAPED_TEMPLATES) {
            CraftingRecipe recipe = activeTemplates.get(shapedId);
            helper.assertTrue(
                    recipe instanceof StoneShapedCraftingRecipe
                            && recipe.isSpecial()
                            && !recipe.isIncomplete()
                            && recipe.getResultItem(access).isEmpty(),
                    "shaped stone template is active, special, complete, and has empty base result: " + shapedId);
        }
        for (String shapelessId : EXPECTED_SHAPELESS_TEMPLATES) {
            CraftingRecipe recipe = activeTemplates.get(shapelessId);
            helper.assertTrue(
                    recipe instanceof StoneShapelessCraftingRecipe
                            && recipe.isSpecial()
                            && !recipe.isIncomplete()
                            && recipe.getResultItem(access).isEmpty(),
                    "shapeless stone template is active, special, complete, and has empty base result: " + shapelessId);
        }
        var allEntries = StoneCraftingRules.allEntries();
        helper.assertTrue(!allEntries.isEmpty(), "StoneCraftingRules compiles rock masonry entries");
        var seenIds = new HashSet<ResourceLocation>(allEntries.size());
        for (var entry : allEntries) {
            helper.assertTrue(seenIds.add(entry.id()), "duplicate StoneCraftingRules id: " + entry.id());
            helper.assertTrue(
                    expectedAll.contains(entry.templateId()),
                    "entry template declared in expected catalog: " + entry.templateId());
        }

        // Mismatched override on a template recipe ID (shapeless overriding shaped) is ignored by activation and viewer.
        var scratch = CraftingRecipeCompat.newScratchRecipeManager(access);
        var overrideBatch = RecipeLookupCompat.MutableBatch.empty();
        ResourceLocation smallBricksId = StoneCraftingRules.templateRecipeId("smooth_to_small_bricks");
        var wrongKindOverride = new StoneShapelessCraftingRecipe(
                smallBricksId, CraftingBookCategory.BUILDING, "mossy_from_vine", 2);
        overrideBatch.add(smallBricksId, wrongKindOverride);
        overrideBatch.replaceDeduped(scratch, null, ignored -> {});
        helper.assertTrue(
                StoneCraftingRules.activeRecipe(scratch, "smooth_to_small_bricks") == null
                        && new StoneCraftingRecipeFamily().staticEmiSpecs(scratch).isEmpty(),
                "activeRecipe and viewer reject mismatched shapeless recipe overriding shaped template ID");

        ItemStack marbleRock = GTItems.getStack(MaterialPrefix.rockGt, StoneType.MARBLE.material(), 1);
        ItemStack marbleCobble = new ItemStack(GTBlocks.getStone(StoneType.MARBLE, StoneVariant.COBBLE));
        ItemStack marbleCobbleSlab = new ItemStack(GTBlocks.getStoneSlab(StoneType.MARBLE, StoneVariant.COBBLE));
        ItemStack marbleBricks = new ItemStack(GTBlocks.getStone(StoneType.MARBLE, StoneVariant.BRICKS));
        ItemStack marbleBricksSlab = new ItemStack(GTBlocks.getStoneSlab(StoneType.MARBLE, StoneVariant.BRICKS));
        ItemStack marbleCracked = new ItemStack(GTBlocks.getStone(StoneType.MARBLE, StoneVariant.BRICKS_CRACKED));
        ItemStack marbleRedstone = new ItemStack(GTBlocks.getStone(StoneType.MARBLE, StoneVariant.BRICKS_REDSTONE));
        ItemStack marbleSmooth = new ItemStack(GTBlocks.getStone(StoneType.MARBLE, StoneVariant.SMOOTH));
        ItemStack marbleSmallBricks = new ItemStack(GTBlocks.getStone(StoneType.MARBLE, StoneVariant.SMALL_BRICKS));
        ItemStack marbleWindmillA = new ItemStack(GTBlocks.getStone(StoneType.MARBLE, StoneVariant.WINDMILL_TILES_A));
        ItemStack marbleWindmillB = new ItemStack(GTBlocks.getStone(StoneType.MARBLE, StoneVariant.WINDMILL_TILES_B));
        ItemStack marbleTiles = new ItemStack(GTBlocks.getStone(StoneType.MARBLE, StoneVariant.TILES));
        ItemStack marbleSquare = new ItemStack(GTBlocks.getStone(StoneType.MARBLE, StoneVariant.SQUARE_BRICKS));
        ItemStack marbleMossyBricks = new ItemStack(GTBlocks.getStone(StoneType.MARBLE, StoneVariant.BRICKS_MOSSY));
        ItemStack graniteBricksSlab = new ItemStack(GTBlocks.getStoneSlab(StoneType.GRANITE_BLACK, StoneVariant.BRICKS));
        ItemStack graniteStone = new ItemStack(GTBlocks.getStone(StoneType.GRANITE_BLACK, StoneVariant.STONE));
        ItemStack graniteSmallGear = GTItems.getStack(MaterialPrefix.gearGtSmall, StoneType.GRANITE_BLACK.material(), 1);

        // 1) Tool-bearing shaped recipe: stone + file -> small gear (unmirrored, wear applied, bare tool rejected).
        ItemStack file = GTToolHelper.displayTool(GTToolType.FILE);
        var gearGrid = grid(2, 2, graniteStone, ItemStack.EMPTY, ItemStack.EMPTY, file);
        var gearMatch = RecipeLookupCompat.craftingQuery(gearGrid).find(manager, level);
        helper.assertTrue(
                gearMatch != null
                        && StoneCraftingRules.templateRecipeId("stone_to_small_gear").equals(gearMatch.id())
                        && RecipeLookupCompat.craftingQuery(gearGrid)
                                .assemble(gearMatch, access)
                                .is(graniteSmallGear.getItem()),
                "stone_to_small_gear matches black granite stone + file");
        var gearRemains = RecipeLookupCompat.craftingQuery(gearGrid).positionedRemainingItems(gearMatch);
        helper.assertTrue(
                gearRemains.get(3).is(file.getItem())
                        && gearRemains.get(3).getDamageValue() > file.getDamageValue(),
                "stone_to_small_gear wears and returns file");

        var mirroredGearGrid = grid(2, 2, ItemStack.EMPTY, graniteStone, file, ItemStack.EMPTY);
        helper.assertTrue(
                RecipeLookupCompat.craftingQuery(mirroredGearGrid).find(manager, level) == null,
                "stone_to_small_gear rejects mirrored placement");

        ItemStack bareFile = new ItemStack(GTToolItems.get(GTToolType.FILE));
        var bareFileGrid = grid(2, 2, graniteStone, ItemStack.EMPTY, ItemStack.EMPTY, bareFile);
        helper.assertTrue(
                RecipeLookupCompat.craftingQuery(bareFileGrid).find(manager, level) == null,
                "stone_to_small_gear rejects uninitialized bare file");

        // 2) Full 16-variant slab sawing and slab-to-block rebuild round-trip (plus cross-rock isolation).
        ItemStack saw = GTToolHelper.displayTool(GTToolType.SAW);
        for (StoneVariant variant : StoneVariant.values()) {
            ItemStack fullBlock = new ItemStack(GTBlocks.getStone(StoneType.MARBLE, variant));
            ItemStack halfSlab = new ItemStack(GTBlocks.getStoneSlab(StoneType.MARBLE, variant));
            var sawGrid = grid(2, 1, saw, fullBlock);
            var sawMatch = RecipeLookupCompat.craftingQuery(sawGrid).find(manager, level);
            helper.assertTrue(
                    sawMatch != null
                            && StoneCraftingRules.templateRecipeId("block_to_slab_by_saw").equals(sawMatch.id()),
                    "block_to_slab_by_saw matches saw + marble " + variant.registrySuffix());
            var sawOut = RecipeLookupCompat.craftingQuery(sawGrid).assemble(sawMatch, access);
            helper.assertTrue(
                    sawOut.is(halfSlab.getItem()) && sawOut.getCount() == 2,
                    "block_to_slab_by_saw produces 2 slabs for marble " + variant.registrySuffix());

            var rebuildGrid = grid(1, 2, halfSlab, halfSlab);
            var rebuildMatch = RecipeLookupCompat.craftingQuery(rebuildGrid).find(manager, level);
            helper.assertTrue(
                    rebuildMatch != null
                            && StoneCraftingRules.templateRecipeId("slabs_to_block").equals(rebuildMatch.id())
                            && RecipeLookupCompat.craftingQuery(rebuildGrid)
                                    .assemble(rebuildMatch, access)
                                    .is(fullBlock.getItem()),
                    "slabs_to_block rebuilds full marble " + variant.registrySuffix());
        }

        var mixedSlabGrid = grid(1, 2, marbleBricksSlab, graniteBricksSlab);
        helper.assertTrue(
                RecipeLookupCompat.craftingQuery(mixedSlabGrid).find(manager, level) == null,
                "slabs_to_block rejects mixed rock slabs");

        // 3) Unmirrored mutual-mirror templates: smooth_to_small_bricks vs smooth_to_windmill_tiles.
        var smallBricksGrid = grid(2, 2, marbleSmooth, ItemStack.EMPTY, ItemStack.EMPTY, marbleSmooth);
        var smallBricksMatch = RecipeLookupCompat.craftingQuery(smallBricksGrid).find(manager, level);
        helper.assertTrue(
                smallBricksMatch != null
                        && StoneCraftingRules.templateRecipeId("smooth_to_small_bricks").equals(smallBricksMatch.id())
                        && RecipeLookupCompat.craftingQuery(smallBricksGrid)
                                .assemble(smallBricksMatch, access)
                                .is(marbleSmallBricks.getItem()),
                "smooth_to_small_bricks matches top-left to bottom-right diagonal");

        var windmillGrid = grid(2, 2, ItemStack.EMPTY, marbleSmooth, marbleSmooth, ItemStack.EMPTY);
        var windmillMatch = RecipeLookupCompat.craftingQuery(windmillGrid).find(manager, level);
        helper.assertTrue(
                windmillMatch != null
                        && StoneCraftingRules.templateRecipeId("smooth_to_windmill_tiles").equals(windmillMatch.id())
                        && RecipeLookupCompat.craftingQuery(windmillGrid)
                                .assemble(windmillMatch, access)
                                .is(marbleWindmillA.getItem()),
                "smooth_to_windmill_tiles matches top-right to bottom-left diagonal");

        // 4) Mirrored stairs/wall templates (allowMirror = true) and 2x1 cobble slab.
        var stairsNormal = grid(2, 2, ItemStack.EMPTY, marbleRock, marbleRock, marbleRock);
        var stairsMirrored = grid(2, 2, marbleRock, ItemStack.EMPTY, marbleRock, marbleRock);
        var stairsNormalMatch = RecipeLookupCompat.craftingQuery(stairsNormal).find(manager, level);
        var stairsMirroredMatch = RecipeLookupCompat.craftingQuery(stairsMirrored).find(manager, level);
        helper.assertTrue(
                stairsNormalMatch != null
                        && stairsMirroredMatch != null
                        && StoneCraftingRules.templateRecipeId("rocks_to_stairs").equals(stairsNormalMatch.id())
                        && StoneCraftingRules.templateRecipeId("rocks_to_stairs").equals(stairsMirroredMatch.id())
                        && RecipeLookupCompat.craftingQuery(stairsMirrored)
                                .assemble(stairsMirroredMatch, access)
                                .is(Items.STONE_STAIRS),
                "rocks_to_stairs accepts both normal and horizontally mirrored placements");

        var cobbleSlabTopRow = grid(2, 2, marbleCobble, marbleCobble, ItemStack.EMPTY, ItemStack.EMPTY);
        var cobbleSlabMatch = RecipeLookupCompat.craftingQuery(cobbleSlabTopRow).find(manager, level);
        helper.assertTrue(
                cobbleSlabMatch != null
                        && StoneCraftingRules.templateRecipeId("cobble_to_slabs").equals(cobbleSlabMatch.id())
                        && RecipeLookupCompat.craftingQuery(cobbleSlabTopRow)
                                .assemble(cobbleSlabMatch, access)
                                .is(marbleCobbleSlab.getItem()),
                "cobble_to_slabs accepts 2x1 row in any grid row");

        // 5) Redstone bricks with hammer.
        ItemStack hammer = GTToolHelper.displayTool(GTToolType.HARD_HAMMER);
        var redstoneGrid = grid(2, 2, new ItemStack(Items.REDSTONE), hammer, marbleBricks, ItemStack.EMPTY);
        var redstoneMatch = RecipeLookupCompat.craftingQuery(redstoneGrid).find(manager, level);
        helper.assertTrue(
                redstoneMatch != null
                        && StoneCraftingRules.templateRecipeId("bricks_redstone").equals(redstoneMatch.id())
                        && RecipeLookupCompat.craftingQuery(redstoneGrid)
                                .assemble(redstoneMatch, access)
                                .is(marbleRedstone.getItem()),
                "bricks_redstone matches redstone + hammer + bricks");

        // 6) Shapeless templates: tile_variant_cycle (1-slot) and mossy_from_vine (2-slot order-independent).
        var tileCycleGrid = grid(2, 2, marbleTiles, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
        var tileCycleMatch = RecipeLookupCompat.craftingQuery(tileCycleGrid).find(manager, level);
        helper.assertTrue(
                tileCycleMatch != null
                        && StoneCraftingRules.templateRecipeId("tile_variant_cycle").equals(tileCycleMatch.id())
                        && RecipeLookupCompat.craftingQuery(tileCycleGrid)
                                .assemble(tileCycleMatch, access)
                                .is(marbleSquare.getItem()),
                "tile_variant_cycle converts marble tiles to square bricks");

        var windmillCycleGrid = grid(2, 2, ItemStack.EMPTY, marbleWindmillB, ItemStack.EMPTY, ItemStack.EMPTY);
        var windmillCycleMatch = RecipeLookupCompat.craftingQuery(windmillCycleGrid).find(manager, level);
        helper.assertTrue(
                windmillCycleMatch != null
                        && RecipeLookupCompat.craftingQuery(windmillCycleGrid)
                                .assemble(windmillCycleMatch, access)
                                .is(marbleWindmillA.getItem()),
                "tile_variant_cycle converts windmill B back to windmill A");

        var mossyOrderA = grid(2, 2, new ItemStack(Items.VINE), marbleCracked, ItemStack.EMPTY, ItemStack.EMPTY);
        var mossyOrderB = grid(2, 2, ItemStack.EMPTY, marbleBricks, new ItemStack(Items.VINE), ItemStack.EMPTY);
        var mossyMatchA = RecipeLookupCompat.craftingQuery(mossyOrderA).find(manager, level);
        var mossyMatchB = RecipeLookupCompat.craftingQuery(mossyOrderB).find(manager, level);
        helper.assertTrue(
                mossyMatchA != null
                        && mossyMatchB != null
                        && StoneCraftingRules.templateRecipeId("mossy_from_vine").equals(mossyMatchA.id())
                        && StoneCraftingRules.templateRecipeId("mossy_from_vine").equals(mossyMatchB.id())
                        && RecipeLookupCompat.craftingQuery(mossyOrderA)
                                .assemble(mossyMatchA, access)
                                .is(marbleMossyBricks.getItem())
                        && RecipeLookupCompat.craftingQuery(mossyOrderB)
                                .assemble(mossyMatchB, access)
                                .is(marbleMossyBricks.getItem()),
                "mossy_from_vine accepts vine + stone in any order");

        var twoVines = grid(2, 2, new ItemStack(Items.VINE), new ItemStack(Items.VINE), ItemStack.EMPTY, ItemStack.EMPTY);
        helper.assertTrue(
                RecipeLookupCompat.craftingQuery(twoVines).find(manager, level) == null,
                "mossy_from_vine rejects two vines without a stone block");

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void templateIngredientsSupportAe2SubstitutionsAndBlockWeights(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        var activeTemplates = StoneCraftingRules.activeTemplates(manager);

        for (var entry : activeTemplates.entrySet()) {
            CraftingRecipe recipe = entry.getValue();
            var ingredients = recipe.getIngredients();
            helper.assertTrue(
                    !ingredients.isEmpty() && ingredients.stream().anyMatch(ing -> !ing.isEmpty()),
                    "template exposes non-empty native getIngredients(): " + entry.getKey());
            if (recipe instanceof StoneShapedCraftingRecipe shaped) {
                helper.assertTrue(
                        ingredients.size() == shaped.getWidth() * shaped.getHeight(),
                        "shaped template ingredient list matches width*height: " + entry.getKey());
            } else if (recipe instanceof StoneShapelessCraftingRecipe shapeless) {
                helper.assertTrue(
                        ingredients.size() == shapeless.ingredientCount(),
                        "shapeless template ingredient list matches ingredientCount: " + entry.getKey());
            }
        }

        // Tool-bearing template exposes CraftingToolIngredient that accepts usable tools and rejects bare/0-EU tools.
        CraftingRecipe sawTemplate = activeTemplates.get("block_to_slab_by_saw");
        helper.assertTrue(sawTemplate != null, "block_to_slab_by_saw template active");
        Ingredient sawSlot = sawTemplate.getIngredients().get(0);
        Ingredient blockSlot = sawTemplate.getIngredients().get(1);
        helper.assertTrue(
                CraftingRecipeCompat.customIngredientOf(sawSlot) instanceof CraftingToolIngredient,
                "block_to_slab_by_saw tool slot uses CraftingToolIngredient");
        helper.assertTrue(
                sawSlot.test(GTToolHelper.displayTool(GTToolType.SAW)),
                "block_to_slab_by_saw tool slot accepts initialized saw");
        helper.assertFalse(
                sawSlot.test(new ItemStack(GTToolItems.get(GTToolType.SAW))),
                "block_to_slab_by_saw tool slot rejects uninitialized bare saw");
        ItemStack unpoweredChainsaw = ElectricToolAssembly.CHAINSAW
                .item()
                .assembled(Materials.Steel, ElectricToolAssembly.CHAINSAW.defaultBattery(), 0L);
        helper.assertFalse(
                sawSlot.test(unpoweredChainsaw),
                "block_to_slab_by_saw tool slot rejects 0-EU electric chainsaw");
        helper.assertTrue(
                blockSlot.test(new ItemStack(GTBlocks.getStone(StoneType.MARBLE, StoneVariant.BRICKS)))
                        && blockSlot.test(new ItemStack(GTBlocks.getStone(StoneType.SHALE, StoneVariant.SQUARE_BRICKS))),
                "block_to_slab_by_saw varying slot covers all rocks and variants");

        // Shapeless mossy template preserves exact vine slot and all clean stone blocks.
        CraftingRecipe mossyTemplate = activeTemplates.get("mossy_from_vine");
        helper.assertTrue(mossyTemplate != null, "mossy_from_vine template active");
        helper.assertTrue(
                mossyTemplate.getIngredients().get(0).test(new ItemStack(Items.VINE))
                        && mossyTemplate
                                .getIngredients()
                                .get(1)
                                .test(new ItemStack(GTBlocks.getStone(StoneType.MARBLE, StoneVariant.COBBLE))),
                "mossy_from_vine native ingredients expose vine and stone blocks");

        // StoneMaterialWeights (via MaterialItemCompositions BLOCK_WEIGHT) supplies full-block and slab compositions.
        ItemStack marbleRedstone = new ItemStack(GTBlocks.getStone(StoneType.MARBLE, StoneVariant.BRICKS_REDSTONE));
        ItemStack marbleRedstoneSlab =
                new ItemStack(GTBlocks.getStoneSlab(StoneType.MARBLE, StoneVariant.BRICKS_REDSTONE));
        var fullComp = ItemMaterialRegistry.get(marbleRedstone);
        var slabComp = ItemMaterialRegistry.get(marbleRedstoneSlab);
        helper.assertTrue(
                fullComp.isPresent()
                        && fullComp.get().sources().stream()
                                .anyMatch(src -> src.kind() == ItemCompositionSource.Kind.BLOCK_WEIGHT)
                        && fullComp.get().components().stream()
                                .anyMatch(c -> c.material().resolve() == StoneType.MARBLE.material().resolve()
                                        && c.amount() == GTValues.U * 9)
                        && fullComp.get().components().stream()
                                .anyMatch(c -> c.material().resolve() == Materials.Redstone.resolve()
                                        && c.amount() == GTValues.U),
                "marble redstone bricks carry declared BLOCK_WEIGHT amounts (9U marble + 1U redstone)");
        helper.assertTrue(
                slabComp.isPresent()
                        && slabComp.get().sources().stream()
                                .anyMatch(src -> src.kind() == ItemCompositionSource.Kind.BLOCK_WEIGHT)
                        && slabComp.get().components().stream()
                                .anyMatch(c -> c.material().resolve() == StoneType.MARBLE.material().resolve()
                                        && c.amount() == GTValues.U * 9 / 2)
                        && slabComp.get().components().stream()
                                .anyMatch(c -> c.material().resolve() == Materials.Redstone.resolve()
                                        && c.amount() == GTValues.U / 2),
                "marble redstone brick slabs carry declared BLOCK_WEIGHT amounts (4.5U marble + 0.5U redstone)");

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void viewerLookupSummariesPinningAndMaterialAtlasPreviews(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var family = new StoneCraftingRecipeFamily();

        var activeTemplates = StoneCraftingRules.activeTemplates(manager);
        var staticSpecs = family.staticEmiSpecs(manager);
        helper.assertTrue(
                staticSpecs.size() == activeTemplates.size(),
                "staticEmiSpecs registers one compact summary per active stone template");
        for (CraftingDisplaySpec spec : staticSpecs) {
            helper.assertTrue(
                    spec.transferPolicy() == TransferPolicy.DISPLAY_ONLY && !spec.effectiveSupportsRecipeTree(),
                    "stone summary is DISPLAY_ONLY and excluded from BoM: " + spec.id());
        }

        // Output lookup on concrete stone slab returns exact FULL_CRAFTING_AND_PATTERN spec with real backing recipe.
        ItemStack marbleBricksSlab = new ItemStack(GTBlocks.getStoneSlab(StoneType.MARBLE, StoneVariant.BRICKS));
        var slabOutLookup = family.lookup(FocusQuery.outputItem(marbleBricksSlab), manager);
        helper.assertTrue(
                slabOutLookup.specs().size() == 1
                        && slabOutLookup.specs().get(0).transferPolicy() == TransferPolicy.FULL_CRAFTING_AND_PATTERN,
                "output lookup on marble bricks slab returns exact transferable recipe");
        CraftingRecipe slabSynthetic = SyntheticRecipeFactory.create(slabOutLookup.specs().get(0));
        helper.assertTrue(
                slabSynthetic != null && !slabSynthetic.getIngredients().isEmpty(),
                "SyntheticRecipeFactory materializes exact stone slab sawing recipe");
        Ingredient transientSawSlot = slabSynthetic.getIngredients().get(0);
        helper.assertTrue(
                CraftingRecipeCompat.customIngredientOf(transientSawSlot) instanceof CraftingToolIngredient
                        && !transientSawSlot.test(new ItemStack(GTToolItems.get(GTToolType.SAW))),
                "transient viewer saw slot rejects bare uninitialized saw");

        // Output lookup on mossy bricks returns 2 exact shapeless vine specs plus 1 shaped slabs_to_block spec.
        ItemStack marbleMossyBricks = new ItemStack(GTBlocks.getStone(StoneType.MARBLE, StoneVariant.BRICKS_MOSSY));
        var mossyLookup = family.lookup(FocusQuery.outputItem(marbleMossyBricks), manager);
        long mossyShapelessCount = mossyLookup.specs().stream()
                .filter(s -> s.shape().shapeless()
                        && s.transferPolicy() == TransferPolicy.FULL_CRAFTING_AND_PATTERN
                        && SyntheticRecipeFactory.create(s) instanceof ShapelessRecipe)
                .count();
        helper.assertTrue(
                mossyLookup.specs().size() == 3 && mossyShapelessCount == 2,
                "output lookup on mossy bricks returns 2 exact shapeless vine recipes + 1 slabs_to_block recipe");

        // Output lookup on vanilla stone stairs returns 11 rock recipes.
        var stairsLookup = family.lookup(FocusQuery.outputItem(new ItemStack(Items.STONE_STAIRS)), manager);
        helper.assertTrue(
                stairsLookup.specs().size() == StoneType.values().length
                        && stairsLookup.specs().stream()
                                .allMatch(s -> s.transferPolicy() == TransferPolicy.FULL_CRAFTING_AND_PATTERN),
                "output lookup on STONE_STAIRS returns one exact recipe per rock type");

        // Shared input lookup on copper saw returns compact summary pinned to copper saw and bound to static summary.
        ItemStack copperSaw = GTToolHelper.write(
                new ItemStack(GTToolItems.get(GTToolType.SAW)), Materials.Copper, GTMaterialRegistry.get("Wood"));
        var sawUseLookup = family.lookup(FocusQuery.inputItem(copperSaw), manager);
        helper.assertTrue(
                sawUseLookup.specs().size() == 1
                        && StoneCraftingRecipeFamily.summaryId("block_to_slab_by_saw")
                                .equals(sawUseLookup.specs().get(0).requiredStaticSummaryId()),
                "saw input lookup collapses 176 slab sawing rows into 1 summary bound to static summary ID");
        SlotSpec pinnedSawSlot = sawUseLookup.specs().get(0).inputs().get(0);
        helper.assertTrue(
                pinnedSawSlot instanceof SlotSpec.Exact exact && StackCompat.sameItem(exact.stack(), copperSaw),
                "saw input lookup pins focused copper saw into the tool slot");

        // Charged electric chainsaw uses the group-level fixed-slot path and pins the focused chainsaw.
        ItemStack chargedChainsaw = ElectricToolAssembly.CHAINSAW
                .item()
                .assembledCharged(Materials.Steel, ElectricToolAssembly.CHAINSAW.defaultBattery());
        var chainsawLookup = family.lookup(FocusQuery.inputItem(chargedChainsaw), manager);
        helper.assertTrue(
                chainsawLookup.specs().size() == 1
                        && StoneCraftingRecipeFamily.summaryId("block_to_slab_by_saw")
                                .equals(chainsawLookup.specs().get(0).requiredStaticSummaryId())
                        && chainsawLookup.specs().get(0).inputs().get(0) instanceof SlotSpec.Exact pinnedElectric
                        && StackCompat.sameItem(pinnedElectric.stack(), chargedChainsaw),
                "charged chainsaw input lookup returns 1 pinned slab sawing summary");

        // 0-EU electric chainsaw returns no uses in stone crafting.
        ItemStack unpoweredChainsaw = ElectricToolAssembly.CHAINSAW
                .item()
                .assembled(Materials.Steel, ElectricToolAssembly.CHAINSAW.defaultBattery(), 0L);
        helper.assertTrue(
                family.lookup(FocusQuery.inputItem(unpoweredChainsaw), manager).specs().isEmpty(),
                "0-EU electric chainsaw yields no stone crafting uses");

        // Shared vine lookup collapses all 33 mossy rows into 1 compact summary.
        var vineLookup = family.lookup(FocusQuery.inputItem(new ItemStack(Items.VINE)), manager);
        helper.assertTrue(
                vineLookup.specs().size() == 1
                        && StoneCraftingRecipeFamily.summaryId("mossy_from_vine")
                                .equals(vineLookup.specs().get(0).requiredStaticSummaryId()),
                "vine input lookup collapses 33 mossy stone rows into 1 summary");

        // MaterialAtlas preserves lexicographical previewOrder (HandMaterial 'h' < Stone 's') and keeps sources distinct.
        MaterialAtlas atlas = MaterialAtlasTestFixtures.sharedReadOnlyAtlas(level);
        ItemStack graniteSmallGear = GTItems.getStack(MaterialPrefix.gearGtSmall, StoneType.GRANITE_BLACK.material(), 1);
        var graniteEntry = atlas.pages(MaterialAtlas.Kind.MATERIAL).stream()
                .map(MaterialAtlas.Page::entry)
                .filter(e -> e.material.resolve() == StoneType.GRANITE_BLACK.material().resolve())
                .findFirst()
                .orElse(null);
        var gearPreview = graniteEntry == null ? null : graniteEntry.preview(graniteSmallGear);
        HandMaterialRules.Entry expectedHandGearEntry = HandMaterialRules.entriesForOutput(graniteSmallGear.getItem())
                .stream()
                .findFirst()
                .orElse(null);
        StoneCraftingRules.Entry expectedStoneGearEntry =
                StoneCraftingRules.entryByPath("stone_granite_black/stone_to_small_gear");
        helper.assertTrue(
                expectedHandGearEntry != null && expectedStoneGearEntry != null,
                "both HandMaterialRules and StoneCraftingRules declare black granite small gear entries");
        ResourceLocation expectedHandGearId = HandMaterialRecipeFamily.exactRecipeId(expectedHandGearEntry);
        ResourceLocation expectedStoneGearId = StoneCraftingRecipeFamily.exactRecipeId(expectedStoneGearEntry);
        helper.assertTrue(
                !expectedHandGearId.equals(expectedStoneGearId)
                        && gearPreview instanceof MaterialAtlas.Assembly assembly
                        && expectedHandGearId.equals(assembly.id())
                        && StoneCraftingRules.displayRecipe(
                                        expectedStoneGearEntry, new java.util.HashMap<>(), new java.util.HashMap<>())
                                != null,
                "MaterialAtlas selects HandMaterial Assembly.id() by previewOrder while StoneCraftingRules builds its distinct display recipe");

        var stoneGearLookup = family.lookup(FocusQuery.outputItem(graniteSmallGear), manager);
        var handGearLookup = new HandMaterialRecipeFamily().lookup(FocusQuery.outputItem(graniteSmallGear), manager);
        helper.assertTrue(
                stoneGearLookup.specs().stream().anyMatch(spec -> spec.id().equals(expectedStoneGearId))
                        && stoneGearLookup.specs().stream().noneMatch(spec -> spec.id().equals(expectedHandGearId))
                        && handGearLookup.specs().stream().anyMatch(spec -> spec.id().equals(expectedHandGearId)),
                "StoneCraftingRecipeFamily and HandMaterialRecipeFamily expose distinct output spec IDs for granite small gear");

        helper.succeed();
    }

    private static TransientCraftingContainer grid(int width, int height, ItemStack... stacks) {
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
        for (int i = 0; i < stacks.length; i++) {
            container.setItem(i, stacks[i].copy());
        }
        return container;
    }
}
