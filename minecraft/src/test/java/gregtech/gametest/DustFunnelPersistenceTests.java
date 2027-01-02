package gregtech.gametest;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.BlockEntityData;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackData;
import gregtech.content.block.tool.DustFunnelBlock;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.blockentity.tool.DustFunnelBlockEntity;
import gregtech.content.cover.CoverUtilityBehaviors;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.Materials;
import gregtech.content.recipe.MaterialRecoveryRules;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTManualStations;
import gregtech.engine.machine.crucible.CrucibleItemInput;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.recipe.RecipeInputs;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class DustFunnelPersistenceTests {
    private static final String BATCH = "dust_funnel_persistence";
    private static final String MODE_TAG = DustFunnelBlock.MODE_TAG;

    private DustFunnelPersistenceTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void packedDustFeedsBronzeShredderWithoutBorrowingVanillaRecipes(GameTestHelper helper) {
        assertPackedDust(helper, Materials.Redstone, new ItemStack(Items.REDSTONE_BLOCK));
        assertPackedDust(helper, Materials.Soulsand, new ItemStack(Items.SOUL_SAND));
        helper.succeed();
    }

    private static void assertPackedDust(GameTestHelper helper, GTMaterial material, ItemStack vanilla) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var shredder = BuiltInRegistries.BLOCK.get(Mc.gregtechId("shredder_bronze"));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, shredder.defaultBlockState());
        var machine = (BasicMachineBlockEntity) level.getBlockEntity(pos);
        var funnel = funnelAt(level, pos.above(), 0);
        var dust = GTItems.getStack(MaterialPrefix.dust, material, 9);
        helper.assertTrue(funnel.insert(dust) == 9, "the funnel accepts " + dust);
        DustFunnelBlockEntity.serverTick(level, pos.above(), funnel.getBlockState(), funnel);
        var items = machine.autoIOInventory().items();
        var packed = items.getStackInSlot(0).copy();
        helper.assertTrue(!packed.isEmpty()
                        && ItemStack.matches(packed, GTBlocks.getStack(BlockMaterialPrefix.blockDust, material))
                        && funnel.inputForInspection().isEmpty()
                        && funnel.outputForInspection().isEmpty()
                        && funnel.retainedAmount() == 0,
                "the funnel pushes its native dust block directly into the Shredder: " + material);

        var map = MachineRecipeMaps.Shredder;
        var row = map.findRecipe(List.of(packed), List.of(), true, 1, 1);
        var original = map.findRecipe(List.of(vanilla), List.of(), true, 1, 1);
        helper.assertTrue(row != null && row.durationTicks == 9 * MaterialRecoveryRules.staticShredderWork(material)
                        && original != null && ItemStack.matches(original.getOutput(0), dust)
                        && RecipeInputs.consume(original, List.of(packed), List.of(), 1) == null
                        && RecipeInputs.consume(row, List.of(vanilla), List.of(), 1) == null,
                "native and vanilla blocks each own their grinding cost: " + packed + " and " + vanilla);
        var visible = map.recipesByInputItem.getOrDefault(packed.getItem(), List.of()).stream()
                .filter(recipe -> recipe.enabled && !recipe.hidden && recipe.matchesItemInput(0, packed))
                .count();
        helper.assertTrue(visible == 1, "exactly one visible Shredder recipe for " + packed);
        var spec = machine.spec();
        int output = machine.inputSlots();
        for (int tick = 0; tick < row.durationTicks && items.getStackInSlot(output).isEmpty(); tick++) {
            helper.assertTrue(machine.doInject(spec.energyTag(), null, spec.energyInMax(), 1, true) == 1,
                    "the bronze Shredder accepts its rated energy packet");
            BasicMachineBlockEntity.serverTick(level, pos, machine.getBlockState(), machine);
        }
        helper.assertTrue(items.getStackInSlot(0).isEmpty() && ItemStack.matches(items.getStackInSlot(output), dust),
                "the bronze Shredder returns all nine dusts from " + packed);
        items.setStackInSlot(output, ItemStack.EMPTY);
        level.removeBlock(pos.above(), false);
        level.removeBlock(pos, false);
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void funnelPullsOnlyTheFirstPermittedDust(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos.above(), Blocks.BARREL.defaultBlockState());
        var barrel = (net.minecraft.world.Container) level.getBlockEntity(pos.above());
        var gold = GTItems.getStack(MaterialPrefix.dust, Materials.Gold, 1);
        var iron = GTItems.getStack(MaterialPrefix.dust, Materials.Iron, 1);
        barrel.setItem(0, gold.copy());
        barrel.setItem(1, iron.copy());
        barrel.setItem(2, iron.copyWithCount(3));
        var funnel = funnelAt(level, pos, 1);
        var top = BlockCapabilities.itemHandler(funnel, Direction.UP);
        var filter = new ItemStack(BuiltInRegistries.ITEM.get(Mc.gregtechId("item_filter")));
        helper.assertTrue(top != null && top.insertItem(0, gold, true).isEmpty()
                        && CoverUtilityBehaviors.setItemFilter(filter, iron, level.registryAccess())
                        && funnel.attachCover(Direction.UP, filter), "both dusts are valid feed before filtering");
        helper.assertTrue(ItemStack.matches(top.insertItem(0, gold, false), gold)
                        && top.insertItem(0, iron, true).isEmpty(), "only iron passes the top filter");
        funnel.tick();
        helper.assertTrue(ItemStack.matches(barrel.getItem(0), gold) && barrel.getItem(1).isEmpty()
                        && ItemStack.matches(barrel.getItem(2), iron.copyWithCount(3))
                        && ItemStack.matches(funnel.outputForInspection(), iron)
                        && funnel.inputForInspection().isEmpty() && funnel.retainedAmount() == 0,
                "skip gold, process one iron dust, and stop before the next stack");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void namedDustRemainsLooseFeedWithoutBecomingSubstitutable(GameTestHelper helper) {
        var funnel = funnelAt(helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 1)), 1);
        var dust = GTItems.getStack(MaterialPrefix.dust, Materials.Iron, 1);
        Mc.setCustomName(dust, Component.literal("Iron sample"));
        helper.assertTrue(MaterialEquivalence.pureForm(dust) == null,
                "a named dust cannot be substituted by a plain item");
        var parts = CrucibleItemInput.parse(dust);
        helper.assertTrue(parts.size() == 1 && parts.get(0).material == Materials.Iron
                        && parts.get(0).amount == GTValues.U,
                "named iron dust supplies one unit of iron");
        var top = BlockCapabilities.itemHandler(funnel, Direction.UP);
        helper.assertTrue(top != null && top.insertItem(0, dust, true).isEmpty()
                        && funnel.inputForInspection().isEmpty(),
                "simulated top insertion accepts the dust without modifying the funnel");
        helper.assertTrue(funnel.insert(dust) == 1 && ItemStack.matches(funnel.retrieve(), dust),
                "the empty funnel accepts named dust and preserves the unprocessed stack");

        var scrap = GTItems.getStack(MaterialPrefix.scrapGt, Materials.Iron, 1);
        Mc.setCustomName(scrap, Component.literal("Iron scrap"));
        helper.assertTrue(CrucibleItemInput.parse(scrap).size() == 1 && funnel.insert(scrap) == 0,
                "named scrap is valid crucible feed but not dust");
        var loaded = dust.copy();
        StackData.update(loaded, tag -> tag.put("Items", new ListTag()));
        helper.assertTrue(CrucibleItemInput.parse(loaded).isEmpty() && funnel.insert(loaded) == 0,
                "stored contents still block both crucible and funnel paths");
//? if >=1.21.1 {
        /*var bundled = dust.copy();
        bundled.set(net.minecraft.core.component.DataComponents.BUNDLE_CONTENTS,
                new net.minecraft.world.item.component.BundleContents(List.of(new ItemStack(net.minecraft.world.item.Items.DIAMOND))));
        helper.assertTrue(MaterialEquivalence.processingForm(bundled) == null
                        && CrucibleItemInput.parse(bundled).isEmpty() && funnel.insert(bundled) == 0,
                "attached bundle contents cannot be consumed as dust");
*///?}
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void legacyModeSurvivesSavingPickingAndBreakingBeforeFirstTick(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        var funnel = funnelAt(level, pos, 0);
        var state = level.getBlockState(pos);
        NbtCompat.loadBlockEntity(funnel, savedMode(3), level.registryAccess());

        helper.assertTrue(state.getValue(DustFunnelBlock.MODE) == 0 && funnel.mode() == 3,
                "the legacy size is available while the block state still has its default");
        helper.assertTrue(NbtCompat.saveWithoutMetadata(funnel, level.registryAccess()).getInt(MODE_TAG) == 3,
                "saving before the first tick keeps the legacy size");

        var player = ToolParityRegressionTests.survivalPlayer(helper);
        player.setPos(Vec3.atBottomCenterOf(pos.offset(2, 0, 2)));
        try {
            var hit = new BlockHitResult(Vec3.upFromBottomCenterOf(pos, 1), Direction.UP, pos, false);
            helper.assertTrue(DustFunnelBlock.itemMode(Mc.cloneItemStack(state, hit, level, pos, player)) == 3,
                    "picking the unmigrated funnel keeps its size");

            player.setItemInHand(InteractionHand.MAIN_HAND, GTToolHelper.displayTool(GTToolType.WRENCH));
            helper.assertTrue(state.canHarvestBlock(level, pos, player) && player.gameMode.destroyBlock(pos),
                    "the wrench dismantles the funnel before its first tick");
            helper.assertTrue(level.getBlockState(pos).isAir(), "dismantling removes the funnel");
            ItemStack recovered = player.getInventory().items.stream()
                    .filter(stack -> stack.is(state.getBlock().asItem()))
                    .findFirst()
                    .orElse(ItemStack.EMPTY);
            helper.assertTrue(DustFunnelBlock.itemMode(recovered) == 3, "the recovered item keeps the legacy size");

            int recoveredSlot = player.getInventory().items.indexOf(recovered);
            player.setItemInHand(InteractionHand.MAIN_HAND, player.getInventory().removeItem(recoveredSlot, 1));
            var placeHit = new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.UP, pos.below(), false);
            var placement = new UseOnContext(player, InteractionHand.MAIN_HAND, placeHit);
            helper.assertTrue(player.getMainHandItem().useOn(placement).consumesAction(),
                    "the recovered funnel can be placed");
            helper.assertTrue(level.getBlockState(pos).getValue(DustFunnelBlock.MODE) == 3,
                    "placement restores the saved size");
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void firstTickUsesLegacyModeOnlyWhenBlockStateIsDefault(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos legacyPos = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos modernPos = legacyPos.east();
        BlockPos staleTagPos = modernPos.east();
        BlockPos switchedPos = staleTagPos.east();
        BlockPos invalidPos = legacyPos.south();
        NbtCompat.loadBlockEntity(funnelAt(level, legacyPos, 0), savedMode(2), level.registryAccess());
        NbtCompat.loadBlockEntity(funnelAt(level, modernPos, 3), new CompoundTag(), level.registryAccess());
        NbtCompat.loadBlockEntity(funnelAt(level, staleTagPos, 4), savedMode(1), level.registryAccess());
        NbtCompat.loadBlockEntity(funnelAt(level, invalidPos, 0), savedMode(-1), level.registryAccess());
        var switched = funnelAt(level, switchedPos, 0);
        NbtCompat.loadBlockEntity(switched, savedMode(4), level.registryAccess());

        switched.cycleMode(false);
        helper.assertTrue(switched.mode() == 0, "cycling uses the pending mode and can select the current default");
        var modernState = level.getBlockState(modernPos);
        var drops = Block.getDrops(modernState, level, modernPos, null);
        helper.assertTrue(drops.size() == 1 && DustFunnelBlock.itemMode(drops.get(0)) == 3,
                "loot without a block entity uses the block state");

        helper.succeedWhen(() -> {
            helper.assertTrue(level.getBlockState(legacyPos).getValue(DustFunnelBlock.MODE) == 2,
                    "the first tick migrates a legacy mode to the block state");
            helper.assertTrue(level.getBlockState(modernPos).getValue(DustFunnelBlock.MODE) == 3,
                    "missing mode NBT preserves a modern block state");
            helper.assertTrue(level.getBlockState(staleTagPos).getValue(DustFunnelBlock.MODE) == 4,
                    "a stale NBT value cannot replace a non-default block state");
            helper.assertTrue(level.getBlockState(switchedPos).getValue(DustFunnelBlock.MODE) == 0,
                    "the first tick preserves a mode explicitly selected before migration");
            helper.assertTrue(level.getBlockState(invalidPos).getValue(DustFunnelBlock.MODE) == 0,
                    "invalid old mode NBT preserves the default");
        });
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void tooltipRecoveryModeMessageAndAirEjection(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos airFunnelPos = helper.absolutePos(new BlockPos(1, 2, 1));
        BlockPos blockedFunnelPos = airFunnelPos.east(2);
        level.setBlockAndUpdate(airFunnelPos.below(2), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(airFunnelPos.below(), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(blockedFunnelPos.below(), Blocks.STONE.defaultBlockState());

        var funnelBlock = GTManualStations.DUST_FUNNEL.get();
        for (int mode = 0; mode < 5; mode++) {
            var state = funnelBlock.defaultBlockState().setValue(DustFunnelBlock.MODE, mode);
            List<ItemStack> drops = Block.getDrops(state, level, airFunnelPos, null);
            helper.assertTrue(drops.size() == 1, "mode " + mode + " drops a single funnel item");
            ItemStack dropped = drops.get(0);

            helper.assertFalse(
                    ItemMaterialRegistry.hasStoredContents(dropped),
                    "empty funnel item in mode " + mode + " is not treated as holding stored contents");
            helper.assertTrue(
                    ItemMaterialRegistry.recoveryRejection(dropped) == ItemMaterialRegistry.RecoveryRejection.ELIGIBLE,
                    "empty funnel item in mode " + mode + " remains eligible for material recovery");

            List<Component> tooltip = new ArrayList<>();
            funnelBlock.appendTooltip(dropped, level, tooltip, TooltipFlag.NORMAL);
            helper.assertTrue(
                    !tooltip.isEmpty() && matchesSizeKey(tooltip.get(0), "gt.tooltip.dust_funnel.1", mode),
                    "first tooltip row reports current output size for mode " + mode);
            helper.assertTrue(
                    matchesSizeKey(DustFunnelBlock.modeMessage(mode), "message.gt6ce.dust_funnel.mode", mode),
                    "mode switch message reports output size key for mode " + mode);
        }

        ItemStack contaminated = Block.getDrops(
                        funnelBlock.defaultBlockState().setValue(DustFunnelBlock.MODE, 2), level, airFunnelPos, null)
                .get(0);
        BlockEntityData.update(contaminated, tag -> tag.put("Buffer", new CompoundTag()));
        helper.assertTrue(
                ItemMaterialRegistry.hasStoredContents(contaminated)
                        && ItemMaterialRegistry.recoveryRejection(contaminated)
                                == ItemMaterialRegistry.RecoveryRejection.STORED_CONTENTS,
                "non-mode block entity payload still blocks material recovery");

        DustFunnelBlockEntity airFunnel = funnelAt(level, airFunnelPos, 1);
        DustFunnelBlockEntity blockedFunnel = funnelAt(level, blockedFunnelPos, 1);
        ItemStack ironDust = GTItems.getStack(MaterialPrefix.dust, Materials.Iron, 1);
        helper.assertTrue(airFunnel.insert(ironDust.copy()) == 1, "air funnel accepts iron dust");
        helper.assertTrue(blockedFunnel.insert(ironDust.copy()) == 1, "blocked funnel accepts iron dust");

        helper.succeedWhen(() -> {
            helper.assertTrue(
                    airFunnel.outputForInspection().isEmpty(),
                    "converted dust leaves the output slot when air is below");
            List<ItemEntity> belowAirItems =
                    level.getEntitiesOfClass(ItemEntity.class, new AABB(airFunnelPos.below()).inflate(0.25));
            helper.assertTrue(
                    belowAirItems.size() == 1
                            && belowAirItems.get(0).getItem().is(ironDust.getItem())
                            && belowAirItems.get(0).getItem().getCount() == 1,
                    "dust funnel ejects converted dust into air below");

            helper.assertFalse(
                    blockedFunnel.outputForInspection().isEmpty(),
                    "converted dust stays in the output slot when a solid block is below");
            List<ItemEntity> belowBlockedItems =
                    level.getEntitiesOfClass(ItemEntity.class, new AABB(blockedFunnelPos.below()).inflate(0.25));
            helper.assertTrue(
                    belowBlockedItems.isEmpty(),
                    "dust funnel does not eject dropped items into a solid block below");
        });
    }

    private static boolean matchesSizeKey(Component component, String outerKey, int mode) {
        if (!(component.getContents() instanceof TranslatableContents outer) || !outerKey.equals(outer.getKey())) {
            return false;
        }
        Object[] args = outer.getArgs();
        if (args.length != 1 || !(args[0] instanceof Component sizeComponent)) {
            return false;
        }
        return sizeComponent.getContents() instanceof TranslatableContents size
                && ("jade.gt6ce.dust_funnel.size." + mode).equals(size.getKey());
    }

    private static DustFunnelBlockEntity funnelAt(ServerLevel level, BlockPos pos, int mode) {
        level.setBlockAndUpdate(pos, GTManualStations.DUST_FUNNEL.get().defaultBlockState()
                .setValue(DustFunnelBlock.MODE, mode));
        return (DustFunnelBlockEntity) level.getBlockEntity(pos);
    }

    private static CompoundTag savedMode(int mode) {
        var tag = new CompoundTag();
        tag.putInt(MODE_TAG, mode);
        return tag;
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void retiredMaterialNbtClearsReservoirAndKeepsSettingsAndBuffer(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var lookup = level.registryAccess();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        DustFunnelBlockEntity funnel = funnelAt(level, pos, 2);

        ItemStack ironDust = GTItems.getStack(MaterialPrefix.dust, Materials.Iron, 1);
        helper.assertTrue(funnel.insert(ironDust.copy()) == 1, "funnel accepts valid dust into buffer before save");
        CompoundTag tag = NbtCompat.saveWithoutMetadata(funnel, lookup);
        tag.putString("gt.material", "Alumite");
        tag.putLong("gt.amount", gregtech.api.material.GTValues.U);
        NbtCompat.loadBlockEntity(funnel, tag, lookup);

        helper.assertTrue(funnel.mode() == 2, "dust funnel preserves mode after clearing invalid material");
        helper.assertTrue(funnel.retainedMaterial() == null && funnel.retainedAmount() == 0,
                "dust funnel clears retired material and amount on load");
        helper.assertTrue(ItemStack.isSameItem(funnel.inputForInspection(), ironDust),
                "dust funnel preserves valid buffered item when clearing invalid reservoir");
        helper.assertTrue(funnel.insert(ironDust.copy()) == 1,
                "dust funnel accepts fresh Iron dust in place after invalid material cleanup");
        helper.succeed();
    }
}
