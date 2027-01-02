package gregtech.gametest;

import static gregtech.gametest.PipePlacementTestSupport.BATCH;
import static gregtech.gametest.PipePlacementTestSupport.at;
import static gregtech.gametest.PipePlacementTestSupport.block;
import static gregtech.gametest.PipePlacementTestSupport.clear;
import static gregtech.gametest.PipePlacementTestSupport.connected;
import static gregtech.gametest.PipePlacementTestSupport.id;
import static gregtech.gametest.PipePlacementTestSupport.place;

import gregtech.bridge.platform.ModelValues;
import gregtech.bridge.stack.NbtCompat;
import gregtech.content.block.energy.AxleBlock;
import gregtech.content.block.energy.ElectricWireBlock;
import gregtech.content.blockentity.energy.AxleBlockEntity;
import gregtech.content.blockentity.energy.ElectricWireBlockEntity;
import gregtech.content.blockentity.energy.SignalWireBlockEntity;
import gregtech.content.cover.CoverConnections;
import gregtech.content.transport.pipe.PipeBlockEntity;
import gregtech.content.transport.pipe.fluid.FluidPipeBlock;
import gregtech.content.transport.pipe.fluid.FluidPipeBlockEntity;
import gregtech.content.transport.pipe.item.ItemPipeBlock;
import gregtech.content.transport.pipe.item.ItemPipeBlockEntity;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler.FluidAction;
import gregtech.engine.machine.PipeConnectionGeometry;
import gregtech.engine.machine.PipeGeometry;
import gregtech.engine.machine.PipeModelData;
import gregtech.engine.transport.PipeConnections;
import gregtech.testcompat.TestSyncCompat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** Connector geometry, collision/conduction shapes, client model-data refresh, and update-tag sync. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class PipeGeometryAndSyncTests {
    private PipeGeometryAndSyncTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void fluidPipeConductionMatchesPhysicalShape(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 2, 1));
        level.setBlockAndUpdate(pos, block("pipe_quadruple_bronze").defaultBlockState());
        checkConduction(helper, pos, true);
        var state = block("pipe_large_steel").defaultBlockState();
        for (var side : Direction.values()) state = state.setValue(FluidPipeBlock.propFor(side), true);
        level.setBlockAndUpdate(pos, state);
        checkConduction(helper, pos, false);

        var pipe = (FluidPipeBlockEntity) level.getBlockEntity(pos);
        for (var side : Direction.values()) {
            helper.assertTrue(pipe.attachCover(side, new ItemStack(BuiltInRegistries.ITEM.get(id("shutter_cover")))),
                    "a shutter attaches on each face");
        }
        checkConduction(helper, pos, true);
        pipe.removeCover(Direction.UP);
        pipe.removeCover(Direction.EAST);
        checkConduction(helper, pos, false);
        clear(helper, pos);
    }

    private static void checkConduction(GameTestHelper helper, BlockPos pos, boolean full) {
        var level = helper.getLevel();
        var state = level.getBlockState(pos);
        helper.assertTrue(net.minecraft.world.level.block.Block.isShapeFullBlock(state.getCollisionShape(level, pos)) == full,
                "fixture has the expected collision volume");
        helper.assertTrue(state.isRedstoneConductor(level, pos) == full,
                "comparator updates must see the same solid volume as the physical shape");
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void connectorGeometryKeepsPipeWireAndAxleWidthsSeparate(GameTestHelper helper) {
        double none = PipeGeometry.NONE;
        var fluid = block("pipe_tiny_steel").defaultBlockState();
        var item = block("item_pipe_medium_brass").defaultBlockState();
        checkWidths(helper, fluid, 2, none, none);
        checkWidths(helper, item, 4, none, none);
        checkWidths(helper, block("wire_02_copper").defaultBlockState(), none, 1.5, none);
        checkWidths(helper, block("wire_01_redalloy").defaultBlockState(), none, 1, none);
        checkWidths(helper, block("cable_01_redalloy").defaultBlockState(), none, 2, none);
        checkWidths(helper, block("axle_steel_2").defaultBlockState(), none, none, 4.5);
        checkWidths(helper, Blocks.STONE.defaultBlockState(), none, none, none);

        double thin = PipeGeometry.pipeHalfOf(fluid);
        double thick = PipeGeometry.fluidNeighborHalf(item, Direction.EAST);
        helper.assertTrue(Arrays.equals(PipeGeometry.armBox(Direction.EAST, thin, thick),
                        new double[] {10, 6, 6, 20, 10, 10}),
                "the thin fluid pipe renders its arm up to the thick item pipe's core");
        helper.assertTrue(PipeGeometry.armBox(Direction.WEST, thick, thin) == null,
                "the thick item pipe leaves rendering to the thin fluid pipe");
        helper.assertTrue(Arrays.equals(PipeGeometry.localArmBox(Direction.WEST, thick, thin),
                        new double[] {0, 6, 6, 4, 10, 10}),
                "the thick pipe's collision arm fills its own cell at the thin pipe's width");
        helper.succeed();
    }

    private static void checkWidths(GameTestHelper helper, BlockState state, double pipe, double wire, double axle) {
        helper.assertTrue(PipeGeometry.pipeHalfOf(state) == pipe, "pipe half-width for " + state);
        helper.assertTrue(PipeGeometry.wireHalfOf(state) == wire, "wire half-width for " + state);
        helper.assertTrue(PipeGeometry.axleHalfOf(state) == axle, "axle half-width for " + state);
    }

    @GameTest(template = "test_empty", batch = BATCH, setupTicks = 3, timeoutTicks = 20)
    public static void fluidPipeCollisionTracksConnectionsAndCovers(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = at(helper, 2, 1, 2);
        var neighbor = pos.east();
        var medium = block("pipe_medium_steel").defaultBlockState();
        var open = medium.setValue(FluidPipeBlock.EAST, true);
        var sink = FluidNetworkTests.drum(helper, neighbor.above());
        level.setBlock(pos, open, Block.UPDATE_CLIENTS);
        level.setBlock(neighbor, medium.setValue(FluidPipeBlock.WEST, true).setValue(FluidPipeBlock.UP, true),
                Block.UPDATE_CLIENTS);
        var pipe = (FluidPipeBlockEntity) level.getBlockEntity(pos);
        var wide = open.getCollisionShape(level, pos);
        // Inside the medium arm (4..12 px), outside the tiny arm (6..10 px) and beyond the core.
        var edge = Block.box(13, 4, 7, 15, 5, 9);
        helper.assertTrue(Shapes.joinIsNotEmpty(wide, edge, BooleanOp.AND), "the medium arm reaches its edge");
        helper.assertTrue(pipe.fill(FluidAmount.of(Fluids.WATER, 80), FluidAction.EXECUTE) == 80
                        && FluidNetworkTests.amount(sink) == 80,
                "water crosses the arm into the drum");
        helper.assertTrue(open.getCollisionShape(level, pos) == wide, "flow alone reuses the cached shape");

        var tiny = block("pipe_tiny_steel").defaultBlockState();
        level.setBlock(neighbor, tiny.setValue(FluidPipeBlock.WEST, true), Block.UPDATE_CLIENTS);
        var narrow = open.getCollisionShape(level, pos);
        helper.assertTrue(level.getBlockState(pos) == open && narrow.max(Direction.Axis.X) == 1
                        && !Shapes.joinIsNotEmpty(narrow, edge, BooleanOp.AND),
                "replacing only the neighbor narrows the arm without disconnecting it");
        level.setBlock(neighbor, tiny, Block.UPDATE_CLIENTS);
        helper.assertTrue(Shapes.joinIsNotEmpty(open.getCollisionShape(level, pos), edge, BooleanOp.AND),
                "closing only the opposite face restores the full-width open end");
        level.setBlock(pos, medium, Block.UPDATE_CLIENTS);
        var core = medium.getCollisionShape(level, pos);
        helper.assertTrue(core.max(Direction.Axis.X) == .75, "closing our face removes the arm");

        helper.assertTrue(pipe.attachCover(Direction.UP, new ItemStack(BuiltInRegistries.ITEM.get(id("fluid_filter")))),
                "the top cover attaches");
        helper.assertTrue(level.getBlockState(pos) == medium && medium.getCollisionShape(level, pos).max(Direction.Axis.Y) == 1,
                "the cover extends collision without changing the block state");
        helper.assertTrue(!pipe.removeCover(Direction.UP).isEmpty() && medium.getCollisionShape(level, pos) == core,
                "removing the cover exposes the original cached core");
        clear(helper, pos, neighbor, sink.getBlockPos());
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void steamEngineVirtualSocketsFollowTheirFaces(GameTestHelper helper) {
        var engine = block("engine_steam_bronze").defaultBlockState()
                .setValue(BlockStateProperties.FACING, Direction.NORTH);
        helper.assertTrue(PipeGeometry.pipeHalfOf(engine) == PipeGeometry.NONE,
                "a machine socket supplies only face-specific fluid geometry");
        helper.assertTrue(PipeGeometry.fluidNeighborHalf(engine, Direction.SOUTH) == PipeGeometry.NONE,
                "a pipe facing the engine's kinetic output sees no socket");
        helper.assertTrue(PipeGeometry.fluidNeighborHalf(engine, Direction.NORTH) == PipeGeometry.virtual(4),
                "a pipe facing the steam input sees a medium socket");
        helper.assertTrue(PipeGeometry.fluidNeighborHalf(engine, Direction.DOWN) == PipeGeometry.virtual(2),
                "a pipe facing the water return sees a tiny socket");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void pipeManualDisconnectsSyncViaUpdateTag(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        int eastBit = 1 << Direction.EAST.ordinal();

        BlockPos fluidPos = at(helper, 1, 1, 2);
        var fluidState = block("pipe_tiny_steel").defaultBlockState();
        level.setBlockAndUpdate(fluidPos, fluidState);
        var fluidPipe = (FluidPipeBlockEntity) level.getBlockEntity(fluidPos);
        helper.assertTrue(
                (fluidPipe.getUpdatePacket().getTag().getByte("gt.manual_disconnects") & eastBit) == 0,
                "fresh fluid pipe starts without manual disconnect bits");
        fluidPipe.setFaceManuallyDisconnected(Direction.EAST, true);
        var fluidObserver = new FluidPipeBlockEntity(fluidPos, fluidState);
        applyUpdateTag(fluidObserver, fluidPipe.getUpdatePacket().getTag(), lookup);
        helper.assertTrue(
                (updateTag(fluidObserver, lookup).getByte("gt.manual_disconnects") & eastBit) != 0,
                "fluid pipe observer preserves gt.manual_disconnects across handleUpdateTag");

        BlockPos itemPos = at(helper, 3, 1, 2);
        var itemState = block("item_pipe_medium_brass").defaultBlockState();
        level.setBlockAndUpdate(itemPos, itemState);
        var itemPipe = (ItemPipeBlockEntity) level.getBlockEntity(itemPos);
        helper.assertTrue(
                (itemPipe.getUpdatePacket().getTag().getByte("gt.manual_disconnects") & eastBit) == 0,
                "fresh item pipe starts without manual disconnect bits");
        itemPipe.setFaceManuallyDisconnected(Direction.EAST, true);
        var itemObserver = new ItemPipeBlockEntity(itemPos, itemState);
        applyUpdateTag(itemObserver, itemPipe.getUpdatePacket().getTag(), lookup);
        helper.assertTrue(
                (updateTag(itemObserver, lookup).getByte("gt.manual_disconnects") & eastBit) != 0,
                "item pipe observer preserves gt.manual_disconnects across COVER_UPDATE handleUpdateTag");

        clear(helper, fluidPos, itemPos);
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void connectedGeometryKeepsEndCapWhenNeighborFaceIsClosed(GameTestHelper helper) {
        var closedAxle = block("axle_steel_2").defaultBlockState();
        var openAxle = closedAxle.setValue(AxleBlock.WEST, true);
        helper.assertTrue(
                PipeGeometry.hasEndCap(PipeGeometry.connectedAxleHalfOf(closedAxle, Direction.EAST)),
                "unconnected adjacent axle keeps the open end cap on the facing axle");
        helper.assertFalse(
                PipeGeometry.hasEndCap(PipeGeometry.connectedAxleHalfOf(openAxle, Direction.EAST)),
                "mutually connected adjacent axle joins flush without an interior end cap");

        var closedFluid = block("pipe_tiny_steel").defaultBlockState();
        var openFluid = closedFluid.setValue(FluidPipeBlock.WEST, true);
        helper.assertTrue(
                PipeGeometry.hasEndCap(PipeGeometry.connectedFluidNeighborHalf(closedFluid, Direction.EAST)),
                "unconnected adjacent fluid pipe keeps the open end cap");
        helper.assertFalse(
                PipeGeometry.hasEndCap(PipeGeometry.connectedFluidNeighborHalf(openFluid, Direction.EAST)),
                "mutually connected adjacent fluid pipe joins flush without an interior end cap");

        var closedItem = block("item_pipe_medium_brass").defaultBlockState();
        var openItem = closedItem.setValue(ItemPipeBlock.WEST, true);
        helper.assertTrue(
                PipeGeometry.hasEndCap(PipeGeometry.connectedPipeHalfOf(closedItem, Direction.EAST)),
                "unconnected adjacent item pipe keeps the open end cap");
        helper.assertFalse(
                PipeGeometry.hasEndCap(PipeGeometry.connectedPipeHalfOf(openItem, Direction.EAST)),
                "mutually connected adjacent item pipe joins flush without an interior end cap");

        var closedWire = block("wire_02_copper").defaultBlockState();
        var openWire = closedWire.setValue(ElectricWireBlock.WEST, true);
        helper.assertTrue(
                PipeGeometry.hasEndCap(PipeGeometry.connectedWireHalfOf(closedWire, Direction.EAST)),
                "unconnected adjacent electric wire keeps the open end cap");
        helper.assertFalse(
                PipeGeometry.hasEndCap(PipeGeometry.connectedWireHalfOf(openWire, Direction.EAST)),
                "mutually connected adjacent electric wire joins flush without an interior end cap");

        var closedSignal = block("wire_01_redalloy").defaultBlockState();
        var openSignal = closedSignal.setValue(ElectricWireBlock.WEST, true);
        helper.assertTrue(
                PipeGeometry.hasEndCap(PipeGeometry.connectedWireHalfOf(closedSignal, Direction.EAST)),
                "unconnected adjacent signal wire keeps the open end cap");
        helper.assertFalse(
                PipeGeometry.hasEndCap(PipeGeometry.connectedWireHalfOf(openSignal, Direction.EAST)),
                "mutually connected adjacent signal wire joins flush without an interior end cap");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void electricAndSignalWireShareConnectedGeometrySymmetry(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos electricPos = at(helper, 2, 1, 2);
        BlockPos signalPos = electricPos.east();
        var electricOpen = block("wire_02_copper").defaultBlockState().setValue(ElectricWireBlock.EAST, true);
        var signalOpen = block("wire_01_redalloy").defaultBlockState().setValue(ElectricWireBlock.WEST, true);
        level.setBlockAndUpdate(electricPos, electricOpen);
        level.setBlockAndUpdate(signalPos, signalOpen);

        var electricBe = (ElectricWireBlockEntity) level.getBlockEntity(electricPos);
        var signalBe = (SignalWireBlockEntity) level.getBlockEntity(signalPos);
        float[] electricHalves = ModelValues.get(electricBe, PipeModelData.NEIGHBOR_HALVES);
        float[] signalHalves = ModelValues.get(signalBe, PipeModelData.NEIGHBOR_HALVES);
        helper.assertTrue(
                electricHalves != null && Math.abs(electricHalves[Direction.EAST.ordinal()] - 1.0f) < 1e-4f,
                "thick electric wire sees connected thin signal wire half-width");
        helper.assertTrue(
                signalHalves != null && Math.abs(signalHalves[Direction.WEST.ordinal()] - 1.5f) < 1e-4f,
                "thin signal wire sees connected thick electric wire half-width");
        double[] thickArm = PipeConnectionGeometry.renderArm(0, true, 1.5, electricHalves[Direction.EAST.ordinal()]);
        double[] thinArm = PipeConnectionGeometry.renderArm(0, false, 1.0, signalHalves[Direction.WEST.ordinal()]);
        helper.assertTrue(thickArm == null, "thick electric wire defers arm rendering to thin signal wire");
        helper.assertTrue(
                Arrays.equals(thinArm, new double[] {-6.5, 7.0, 7.0, 7.0, 9.0, 9.0}),
                "thin signal wire extends to x=-6.5 (thick electric core east face) with zero gap");

        // Closing the electric wire's east face must return NONE so the signal wire restores its end cap.
        level.setBlockAndUpdate(electricPos, block("wire_02_copper").defaultBlockState());
        float[] closedSignalHalves = ModelValues.get(signalBe, PipeModelData.NEIGHBOR_HALVES);
        helper.assertTrue(
                closedSignalHalves != null && PipeGeometry.hasEndCap(closedSignalHalves[Direction.WEST.ordinal()]),
                "signal wire restores its end cap once the adjacent electric wire closes");

        // On client, toggling the electric wire without neighbor updateShape() must refresh the signal wire's
        // cached ModelData and schedule a client rerender flag (8).
        var clientLevel = new ClientConnectorRefreshLevel(level);
        var electricClosed = block("wire_02_copper").defaultBlockState();
        var clientElectric = new ElectricWireBlockEntity(electricPos, electricClosed);
        var clientSignal = new SignalWireBlockEntity(signalPos, signalOpen);
        clientLevel.put(electricPos, electricClosed, clientElectric);
        clientLevel.put(signalPos, signalOpen, clientSignal);
        float[] initialSignalCache = clientLevel.cachedModelData(signalPos).get(PipeModelData.NEIGHBOR_HALVES);
        helper.assertTrue(
                initialSignalCache != null && PipeGeometry.hasEndCap(initialSignalCache[Direction.WEST.ordinal()]),
                "cached signal wire ModelData starts at NONE before electric wire opens");

        clientLevel.clearRecordedUpdates();
        clientLevel.applyServerStateUpdate(electricPos, electricOpen);
        float[] refreshedSignalCache = clientLevel.cachedModelData(signalPos).get(PipeModelData.NEIGHBOR_HALVES);
        helper.assertTrue(
                clientLevel.recordedUpdateFlags(signalPos).contains(8),
                "opening electric wire marks adjoining signal wire dirty with client rerender flag 8");
        helper.assertTrue(
                refreshedSignalCache != null && Math.abs(refreshedSignalCache[Direction.WEST.ordinal()] - 1.5f) < 1e-4f,
                "adjoining signal wire cached ModelData refreshes automatically after flags=19 style update");
        clear(helper, electricPos, signalPos);
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void nativePipesSyncCoverControllerStoppedStateForShutterPrediction(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        BlockPos fluidPos = at(helper, 2, 1, 2);
        BlockPos fluidRedstonePos = fluidPos.south();
        BlockPos itemPos = at(helper, 4, 1, 2);
        BlockPos itemRedstonePos = itemPos.south();
        ItemStack controller = new ItemStack(BuiltInRegistries.ITEM.get(id("cover_controller")));
        ItemStack shutter = new ItemStack(BuiltInRegistries.ITEM.get(id("shutter_cover")));

        // Fluid pipe: controller with no redstone stops covers -> shutter closed on both server and synced client.
        var fluidState = block("pipe_tiny_steel").defaultBlockState();
        level.setBlockAndUpdate(fluidPos, fluidState);
        var serverFluid = (FluidPipeBlockEntity) level.getBlockEntity(fluidPos);
        helper.assertTrue(
                serverFluid.attachCover(Direction.SOUTH, controller.copy())
                        && serverFluid.attachCover(Direction.EAST, shutter.copy()),
                "controller and shutter attach to fluid pipe");
        helper.assertTrue(
                serverFluid.panels().stopped() && serverFluid.panels().shuttered(Direction.EAST),
                "server fluid pipe shutter is closed while controller is unpowered");

        var clientFluid = new FluidPipeBlockEntity(fluidPos, fluidState);
        CompoundTag fluidClosedTag = updateTag(serverFluid, lookup);
        helper.assertTrue(
                fluidClosedTag.getBoolean(PipeBlockEntity.COVER_STOPPED),
                "fluid pipe update tag carries gt.cover.stopped=true");
        applyUpdateTag(clientFluid, fluidClosedTag, lookup);
        helper.assertTrue(
                clientFluid.panels().stopped() && CoverConnections.blocks(clientFluid, Direction.EAST),
                "synced fluid pipe client replica sees shutter as closed");

        // Powering the controller flips stopped=false on server tick and syncs to client replica.
        level.setBlockAndUpdate(fluidRedstonePos, Blocks.REDSTONE_BLOCK.defaultBlockState());
        serverFluid.panels().beforeTick();
        helper.assertFalse(
                serverFluid.panels().stopped() || serverFluid.panels().shuttered(Direction.EAST),
                "powering controller opens fluid pipe shutter on server");
        CompoundTag fluidOpenTag = updateTag(serverFluid, lookup);
        helper.assertFalse(
                fluidOpenTag.getBoolean(PipeBlockEntity.COVER_STOPPED),
                "fluid pipe update tag carries gt.cover.stopped=false after redstone change");
        applyUpdateTag(clientFluid, fluidOpenTag, lookup);
        helper.assertFalse(
                clientFluid.panels().stopped() || CoverConnections.blocks(clientFluid, Direction.EAST),
                "synced fluid pipe client replica sees shutter as open after redstone change");

        // Item pipe: same first-sync, redstone-toggle, and cover-removal reset guarantees.
        var itemState = block("item_pipe_medium_brass").defaultBlockState();
        level.setBlockAndUpdate(itemPos, itemState);
        var serverItem = (ItemPipeBlockEntity) level.getBlockEntity(itemPos);
        helper.assertTrue(
                serverItem.attachCover(Direction.SOUTH, controller.copy())
                        && serverItem.attachCover(Direction.EAST, shutter.copy()),
                "controller and shutter attach to item pipe");
        var clientItem = new ItemPipeBlockEntity(itemPos, itemState);
        CompoundTag itemClosedTag = updateTag(serverItem, lookup);
        helper.assertTrue(
                itemClosedTag.getBoolean(PipeBlockEntity.COVER_STOPPED),
                "item pipe update tag carries gt.cover.stopped=true");
        applyUpdateTag(clientItem, itemClosedTag, lookup);
        helper.assertTrue(
                clientItem.panels().stopped() && CoverConnections.blocks(clientItem, Direction.EAST),
                "synced item pipe client replica sees shutter as closed");

        level.setBlockAndUpdate(itemRedstonePos, Blocks.REDSTONE_BLOCK.defaultBlockState());
        serverItem.panels().beforeTick();
        applyUpdateTag(clientItem, updateTag(serverItem, lookup), lookup);
        helper.assertFalse(
                clientItem.panels().stopped() || CoverConnections.blocks(clientItem, Direction.EAST),
                "synced item pipe client replica sees shutter as open after redstone change");

        // Removing all covers clears stopped on both server and client even when gt.cover.stopped is omitted.
        level.setBlockAndUpdate(itemRedstonePos, Blocks.AIR.defaultBlockState());
        serverItem.panels().beforeTick();
        applyUpdateTag(clientItem, updateTag(serverItem, lookup), lookup);
        helper.assertTrue(clientItem.panels().stopped(), "client replica tracks re-stopped state before removal");
        serverItem.removeCover(Direction.SOUTH);
        serverItem.removeCover(Direction.EAST);
        applyUpdateTag(clientItem, updateTag(serverItem, lookup), lookup);
        helper.assertFalse(clientItem.panels().stopped(), "removing all covers resets client replica stopped flag");

        clear(helper, fluidPos, fluidRedstonePos, itemPos, itemRedstonePos);
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void axleToggleUpdatesThinNeighborAndDirectPlacementLeavesNoStaleFlag(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos floor = at(helper, 2, 0, 2);
        BlockPos thickFloor = floor.east();
        BlockPos thinPos = floor.above();
        BlockPos thickPos = thinPos.east();
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(thickFloor, Blocks.STONE.defaultBlockState());

        // Direct BlockItem placement outside snapshot capture must not leave an unconsumed placedByItem flag.
        helper.assertTrue(place(helper, floor, Direction.UP, "axle_steel_1"), "thin axle places directly on stone");
        var thinBe = (AxleBlockEntity) level.getBlockEntity(thinPos);
        helper.assertFalse(
                thinBe.consumePlacedByItem(),
                "direct non-snapshot server placement does not retain stale placedByItem state");

        // Open thin east, then place thick axle on eastern floor so its west side stays closed -> thin reports NONE.
        level.setBlockAndUpdate(thinPos, block("axle_steel_1").defaultBlockState().setValue(AxleBlock.EAST, true));
        helper.assertTrue(place(helper, thickFloor, Direction.UP, "axle_steel_2"), "thick axle places on east stone");
        helper.assertFalse(
                connected(helper, thickPos, AxleBlock.WEST), "ground-placed thick axle keeps its west side closed");
        float[] beforeHalves = ModelValues.get(thinBe, PipeModelData.NEIGHBOR_HALVES);
        helper.assertTrue(
                beforeHalves != null && PipeGeometry.hasEndCap(beforeHalves[Direction.EAST.ordinal()]),
                "thin axle keeps NONE before thick neighbor opens west");

        // Real client ModelDataManager transition matching flags=19 (skipping neighbor updateShape()):
        // toggling the thick axle west open must refresh the same-chunk thin axle cache and mark it dirty (flag 8).
        var thinOpen = block("axle_steel_1").defaultBlockState().setValue(AxleBlock.EAST, true);
        var thickClosed = block("axle_steel_2").defaultBlockState();
        var thickOpen = thickClosed.setValue(AxleBlock.WEST, true);
        var clientLevel = new ClientConnectorRefreshLevel(level);
        var clientThin = new AxleBlockEntity(thinPos, thinOpen);
        var clientThick = new AxleBlockEntity(thickPos, thickClosed);
        clientLevel.put(thinPos, thinOpen, clientThin);
        clientLevel.put(thickPos, thickClosed, clientThick);
        float[] cachedBefore = clientLevel.cachedModelData(thinPos).get(PipeModelData.NEIGHBOR_HALVES);
        helper.assertTrue(
                cachedBefore != null && PipeGeometry.hasEndCap(cachedBefore[Direction.EAST.ordinal()]),
                "cached thin axle ModelData starts at NONE while thick west is closed");

        clientLevel.clearRecordedUpdates();
        clientLevel.applyServerStateUpdate(thickPos, thickOpen);
        float[] cachedThinAfter = clientLevel.cachedModelData(thinPos).get(PipeModelData.NEIGHBOR_HALVES);
        float[] cachedThickAfter = clientLevel.cachedModelData(thickPos).get(PipeModelData.NEIGHBOR_HALVES);
        double thinHalf = ((AxleBlock) thinOpen.getBlock()).axleHalfThickness();
        double thickHalf = ((AxleBlock) thickOpen.getBlock()).axleHalfThickness();
        helper.assertTrue(
                clientLevel.recordedUpdateFlags(thinPos).contains(8),
                "opening thick axle marks same-chunk thin axle dirty with client rerender flag 8");
        helper.assertTrue(
                cachedThinAfter != null
                        && Math.abs(cachedThinAfter[Direction.EAST.ordinal()] - (float) thickHalf) < 1e-4f,
                "same-chunk thin axle cached ModelData refreshes automatically when thick axle opens west");
        helper.assertTrue(
                cachedThickAfter != null
                        && Math.abs(cachedThickAfter[Direction.WEST.ordinal()] - (float) thinHalf) < 1e-4f,
                "thick axle cached ModelData sees thin neighbor after west opens");
        double[] thinArm =
                PipeConnectionGeometry.renderArm(0, true, thinHalf, cachedThinAfter[Direction.EAST.ordinal()]);
        double[] thickArm =
                PipeConnectionGeometry.renderArm(0, false, thickHalf, cachedThickAfter[Direction.WEST.ordinal()]);
        helper.assertTrue(thickArm == null, "thick axle omits its own arm when joined to thinner axle");
        helper.assertTrue(
                Arrays.equals(thinArm, new double[] {11.0, 5.0, 5.0, 19.5, 11.0, 11.0}),
                "refreshed thin axle arm reaches x=19.5 (thick axle core west face) with zero gap");
        clear(helper, floor, thickFloor, thinPos, thickPos);
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void sameChunkConnectorAddAndRemoveRefreshesAdjoiningModelData(GameTestHelper helper) {
        var level = helper.getLevel();
        helper.assertTrue(
                PipeConnections.activeFaces(Blocks.STONE.defaultBlockState(), AxleBlock::propFor) == 0,
                "PipeConnections.activeFaces ignores states without connector properties");

        // Same-chunk wire_01_copper[east=true] (half=1.0) followed by fresh cable_01_redalloy[west=true] (half=2.0).
        BlockPos thinWirePos = at(helper, 2, 1, 2);
        BlockPos thickSignalPos = thinWirePos.east();
        var thinWireState = block("wire_01_copper").defaultBlockState().setValue(ElectricWireBlock.EAST, true);
        var thickSignalState = block("cable_01_redalloy").defaultBlockState().setValue(ElectricWireBlock.WEST, true);

        var clientLevel = new ClientConnectorRefreshLevel(level);
        clientLevel.put(thinWirePos, thinWireState, new ElectricWireBlockEntity(thinWirePos, thinWireState));
        float[] thinBeforeAdd = clientLevel.cachedModelData(thinWirePos).get(PipeModelData.NEIGHBOR_HALVES);
        helper.assertTrue(
                thinBeforeAdd != null && PipeGeometry.hasEndCap(thinBeforeAdd[Direction.EAST.ordinal()]),
                "existing thin copper wire caches NONE before same-chunk thick signal wire is added");

        clientLevel.clearRecordedUpdates();
        clientLevel.addFresh(
                thickSignalPos, thickSignalState, new SignalWireBlockEntity(thickSignalPos, thickSignalState));
        float[] thinAfterAdd = clientLevel.cachedModelData(thinWirePos).get(PipeModelData.NEIGHBOR_HALVES);
        float[] thickAfterAdd = clientLevel.cachedModelData(thickSignalPos).get(PipeModelData.NEIGHBOR_HALVES);
        helper.assertTrue(
                clientLevel.recordedUpdateFlags(thinWirePos).contains(8),
                "adding same-chunk thick signal wire marks adjoining thin copper wire dirty with flag 8");
        helper.assertTrue(
                thinAfterAdd != null && Math.abs(thinAfterAdd[Direction.EAST.ordinal()] - 2.0f) < 1e-4f,
                "thin copper wire refreshes cached neighbor half to 2.0 on same-chunk signal wire addition");
        helper.assertTrue(
                thickAfterAdd != null && Math.abs(thickAfterAdd[Direction.WEST.ordinal()] - 1.0f) < 1e-4f,
                "fresh thick signal wire sees adjoining thin copper wire half 1.0");
        double[] thinAddArm =
                PipeConnectionGeometry.renderArm(0, true, 1.0, thinAfterAdd[Direction.EAST.ordinal()]);
        double[] thickAddArm =
                PipeConnectionGeometry.renderArm(0, false, 2.0, thickAfterAdd[Direction.WEST.ordinal()]);
        helper.assertTrue(thickAddArm == null, "thick signal wire omits west arm while joined to thinner copper wire");
        helper.assertTrue(
                Arrays.equals(thinAddArm, new double[] {9.0, 7.0, 7.0, 22.0, 9.0, 9.0}),
                "refreshed thin copper wire extends to x=22.0 (thick signal core west face) with zero gap");

        // Removing the thin copper wire to air must refresh the thick signal wire back to NONE so its arm restores.
        clientLevel.clearRecordedUpdates();
        clientLevel.removeBlock(thinWirePos);
        float[] thickAfterRemove = clientLevel.cachedModelData(thickSignalPos).get(PipeModelData.NEIGHBOR_HALVES);
        helper.assertTrue(
                clientLevel.recordedUpdateFlags(thickSignalPos).contains(8),
                "removing same-chunk thin copper wire marks adjoining thick signal wire dirty with flag 8");
        helper.assertTrue(
                thickAfterRemove != null && PipeGeometry.hasEndCap(thickAfterRemove[Direction.WEST.ordinal()]),
                "thick signal wire resets cached west half to NONE after thin copper wire removal");
        double[] restoredArm =
                PipeConnectionGeometry.renderArm(0, false, 2.0, thickAfterRemove[Direction.WEST.ordinal()]);
        double[] expectedRestoredArm = {0.0, 6.0, 6.0, 6.0, 10.0, 10.0};
        boolean armMatches = restoredArm != null && restoredArm.length == expectedRestoredArm.length;
        for (int i = 0; armMatches && i < expectedRestoredArm.length; i++) {
            armMatches = Math.abs(restoredArm[i] - expectedRestoredArm[i]) < 1e-6;
        }
        helper.assertTrue(
                armMatches, "thick signal wire restores its west arm to x=0..6 after thin neighbor is removed");

        // Chunk unload (onChunkUnloaded before setRemoved) must not trigger spurious neighbor rerenders.
        BlockPos unloadNeighborPos = thickSignalPos.east();
        var unloadNeighborState = block("cable_01_redalloy")
                .defaultBlockState()
                .setValue(ElectricWireBlock.WEST, true);
        var thickBothState = thickSignalState.setValue(ElectricWireBlock.EAST, true);
        clientLevel.applyServerStateUpdate(thickSignalPos, thickBothState);
        clientLevel.put(
                unloadNeighborPos,
                unloadNeighborState,
                new SignalWireBlockEntity(unloadNeighborPos, unloadNeighborState));
        clientLevel.clearRecordedUpdates();
        clientLevel.unloadChunkBlock(thickSignalPos);
        helper.assertTrue(
                clientLevel.recordedUpdateFlags(unloadNeighborPos).isEmpty(),
                "chunk unload does not schedule spurious rerenders on adjoining connectors");

        // Verify same-chunk add and remove on axles and fluid pipes as well.
        BlockPos axleThinPos = at(helper, 2, 1, 4);
        BlockPos axleThickPos = axleThinPos.east();
        var axleThinState = block("axle_steel_1").defaultBlockState().setValue(AxleBlock.EAST, true);
        var axleThickState = block("axle_steel_2").defaultBlockState().setValue(AxleBlock.WEST, true);
        clientLevel.put(axleThinPos, axleThinState, new AxleBlockEntity(axleThinPos, axleThinState));
        clientLevel.clearRecordedUpdates();
        clientLevel.addFresh(axleThickPos, axleThickState, new AxleBlockEntity(axleThickPos, axleThickState));
        float[] axleThinAfterAdd = clientLevel.cachedModelData(axleThinPos).get(PipeModelData.NEIGHBOR_HALVES);
        helper.assertTrue(
                clientLevel.recordedUpdateFlags(axleThinPos).contains(8)
                        && axleThinAfterAdd != null
                        && Math.abs(axleThinAfterAdd[Direction.EAST.ordinal()] - 4.5f) < 1e-4f,
                "same-chunk fresh thick axle refreshes adjoining thin axle cache to 4.5");
        clientLevel.clearRecordedUpdates();
        clientLevel.removeBlock(axleThinPos);
        float[] axleThickAfterRemove = clientLevel.cachedModelData(axleThickPos).get(PipeModelData.NEIGHBOR_HALVES);
        helper.assertTrue(
                clientLevel.recordedUpdateFlags(axleThickPos).contains(8)
                        && axleThickAfterRemove != null
                        && PipeGeometry.hasEndCap(axleThickAfterRemove[Direction.WEST.ordinal()]),
                "removing same-chunk thin axle resets adjoining thick axle cache to NONE");

        BlockPos pipeThinPos = at(helper, 2, 1, 6);
        BlockPos pipeThickPos = pipeThinPos.east();
        var pipeThinState = block("pipe_tiny_steel").defaultBlockState().setValue(FluidPipeBlock.EAST, true);
        var pipeThickState = block("pipe_medium_steel").defaultBlockState().setValue(FluidPipeBlock.WEST, true);
        double thickPipeHalf = ((FluidPipeBlock) pipeThickState.getBlock()).pipeHalfThickness();
        clientLevel.put(pipeThinPos, pipeThinState, new FluidPipeBlockEntity(pipeThinPos, pipeThinState));
        clientLevel.clearRecordedUpdates();
        clientLevel.addFresh(pipeThickPos, pipeThickState, new FluidPipeBlockEntity(pipeThickPos, pipeThickState));
        float[] pipeThinAfterAdd = clientLevel.cachedModelData(pipeThinPos).get(PipeModelData.NEIGHBOR_HALVES);
        helper.assertTrue(
                clientLevel.recordedUpdateFlags(pipeThinPos).contains(8)
                        && pipeThinAfterAdd != null
                        && Math.abs(pipeThinAfterAdd[Direction.EAST.ordinal()] - (float) thickPipeHalf) < 1e-4f,
                "same-chunk fresh medium pipe refreshes adjoining tiny pipe cache");
        clientLevel.clearRecordedUpdates();
        clientLevel.removeBlock(pipeThinPos);
        float[] pipeThickAfterRemove = clientLevel.cachedModelData(pipeThickPos).get(PipeModelData.NEIGHBOR_HALVES);
        helper.assertTrue(
                clientLevel.recordedUpdateFlags(pipeThickPos).contains(8)
                        && pipeThickAfterRemove != null
                        && PipeGeometry.hasEndCap(pipeThickAfterRemove[Direction.WEST.ordinal()]),
                "removing same-chunk tiny pipe resets adjoining medium pipe cache to NONE");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void unregisteredNeighborNotEagerlyCreatedDuringChunkLoadRefresh(GameTestHelper helper) {
        var clientLevel = new ClientConnectorRefreshLevel(helper.getLevel());

        // Chunk (0, 0): both BlockStates exist in the chunk section, but neither BE is registered yet.
        BlockPos thinPos = new BlockPos(2, 64, 2);
        BlockPos thickPos = thinPos.east();
        ChunkPos pairChunk = new ChunkPos(thinPos);
        var thinState = block("wire_01_copper").defaultBlockState().setValue(ElectricWireBlock.EAST, true);
        var thickState = block("cable_01_redalloy").defaultBlockState().setValue(ElectricWireBlock.WEST, true);
        clientLevel.seedBlockStateOnly(thinPos, thinState);
        clientLevel.seedBlockStateOnly(thickPos, thickState);

        helper.assertTrue(
                clientLevel.loadFromChunkPacket(thinPos) != null,
                "loading thin copper wire BE from chunk packet succeeds");
        helper.assertTrue(
                clientLevel.existingBlockEntity(thickPos) == null,
                "onLoad refresh must not eagerly create an unregistered same-chunk neighbor BE");
        helper.assertTrue(
                clientLevel.registeredBlockEntityCount(pairChunk) == 1,
                "only the loaded thin wire BE is registered in the chunk before its neighbor loads");
        helper.assertTrue(
                clientLevel.recordedUpdateFlags(thickPos).isEmpty(),
                "unregistered neighbor receives no spurious block-update mark");

        // Loading the neighbor normally afterwards refreshes the already-loaded thin wire and converges both sides.
        clientLevel.clearRecordedUpdates();
        helper.assertTrue(
                clientLevel.loadFromChunkPacket(thickPos) != null,
                "loading thick signal wire BE from chunk packet succeeds");
        float[] thinHalves = clientLevel.cachedModelData(thinPos).get(PipeModelData.NEIGHBOR_HALVES);
        float[] thickHalves = clientLevel.cachedModelData(thickPos).get(PipeModelData.NEIGHBOR_HALVES);
        helper.assertTrue(
                clientLevel.recordedUpdateFlags(thinPos).contains(8),
                "later-loaded thick signal wire refreshes already-loaded thin copper wire with flag 8");
        helper.assertTrue(
                thinHalves != null && Math.abs(thinHalves[Direction.EAST.ordinal()] - 2.0f) < 1e-4f,
                "thin copper wire caches thick signal neighbor half 2.0 once both BEs are loaded");
        helper.assertTrue(
                thickHalves != null && Math.abs(thickHalves[Direction.WEST.ordinal()] - 1.0f) < 1e-4f,
                "thick signal wire caches thin copper neighbor half 1.0 once both BEs are loaded");
        double[] thinArm = PipeConnectionGeometry.renderArm(0, true, 1.0, thinHalves[Direction.EAST.ordinal()]);
        double[] thickArm = PipeConnectionGeometry.renderArm(0, false, 2.0, thickHalves[Direction.WEST.ordinal()]);
        helper.assertTrue(thickArm == null, "thick signal wire omits its west arm after staggered chunk load");
        helper.assertTrue(
                Arrays.equals(thinArm, new double[] {9.0, 7.0, 7.0, 22.0, 9.0, 9.0}),
                "thin copper wire arm reaches thick signal core face with zero gap after staggered load");

        // Chunk (1, 0): 64-block connected snake in one chunk must load sequentially with zero cascading BE creation.
        List<BlockPos> snake = new ArrayList<>(64);
        for (int z = 0; z < 4; z++) {
            for (int step = 0; step < 16; step++) {
                int x = (z % 2 == 0) ? (16 + step) : (31 - step);
                snake.add(new BlockPos(x, 66, z));
            }
        }
        ChunkPos snakeChunk = new ChunkPos(snake.get(0));
        var baseWire = block("wire_01_copper").defaultBlockState();
        for (int i = 0; i < snake.size(); i++) {
            BlockState st = baseWire;
            if (i > 0) st = st.setValue(ElectricWireBlock.propFor(stepDirection(snake.get(i), snake.get(i - 1))), true);
            if (i + 1 < snake.size()) {
                st = st.setValue(ElectricWireBlock.propFor(stepDirection(snake.get(i), snake.get(i + 1))), true);
            }
            clientLevel.seedBlockStateOnly(snake.get(i), st);
        }
        helper.assertTrue(
                clientLevel.registeredBlockEntityCount(snakeChunk) == 0,
                "seeding snake block states registers zero block entities");
        for (int i = 0; i < snake.size(); i++) {
            helper.assertTrue(
                    clientLevel.loadFromChunkPacket(snake.get(i)) != null,
                    "snake node " + i + " loads via chunk packet path");
            helper.assertTrue(
                    clientLevel.registeredBlockEntityCount(snakeChunk) == i + 1,
                    "loading snake node " + i + " must not eagerly instantiate downstream neighbor BEs");
            if (i + 1 < snake.size()) {
                helper.assertTrue(
                        clientLevel.existingBlockEntity(snake.get(i + 1)) == null,
                        "downstream snake node " + (i + 1) + " remains unregistered until its own load step");
            }
        }
        float[] headHalves = clientLevel.cachedModelData(snake.get(0)).get(PipeModelData.NEIGHBOR_HALVES);
        float[] tailHalves = clientLevel.cachedModelData(snake.get(63)).get(PipeModelData.NEIGHBOR_HALVES);
        helper.assertTrue(
                headHalves != null && Math.abs(headHalves[Direction.EAST.ordinal()] - 1.0f) < 1e-4f,
                "snake head cached east neighbor half is 1.0 after full sequential load");
        helper.assertTrue(
                tailHalves != null && Math.abs(tailHalves[Direction.EAST.ordinal()] - 1.0f) < 1e-4f,
                "snake tail cached east neighbor half is 1.0 after full sequential load");
        helper.succeed();
    }

    private static Direction stepDirection(BlockPos from, BlockPos to) {
        int dx = to.getX() - from.getX();
        int dz = to.getZ() - from.getZ();
        if (dx == 1) return Direction.EAST;
        if (dx == -1) return Direction.WEST;
        if (dz == 1) return Direction.SOUTH;
        if (dz == -1) return Direction.NORTH;
        throw new IllegalArgumentException("Non-adjacent horizontal positions: " + from + " -> " + to);
    }

    private static CompoundTag updateTag(BlockEntity be, HolderLookup.Provider lookup) {
        return NbtCompat.getUpdateTag(be, lookup);
    }

    private static void applyUpdateTag(BlockEntity be, CompoundTag tag, HolderLookup.Provider lookup) {
        TestSyncCompat.handleUpdateTag(be, tag, lookup);
    }
}
