package gregtech.gametest;

import gregtech.api.addon.platform.AddonStructures;
import gregtech.api.addon.platform.StructureProblem;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.blockentity.machine.LargeRecipeMachineBlockEntity;
import gregtech.content.blockentity.machine.MultiblockPortBlockEntity;
import gregtech.content.cover.CoverAdmission;
import gregtech.content.cover.CoverStackData;
import gregtech.content.data.GregTechTags;
import gregtech.content.multiblock.LargeMachineParts;
import gregtech.engine.inventory.menu.BasicMachineContainerMenu;
import gregtech.engine.multiblock.tracking.StructurePlan;
import gregtech.engine.multiblock.tracking.StructureTracking;
import gregtech.engine.multiblock.tracking.WorldStructureClaims;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class MultiblockStructureApiTests {
    @GameTest(template = "test_empty", timeoutTicks = 180)
    public static void partsOpenTheControllerMenuAndInvalidateWithTheStructure(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(1, 1, 1));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "structure_api_test"));
        level.setBlockAndUpdate(origin, block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        var machine = (LargeRecipeMachineBlockEntity) level.getBlockEntity(origin);
        for (int y = 0; y < 2; y++) {
            level.setBlockAndUpdate(origin.offset(1, y, 0), LargeMachineParts.block(18009).defaultBlockState());
            level.setBlockAndUpdate(origin.offset(2, y, 0), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(origin.offset(3, y, 0), Blocks.OAK_LOG.defaultBlockState());
        }
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(machine.isStructureOk(), "Menu fixture did not form"))
                .thenExecute(() -> {
                    var player = GameTestPlayers.menuPlayer(helper);
                    try {
                        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
                        for (var part : java.util.List.of(origin.east(), origin.east(2), origin.east(3).above())) {
                            player.setPos(part.getX() + 0.5, part.getY() + 1, part.getZ() + 0.5);
                            var hit = new net.minecraft.world.phys.BlockHitResult(part.getCenter(), Direction.UP, part, false);
                            var result = player.gameMode.useItemOn(player, level, net.minecraft.world.item.ItemStack.EMPTY, hand, hit);
                            helper.assertTrue(result.consumesAction(), "Part click was not handled: " + part);
                            helper.assertTrue(player.containerMenu instanceof BasicMachineContainerMenu menu
                                    && menu.blockEntity() == machine && menu.stillValid(player), "Part opened the wrong menu or closed it immediately");
                            player.closeContainer();
                        }
                        var part = origin.east();
                        player.setPos(part.getX() + 0.5, part.getY() + 1, part.getZ() + 0.5);
                        player.setShiftKeyDown(true);
                        helper.assertTrue(gregtech.engine.multiblock.MultiblockMenus.use(player, hand, part)
                                == net.minecraft.world.InteractionResult.PASS, "Sneaking was intercepted");
                        player.setShiftKeyDown(false);
                        player.setItemInHand(hand, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.WATER_BUCKET));
                        helper.assertTrue(gregtech.engine.multiblock.MultiblockMenus.use(player, hand, part)
                                == net.minecraft.world.InteractionResult.PASS, "Fluid container interaction was intercepted");
                        player.setItemInHand(
                                hand, gregtech.content.tool.ElectricToolAssembly.MINING_DRILL.canonicalEmptyChassis());
                        player.setItemInHand(
                                net.minecraft.world.InteractionHand.OFF_HAND, net.minecraft.world.item.ItemStack.EMPTY);
                        var emptyChassisHit =
                                new net.minecraft.world.phys.BlockHitResult(part.getCenter(), Direction.UP, part, false);
                        helper.assertTrue(
                                gregtech.engine.multiblock.MultiblockMenus.use(player, hand, part)
                                        == net.minecraft.world.InteractionResult.PASS,
                                "Empty electric power unit opened multiblock controller GUI on MAIN_HAND");
                        helper.assertTrue(
                                gregtech.engine.multiblock.MultiblockMenus.use(
                                                player, net.minecraft.world.InteractionHand.OFF_HAND, part)
                                        == net.minecraft.world.InteractionResult.PASS,
                                "Empty off-hand fallback bypassed main-hand empty electric power unit in MultiblockMenus");
                        var mainClick = player.gameMode.useItemOn(
                                player, level, player.getMainHandItem(), hand, emptyChassisHit);
                        var offClick = player.gameMode.useItemOn(
                                player,
                                level,
                                player.getOffhandItem(),
                                net.minecraft.world.InteractionHand.OFF_HAND,
                                emptyChassisHit);
                        helper.assertTrue(
                                !mainClick.consumesAction()
                                        && !offClick.consumesAction()
                                        && !(player.containerMenu
                                                instanceof BasicMachineContainerMenu),
                                "Two-hand right-click sequence with main-hand empty electric power unit must not open multiblock GUI");
                        player.setItemInHand(hand, net.minecraft.world.item.ItemStack.EMPTY);
                        helper.assertTrue(gregtech.engine.multiblock.MultiblockMenus.use(player, hand, part).consumesAction(), "Part menu did not reopen");
                        var menu = player.containerMenu;
                        player.setPos(part.getX() + 8.5, part.getY() + 0.5, part.getZ() + 0.5);
                        helper.assertTrue(menu.stillValid(player), "Part menu closed inside the eight-block range");
                        player.setPos(part.getX() + 8.51, part.getY() + 0.5, part.getZ() + 0.5);
                        helper.assertTrue(!menu.stillValid(player), "Part menu stayed open beyond eight blocks");
                        var direct = new gregtech.engine.inventory.MultiblockMenuAccess(machine);
                        player.setPos(origin.getX() + 8.5, origin.getY() + 0.5, origin.getZ() + 0.5);
                        helper.assertTrue(direct.stillValid(player), "Controller menu range changed");
                        player.setPos(origin.getX() + 8.51, origin.getY() + 0.5, origin.getZ() + 0.5);
                        helper.assertTrue(!direct.stillValid(player), "Controller menu ignored the eight-block boundary");
                        player.setPos(part.getX() + 0.5, part.getY() + 1, part.getZ() + 0.5);
                        level.setBlockAndUpdate(origin.east(3).above(), Blocks.AIR.defaultBlockState());
                        helper.assertTrue(!menu.stillValid(player), "Part menu survived a broken structure");
                        player.closeContainer();
                        helper.assertTrue(gregtech.engine.multiblock.MultiblockMenus.use(player, hand, part)
                                == net.minecraft.world.InteractionResult.PASS, "Incomplete structure opened a menu through its retained binding");
                    } finally {
                        player.closeContainer();
                        player.discard();
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 180)
    public static void addonRulesCellsAndLifecycleUseTheHostMatcher(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(1, 1, 1));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "structure_api_test"));
        helper.assertTrue(block != Blocks.AIR, "Test addon did not register through the public API");
        level.setBlockAndUpdate(origin, block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        var machine = (LargeRecipeMachineBlockEntity) level.getBlockEntity(origin);
        var state = machine.getBlockState();
        var client = (LargeRecipeMachineBlockEntity) ((net.minecraft.world.level.block.EntityBlock) block)
                .newBlockEntity(origin, state);
        new ClientPreviewTestLevel(level).attach(origin, state, client);
        var shutter = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "shutter_cover")));
        CoverStackData.putBoolean(shutter, "gt.cover.inverted", true);
        helper.assertTrue(machine.attachCover(Direction.EAST, shutter) && machine.isCoverShuttered(Direction.EAST),
                "Unformed recipe controller refused its shutter");
        var steel = LargeMachineParts.block(18009).defaultBlockState();
        var titanium = LargeMachineParts.block(18006).defaultBlockState();
        for (int y = 0; y < 2; y++) {
            level.setBlockAndUpdate(origin.offset(1, y, 0), steel);
            level.setBlockAndUpdate(origin.offset(2, y, 0), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(origin.offset(3, y, 0), Blocks.OAK_LOG.defaultBlockState());
        }
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(machine.isStructureOk(), "API structure did not form"))
                .thenExecute(() -> {
                    assertMatchedLayers(helper, machine, client, 1);
                    assertDesign(helper, origin.east(), 3);
                    assertDesign(helper, origin.east().above(), 3);
                    level.setBlockAndUpdate(origin.offset(2, 1, 0), Blocks.DIRT.defaultBlockState());
                })
                .thenWaitUntil(() -> helper.assertTrue(!machine.isStructureOk(), "Wrong matched alternative count was accepted"))
                .thenExecute(() -> {
                    helper.assertTrue(machine.isCoverShuttered(Direction.EAST), "Broken machine did not restore its shutter");
                    assertDesign(helper, origin.east(), 0);
                    assertDesign(helper, origin.east().above(), 0);
                    helper.assertTrue(AddonStructures.diagnose(level, origin).stream().anyMatch(problem ->
                        problem instanceof StructureProblem.Count count && count.actual() == 1 && count.minimum() == 2
                                && count.maximum() == 2 && count.selection().contains("minecraft:stone")),
                        "Structure diagnostic did not expose the actual count and constraint");
                })
                .thenExecute(() -> level.setBlockAndUpdate(origin.offset(2, 1, 0), Blocks.STONE.defaultBlockState()))
                .thenWaitUntil(() -> helper.assertTrue(machine.isStructureOk(), "Count repair did not reform"))
                .thenExecute(() -> level.setBlockAndUpdate(origin.offset(1, 1, 0), titanium))
                .thenWaitUntil(() -> helper.assertTrue(!machine.isStructureOk(), "Mixed part blocks were accepted"))
                .thenExecute(() -> helper.assertTrue(AddonStructures.diagnose(level, origin).stream().anyMatch(problem ->
                        problem instanceof StructureProblem.DifferentBlocks different
                                && different.position().equals(origin.offset(1, 1, 0))
                                && different.firstPosition().equals(origin.offset(1, 0, 0))
                                && !different.first().equals(different.found())), "Mixed-material diagnostic lost block identities or positions"))
                .thenExecute(() -> level.setBlockAndUpdate(origin.offset(1, 0, 0), titanium))
                .thenWaitUntil(() -> helper.assertTrue(machine.isStructureOk(), "Uniform alternative parts were rejected"))
                .thenExecute(() -> level.setBlockAndUpdate(origin.offset(3, 1, 0), Blocks.SPRUCE_LOG.defaultBlockState()))
                .thenWaitUntil(() -> helper.assertTrue(!machine.isStructureOk(), "Same-tag replacement did not invalidate the block-identity rule"))
                .thenExecute(() -> level.setBlockAndUpdate(origin.offset(3, 0, 0), Blocks.SPRUCE_LOG.defaultBlockState()))
                .thenWaitUntil(() -> helper.assertTrue(machine.isStructureOk(), "Uniform tagged blocks were rejected"))
                .thenExecute(() -> {
                    level.setBlockAndUpdate(origin.offset(1, 2, 0), titanium);
                    level.setBlockAndUpdate(origin.offset(2, 2, 0), Blocks.DIRT.defaultBlockState());
                    level.setBlockAndUpdate(origin.offset(3, 2, 0), Blocks.SPRUCE_LOG.defaultBlockState());
                })
                .thenWaitUntil(() -> helper.assertTrue(machine.isStructureOk()
                        && StructureTracking.tracker(machine).matchedLayers()[0] == 2, "Repeat cells or constraints were lost"))
                .thenExecute(() -> {
                    helper.assertTrue(AddonStructures.diagnose(level, origin).isEmpty()
                            && AddonStructures.diagnose(level, origin.east()).isEmpty(), "Complete controller/part reported a false failure");
                    assertDesign(helper, origin.east(), 3);
                    assertDesign(helper, origin.east().above(2), 3);
                    assertMatchedLayers(helper, machine, client, 2);
                    level.setBlockAndUpdate(origin, Blocks.AIR.defaultBlockState());
                    helper.assertTrue(WorldStructureClaims.owner(level, origin.east()) == null
                            && WorldStructureClaims.owner(level, origin.east().above(2)) == null,
                            "Removing the controller leaked fixed or repeated part claims");
                    assertDesign(helper, origin.east(), 0);
                    assertDesign(helper, origin.east().above(2), 0);
                })
                .thenSucceed();
    }

    private static void assertMatchedLayers(GameTestHelper helper, LargeRecipeMachineBlockEntity machine,
                                            LargeRecipeMachineBlockEntity client, int repeats) {
        var tracker = StructureTracking.tracker(machine);
        var origin = machine.getBlockPos();
        helper.assertTrue(tracker.matchedLayers()[0] == repeats, "Unexpected repeat count");
        helper.assertTrue(!CoverAdmission.allowCovers(machine, Direction.EAST)
                        && !machine.isCoverShuttered(Direction.EAST)
                        && CoverAdmission.allowCovers(machine, Direction.UP),
                "A sparse layout must block the controller seam but not the gap above it");
        for (int y = 0; y <= repeats; y++) {
            for (int x = 1; x <= 3; x++)
                helper.assertTrue(tracker.containsFormedPart(origin.offset(x, y, 0)), "Matched cell missing from the controller");
            var part = (MultiblockPortBlockEntity) helper.getLevel().getBlockEntity(origin.east().above(y));
            helper.assertTrue(CoverAdmission.allowCovers(part, Direction.UP) == (y == repeats)
                            && !CoverAdmission.allowCovers(part, Direction.EAST)
                            && CoverAdmission.allowCovers(part, Direction.WEST) == (y > 0),
                    "Cover mask included the unbuilt frontier or missed a plain cell at layer " + y);
            helper.assertTrue(part.isEnergyAcceptingFrom(GregTechTags.Energy.EU, Direction.NORTH, false),
                    "Lost the energy input role in layer " + y);
        }
        helper.assertTrue(!tracker.containsFormedPart(origin.east().above(repeats + 1)), "An unused layer was claimed");
        var lookup = helper.getLevel().registryAccess();
        ClientPreviewTestLevel.applyUpdateTag(client, NbtCompat.getUpdateTag(machine, lookup), lookup);
        helper.assertTrue(!CoverAdmission.allowCovers(client, Direction.EAST)
                        && CoverAdmission.allowCovers(client, Direction.UP)
                        && StructurePlan.locate(client, origin.east().above(repeats)) == StructurePlan.Location.INSIDE
                        && StructurePlan.locate(client, origin.east().above(repeats + 1)) == StructurePlan.Location.OUTSIDE,
                "Client cover preview used a different repeat count");
    }

    private static void assertDesign(GameTestHelper helper, BlockPos pos, int expected) {
        var part = (MultiblockPortBlockEntity) helper.getLevel().getBlockEntity(pos);
        helper.assertTrue(part != null && part.structureDesign() == expected,
                "Wrong formed/released part design at " + pos + ", expected " + expected);
        var tag = NbtCompat.getUpdateTag(part, helper.getLevel().registryAccess());
        helper.assertTrue((tag.getByte("gt.design") & 255) == expected, "Part appearance missing from client update");
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void diagnosticDetailsDoNotClaimPartsOrLoadChunks(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(1, 1, 1));
        var other = helper.absolutePos(new BlockPos(0, 1, 4));
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "structure_api_test"));
        var state = block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
        level.setBlockAndUpdate(origin, state);
        level.setBlockAndUpdate(other, state);
        var part = origin.east();
        level.setBlockAndUpdate(part, LargeMachineParts.block(18009).defaultBlockState());
        var claims = WorldStructureClaims.table(level);
        helper.assertTrue(WorldStructureClaims.claim(level, part, other), "Fixture could not claim part");
        var problems = AddonStructures.diagnose(level, origin);
        helper.assertTrue(problems.stream().anyMatch(problem -> problem instanceof StructureProblem.Occupied occupied
                && occupied.position().equals(part) && occupied.controller().equals(other)), "Missing owner diagnostic");
        helper.assertTrue(problems.stream().anyMatch(problem -> problem instanceof StructureProblem.WrongBlock wrong
                && wrong.position().equals(origin.east(2)) && wrong.expected().containsAll(java.util.List.of("minecraft:stone", "minecraft:dirt"))
                && wrong.found().equals(BuiltInRegistries.BLOCK.getKey(Blocks.AIR))), "Missing alternative block expectations");
        helper.assertTrue(problems.stream().anyMatch(problem -> problem instanceof StructureProblem.Layers layers
                && layers.group().equals("upper") && layers.actual() == 0 && layers.minimum() == 1), "Missing repeat-layer diagnostic");
        helper.assertTrue(claims.owner(part.asLong()) == other.asLong(), "Diagnostic stole or released a part");
        helper.assertTrue(AddonStructures.describe(problems.get(0)).getContents()
                instanceof net.minecraft.network.chat.contents.TranslatableContents, "Diagnostic text was not localizable");
        var far = origin.offset(10000, 0, 10000);
        helper.assertTrue(!level.hasChunkAt(far), "Fixture target was already loaded");
        helper.assertTrue(AddonStructures.diagnose(level, far).get(0) instanceof StructureProblem.Unloaded
                && !level.hasChunkAt(far), "Diagnostic loaded a chunk");
        var apiConditionId = ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "api_condition");
        var blockDisplay = gregtech.engine.multiblock.tracking.StructureDisplayNames.blockName(apiConditionId);
        helper.assertTrue(
                blockDisplay.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                        && "gt6ce_api_test:api_condition".equals(tc.getFallback())
                        && "gt6ce_api_test:api_condition".equals(blockDisplay.getString()),
                "Untranslated registered blockName leaked raw translation key: " + blockDisplay.getString());
        var untranslatedText = AddonStructures.describe(
                        new StructureProblem.WrongBlock(
                                origin, java.util.List.of(apiConditionId.toString()), apiConditionId))
                .getString();
        helper.assertTrue(
                untranslatedText.contains("gt6ce_api_test:api_condition")
                        && !untranslatedText.contains("block.gt6ce_api_test.api_condition"),
                "Untranslated registered block leaked raw translation key: " + untranslatedText);
        var partChoice = gregtech.engine.multiblock.tracking.StructureDisplayNames.formatChoice(
                gregtech.content.multiblock.SharedLargeMachineParts.idForName("api_condition"),
                null,
                gregtech.engine.multiblock.tracking.StructureDisplayNames::blockName);
        helper.assertTrue(
                partChoice.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                        && "gt6ce_api_test:api_condition".equals(tc.getFallback())
                        && "gt6ce_api_test:api_condition".equals(partChoice.getString()),
                "Untranslated registered part leaked raw translation key: " + partChoice.getString());
        java.util.function.Function<ResourceLocation, net.minecraft.network.chat.Component> customNames =
                id -> net.minecraft.network.chat.Component.literal("custom:" + id);
        int apiPartId = gregtech.content.multiblock.SharedLargeMachineParts.idForName("api_condition");
        helper.assertTrue(
                gregtech.content.multiblock.LargeMachineParts.find(apiPartId) != null
                        && "custom:gt6ce_api_test:api_condition"
                                .equals(gregtech.engine.multiblock.tracking.StructureDisplayNames.formatChoice(
                                                apiPartId, null, customNames)
                                        .getString())
                        && "custom:gt6ce_api_test:api_condition"
                                .equals(gregtech.engine.multiblock.tracking.StructureDisplayNames.formatMatch(
                                                gregtech.api.multiblock.CellMatch.part("api_condition"), customNames)
                                        .getString())
                        && "custom:gt6ce:steel_wall"
                                .equals(gregtech.engine.multiblock.tracking.StructureDisplayNames.formatMatch(
                                                gregtech.api.multiblock.CellMatch.part("steel_wall"), customNames)
                                        .getString()),
                "Registered part formatting bypassed custom blockNames callback");
        helper.succeed();
    }
}
