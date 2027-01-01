package gregtech.gametest;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.block.machine.MoldBlock;
import gregtech.content.block.machine.MoldItemData;
import gregtech.content.blockentity.machine.CrucibleFaucetBlockEntity;
import gregtech.content.blockentity.machine.MoldBasinBlockEntity;
import gregtech.content.blockentity.machine.MoldBlockEntity;
import gregtech.content.blockentity.machine.SmeltingCrucibleBlockEntity;
import gregtech.content.data.GregTechTags;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.Materials;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.content.recipe.ClayMoldCatalog;
import gregtech.content.registry.GTItems;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.machine.crucible.CrucibleMaterialStack;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.testcompat.TestGameCompat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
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

    private static final int BOLT_SHAPE = (1 << 0) | (1 << 5);
    private static final int CHUNK_SHAPE = (1 << 0) | (1 << 1) | (1 << 5) | (1 << 6);

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void moltenMaterialCannotBeTransferredTwiceDuringAPour(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, block("smelting_crucible_ceramic").defaultBlockState());
        var crucible = (SmeltingCrucibleBlockEntity) level.getBlockEntity(pos);
        var tin = GTMaterialRegistry.get("Tin");
        setCrucibleTemperature(crucible, level, 700);
        helper.assertTrue(crucible.addMaterialStacks(List.of(CrucibleMaterialStack.of(tin, GTValues.U)), 700),
                "Cannot prepare a molten charge");
        var state = block("mold_ceramic").defaultBlockState();
        level.setBlockAndUpdate(pos.south(), state);
        var second = (MoldBlockEntity) level.getBlockEntity(pos.south());
        var first = MachineDefinition.finish(new MoldBlockEntity(pos.east(), state) {
            @Override
            public long fillMold(GTMaterial material, long amount, long temperature, int side) {
                helper.assertTrue(!crucible.fillMoldAtSide(second, Direction.SOUTH.ordinal(), Direction.NORTH.ordinal()),
                        "A second mold took the pending charge");
                helper.assertTrue(crucible.drainMoltenMaterial(material, 144, true) == 0,
                        "A pipe took the pending charge");
                return super.fillMold(material, amount, temperature, side);
            }
        });
        level.setBlockAndUpdate(pos.east(), state);
        level.setBlockEntity(first);
        helper.assertTrue(first.setDungeonShape(BOLT_SHAPE) && second.setDungeonShape(BOLT_SHAPE), "No bolt shapes");
        helper.assertTrue(crucible.fillMoldAtSide(first, Direction.EAST.ordinal(), Direction.WEST.ordinal())
                        && first.getMoldContentAmount() > 0 && second.getMoldContentAmount() == 0
                        && crucible.getCrucibleContentAmount() + first.getMoldContentAmount() == GTValues.U,
                "The crucible must settle only the first mold's receipt");
        helper.assertTrue(crucible.fillMoldAtSide(second, Direction.SOUTH.ordinal(), Direction.NORTH.ordinal()),
                "The next pour remained locked");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void aRetiredFaucetCannotPourOrMeltItsReplacement(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 2, 1));
        var source = pos.north();
        var faucetBlock = block("crucible_faucet_bronze");
        level.setBlockAndUpdate(pos, faucetBlock.defaultBlockState());
        level.setBlockAndUpdate(source, block("smelting_crucible_ceramic").defaultBlockState());
        level.setBlockAndUpdate(pos.below(), block("mold_ceramic").defaultBlockState());
        var faucet = (CrucibleFaucetBlockEntity) level.getBlockEntity(pos);
        var crucible = (SmeltingCrucibleBlockEntity) level.getBlockEntity(source);
        var mold = (MoldBlockEntity) level.getBlockEntity(pos.below());
        helper.assertTrue(mold.setDungeonShape(BOLT_SHAPE), "Mold shape missing");
        var tin = GTMaterialRegistry.get("Tin");
        var bronze = GTMaterialRegistry.get("Bronze");
        long hot = Math.max(2000L, faucet.getMoldMaxTemperature() + 1);
        setCrucibleTemperature(crucible, level, hot);
        helper.assertTrue(crucible.addMaterialStacks(
                        List.of(CrucibleMaterialStack.of(tin, GTValues.U), CrucibleMaterialStack.of(bronze, GTValues.U)), hot),
                "Could not load two molten portions");

        int top = Direction.UP.ordinal();
        mold.onChunkUnloaded();
        helper.assertTrue(mold.fillMold(bronze, GTValues.U, 1500, top) == 0, "Suspended mold consumed material");
        mold.onLoad();
        helper.assertTrue(mold.fillMold(bronze, GTValues.U, 1500, top, false) > 0, "Resumed mold should accept bronze");
        crucible.onChunkUnloaded();
        helper.assertTrue(!crucible.fillMoldAtSide(mold, Direction.DOWN.ordinal(), top)
                        && crucible.drainMoltenMaterial(tin, 144, true) == 0,
                "Suspended crucible transferred material");
        crucible.onLoad();

        int side = faucet.getFacing().ordinal();
        faucet.onChunkUnloaded();
        helper.assertTrue(!faucet.pullFromCrucible() && faucet.fillMold(tin, GTValues.U, hot, side) == 0
                        && level.getBlockEntity(pos) == faucet, "A suspended faucet melted");
        faucet.onLoad();
        helper.assertTrue(!faucet.pullFromCrucible() && level.getBlockState(pos).is(Blocks.LAVA)
                        && crucible.getCrucibleContentAmount() == 2L * GTValues.U,
                "The first portion must melt the faucet without transferring material");

        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        helper.assertTrue(faucet.fillMold(tin, GTValues.U, 700, side) == 0 && mold.getMoldContentAmount() == 0,
                "A retired faucet still forwarded material to a mold");
        faucet.fillMold(tin, GTValues.U, hot, side);
        helper.assertTrue(level.getBlockState(pos).is(Blocks.STONE), "A retired faucet melted its replacement");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void waterRejectedByMoldBasinAndAutomationWhileCastablesPass(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos cruciblePos = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos moldPos = cruciblePos.east();
        BlockPos basinPos = helper.absolutePos(new BlockPos(3, 1, 1));

        Block crucibleBlock = block("smelting_crucible_ceramic");
        Block moldBlock = block("mold_ceramic");
        Block basinBlock = block("mold_basin_ceramic");
        level.setBlockAndUpdate(cruciblePos, crucibleBlock.defaultBlockState());
        level.setBlockAndUpdate(moldPos, moldBlock.defaultBlockState());
        level.setBlockAndUpdate(basinPos, basinBlock.defaultBlockState());

        var crucible = (SmeltingCrucibleBlockEntity) level.getBlockEntity(cruciblePos);
        var mold = (MoldBlockEntity) level.getBlockEntity(moldPos);
        var basin = (MoldBasinBlockEntity) level.getBlockEntity(basinPos);
        helper.assertTrue(crucible != null && mold != null && basin != null, "smeltery fixtures missing");
        helper.assertTrue(mold.setDungeonShape(CHUNK_SHAPE), "carving chunk shape on mold failed");

        var cheese = GTMaterialRegistry.get("Cheese");
        var ice = GTMaterialRegistry.get("Ice");
        helper.assertTrue(cheese.isValid() && ice.isValid(), "Cheese and Ice materials must be registered");

        // Crucible at 350K holds both rainwater (mp 273K) and molten Cheese (mp 320K):
        // Water is rejected without stalling Cheese casting into the mold.
        setCrucibleTemperature(crucible, level, 350L);
        helper.assertTrue(
                crucible.addMaterialStacks(
                        List.of(
                                CrucibleMaterialStack.of(Materials.Water, 10L * GTValues.U),
                                CrucibleMaterialStack.of(cheese, 2L * GTValues.U)),
                        350L),
                "adding Water and Cheese to crucible failed");
        helper.assertTrue(
                crucible.fillMoldAtSide(mold, Direction.EAST.ordinal(), Direction.WEST.ordinal()),
                "crucible should skip Water and pour Cheese into mold");
        helper.assertTrue(
                mold.getMoldContentMaterial() == cheese
                        && mold.getMoldContentAmount() == MaterialPrefix.chunkGt.getMaterialWeight(),
                "mold must contain one chunk charge of Cheese, not Water");
        long waterRemaining = crucible.getContentView().stream()
                .filter(stack -> stack.material.resolve() == Materials.Water.resolve())
                .mapToLong(stack -> stack.amount)
                .sum();
        helper.assertTrue(waterRemaining == 10L * GTValues.U, "crucible Water must remain unconsumed");

        // Water-only crucible is rejected by the basin as well; direct Ice/Snow pours are rejected too.
        level.setBlockAndUpdate(cruciblePos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(cruciblePos, crucibleBlock.defaultBlockState());
        crucible = (SmeltingCrucibleBlockEntity) level.getBlockEntity(cruciblePos);
        setCrucibleTemperature(crucible, level, 350L);
        crucible.addMaterialStacks(List.of(CrucibleMaterialStack.of(Materials.Water, 10L * GTValues.U)), 350L);
        helper.assertFalse(
                crucible.fillMoldAtSide(basin, Direction.DOWN.ordinal(), Direction.UP.ordinal()),
                "basin must reject Water from crucible");
        helper.assertTrue(basin.getMoldContentMaterial() == null, "basin must remain empty after Water rejection");

        // Reset mold to empty bolt mold and verify MoldAutomation fluid eligibility.
        level.setBlockAndUpdate(moldPos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(moldPos, moldBlock.defaultBlockState());
        mold = (MoldBlockEntity) level.getBlockEntity(moldPos);
        mold.setDungeonShape(BOLT_SHAPE);
        helper.assertTrue(
                mold.fillMold(ice, GTValues.U, 350L, Direction.UP.ordinal()) == 0,
                "mold must reject direct Ice casting");

        var waterFluid = FluidAmount.of(Fluids.WATER, 1000);
        var lavaFluid = FluidAmount.of(Fluids.LAVA, 1000);
        var moldAuto = BlockCapabilities.fluidHandler(mold, Direction.UP);
        var basinAuto = BlockCapabilities.fluidHandler(basin, Direction.UP);
        helper.assertFalse(moldAuto.isFluidValid(0, waterFluid), "mold automation must reject water as invalid fluid");
        helper.assertTrue(
                moldAuto.fill(waterFluid, GTFluidHandler.FluidAction.EXECUTE) == 0,
                "mold automation must refuse filling water");
        helper.assertFalse(
                basinAuto.isFluidValid(0, waterFluid), "basin automation must reject water as invalid fluid");
        helper.assertTrue(
                basinAuto.fill(waterFluid, GTFluidHandler.FluidAction.EXECUTE) == 0,
                "basin automation must refuse filling water");
        helper.assertTrue(moldAuto.isFluidValid(0, lavaFluid), "mold automation must accept lava");
        helper.assertTrue(basinAuto.isFluidValid(0, lavaFluid), "basin automation must accept lava");

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void breakingLiquidMoldOrBasinDropsNoItemsWhileSolidifiedDropsOutput(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos moldPos = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos basinPos = helper.absolutePos(new BlockPos(3, 1, 1));
        Block moldBlock = block("mold_ceramic");
        Block basinBlock = block("mold_basin_ceramic");
        var bronze = GTMaterialRegistry.get("Bronze");
        var mercury = GTMaterialRegistry.get("Mercury");
        helper.assertTrue(bronze.isValid() && mercury.isValid(), "Bronze and Mercury materials missing");

        // 1. Hot molten Bronze in mold -> dropContent discards liquid, drops nothing.
        clearItemsNear(level, moldPos);
        level.setBlockAndUpdate(moldPos, moldBlock.defaultBlockState());
        var mold = (MoldBlockEntity) level.getBlockEntity(moldPos);
        mold.setDungeonShape(BOLT_SHAPE);
        helper.assertTrue(
                mold.fillMold(bronze, GTValues.U, 1500L, Direction.UP.ordinal())
                        == MaterialPrefix.bolt.getMaterialWeight(),
                "mold should accept molten Bronze");
        mold.dropContents();
        helper.assertTrue(itemsNear(level, moldPos).isEmpty(), "liquid molten Bronze mold must drop nothing on break");

        // 2. Room-temperature liquid Mercury (295K > mp 234K) in mold -> drops nothing.
        helper.assertTrue(
                mold.fillMold(mercury, GTValues.U, 295L, Direction.UP.ordinal())
                        == MaterialPrefix.bolt.getMaterialWeight(),
                "mold should accept room-temperature liquid Mercury");
        MoldBlockEntity.serverTick(level, moldPos, level.getBlockState(moldPos), mold);
        helper.assertFalse(mold.isContentSolidified(), "295K Mercury must remain liquid");
        mold.dropContents();
        helper.assertTrue(itemsNear(level, moldPos).isEmpty(), "liquid Mercury mold must drop nothing on break");

        // 3. Solidified Bronze in mold -> drops bronze bolt.
        helper.assertTrue(
                mold.fillMold(bronze, GTValues.U, 1500L, Direction.UP.ordinal())
                        == MaterialPrefix.bolt.getMaterialWeight(),
                "mold should accept Bronze for solidification test");
        mold.doInject(GregTechTags.Energy.CU, Direction.DOWN, mold.getTemperature() - 300L, 1, true);
        MoldBlockEntity.serverTick(level, moldPos, level.getBlockState(moldPos), mold);
        helper.assertTrue(mold.isContentSolidified(), "cooled Bronze must solidify in mold");
        mold.dropContents();
        var expectedBolt = GTItems.getStack(MaterialPrefix.bolt, bronze);
        List<ItemEntity> moldDrops = itemsNear(level, moldPos);
        helper.assertTrue(
                moldDrops.size() == 1
                        && moldDrops.get(0).getItem().is(expectedBolt.getItem())
                        && moldDrops.get(0).getItem().getCount() == 1,
                "solidified Bronze mold must drop one bronze bolt");
        clearItemsNear(level, moldPos);

        // 4. Liquid Bronze (1500K) and liquid Mercury (295K) in basin -> drop nothing.
        clearItemsNear(level, basinPos);
        level.setBlockAndUpdate(basinPos, basinBlock.defaultBlockState());
        var basin = (MoldBasinBlockEntity) level.getBlockEntity(basinPos);
        helper.assertTrue(
                basin.fillMold(bronze, 9L * GTValues.U, 1500L, Direction.UP.ordinal()) == 9L * GTValues.U,
                "basin should accept 9U molten Bronze");
        basin.dropContents();
        helper.assertTrue(itemsNear(level, basinPos).isEmpty(), "liquid Bronze basin must drop nothing on break");

        helper.assertTrue(
                basin.fillMold(mercury, 9L * GTValues.U, 295L, Direction.UP.ordinal()) == 9L * GTValues.U,
                "basin should accept 9U liquid Mercury");
        basin.dropContents();
        helper.assertTrue(itemsNear(level, basinPos).isEmpty(), "liquid Mercury basin must drop nothing on break");

        // 5. Solidified Bronze in basin -> drops solid bronze block.
        helper.assertTrue(
                basin.fillMold(bronze, 9L * GTValues.U, 1500L, Direction.UP.ordinal()) == 9L * GTValues.U,
                "basin should accept Bronze for solidification test");
        setTemperatureViaNbt(basin, level, 300L);
        MoldBasinBlockEntity.serverTick(level, basinPos, level.getBlockState(basinPos), basin);
        helper.assertFalse(basin.getSolidOutput().isEmpty(), "cooled Bronze basin must solidify into block");
        basin.dropContents();
        List<ItemEntity> basinDrops = itemsNear(level, basinPos);
        helper.assertTrue(
                basinDrops.size() == 1 && !basinDrops.get(0).getItem().isEmpty(),
                "solidified Bronze basin must drop its solid block");
        clearItemsNear(level, basinPos);

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void boilingContentVaporizesWithoutMeltdownInMoldAndBasin(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos moldPos = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos basinPos = helper.absolutePos(new BlockPos(3, 1, 1));
        Block moldBlock = block("mold_ceramic");
        Block basinBlock = block("mold_basin_ceramic");
        var mercury = GTMaterialRegistry.get("Mercury");

        // 1. Ceramic mold (max 2500K) holding 700K Mercury (bp 629K) vaporizes without melting the mold.
        level.setBlockAndUpdate(moldPos, moldBlock.defaultBlockState());
        var mold = (MoldBlockEntity) level.getBlockEntity(moldPos);
        mold.setDungeonShape(BOLT_SHAPE);
        helper.assertTrue(
                mold.fillMold(mercury, GTValues.U, 700L, Direction.UP.ordinal())
                        == MaterialPrefix.bolt.getMaterialWeight(),
                "mold should accept 700K Mercury");
        MoldBlockEntity.serverTick(level, moldPos, level.getBlockState(moldPos), mold);
        helper.assertTrue(
                level.getBlockState(moldPos).is(moldBlock)
                        && mold.getMoldContentMaterial() == null
                        && mold.getMoldContentAmount() == 0,
                "boiling Mercury in ceramic mold must vaporize and clear content without meltdown");

        // 2. Legacy saved mold carrying 380K Water (bp 373K) vaporizes on first tick.
        var lookup = level.registryAccess();
        CompoundTag legacyWater = NbtCompat.saveWithoutMetadata(mold, lookup);
        legacyWater.putString("gt.content.material", "Water");
        legacyWater.putLong("gt.content.amount", MaterialPrefix.bolt.getMaterialWeight());
        legacyWater.putLong("gt.temperature", 380L);
        NbtCompat.loadBlockEntity(mold, legacyWater, lookup);
        helper.assertTrue(mold.getMoldContentMaterial() == Materials.Water, "legacy Water tag did not load");
        MoldBlockEntity.serverTick(level, moldPos, level.getBlockState(moldPos), mold);
        helper.assertTrue(
                level.getBlockState(moldPos).is(moldBlock)
                        && mold.getMoldContentMaterial() == null
                        && mold.getMoldContentAmount() == 0,
                "legacy 380K Water in mold must vaporize cleanly");

        // 3. Ceramic basin holding 700K Mercury vaporizes without melting the basin.
        level.setBlockAndUpdate(basinPos, basinBlock.defaultBlockState());
        var basin = (MoldBasinBlockEntity) level.getBlockEntity(basinPos);
        helper.assertTrue(
                basin.fillMold(mercury, 9L * GTValues.U, 700L, Direction.UP.ordinal()) == 9L * GTValues.U,
                "basin should accept 700K Mercury");
        MoldBasinBlockEntity.serverTick(level, basinPos, level.getBlockState(basinPos), basin);
        helper.assertTrue(
                level.getBlockState(basinPos).is(basinBlock)
                        && basin.getMoldContentMaterial() == null
                        && basin.getMoldContentAmount() == 0,
                "boiling Mercury in ceramic basin must vaporize and clear content without meltdown");

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void fluidUnitsJadeHidesEmptyTankBarForMoldAndBasin(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos moldPos = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos basinPos = helper.absolutePos(new BlockPos(3, 1, 1));
        level.setBlockAndUpdate(moldPos, block("mold_ceramic").defaultBlockState());
        level.setBlockAndUpdate(basinPos, block("mold_basin_ceramic").defaultBlockState());

        var mold = (MoldBlockEntity) level.getBlockEntity(moldPos);
        var basin = (MoldBasinBlockEntity) level.getBlockEntity(basinPos);
        helper.assertTrue(mold != null && basin != null, "mold/basin fixture missing");
        mold.setDungeonShape(BOLT_SHAPE);

        List<?> moldGroups = fluidUnitsJadeGroups(mold);
        List<?> basinGroups = fluidUnitsJadeGroups(basin);
        helper.assertTrue(moldGroups != null && moldGroups.isEmpty(), "mold must not expose an empty Jade fluid bar");
        helper.assertTrue(
                basinGroups != null && basinGroups.isEmpty(), "basin must not expose an empty Jade fluid bar");

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void hotCastingsCanBeMeasuredBeforePickup(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var hand = InteractionHand.MAIN_HAND;
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).relative(Direction.UP, 0.5), Direction.UP, pos, false);
        var bronze = GTMaterialRegistry.get("Bronze");
        for (boolean basin : new boolean[] {false, true}) {
            for (boolean pincers : new boolean[] {false, true}) {
                var readings = new ArrayList<Long>();
                var player = TestGameCompat.serverPlayer(level, "casting", GameType.SURVIVAL, packet -> {
                    if (packet instanceof ClientboundSystemChatPacket chat
                            && chat.content().getContents() instanceof TranslatableContents text
                            && text.getKey().equals("jade.gt6ce.crucible.temperature"))
                        readings.add(((Number) text.getArgs()[0]).longValue());
                });
                try {
                    // Let the survival player's initial damage immunity expire.
                    for (int tick = 0; tick < 65; tick++) player.tick();
                    level.setBlockAndUpdate(pos, block(basin ? "mold_basin_ceramic" : "mold_ceramic").defaultBlockState());
                    var state = level.getBlockState(pos);
                    if (basin) {
                        var vessel = (MoldBasinBlockEntity) level.getBlockEntity(pos);
                        vessel.fillMold(bronze, 9L * GTValues.U, 1500, Direction.UP.ordinal());
                        for (int tick = 0; tick < 120; tick++) MoldBasinBlockEntity.serverTick(level, pos, state, vessel);
                        helper.assertTrue(!vessel.getSolidOutput().isEmpty() && vessel.automaticOutput().isEmpty(),
                                "hot basin holds a solid block that automation cannot take");
                    } else {
                        var mold = (MoldBlockEntity) level.getBlockEntity(pos);
                        mold.setDungeonShape(BOLT_SHAPE);
                        mold.fillMold(bronze, GTValues.U, 1500, Direction.UP.ordinal());
                        for (int tick = 0; tick < 120; tick++) MoldBlockEntity.serverTick(level, pos, state, mold);
                        helper.assertTrue(mold.isContentSolidified() && mold.automaticOutput().isEmpty(),
                                "hot mold holds a casting that automation cannot take");
                    }
                    var product = Mc.item(Mc.gregtechId(basin ? "block_solid_bronze" : "bolt_bronze"));
                    player.setItemInHand(hand, new ItemStack(Mc.item(Mc.gregtechId("quicksilver_thermometer"))));
                    for (boolean sneak : new boolean[] {false, true}) {
                        player.setShiftKeyDown(sneak);
                        player.gameMode.useItemOn(player, level, player.getMainHandItem(), hand, hit);
                    }
                    helper.assertTrue(readings.equals(List.of(900L, 900L)) && player.getHealth() == 20
                                    && player.getInventory().countItem(product) == 0,
                            "both thermometer clicks report the temperature without pickup or burns: " + readings);
                    player.setShiftKeyDown(false);
                    player.setItemInHand(hand, pincers ? GTToolHelper.displayTool(GTToolType.PINCERS) : ItemStack.EMPTY);
                    player.gameMode.useItemOn(player, level, player.getMainHandItem(), hand, hit);
                    helper.assertTrue(player.getInventory().countItem(product) == 1
                                    && player.getHealth() == (pincers ? 20 : 15),
                            "pickup gives one casting and burns only bare hands");
                } finally {
                    player.discard();
                    level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void retiredMaterialNbtClearsMoldAndBasinWithoutJammingRefill(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var lookup = level.registryAccess();
        BlockPos moldPos = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos basinPos = helper.absolutePos(new BlockPos(3, 1, 1));
        BlockPos basinWithSolidPos = helper.absolutePos(new BlockPos(5, 1, 1));
        level.setBlockAndUpdate(moldPos, block("mold_bronze").defaultBlockState());
        level.setBlockAndUpdate(basinPos, block("mold_basin_bronze").defaultBlockState());
        level.setBlockAndUpdate(basinWithSolidPos, block("mold_basin_bronze").defaultBlockState());

        var mold = (MoldBlockEntity) level.getBlockEntity(moldPos);
        helper.assertTrue(mold != null, "mold block entity exists");
        int boltShape = MoldBlockEntity.randomDungeonShape(level.random);
        helper.assertTrue(mold.setDungeonShape(boltShape), "carved mold shape is valid");
        helper.assertTrue(
                mold.fillMold(Materials.Bronze, mold.getMoldRequiredMaterialUnits(), 1500, Direction.UP.ordinal()) > 0,
                "mold fills with Bronze to produce real serialized content NBT");
        CompoundTag moldTag = NbtCompat.saveWithoutMetadata(mold, lookup);
        helper.assertTrue("Bronze".equals(moldTag.getString("gt.content.material"))
                        && moldTag.getLong("gt.content.amount") > 0,
                "mold serializes content under gt.content.material and gt.content.amount");
        moldTag.putByte("gt.mold.auto_pull", (byte) 4);
        moldTag.putBoolean("gt.mold.use_redstone", true);
        moldTag.putString("gt.content.material", "Alumite");
        moldTag.putBoolean("gt.content.solidified", true);
        NbtCompat.loadBlockEntity(mold, moldTag, lookup);

        helper.assertTrue(mold.getMoldShape() == boltShape, "mold keeps carved shape after clearing invalid material");
        helper.assertTrue(mold.getAutoPullDirections() == 4 && mold.isUseRedstone(),
                "mold keeps settings after clearing invalid material");
        helper.assertTrue(mold.getMoldContentMaterial() == null && mold.getMoldContentAmount() == 0
                        && !mold.isContentSolidified(),
                "mold clears retired material, amount, and solidified state on load");
        long moldAccepted = mold.fillMold(Materials.Bronze, mold.getMoldRequiredMaterialUnits(), 1500, Direction.UP.ordinal());
        helper.assertTrue(moldAccepted > 0 && mold.getMoldContentMaterial() == Materials.Bronze,
                "mold accepts new molten Bronze in place after invalid material cleanup");

        var basin = (MoldBasinBlockEntity) level.getBlockEntity(basinPos);
        helper.assertTrue(basin != null, "basin block entity exists");
        helper.assertTrue(
                basin.fillMold(Materials.Bronze, 9L * GTValues.U, 1500, Direction.UP.ordinal()) == 9L * GTValues.U,
                "basin fills with Bronze to produce real serialized content NBT");
        CompoundTag basinTag = NbtCompat.saveWithoutMetadata(basin, lookup);
        helper.assertTrue("Bronze".equals(basinTag.getString("gt.content.material"))
                        && basinTag.getLong("gt.content.amount") == 9L * GTValues.U,
                "basin serializes content under gt.content.material and gt.content.amount");
        basinTag.putByte("gt.basin.auto_pull", (byte) 2);
        basinTag.putString("gt.content.material", "Alumite");
        NbtCompat.loadBlockEntity(basin, basinTag, lookup);

        helper.assertTrue(basin.getAutoPullDirections() == 2, "basin keeps settings after clearing invalid material");
        helper.assertTrue(basin.getMoldContentMaterial() == null && basin.getMoldContentAmount() == 0,
                "basin clears retired material and amount on load");
        long basinAccepted = basin.fillMold(Materials.Bronze, 9L * GTValues.U, 1500, Direction.UP.ordinal());
        helper.assertTrue(basinAccepted == 9L * GTValues.U && basin.getMoldContentMaterial() == Materials.Bronze,
                "basin accepts new molten Bronze in place after invalid material cleanup");

        var solidBasin = (MoldBasinBlockEntity) level.getBlockEntity(basinWithSolidPos);
        helper.assertTrue(solidBasin != null, "second basin block entity exists");
        ItemStack validBlock = new ItemStack(Mc.item(Mc.gregtechId("block_solid_bronze")));
        CompoundTag solidTag = NbtCompat.saveWithoutMetadata(solidBasin, lookup);
        solidTag.putString("gt.content.material", "Alumite");
        solidTag.putLong("gt.content.amount", 9L * GTValues.U);
        solidTag.put("gt.basin.solid_output", NbtCompat.saveItem(validBlock, lookup));
        NbtCompat.loadBlockEntity(solidBasin, solidTag, lookup);

        helper.assertTrue(solidBasin.getMoldContentMaterial() == null && solidBasin.getMoldContentAmount() == 0,
                "basin with valid solid output still clears retired molten content");
        helper.assertTrue(ItemStack.isSameItem(solidBasin.getSolidOutput(), validBlock),
                "basin preserves valid solid output when clearing retired molten content");

        helper.succeed();
    }

    private static Block block(String path) {
        Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", path));
        if (block == Blocks.AIR) throw new IllegalStateException("missing block gt6ce:" + path);
        return block;
    }

    private static void setCrucibleTemperature(SmeltingCrucibleBlockEntity crucible, ServerLevel level, long tempK) {
        var lookup = level.registryAccess();
        CompoundTag tag = NbtCompat.saveWithoutMetadata(crucible, lookup);
        tag.putLong("gt.temperature", tempK);
        tag.putLong("gt.temperature.old", tempK);
        NbtCompat.loadBlockEntity(crucible, tag, lookup);
    }

    private static void setTemperatureViaNbt(BlockEntity entity, ServerLevel level, long tempK) {
        var lookup = level.registryAccess();
        CompoundTag tag = NbtCompat.saveWithoutMetadata(entity, lookup);
        tag.putLong("gt.temperature", tempK);
        NbtCompat.loadBlockEntity(entity, tag, lookup);
    }

    private static List<ItemEntity> itemsNear(ServerLevel level, BlockPos pos) {
        return level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1.25));
    }

    private static void clearItemsNear(ServerLevel level, BlockPos pos) {
        for (ItemEntity entity : itemsNear(level, pos)) entity.discard();
    }

    private static List<?> fluidUnitsJadeGroups(BlockEntity entity) {
        return gregtech.compat.jade.FluidUnitsJadeProvider.INSTANCE.groups(entity);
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
        return TestGameCompat.mockPlayer(helper);
    }
}
