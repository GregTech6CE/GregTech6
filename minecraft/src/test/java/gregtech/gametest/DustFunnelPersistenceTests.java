package gregtech.gametest;

import gregtech.content.block.tool.DustFunnelBlock;
import gregtech.content.blockentity.tool.DustFunnelBlockEntity;
import gregtech.content.registry.GTManualStations;
import gregtech.engine.stack.NbtCompat;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.platform.Mc;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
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
    private static final String MODE_TAG = "gt.mode";

    private DustFunnelPersistenceTests() {}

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
}
