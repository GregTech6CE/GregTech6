package gregtech.gametest;

import gregtech.content.block.machine.TankBlock;
import gregtech.content.block.tool.MaterialAnvilBlock;
import gregtech.content.blockentity.inventory.BottleCrateBlockEntity;
import gregtech.content.blockentity.inventory.MassStorageBlockEntity;
import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.blockentity.misc.SandwichBlockEntity;
import gregtech.content.blockentity.tool.MaterialAnvilBlockEntity;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTMassStorages;
import gregtech.content.registry.GTSandwich;
import gregtech.content.registry.GTStorageContainers;
import gregtech.content.tool.PaintTargets;
import gregtech.engine.stack.BlockEntityData;
import gregtech.engine.stack.NbtCompat;
import gregtech.engine.tool.Paintable;
import gregtech.platform.Mc;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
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

/**
 * Verifies client placement previews via {@code Block#setPlacedBy}, server placement loading,
 * default-field parity, and authoritative correction via both {@code handleUpdateTag} and
 * {@code onDataPacket}.
 */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class ItemDataPlacementSyncTests {
    private static final String BATCH = "item_data_placement_sync";

    private ItemDataPlacementSyncTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void bottleCratePlacementSyncsUpdatePacket(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var lookup = level.registryAccess();
        var player = mockPlayer(helper);
        BlockPos floor = helper.absolutePos(new BlockPos(0, 0, 1));
        BlockPos pos = floor.above();
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());

        var crateBlock = GTStorageContainers.BOTTLE_CRATE.get();
        var seed = new BottleCrateBlockEntity(pos, crateBlock.defaultBlockState());
        seed.setLevel(level);
        seed.items().setStackInSlot(0, new ItemStack(Items.GLASS_BOTTLE, 3));
        ItemStack packedCrate = seed.packedStack();

        var alternateSeed = new BottleCrateBlockEntity(pos, crateBlock.defaultBlockState());
        alternateSeed.setLevel(level);
        alternateSeed.items().setStackInSlot(0, new ItemStack(Items.HONEY_BOTTLE, 1));
        ItemStack alternateCrate = alternateSeed.packedStack();

        placeItem(helper, level, player, crateBlock, floor, packedCrate);
        BlockState placedState = level.getBlockState(pos);
        var placed = (BottleCrateBlockEntity) level.getBlockEntity(pos);
        placed.previewClientContents(alternateCrate, lookup);
        helper.assertTrue(
                placed.items().getStackInSlot(0).is(Items.GLASS_BOTTLE)
                        && placed.items().getStackInSlot(0).getCount() == 3,
                "previewClientContents does not mutate server bottle crate state");

        var clientLevel = new ClientPreviewTestLevel(level);
        var preview = new BottleCrateBlockEntity(pos, placedState);
        clientLevel.attach(pos, placedState, preview);
        crateBlock.setPlacedBy(clientLevel, pos, placedState, null, packedCrate);
        helper.assertTrue(
                preview.items().getStackInSlot(0).is(Items.GLASS_BOTTLE)
                        && preview.items().getStackInSlot(0).getCount() == 3
                        && clientLevel.blockUpdates() > 0,
                "BottleCrateBlock#setPlacedBy previews packed bottles on client");

        var snapshotReplica = new BottleCrateBlockEntity(pos, placedState);
        clientLevel.attach(pos, placedState, snapshotReplica);
        crateBlock.setPlacedBy(clientLevel, pos, placedState, null, alternateCrate);
        ClientPreviewTestLevel.applyUpdateTag(snapshotReplica, NbtCompat.getUpdateTag(placed, lookup), lookup);
        helper.assertTrue(
                snapshotReplica.items().getStackInSlot(0).is(Items.GLASS_BOTTLE)
                        && snapshotReplica.items().getStackInSlot(0).getCount() == 3,
                "chunk snapshot corrects mismatched bottle crate preview");

        var packetReplica = new BottleCrateBlockEntity(pos, placedState);
        clientLevel.attach(pos, placedState, packetReplica);
        crateBlock.setPlacedBy(clientLevel, pos, placedState, null, alternateCrate);
        ClientPreviewTestLevel.applyDataPacket(packetReplica, placed.getUpdatePacket(), lookup);
        helper.assertTrue(
                packetReplica.items().getStackInSlot(0).is(Items.GLASS_BOTTLE)
                        && packetReplica.items().getStackInSlot(0).getCount() == 3,
                "onDataPacket corrects mismatched bottle crate preview");

        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void sandwichPlacementSyncsUpdatePacket(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var lookup = level.registryAccess();
        var player = mockPlayer(helper);
        BlockPos floor = helper.absolutePos(new BlockPos(1, 0, 1));
        BlockPos pos = floor.above();
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());

        var sandwichBlock = GTSandwich.SANDWICH_BLOCK.get();
        var seed = new SandwichBlockEntity(pos, sandwichBlock.defaultBlockState());
        int defaultHeight = seed.sizePixels();
        seed.seedBase(new ItemStack(Mc.item(Mc.gregtechId("toast"))));
        int customHeight = seed.sizePixels();
        helper.assertTrue(customHeight < defaultHeight, "single-layer sandwich is shorter than default sample");
        ItemStack customSandwich = seed.sandwichItem(1);

        var tallerSeed = new SandwichBlockEntity(pos, sandwichBlock.defaultBlockState());
        ItemStack defaultLikeSandwich = tallerSeed.sandwichItem(1);

        placeItem(helper, level, player, sandwichBlock, floor, customSandwich);
        BlockState placedState = level.getBlockState(pos);
        var placed = (SandwichBlockEntity) level.getBlockEntity(pos);
        placed.previewClientContents(defaultLikeSandwich, lookup);
        helper.assertTrue(
                placed.sizePixels() == customHeight, "previewClientContents does not mutate server sandwich state");

        var clientLevel = new ClientPreviewTestLevel(level);
        var preview = new SandwichBlockEntity(pos, placedState);
        clientLevel.attach(pos, placedState, preview);
        sandwichBlock.setPlacedBy(clientLevel, pos, placedState, null, customSandwich);
        helper.assertTrue(
                preview.sizePixels() == customHeight && clientLevel.blockUpdates() > 0,
                "SandwichBlock#setPlacedBy previews custom layers on client");

        var snapshotReplica = new SandwichBlockEntity(pos, placedState);
        clientLevel.attach(pos, placedState, snapshotReplica);
        helper.assertTrue(snapshotReplica.sizePixels() == defaultHeight, "fresh replica starts at sample height");
        ClientPreviewTestLevel.applyUpdateTag(snapshotReplica, NbtCompat.getUpdateTag(placed, lookup), lookup);
        helper.assertTrue(
                snapshotReplica.sizePixels() == customHeight, "chunk snapshot corrects default sandwich sample");

        var packetReplica = new SandwichBlockEntity(pos, placedState);
        clientLevel.attach(pos, placedState, packetReplica);
        ClientPreviewTestLevel.applyDataPacket(packetReplica, placed.getUpdatePacket(), lookup);
        helper.assertTrue(
                packetReplica.sizePixels() == customHeight, "onDataPacket corrects default sandwich sample");

        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void massStoragePlacementSyncsUpdatePacket(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var lookup = level.registryAccess();
        var player = mockPlayer(helper);
        BlockPos floor = helper.absolutePos(new BlockPos(2, 0, 1));
        BlockPos pos = floor.above();
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());

        var massBlock = GTMassStorages.MASS_STORAGE.get();
        ItemStack tapedStorage = tapedMassStorage(massBlock, Items.IRON_INGOT, 42L, lookup);
        ItemStack alternateStorage = tapedMassStorage(massBlock, Items.GOLD_INGOT, 7L, lookup);

        placeItem(helper, level, player, massBlock, floor, tapedStorage);
        BlockState placedState = level.getBlockState(pos);
        var placed = (MassStorageBlockEntity) level.getBlockEntity(pos);
        placed.previewClientContents(alternateStorage, lookup);
        helper.assertTrue(
                placed.isPacked() && placed.stored() == 42L && placed.template().is(Items.IRON_INGOT),
                "previewClientContents does not mutate server mass storage state");

        var clientLevel = new ClientPreviewTestLevel(level);
        var preview = new MassStorageBlockEntity(pos, placedState);
        clientLevel.attach(pos, placedState, preview);
        massBlock.setPlacedBy(clientLevel, pos, placedState, null, tapedStorage);
        helper.assertTrue(
                preview.isPacked()
                        && preview.stored() == 42L
                        && preview.template().is(Items.IRON_INGOT)
                        && clientLevel.blockUpdates() > 0,
                "MassStorageBlock#setPlacedBy previews tape, template, and count on client");

        var snapshotReplica = new MassStorageBlockEntity(pos, placedState);
        clientLevel.attach(pos, placedState, snapshotReplica);
        massBlock.setPlacedBy(clientLevel, pos, placedState, null, alternateStorage);
        ClientPreviewTestLevel.applyUpdateTag(snapshotReplica, NbtCompat.getUpdateTag(placed, lookup), lookup);
        helper.assertTrue(
                snapshotReplica.isPacked()
                        && snapshotReplica.stored() == 42L
                        && snapshotReplica.template().is(Items.IRON_INGOT),
                "chunk snapshot corrects mismatched mass storage preview");

        var packetReplica = new MassStorageBlockEntity(pos, placedState);
        clientLevel.attach(pos, placedState, packetReplica);
        massBlock.setPlacedBy(clientLevel, pos, placedState, null, alternateStorage);
        ClientPreviewTestLevel.applyDataPacket(packetReplica, placed.getUpdatePacket(), lookup);
        helper.assertTrue(
                packetReplica.isPacked()
                        && packetReplica.stored() == 42L
                        && packetReplica.template().is(Items.IRON_INGOT),
                "onDataPacket corrects mismatched mass storage preview");

        // Missing gt.mode with gt.stored=0 and gt.template keeps mode 0 and template on both server and client.
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        ItemStack missingModeStorage = massStorageWithoutMode(massBlock, Items.IRON_INGOT, lookup);
        placeItem(helper, level, player, massBlock, floor, missingModeStorage);
        BlockState missingModeState = level.getBlockState(pos);
        var placedMissingMode = (MassStorageBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(
                placedMissingMode.mode() == 0
                        && placedMissingMode.stored() == 0L
                        && placedMissingMode.template().is(Items.IRON_INGOT),
                "server placement merges default gt.mode=0 and preserves template");

        var missingModePreview = new MassStorageBlockEntity(pos, missingModeState);
        clientLevel.attach(pos, missingModeState, missingModePreview);
        massBlock.setPlacedBy(clientLevel, pos, missingModeState, null, missingModeStorage);
        helper.assertTrue(
                missingModePreview.mode() == 0
                        && missingModePreview.stored() == 0L
                        && missingModePreview.template().is(Items.IRON_INGOT),
                "client preview merges default gt.mode=0 and preserves template like server");

        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void paintedTankPlacementSyncsUpdatePacket(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var lookup = level.registryAccess();
        var player = mockPlayer(helper);
        BlockPos floor = helper.absolutePos(new BlockPos(3, 0, 1));
        BlockPos pos = floor.above();
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());

        var tankBlock = BuiltInRegistries.BLOCK.stream()
                .filter(TankBlock.class::isInstance)
                .map(TankBlock.class::cast)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("no tank block is registered"));
        int paintColor = 0x33AA66;
        ItemStack paintedTank = paintedStack(tankBlock, GTBlockEntities.TANK.get(), paintColor);
        ItemStack alternateTank = paintedStack(tankBlock, GTBlockEntities.TANK.get(), 0xCC4422);

        placeItem(helper, level, player, tankBlock, floor, paintedTank);
        BlockState placedState = level.getBlockState(pos);
        var placed = (TankBlockEntity) level.getBlockEntity(pos);
        PaintTargets.previewClientPaint(level, pos, alternateTank);
        PaintTargets.previewClientPaint(placed, alternateTank);
        helper.assertTrue(
                placed instanceof Paintable paint && paint.isPainted() && paint.getPaint() == paintColor,
                "previewClientPaint does not mutate server tank paint state");

        var clientLevel = new ClientPreviewTestLevel(level);
        var preview = new TankBlockEntity(pos, placedState);
        clientLevel.attach(pos, placedState, preview);
        tankBlock.setPlacedBy(clientLevel, pos, placedState, null, paintedTank);
        helper.assertTrue(
                preview instanceof Paintable paint
                        && paint.isPainted()
                        && paint.getPaint() == paintColor
                        && clientLevel.blockUpdates() > 0
                        && clientLevel.blockEntityChanges() == 0
                        && clientLevel.comparatorUpdates() == 0,
                "TankBlock#setPlacedBy previews paint on client without dirtying chunk");

        var snapshotReplica = new TankBlockEntity(pos, placedState);
        clientLevel.attach(pos, placedState, snapshotReplica);
        tankBlock.setPlacedBy(clientLevel, pos, placedState, null, alternateTank);
        ClientPreviewTestLevel.applyUpdateTag(snapshotReplica, NbtCompat.getUpdateTag(placed, lookup), lookup);
        helper.assertTrue(
                snapshotReplica instanceof Paintable paint && paint.isPainted() && paint.getPaint() == paintColor,
                "chunk snapshot corrects mismatched tank paint preview");

        var packetReplica = new TankBlockEntity(pos, placedState);
        clientLevel.attach(pos, placedState, packetReplica);
        tankBlock.setPlacedBy(clientLevel, pos, placedState, null, alternateTank);
        ClientPreviewTestLevel.applyDataPacket(packetReplica, placed.getUpdatePacket(), lookup);
        helper.assertTrue(
                packetReplica instanceof Paintable paint && paint.isPainted() && paint.getPaint() == paintColor,
                "onDataPacket corrects mismatched tank paint preview");

        // Server unpaint clears a pre-colored client replica via onDataPacket.
        helper.assertTrue(((Paintable) placed).unpaint(), "server tank unpaints cleanly");
        ClientPreviewTestLevel.applyDataPacket(packetReplica, placed.getUpdatePacket(), lookup);
        helper.assertTrue(
                packetReplica instanceof Paintable paint && !paint.isPainted(),
                "onDataPacket clears pre-colored tank after server unpaint");

        // Missing gt.color defaults to 0xFFFFFF on both server and client preview.
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        ItemStack missingColorTank = paintedStackWithoutColor(tankBlock, GTBlockEntities.TANK.get());
        placeItem(helper, level, player, tankBlock, floor, missingColorTank);
        BlockState missingColorState = level.getBlockState(pos);
        var placedMissingColor = (TankBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(
                placedMissingColor instanceof Paintable paint && paint.isPainted() && paint.getPaint() == 0xFFFFFF,
                "server defaults painted tank without gt.color to white");

        var missingColorPreview = new TankBlockEntity(pos, missingColorState);
        clientLevel.attach(pos, missingColorState, missingColorPreview);
        tankBlock.setPlacedBy(clientLevel, pos, missingColorState, null, missingColorTank);
        helper.assertTrue(
                missingColorPreview instanceof Paintable paint
                        && paint.isPainted()
                        && paint.getPaint() == 0xFFFFFF
                        && clientLevel.blockEntityChanges() == 0,
                "client preview defaults painted tank without gt.color to white");

        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void paintedAnvilPlacementSyncsUpdatePacket(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var lookup = level.registryAccess();
        var player = mockPlayer(helper);
        BlockPos floor = helper.absolutePos(new BlockPos(4, 0, 1));
        BlockPos pos = floor.above();
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());

        var anvilBlock = BuiltInRegistries.BLOCK.stream()
                .filter(MaterialAnvilBlock.class::isInstance)
                .map(MaterialAnvilBlock.class::cast)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("no material anvil block is registered"));
        int paintColor = 0x2266DD;
        ItemStack paintedAnvil = paintedStack(anvilBlock, GTBlockEntities.MATERIAL_ANVIL.get(), paintColor);
        ItemStack alternateAnvil = paintedStack(anvilBlock, GTBlockEntities.MATERIAL_ANVIL.get(), 0xCC4422);

        placeItem(helper, level, player, anvilBlock, floor, paintedAnvil);
        BlockState placedState = level.getBlockState(pos);
        var placed = (MaterialAnvilBlockEntity) level.getBlockEntity(pos);
        PaintTargets.previewClientPaint(level, pos, alternateAnvil);
        helper.assertTrue(
                asPaintable(placed).isPainted() && asPaintable(placed).getPaint() == paintColor,
                "previewClientPaint does not mutate server anvil paint state");

        var clientLevel = new ClientPreviewTestLevel(level);
        var preview = new MaterialAnvilBlockEntity(pos, placedState);
        clientLevel.attach(pos, placedState, preview);
        anvilBlock.setPlacedBy(clientLevel, pos, placedState, null, paintedAnvil);
        helper.assertTrue(
                asPaintable(preview).isPainted()
                        && asPaintable(preview).getPaint() == paintColor
                        && clientLevel.blockUpdates() > 0
                        && clientLevel.blockEntityChanges() == 0,
                "MaterialAnvilBlock#setPlacedBy previews paint on client without dirtying chunk");

        var snapshotReplica = new MaterialAnvilBlockEntity(pos, placedState);
        clientLevel.attach(pos, placedState, snapshotReplica);
        anvilBlock.setPlacedBy(clientLevel, pos, placedState, null, alternateAnvil);
        ClientPreviewTestLevel.applyUpdateTag(snapshotReplica, NbtCompat.getUpdateTag(placed, lookup), lookup);
        helper.assertTrue(
                asPaintable(snapshotReplica).isPainted() && asPaintable(snapshotReplica).getPaint() == paintColor,
                "chunk snapshot corrects mismatched anvil paint preview");

        var packetReplica = new MaterialAnvilBlockEntity(pos, placedState);
        clientLevel.attach(pos, placedState, packetReplica);
        anvilBlock.setPlacedBy(clientLevel, pos, placedState, null, alternateAnvil);
        ClientPreviewTestLevel.applyDataPacket(packetReplica, placed.getUpdatePacket(), lookup);
        helper.assertTrue(
                asPaintable(packetReplica).isPainted() && asPaintable(packetReplica).getPaint() == paintColor,
                "onDataPacket corrects mismatched anvil paint preview");

        helper.assertTrue(asPaintable(placed).unpaint(), "server anvil unpaints cleanly");
        ClientPreviewTestLevel.applyDataPacket(packetReplica, placed.getUpdatePacket(), lookup);
        helper.assertTrue(
                !asPaintable(packetReplica).isPainted(),
                "onDataPacket clears pre-colored anvil after server unpaint");

        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        ItemStack missingColorAnvil = paintedStackWithoutColor(anvilBlock, GTBlockEntities.MATERIAL_ANVIL.get());
        placeItem(helper, level, player, anvilBlock, floor, missingColorAnvil);
        BlockState missingColorState = level.getBlockState(pos);
        var placedMissingColor = (MaterialAnvilBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(
                asPaintable(placedMissingColor).isPainted() && asPaintable(placedMissingColor).getPaint() == 0xFFFFFF,
                "server defaults painted anvil without gt.color to white");

        var missingColorPreview = new MaterialAnvilBlockEntity(pos, missingColorState);
        clientLevel.attach(pos, missingColorState, missingColorPreview);
        anvilBlock.setPlacedBy(clientLevel, pos, missingColorState, null, missingColorAnvil);
        helper.assertTrue(
                asPaintable(missingColorPreview).isPainted()
                        && asPaintable(missingColorPreview).getPaint() == 0xFFFFFF
                        && clientLevel.blockEntityChanges() == 0,
                "client preview defaults painted anvil without gt.color to white");

        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        helper.succeed();
    }

    private static ItemStack tapedMassStorage(
            Block massBlock, Item item, long stored, HolderLookup.Provider lookup) {
        var data = new CompoundTag();
        data.putInt("gt.mode", 8);
        data.putLong("gt.stored", stored);
        data.put("gt.template", NbtCompat.saveItem(new ItemStack(item), lookup));
        ItemStack stack = new ItemStack(massBlock);
        BlockEntityData.write(stack, data, GTBlockEntities.MASS_STORAGE.get());
        return stack;
    }

    private static ItemStack massStorageWithoutMode(Block massBlock, Item item, HolderLookup.Provider lookup) {
        var data = new CompoundTag();
        data.putLong("gt.stored", 0L);
        data.put("gt.template", NbtCompat.saveItem(new ItemStack(item), lookup));
        ItemStack stack = new ItemStack(massBlock);
        BlockEntityData.write(stack, data, GTBlockEntities.MASS_STORAGE.get());
        return stack;
    }

    private static ItemStack paintedStack(Block block, BlockEntityType<?> type, int color) {
        var paintTag = new CompoundTag();
        paintTag.putBoolean("gt.painted", true);
        paintTag.putInt("gt.color", color);
        ItemStack stack = new ItemStack(block);
        BlockEntityData.write(stack, paintTag, type);
        return stack;
    }

    private static ItemStack paintedStackWithoutColor(Block block, BlockEntityType<?> type) {
        var paintTag = new CompoundTag();
        paintTag.putBoolean("gt.painted", true);
        ItemStack stack = new ItemStack(block);
        BlockEntityData.write(stack, paintTag, type);
        return stack;
    }

    private static void placeItem(
            GameTestHelper helper, ServerLevel level, Player player, Block block, BlockPos floor, ItemStack stack) {
        var item = (BlockItem) block.asItem();
        ItemStack held = stack.copy();
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        var ctx = new BlockPlaceContext(
                level,
                player,
                InteractionHand.MAIN_HAND,
                held,
                new BlockHitResult(Vec3.atCenterOf(floor), Direction.UP, floor, false));
        helper.assertTrue(item.place(ctx).consumesAction(), "placing " + block + " succeeds through BlockItem#place");
    }

    private static Paintable asPaintable(BlockEntity entity) {
        return (Paintable) entity;
    }

    private static Player mockPlayer(GameTestHelper helper) {
//? if >=1.21.1 {
        /*return helper.makeMockPlayer(GameType.SURVIVAL);
*///?} else {
        return helper.makeMockPlayer();
//?}
    }
}
