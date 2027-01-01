package gregtech.gametest;

import gregtech.api.material.GTValues;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.platform.ModelValues;
import gregtech.bridge.stack.BlockEntityData;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.blockentity.inventory.BottleCrateBlockEntity;
import gregtech.content.blockentity.inventory.MassStorageBlockEntity;
import gregtech.content.blockentity.machine.CreativeFluidTankBlockEntity;
import gregtech.content.blockentity.misc.SandwichBlockEntity;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.Materials;
import gregtech.content.material.generated.StoneMaterials;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTMassStorages;
import gregtech.content.registry.GTSandwich;
import gregtech.content.registry.GTStorageContainers;
import gregtech.engine.inventory.MassStorageMaterialForms;
import gregtech.content.registry.GTTanks;
import gregtech.engine.fluid.CreativeFluidTankData;
import gregtech.engine.fluid.CreativeFluidTankTint;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidVisualPolicy;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.testcompat.TestGameCompat;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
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
    public static void creativeFluidTankPlacementCloneAndFluidChangeSync(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var lookup = level.registryAccess();
        var player = mockPlayer(helper);
        BlockPos floor = helper.absolutePos(new BlockPos(3, 0, 1));
        BlockPos pos = floor.above();
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());

        var tankBlock = GTTanks.CREATIVE_FLUID_TANK.get();
        FluidAmount fuel = GTFluids.amount("Fuel", CreativeFluidTankData.CANONICAL_AMOUNT);
        FluidAmount water = FluidAmount.of(Fluids.WATER, CreativeFluidTankData.CANONICAL_AMOUNT);
        FluidAmount lava = FluidAmount.of(Fluids.LAVA, CreativeFluidTankData.CANONICAL_AMOUNT);
        helper.assertTrue(!fuel.isEmpty(), "gt6ce:fuel must be registered");

        // Pre-colored texture fluid (Fuel) keeps its semantic yellow representative color rather than 0xFFFFFFFF gray.
        var fuelEntry = GTFluids.entryForFluid(fuel.fluid());
        helper.assertTrue(
                fuelEntry != null
                        && FluidVisualPolicy.rawTint(fuelEntry) == 0xFFFFFF00
                        && CreativeFluidTankTint.normalizeFluidTint(FluidVisualPolicy.rawTint(fuelEntry)) == 0xECEC2A,
                "Fuel must resolve to yellow representative tint rather than neutral gray");

        ItemStack fuelTankItem = CreativeFluidTankData.createStack(fuel, lookup);
        ItemStack waterTankItem = CreativeFluidTankData.createStack(water, lookup);

        // 1. Server placement preserves locked fluid, and client preview does not mutate server state.
        placeItem(helper, level, player, tankBlock, floor, fuelTankItem);
        BlockState placedState = level.getBlockState(pos);
        var placed = (CreativeFluidTankBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(
                placed != null && placed.lockedFluid().sameFluid(fuel),
                "server placement must preserve fuel on creative fluid tank");
        placed.previewClientFluid(waterTankItem, lookup);
        helper.assertTrue(
                placed.lockedFluid().sameFluid(fuel), "previewClientFluid must not mutate server creative tank state");

        // 2. Pick-block clone (onGetCloneItemStack) preserves the locked fluid payload cleanly.
        ItemStack cloned = TestGameCompat.cloneItemStack(placedState, level, pos, player);
        helper.assertTrue(
                CreativeFluidTankData.read(cloned, lookup).sameFluid(fuel),
                "onGetCloneItemStack must preserve locked fuel on cloned creative fluid tank");

        // 3. Client first-frame preview via setPlacedBy loads cloned fuel into lockedFluid + MODEL_FLUID without dirtying.
        var clientLevel = new ClientPreviewTestLevel(level);
        var preview = GTBlockEntities.CREATIVE_FLUID_TANK.get().create(pos, placedState);
        clientLevel.attach(pos, placedState, preview);
        tankBlock.setPlacedBy(clientLevel, pos, placedState, null, cloned);
        helper.assertTrue(
                preview.lockedFluid().sameFluid(fuel)
                        && fuel.sameFluid(ModelValues.get(preview, CreativeFluidTankBlockEntity.MODEL_FLUID))
                        && clientLevel.blockUpdates() > 0
                        && clientLevel.blockEntityChanges() == 0
                        && clientLevel.comparatorUpdates() == 0,
                "CreativeFluidTankBlock#setPlacedBy must preview cloned fluid and refresh ModelData on frame 0");

        // 4. Authoritative chunk snapshot (handleUpdateTag) corrects mismatched preview and updates MODEL_FLUID.
        var snapshotReplica = GTBlockEntities.CREATIVE_FLUID_TANK.get().create(pos, placedState);
        clientLevel.attach(pos, placedState, snapshotReplica);
        tankBlock.setPlacedBy(clientLevel, pos, placedState, null, waterTankItem);
        clientLevel.resetCounters();
        ClientPreviewTestLevel.applyUpdateTag(snapshotReplica, NbtCompat.getUpdateTag(placed, lookup), lookup);
        helper.assertTrue(
                snapshotReplica.lockedFluid().sameFluid(fuel)
                        && fuel.sameFluid(ModelValues.get(snapshotReplica, CreativeFluidTankBlockEntity.MODEL_FLUID))
                        && clientLevel.blockUpdates() > 0,
                "chunk snapshot must correct mismatched preview and trigger client redraw");

        // 5. Server fluid change (Fuel -> Lava -> Empty) syncs via onDataPacket and refreshes MODEL_FLUID each time.
        var packetReplica = GTBlockEntities.CREATIVE_FLUID_TANK.get().create(pos, placedState);
        clientLevel.attach(pos, placedState, packetReplica);
        tankBlock.setPlacedBy(clientLevel, pos, placedState, null, cloned);
        clientLevel.resetCounters();

        placed.setLockedFluid(lava);
        ClientPreviewTestLevel.applyDataPacket(packetReplica, placed.getUpdatePacket(), lookup);
        helper.assertTrue(
                packetReplica.lockedFluid().sameFluid(lava)
                        && lava.sameFluid(ModelValues.get(packetReplica, CreativeFluidTankBlockEntity.MODEL_FLUID))
                        && clientLevel.blockUpdates() > 0,
                "onDataPacket after fluid change to lava must update client fluid, ModelData, and redraw");

        clientLevel.resetCounters();
        placed.setLockedFluid(FluidAmount.EMPTY);
        ClientPreviewTestLevel.applyDataPacket(packetReplica, placed.getUpdatePacket(), lookup);
        FluidAmount clearedModelFluid = ModelValues.get(packetReplica, CreativeFluidTankBlockEntity.MODEL_FLUID);
        helper.assertTrue(
                packetReplica.lockedFluid().isEmpty()
                        && clearedModelFluid != null
                        && clearedModelFluid.isEmpty()
                        && clientLevel.blockUpdates() > 0,
                "onDataPacket after clearing fluid must reset client fluid and ModelData to empty and redraw");

        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void massStorageAcceptsVanillaPrismarineInTheMatchingFamily(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        for (var prefix : List.of(MaterialPrefix.gem, MaterialPrefix.dust)) {
            var template = new ItemStack(prefix == MaterialPrefix.gem ? Items.PRISMARINE_CRYSTALS : Items.PRISMARINE_SHARD);
            var other = prefix == MaterialPrefix.gem ? Items.PRISMARINE_SHARD : Items.PRISMARINE_CRYSTALS;
            level.setBlockAndUpdate(pos, GTMassStorages.MASS_STORAGE.get().defaultBlockState());
            var store = (MassStorageBlockEntity) level.getBlockEntity(pos);
            helper.assertTrue(store.insert(template.copy()) == 1 && store.insert(new ItemStack(other)) == 0 && store.insert(template.copy()) == 1
                            && store.stored() == 2 && store.template().is(template.getItem()),
                    "storage keeps prismarine dust and gem separate: " + template);
            level.removeBlock(pos, false);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void massStorageGlassPaneUsesStoredPlateFamily(GameTestHelper helper) {
        var block = GTBlocks.getStack(BlockMaterialPrefix.blockPlateGem, Materials.Glass);
        var pane = new ItemStack(Items.GLASS_PANE);
        helper.assertTrue(MassStorageMaterialForms.templateUnits(block) == 9 * GTValues.U
                        && MassStorageMaterialForms.compatibleUnits(block, pane) == GTValues.U
                        && MassStorageMaterialForms.reserves(block, pane),
                "a stored block of glass gem plates accepts panes as gem plates");
        helper.assertTrue(MassStorageMaterialForms.compatibleUnits(pane, block) == 0,
                "a pane template keeps its primary family and cannot bridge plate kinds");
        var drops = MassStorageMaterialForms.partialDrops(block, 2 * GTValues.U);
        helper.assertTrue(count(drops, pane) == 2, "a partial glass gem plate block must return its panes");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void massStorageHarvestReturnsMixedFractionsAfterReload(GameTestHelper helper) {
        var ingot = GTItems.getStack(MaterialPrefix.ingot, Materials.Steel);
        for (int chunks = 0; chunks < 4; chunks++) {
            for (int nuggets = 0; chunks * GTValues.U4 + nuggets * GTValues.U9 < GTValues.U; nuggets++) {
                if (chunks + nuggets > 0) checkHarvest(helper, ingot, chunks, nuggets);
            }
        }
        // 37/36 U: taking a whole ingot first would leave an unrepresentable 1/36 U.
        checkHarvest(helper, GTBlocks.getStack(BlockMaterialPrefix.blockIngot, Materials.Steel), 1, 7);
        helper.succeed();
    }

    private static void checkHarvest(GameTestHelper helper, ItemStack template, int chunks, int nuggets) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var block = GTMassStorages.MASS_STORAGE.get();
        var chunk = GTItems.getStack(MaterialPrefix.chunkGt, Materials.Steel);
        var nugget = GTItems.getStack(MaterialPrefix.nugget, Materials.Steel);
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var store = (MassStorageBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(store.insert(template) == 1
                        && store.insert(chunk.copyWithCount(chunks)) == chunks
                        && store.insert(nugget.copyWithCount(nuggets)) == nuggets,
                "storage accepts registered steel forms");
        var saved = NbtCompat.saveWithoutMetadata(store, level.registryAccess());
        level.removeBlock(pos, false);
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var restored = (MassStorageBlockEntity) level.getBlockEntity(pos);
        NbtCompat.loadBlockEntity(restored, saved, level.registryAccess());
        for (boolean packed : List.of(false, true)) {
            if (packed) restored.onTape(level, pos, Direction.UP, null, ItemStack.EMPTY, 100, 1, false, 0, 0, 0);
            var drops = Block.getDrops(restored.getBlockState(), level, pos, restored);
            var shell = drops.stream().filter(s -> s.is(block.asItem())).findFirst().orElseThrow();
            var data = BlockEntityData.readOrEmpty(shell);
            helper.assertTrue(data.getLong("gt.stored") == (packed ? 1 : 0)
                            && !data.contains("gt.partial_units")
                            && count(drops, template) == (packed ? 0 : 1)
                            && count(drops, chunk) == chunks && count(drops, nugget) == nuggets,
                    "harvest of " + template + ", " + chunks + " chunks, " + nuggets + " nuggets, packed=" + packed
                            + " returned " + drops);
        }
        level.removeBlock(pos, false);
    }

    private static int count(List<ItemStack> drops, ItemStack form) {
        return drops.stream().filter(s -> s.is(form.getItem())).mapToInt(ItemStack::getCount).sum();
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

    private static Player mockPlayer(GameTestHelper helper) {
        return TestGameCompat.mockPlayer(helper);
    }
}
