package gregtech.gametest;

import gregtech.content.block.machine.MoldBlock;
import gregtech.content.block.machine.MoldItemData;
import gregtech.content.blockentity.machine.MoldBlockEntity;
import gregtech.content.recipe.ClayMoldCatalog;
import gregtech.engine.stack.NbtCompat;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
//? if >=1.21.1 {
/*import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** Mold harvest drops preserve carved cavity masks and placement syncs them via update packets. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class MoldDropTests {
    private static final String BATCH = "mold_drop";

    private MoldDropTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void ordinaryDropsKeepTheCarvedShape(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(0, 1, 0));
        Block block = BuiltInRegistries.BLOCK.stream().filter(candidate -> candidate instanceof MoldBlock)
                .findFirst().orElseThrow(() -> new IllegalStateException("no mould block is registered"));
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        if (!(level.getBlockEntity(pos) instanceof MoldBlockEntity mold)) {
            helper.fail("mould block entity missing");
            return;
        }
        int shape = MoldBlockEntity.randomDungeonShape(level.random);
        helper.assertTrue(mold.setDungeonShape(shape), "carved mask is a registered casting shape");

        BlockState state = level.getBlockState(pos);
        List<ItemStack> toolDrops = Block.getDrops(state, level, pos, mold, null, new ItemStack(Items.IRON_PICKAXE));
        helper.assertTrue(toolDrops.size() == 1, "the mould drops exactly one host item");
        helper.assertTrue(MoldItemData.shape(toolDrops.get(0)) == shape,
                "breaking with a pickaxe keeps the carved mask");

        List<ItemStack> bareDrops = Block.getDrops(state, level, pos, mold);
        helper.assertTrue(bareDrops.size() == 1 && MoldItemData.shape(bareDrops.get(0)) == shape,
                "tool-free drops keep the carved mask");

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void carvedMoldPlacementLoadsShapeAndSyncsUpdatePacket(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos floor = helper.absolutePos(new BlockPos(1, 0, 1));
        BlockPos pos = floor.above();
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());

        MoldBlock moldBlock = BuiltInRegistries.BLOCK.stream()
                .filter(MoldBlock.class::isInstance)
                .map(MoldBlock.class::cast)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("no mould block is registered"));
        int shape = MoldBlockEntity.randomDungeonShape(level.random);
        int otherShape = shape;
        for (int attempt = 0; attempt < 32 && otherShape == shape; attempt++) {
            otherShape = MoldBlockEntity.randomDungeonShape(level.random);
        }
        helper.assertTrue(otherShape != shape, "sampled alternate mold shape differs from placed shape");

        // Negative baseline: an uncarved mold emits shape 0 in its update packet.
        var player = mockPlayer(helper);
        placeMold(helper, level, player, moldBlock, floor, new ItemStack(moldBlock));
        if (!(level.getBlockEntity(pos) instanceof MoldBlockEntity uncarved)) {
            helper.fail("uncarved mold block entity missing");
            return;
        }
        CompoundTag uncarvedTag = ((ClientboundBlockEntityDataPacket) uncarved.getUpdatePacket()).getTag();
        helper.assertTrue(
                uncarvedTag.getInt(ClayMoldCatalog.SHAPE_KEY) == 0,
                "uncarved mold update packet reports shape 0");
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());

        // Carved placement via BlockItem#place loads the mask and carries it in getUpdatePacket().
        ItemStack carvedStack = MoldItemData.withShape(new ItemStack(moldBlock), shape);
        placeMold(helper, level, player, moldBlock, floor, carvedStack);
        if (!(level.getBlockEntity(pos) instanceof MoldBlockEntity placed)) {
            helper.fail("placed mold block entity missing");
            return;
        }
        helper.assertTrue(placed.getMoldShape() == shape, "server mold entity loads carved shape on placement");

        // Server-side guard: client preview helper must not mutate a server-attached block entity.
        ItemStack alternateStack = MoldItemData.withShape(new ItemStack(moldBlock), otherShape);
        placed.previewClientMoldShape(alternateStack);
        helper.assertTrue(
                placed.getMoldShape() == shape,
                "previewClientMoldShape is a no-op on server-attached mold entities");

        // Positive client placement preview via MoldBlock#setPlacedBy.
        var lookup = level.registryAccess();
        var clientLevel = new ClientPreviewTestLevel(level);
        BlockState placedState = level.getBlockState(pos);
        var clientPreview = new MoldBlockEntity(pos, placedState);
        clientLevel.attach(pos, placedState, clientPreview);
        moldBlock.setPlacedBy(clientLevel, pos, placedState, null, carvedStack);
        helper.assertTrue(
                clientPreview.getMoldShape() == shape && clientLevel.blockUpdates() > 0,
                "MoldBlock#setPlacedBy previews carved shape and refreshes client rendering");

        // Chunk snapshot sync corrects a mismatched pre-populated client replica.
        var snapshotReplica = new MoldBlockEntity(pos, placedState);
        clientLevel.attach(pos, placedState, snapshotReplica);
        moldBlock.setPlacedBy(clientLevel, pos, placedState, null, alternateStack);
        helper.assertTrue(snapshotReplica.getMoldShape() == otherShape, "replica starts with alternate preview shape");
        ClientPreviewTestLevel.applyUpdateTag(snapshotReplica, NbtCompat.getUpdateTag(placed, lookup), lookup);
        helper.assertTrue(
                snapshotReplica.getMoldShape() == shape, "chunk snapshot corrects mismatched mold preview shape");

        // Incremental data packet sync also corrects a mismatched pre-populated client replica.
        ClientboundBlockEntityDataPacket packet = (ClientboundBlockEntityDataPacket) placed.getUpdatePacket();
        helper.assertTrue(
                packet.getTag().getInt(ClayMoldCatalog.SHAPE_KEY) == shape,
                "placed mold update packet carries carved shape");
        var packetReplica = new MoldBlockEntity(pos, placedState);
        clientLevel.attach(pos, placedState, packetReplica);
        moldBlock.setPlacedBy(clientLevel, pos, placedState, null, alternateStack);
        ClientPreviewTestLevel.applyDataPacket(packetReplica, packet, lookup);
        helper.assertTrue(
                packetReplica.getMoldShape() == shape, "onDataPacket corrects mismatched mold preview shape");

        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        helper.succeed();
    }

    private static void placeMold(
            GameTestHelper helper, ServerLevel level, Player player, MoldBlock block, BlockPos floor, ItemStack stack) {
        var item = (BlockItem) block.asItem();
        ItemStack held = stack.copy();
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        var ctx = new BlockPlaceContext(
                level,
                player,
                InteractionHand.MAIN_HAND,
                held,
                new BlockHitResult(Vec3.atCenterOf(floor), Direction.UP, floor, false));
        helper.assertTrue(item.place(ctx).consumesAction(), "placing mold succeeds through BlockItem#place");
    }

    private static Player mockPlayer(GameTestHelper helper) {
//? if >=1.21.1 {
        /*return helper.makeMockPlayer(GameType.SURVIVAL);
*///?} else {
        return helper.makeMockPlayer();
//?}
    }
}
