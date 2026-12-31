package gregtech.gametest;

import gregtech.content.block.energy.AxleBlock;
import gregtech.content.block.energy.ElectricWireBlock;
import gregtech.content.block.energy.LaserConverterBlock;
import gregtech.content.block.energy.LaserFiberBlock;
import gregtech.content.blockentity.energy.AxleBlockEntity;
import gregtech.content.blockentity.energy.ElectricWireBlockEntity;
import gregtech.content.blockentity.energy.SignalWireBlockEntity;
import gregtech.content.cover.CoverConnections;
import gregtech.content.cover.CoverPlacement;
import gregtech.content.transport.pipe.PipeBlockEntity;
import gregtech.content.transport.pipe.fluid.FluidPipeBlock;
import gregtech.content.transport.pipe.fluid.FluidPipeBlockEntity;
import gregtech.content.transport.pipe.item.ItemPipeBlock;
import gregtech.content.transport.pipe.item.ItemPipeBlockEntity;
import gregtech.content.transport.pipe.MaterialPipeBlock;
import gregtech.content.blockentity.machine.LogisticsWireBlockEntity;
import gregtech.content.cover.PipeCoverHost;
import gregtech.content.data.generated.GT6Materials;
import gregtech.content.item.GTToolItem;
import gregtech.content.tool.ElectricWrenchHarvest;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler.FluidAction;
import gregtech.engine.machine.PipeConnectionGeometry;
import gregtech.engine.machine.PipeGeometry;
import gregtech.engine.machine.PipeModelData;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.engine.tool.ToolInteractionSpec.ConnectionKind;
import gregtech.engine.tool.ToolInteractions;
import gregtech.engine.transport.PipeConnections;
import gregtech.engine.transport.PlacementClickContext;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.platform.ModelValues;
import gregtech.bridge.stack.NbtCompat;
import gregtech.testcompat.TestGameCompat;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/**
 * Connections a player gets from placing a pipe or a hopper, driven through the real
 * {@link BlockItem} placement path rather than by writing block states.
 *
 * <p>A pipe links to the block it was placed against (GT6 {@code TileEntityBase09Connector.onPlaced},
 * which connects the clicked side through {@code canConnect}), and a hopper set down with its nozzle
 * on an item pipe links that pipe to itself (GT6 {@code MultiTileEntityHopper.onPlaced}).</p>
 */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class PipePlacementTests {
    private static final String BATCH = "pipe_placement";

    private PipePlacementTests() {}

    @GameTest(template = "test_empty", batch = BATCH)
    public static void offhandCuttersFollowTheSelectedConnectionPreview(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var hit = new BlockHitResult(new Vec3(pos.getX() + 0.875, pos.getY() + 0.5, pos.getZ()),
                Direction.NORTH, pos, false);
        var player = ToolParityRegressionTests.survivalPlayer(helper);
        try {
            for (var name : List.of("logistics_wire", "laser_fiber_wire")) {
                level.setBlockAndUpdate(pos, block(name).defaultBlockState());
                var cutter = GTToolHelper.displayTool(GTToolType.WIRE_CUTTER);
                player.setItemInHand(InteractionHand.OFF_HAND, cutter);
                var state = level.getBlockState(pos);
                var outline = state.getShape(level, pos, CollisionContext.of(player));
                helper.assertFalse(Shapes.joinIsNotEmpty(Shapes.block(), outline, BooleanOp.NOT_SAME),
                        "offhand cutter can target the same edge as a main-hand cutter");
                var spec = ToolInteractions.preview(state, cutter);
                helper.assertTrue(spec != null && ToolInteractions.canApply(spec, state, level, pos, player, cutter,
                        Direction.EAST), "preview allows east connection on " + name);
                helper.assertFalse(player.gameMode.useItemOn(player, level, player.getMainHandItem(),
                        InteractionHand.MAIN_HAND, hit).consumesAction(), "empty main hand passes");
                var damage = cutter.getDamageValue();
                player.gameMode.useItemOn(player, level, cutter, InteractionHand.OFF_HAND, hit);
                helper.assertTrue(spec.activeFaces(level.getBlockState(pos)) == (1 << Direction.EAST.ordinal())
                                && cutter.getDamageValue() == damage + 1, "offhand connects and pays once on " + name);
                player.gameMode.useItemOn(player, level, cutter, InteractionHand.OFF_HAND, hit);
                helper.assertTrue(spec.activeFaces(level.getBlockState(pos)) == 0
                                && cutter.getDamageValue() == damage + 2, "offhand disconnects on " + name);
            }
        } finally {
            player.discard();
        }
        helper.succeed();
    }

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
    public static void connectorToolPreviewsReadEachRegisteredFace(GameTestHelper helper) {
        ItemStack wrench = GTToolHelper.displayTool(GTToolType.WRENCH);
        ItemStack cutter = GTToolHelper.displayTool(GTToolType.WIRE_CUTTER);
        checkPreviewFaces(helper, "pipe_tiny_steel", wrench, ConnectionKind.FLUID);
        checkPreviewFaces(helper, "item_pipe_medium_brass", wrench, ConnectionKind.ITEM);
        checkPreviewFaces(helper, "axle_steel_2", wrench, ConnectionKind.AXLE);
        checkPreviewFaces(helper, "wire_02_copper", cutter, ConnectionKind.ELECTRIC);
        checkPreviewFaces(helper, "laser_fiber_wire", cutter, ConnectionKind.LASER);
        checkPreviewFaces(helper, "wire_01_redalloy", cutter, ConnectionKind.REDSTONE);
        checkPreviewFaces(helper, "logistics_wire", cutter, ConnectionKind.LOGISTICS);
        helper.succeed();
    }

    private static void checkPreviewFaces(GameTestHelper helper, String id, ItemStack tool, ConnectionKind kind) {
        var block = block(id);
        var closed = block.defaultBlockState();
        var preview = ToolInteractions.preview(closed, tool);
        helper.assertTrue(preview != null && preview.connection() == kind, "tool declares " + kind + " for " + id);
        helper.assertTrue(preview.activeFaces(closed) == 0, id + " starts with no active faces");
        for (Direction face : Direction.values()) {
            var property = (BooleanProperty) block.getStateDefinition().getProperty(face.getName());
            var open = closed.setValue(property, true);
            helper.assertTrue(preview.activeFaces(open) == (1 << face.ordinal()), id + " highlights only " + face);
        }
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void axleWrenchChecksBothEndsBeforeChangingEitherFace(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos first = at(helper, 2, 1, 2);
        BlockPos second = first.east();
        var axle = block("axle_steel_2").defaultBlockState();
        var west = axle.setValue(AxleBlock.WEST, true);
        var north = axle.setValue(AxleBlock.NORTH, true);
        var east = axle.setValue(AxleBlock.EAST, true);
        level.setBlockAndUpdate(first, west);
        level.setBlockAndUpdate(second, north);

        var wrench = GTToolHelper.displayTool(GTToolType.WRENCH);
        var player = mockPlayer(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, wrench);
        var preview = ToolInteractions.preview(west, wrench);
        helper.assertTrue(preview != null && preview.allows(west, Direction.EAST),
                "the clicked axle alone can extend straight to the east");
        helper.assertFalse(preview.allows(west, Direction.UP), "a turn on the clicked axle is rejected");
        helper.assertFalse(ToolInteractions.canApply(preview, west, level, first, player, wrench, Direction.EAST),
                "the preview rejects a turn on the neighboring axle");
        clickWithTool(helper, first, Direction.EAST, wrench);
        helper.assertTrue(level.getBlockState(first) == west && level.getBlockState(second) == north,
                "the rejected wrench click preserves both axles' faces");

        level.setBlockAndUpdate(second, east);
        helper.assertTrue(ToolInteractions.canApply(preview, west, level, first, player, wrench, Direction.EAST),
                "the preview allows the shared face when both axles are aligned");
        helper.assertTrue(clickWithTool(helper, first, Direction.EAST, wrench), "the wrench handles the aligned pair");
        var straight = west.setValue(AxleBlock.EAST, true);
        helper.assertTrue(level.getBlockState(first) == straight && level.getBlockState(second) == straight,
                "the click opens both sides of the seam and preserves the far ends");
        clear(helper, first, second);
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

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void pipeHarvestUsesMaterialToolAndWrenchQuality(GameTestHelper helper) {
        Player player = mockPlayer(helper);
        player.setOnGround(true);
        var level = helper.getLevel();
        BlockPos pos = at(helper, 1, 1, 1);
        var wood = (FluidPipeBlock) block("pipe_medium_wood");
        var rubber = (FluidPipeBlock) block("pipe_medium_rubber");
        checkSoftPipeTool(helper, player, pos, wood, new ItemStack(Items.IRON_AXE));
        checkSoftPipeTool(helper, player, pos, rubber, new ItemStack(Items.SHEARS));

        ItemStack wrench = GTToolItem.create(GTToolType.WRENCH, GT6Materials.Compounds.Brass, GT6Materials.Woods.Spruce);
        player.setItemInHand(InteractionHand.MAIN_HAND, wrench);
        var brass = block("item_pipe_medium_brass").defaultBlockState();
        var hard = block("item_pipe_medium_vibranium_silver").defaultBlockState();
        helper.assertTrue(brass.canHarvestBlock(level, pos, player)
                && brass.getDestroyProgress(player, level, pos) > 0,
                "a brass wrench mines a brass item pipe");
        helper.assertFalse(hard.canHarvestBlock(level, pos, player),
                "a brass wrench cannot harvest the higher-quality pipe");
        helper.assertTrue(hard.getDestroyProgress(player, level, pos) == 0,
                "an underqualified wrench makes no mining progress");
        helper.succeed();
    }

    private static void checkSoftPipeTool(GameTestHelper helper, Player player, BlockPos pos,
                                          MaterialPipeBlock pipe, ItemStack tool) {
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        var state = pipe.defaultBlockState();
        var level = helper.getLevel();
        float speed = tool.getDestroySpeed(state) / state.getDestroySpeed(level, pos) / 30.0F;
        helper.assertTrue(state.canHarvestBlock(level, pos, player)
                && state.getDestroyProgress(player, level, pos) == speed,
                "the matching vanilla tool harvests the pipe at its tool speed");
        helper.assertFalse(ElectricWrenchHarvest.target(state), "wood and rubber are excluded from electric wrench targets");
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void pipePlacedAgainstAChestLinksTheClickFace(GameTestHelper helper) {
        BlockPos chest = at(helper, 1, 1, 1);
        helper.getLevel().setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
        BlockPos pipe = chest.above();

        helper.assertTrue(place(helper, chest, Direction.UP, "item_pipe_medium_electrum"),
                "the pipe item is placed against the chest");
        helper.assertTrue(connected(helper, pipe, ItemPipeBlock.DOWN),
                "a pipe placed against an item container connects the face it was placed on");
        clear(helper, chest, pipe);
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void fluidPipePlacedAgainstATankLinksTheClickFace(GameTestHelper helper) {
        BlockPos tank = at(helper, 1, 1, 3);
        helper.getLevel().setBlockAndUpdate(tank, block("drum_bronze").defaultBlockState());
        BlockPos pipe = tank.above();

        helper.assertTrue(place(helper, tank, Direction.UP, "pipe_medium_steel"),
                "the fluid pipe item is placed against the tank");
        helper.assertTrue(connected(helper, pipe, FluidPipeBlock.DOWN),
                "a fluid pipe placed against a fluid container connects the face it was placed on");
        clear(helper, tank, pipe);
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void pipePlacedBetweenTwoClosedPipesLinksOnlyTheClickedPair(GameTestHelper helper) {
        String item = "item_pipe_medium_electrum";
        BlockPos clicked = at(helper, 1, 1, 2);
        BlockPos middle = clicked.east();
        BlockPos other = middle.east();
        helper.getLevel().setBlockAndUpdate(clicked, block(item).defaultBlockState());
        helper.getLevel().setBlockAndUpdate(other, block(item).defaultBlockState());

        helper.assertTrue(place(helper, clicked, Direction.EAST, item), "the middle pipe places against the first pipe");
        helper.assertTrue(connected(helper, clicked, ItemPipeBlock.EAST) && connected(helper, middle, ItemPipeBlock.WEST),
                "the placed pipe and the clicked neighbor open their shared faces");
        helper.assertFalse(connected(helper, middle, ItemPipeBlock.EAST) || connected(helper, other, ItemPipeBlock.WEST),
                "the second neighbor and the placed pipe keep their shared faces closed");
        clear(helper, clicked, middle, other);
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void installedCoversBlockLaterSameFamilyPipePlacement(GameTestHelper helper) {
        BlockPos itemPos = at(helper, 1, 1, 1);
        BlockPos fluidPos = at(helper, 1, 1, 3);
        checkCoveredPipePlacement(helper, itemPos, "item_pipe_medium_electrum", "item_filter",
                ItemPipeBlock.EAST, ItemPipeBlock.WEST);
        checkCoveredPipePlacement(helper, fluidPos, "pipe_medium_steel", "pressure_value",
                FluidPipeBlock.EAST, FluidPipeBlock.WEST);
        clear(helper, itemPos, itemPos.east(), fluidPos, fluidPos.east());
    }

    private static void checkCoveredPipePlacement(GameTestHelper helper, BlockPos pos, String pipeId, String coverId,
            BooleanProperty east, BooleanProperty west) {
        var level = helper.getLevel();
        level.setBlockAndUpdate(pos, block(pipeId).defaultBlockState());
        var host = (PipeCoverHost) level.getBlockEntity(pos);
        var cover = new ItemStack(BuiltInRegistries.ITEM.get(id(coverId)));
        helper.assertTrue(host.attachCover(Direction.EAST, cover), "the cover attaches on an open face");
        helper.assertTrue(place(helper, pos, Direction.EAST, pipeId), "the second pipe can be placed");
        helper.assertFalse(connected(helper, pos, east) || connected(helper, pos.east(), west),
                "neither pipe opens across the covered seam");

        level.setBlockAndUpdate(pos.east(), Blocks.AIR.defaultBlockState());
        helper.assertFalse(host.removeCover(Direction.EAST).isEmpty(), "the cover can be removed");
        helper.assertTrue(place(helper, pos, Direction.EAST, pipeId), "the second pipe can be placed again");
        helper.assertTrue(connected(helper, pos, east) && connected(helper, pos.east(), west),
                "the same placement connects both faces after cover removal");
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void hopperPlacedFacingAPipeLinksThatFace(GameTestHelper helper) {
        BlockPos pipe = at(helper, 2, 1, 1);
        helper.getLevel().setBlockAndUpdate(pipe, block("item_pipe_medium_electrum").defaultBlockState());

        helper.assertTrue(place(helper, pipe, Direction.EAST, "hopper_bronze"),
                "the hopper is placed against the pipe");
        helper.assertTrue(helper.getLevel().getBlockState(pipe.east())
                        .getValue(net.minecraft.world.level.block.DirectionalBlock.FACING) == Direction.WEST,
                "the hopper turns its nozzle toward the pipe");
        helper.assertTrue(connected(helper, pipe, ItemPipeBlock.EAST),
                "a hopper placed with its nozzle on a pipe connects that pipe face");
        clear(helper, pipe, pipe.east());
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void queueHopperPlacedFacingAPipeLinksThatFace(GameTestHelper helper) {
        BlockPos pipe = at(helper, 4, 1, 1);
        helper.getLevel().setBlockAndUpdate(pipe, block("item_pipe_medium_electrum").defaultBlockState());

        helper.assertTrue(place(helper, pipe, Direction.NORTH, "queue_hopper_lead"),
                "the queue hopper is placed against the pipe");
        helper.assertTrue(connected(helper, pipe, ItemPipeBlock.NORTH),
                "a queue hopper placed with its nozzle on a pipe connects that pipe face");
        clear(helper, pipe, pipe.north());
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void logisticsBusPreviewMatchesAttachmentOnOpenAndClosedFaces(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = at(helper, 2, 1, 2);
        var state = block("logistics_wire").defaultBlockState();
        level.setBlockAndUpdate(pos, state.setValue(logisticsProp(Direction.EAST), true));
        level.setBlockAndUpdate(pos.east(), state.setValue(logisticsProp(Direction.WEST), true));
        var wire = (LogisticsWireBlockEntity) level.getBlockEntity(pos);
        var covers = wire.logisticsCovers();
        var player = TestGameCompat.serverPlayer(level, "bus-grid", GameType.SURVIVAL);
        try {
            var bus = new ItemStack(BuiltInRegistries.ITEM.get(id("filtered_logistics_import_bus_item")), 3);
            player.setItemInHand(InteractionHand.MAIN_HAND, bus);
            player.setShiftKeyDown(true);
            helper.assertTrue(!wire.canLogistics(Direction.WEST) && wire.canLogistics(Direction.EAST),
                    "the west face must be disconnected and the east face connected");
            for (var side : List.of(Direction.WEST, Direction.EAST)) {
                helper.assertTrue(CoverPlacement.canPlace(level, pos, side, bus), "bus preview refused " + side);
                var hit = new BlockHitResult(Vec3.atLowerCornerOf(pos).add(
                        side == Direction.WEST ? .125 : .875, .5, 0), Direction.NORTH, pos, false);
                int count = bus.getCount();
                helper.assertTrue(player.gameMode.useItemOn(player, level, bus, InteractionHand.MAIN_HAND, hit).consumesAction()
                                && covers.get(side).is(bus.getItem()) && bus.getCount() == count - 1,
                        "bus placement disagrees with preview on " + side);
                helper.assertFalse(CoverPlacement.canPlace(level, pos, side, bus) || covers.attach(side, bus),
                        "another bus cannot occupy " + side);
            }
            helper.assertFalse(wire.canLogistics(Direction.EAST) || connected(helper, pos.east(), logisticsProp(Direction.WEST)),
                    "installing a bus must still disconnect both ends");
            helper.assertTrue(wire.attachCover(Direction.NORTH, new ItemStack(BuiltInRegistries.ITEM.get(id("panel_wood"))))
                            && !CoverPlacement.canPlace(level, pos, Direction.NORTH, bus)
                            && !covers.attach(Direction.NORTH, bus),
                    "an ordinary panel also occupies the face");
        } finally {
            player.discard();
        }
        clear(helper, pos, pos.east());
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void wireCutterConnectsAndDisconnectsAdjacentLogisticsWires(GameTestHelper helper) {
        BlockPos first = at(helper, 1, 1, 2);
        BlockPos second = first.east();
        helper.getLevel().setBlockAndUpdate(first, block("logistics_wire").defaultBlockState());
        helper.getLevel().setBlockAndUpdate(second, block("logistics_wire").defaultBlockState());

        helper.assertFalse(connected(helper, first, logisticsProp(Direction.EAST)),
                "adjacent logistics wires start disconnected on the shared face");
        helper.assertFalse(connected(helper, second, logisticsProp(Direction.WEST)),
                "adjacent neighbor wire starts disconnected on the opposite face");

        ItemStack cutter = GTToolHelper.displayTool(GTToolType.WIRE_CUTTER);
        helper.assertTrue(clickWithTool(helper, first, Direction.EAST, cutter),
                "wire cutter connects two disconnected adjacent logistics wires");
        helper.assertTrue(connected(helper, first, logisticsProp(Direction.EAST)),
                "clicked logistics wire opens its face toward the neighbor wire");
        helper.assertTrue(connected(helper, second, logisticsProp(Direction.WEST)),
                "neighbor logistics wire opens its opposite face synchronously");
        helper.assertTrue(helper.getLevel().getBlockEntity(first) instanceof LogisticsWireBlockEntity firstWire
                        && firstWire.canLogistics(Direction.EAST),
                "clicked wire reports open logistics connectivity after connecting");
        helper.assertTrue(helper.getLevel().getBlockEntity(second) instanceof LogisticsWireBlockEntity secondWire
                        && secondWire.canLogistics(Direction.WEST),
                "neighbor wire reports open logistics connectivity after connecting");

        helper.assertTrue(clickWithTool(helper, first, Direction.EAST, cutter),
                "clicking the connected face again with a wire cutter disconnects both wires");
        helper.assertFalse(connected(helper, first, logisticsProp(Direction.EAST)),
                "clicked logistics wire closes its face when disconnected");
        helper.assertFalse(connected(helper, second, logisticsProp(Direction.WEST)),
                "neighbor logistics wire closes its opposite face when disconnected");
        clear(helper, first, second);
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void wireCutterRespectsLogisticsCoversAndSolidBlocks(GameTestHelper helper) {
        BlockPos solid = at(helper, 1, 1, 4);
        BlockPos first = solid.east();
        BlockPos second = first.east();
        helper.getLevel().setBlockAndUpdate(solid, Blocks.STONE.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(first, block("logistics_wire").defaultBlockState());
        helper.getLevel().setBlockAndUpdate(second, block("logistics_wire").defaultBlockState());

        var secondEntity = helper.getLevel().getBlockEntity(second);
        helper.assertTrue(secondEntity instanceof LogisticsWireBlockEntity, "neighbor logistics wire has block entity");
        LogisticsWireBlockEntity secondWire = (LogisticsWireBlockEntity) secondEntity;
        var level = helper.getLevel();
        var state = level.getBlockState(first);
        ItemStack cutter = GTToolHelper.displayTool(GTToolType.WIRE_CUTTER);
        var player = mockPlayer(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, cutter);
        var preview = ToolInteractions.preview(state, cutter);
        helper.assertTrue(preview != null && ToolInteractions.canApply(preview, state, level, first, player, cutter, Direction.EAST),
                "the cutter preview allows opening toward an uncovered logistics wire");
        helper.assertFalse(ToolInteractions.canApply(preview, state, level, first, player, cutter, Direction.WEST),
                "the cutter preview refuses to open toward stone");
        ItemStack bus = new ItemStack(BuiltInRegistries.ITEM.get(id("generic_logistics_import_bus")));
        helper.assertTrue(secondWire.logisticsCovers().attach(Direction.WEST, bus),
                "logistics cover attaches to the neighbor wire face");

        helper.assertFalse(ToolInteractions.canApply(preview, state, level, first, player, cutter, Direction.EAST),
                "the cutter preview refuses the same wire face after fitting a logistics cover");
        helper.assertFalse(clickWithTool(helper, first, Direction.EAST, cutter),
                "wire cutter refuses to connect across a neighbor logistics cover");
        helper.assertFalse(connected(helper, first, logisticsProp(Direction.EAST)),
                "blocked connection keeps the clicked face closed");
        helper.assertFalse(connected(helper, second, logisticsProp(Direction.WEST)),
                "blocked connection keeps the covered neighbor face closed");

        helper.assertFalse(clickWithTool(helper, first, Direction.WEST, cutter),
                "wire cutter refuses to connect into an unrelated solid block");
        helper.assertFalse(connected(helper, first, logisticsProp(Direction.WEST)),
                "refused solid-block connection keeps the wire face closed");
        clear(helper, solid, first, second);
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void shutterCoverBlocksAndDisconnectsLogisticsWires(GameTestHelper helper) {
        BlockPos first = at(helper, 1, 1, 2);
        BlockPos second = first.east();
        helper.getLevel().setBlockAndUpdate(first, block("logistics_wire").defaultBlockState());
        helper.getLevel().setBlockAndUpdate(second, block("logistics_wire").defaultBlockState());

        var secondEntity = helper.getLevel().getBlockEntity(second);
        helper.assertTrue(secondEntity instanceof gregtech.content.cover.PanelCoverHost,
                "neighbor logistics wire accepts panel covers");
        var secondHost = (gregtech.content.cover.PanelCoverHost) secondEntity;
        ItemStack shutter = new ItemStack(BuiltInRegistries.ITEM.get(id("shutter_cover")));
        gregtech.content.cover.CoverStackData.putBoolean(shutter, "gt.cover.inverted", true);
        helper.assertTrue(secondHost.attachCover(Direction.WEST, shutter.copy()) && secondHost.panels().shuttered(Direction.WEST),
                "closed shutter cover attaches to the neighbor wire face");

        ItemStack cutter = GTToolHelper.displayTool(GTToolType.WIRE_CUTTER);
        helper.assertFalse(clickWithTool(helper, first, Direction.EAST, cutter),
                "wire cutter refuses to connect across a closed shutter cover");
        helper.assertFalse(connected(helper, first, logisticsProp(Direction.EAST)),
                "shuttered seam keeps clicked wire face closed");
        helper.assertFalse(connected(helper, second, logisticsProp(Direction.WEST)),
                "shuttered seam keeps covered neighbor wire face closed");

        helper.getLevel().setBlockAndUpdate(second, Blocks.AIR.defaultBlockState());
        var firstEntity = helper.getLevel().getBlockEntity(first);
        helper.assertTrue(firstEntity instanceof gregtech.content.cover.PanelCoverHost,
                "first wire accepts panel covers");
        var firstHost = (gregtech.content.cover.PanelCoverHost) firstEntity;
        helper.assertTrue(firstHost.attachCover(Direction.EAST, shutter.copy()) && firstHost.panels().shuttered(Direction.EAST),
                "closed shutter cover attaches to the first wire face");
        helper.assertTrue(place(helper, first, Direction.EAST, "logistics_wire"),
                "placing a wire against a shuttered wire places the block");
        helper.assertFalse(connected(helper, first, logisticsProp(Direction.EAST)),
                "placing against a shuttered wire does not open the covered face");
        helper.assertFalse(connected(helper, second, logisticsProp(Direction.WEST)),
                "newly placed wire does not open into a shuttered face");

        firstHost.removeCover(Direction.EAST);
        helper.assertTrue(clickWithTool(helper, first, Direction.EAST, cutter),
                "removing the shutter lets the wire cutter connect both wires");
        helper.assertTrue(connected(helper, first, logisticsProp(Direction.EAST))
                        && connected(helper, second, logisticsProp(Direction.WEST)),
                "both wires open before re-attaching a closed shutter");
        helper.assertTrue(firstHost.attachCover(Direction.EAST, shutter.copy()) && firstHost.panels().shuttered(Direction.EAST),
                "re-attaching a closed shutter closes cleanly");
        helper.assertFalse(connected(helper, first, logisticsProp(Direction.EAST)),
                "attaching a closed shutter disconnects the host wire face");
        helper.assertFalse(connected(helper, second, logisticsProp(Direction.WEST)),
                "attaching a closed shutter disconnects the neighbor wire face");
        clear(helper, first, second);
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 100)
    public static void logisticsWirePlacedOnSolidGroundStaysDisconnectedDownward(GameTestHelper helper) {
        BlockPos stone = at(helper, 2, 1, 2);
        BlockPos wire = stone.above();
        helper.getLevel().setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());

        helper.assertTrue(place(helper, stone, Direction.UP, "logistics_wire"),
                "logistics wire places on top of solid stone ground");
        helper.assertFalse(connected(helper, wire, logisticsProp(Direction.DOWN)),
                "logistics wire placed against stone ground never opens its downward face");
        clear(helper, stone, wire);
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void axlePlacementSnapshotReplayDoesNotMisconnectCrossAxis(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos floor = at(helper, 2, 0, 2);
        BlockPos target = floor.above();
        BlockPos eastAxle = target.east();
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        var axleState = block("axle_steel_2").defaultBlockState();
        level.setBlockAndUpdate(eastAxle, axleState.setValue(AxleBlock.WEST, true));

        // Simulate Forge/NeoForge BlockSnapshot capture and post-place onPlace(AIR) replay.
        level.captureBlockSnapshots = true;
        boolean placed;
        try {
            placed = place(helper, floor, Direction.UP, "axle_steel_2");
        } finally {
            level.captureBlockSnapshots = false;
            level.capturedBlockSnapshots.clear();
        }
        helper.assertTrue(placed, "axle places on stone under snapshot capture");
        level.getBlockState(target).onPlace(level, target, Blocks.AIR.defaultBlockState(), false);
        for (Direction side : Direction.values()) {
            helper.assertFalse(
                    connected(helper, target, AxleBlock.propFor(side)),
                    "snapshot replay must not auto-connect cross-axis axle face " + side);
        }

        // Clicking a closed axle directly must still open both sides via ConnectorBlockItem.
        level.setBlockAndUpdate(target, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(eastAxle, axleState);
        helper.assertTrue(place(helper, eastAxle, Direction.WEST, "axle_steel_2"), "axle places against closed peer");
        helper.assertTrue(
                connected(helper, target, AxleBlock.propFor(Direction.EAST))
                        && connected(helper, eastAxle, AxleBlock.propFor(Direction.WEST)),
                "clicking a closed axle opens both sides along the clicked axis");
        clear(helper, floor, target, eastAxle);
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

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void laserFiberPlacementFollowsClickedFaceAndOpenNeighbors(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos floor = at(helper, 2, 0, 2);
        BlockPos second = floor.above();
        BlockPos first = second.west();
        var fiber = (LaserFiberBlock) block("laser_fiber_wire");
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(first, fiber.defaultBlockState());

        // Clicking ground beside a closed fiber must leave both fibers disconnected (GT6 TileEntityBase09Connector).
        helper.assertTrue(place(helper, floor, Direction.UP, "laser_fiber_wire"), "fiber places on stone ground");
        helper.assertFalse(
                connected(helper, second, ElectricWireBlock.propFor(Direction.WEST))
                        || connected(helper, first, ElectricWireBlock.propFor(Direction.EAST)),
                "ground-placed fiber does not connect to an adjacent closed fiber");

        // Clicking the closed fiber's face opens both sides.
        level.setBlockAndUpdate(second, Blocks.AIR.defaultBlockState());
        helper.assertTrue(place(helper, first, Direction.EAST, "laser_fiber_wire"), "fiber places against peer face");
        helper.assertTrue(
                connected(helper, second, ElectricWireBlock.propFor(Direction.WEST))
                        && connected(helper, first, ElectricWireBlock.propFor(Direction.EAST)),
                "clicking a closed fiber connects both the new fiber and its clicked peer");

        // Clicking ground beside an already-open fiber adopts that open face (symmetry healing).
        level.setBlockAndUpdate(second, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(first, fiber.defaultBlockState().setValue(ElectricWireBlock.EAST, true));
        helper.assertTrue(place(helper, floor, Direction.UP, "laser_fiber_wire"), "fiber places beside open peer");
        helper.assertTrue(
                connected(helper, second, ElectricWireBlock.propFor(Direction.WEST)),
                "ground-placed fiber adopts an adjacent fiber face that is already open toward it");

        // LU energy port: clicking ground beside the LU output stays disconnected, clicking the LU face connects,
        // and clicking a non-LU side stays disconnected.
        level.setBlockAndUpdate(second, Blocks.AIR.defaultBlockState());
        BlockPos sideFloor = first.north().below();
        BlockPos sideSlot = first.north();
        level.setBlockAndUpdate(sideFloor, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(
                first, block("flux_laser_lv").defaultBlockState().setValue(LaserConverterBlock.FACING, Direction.EAST));
        helper.assertTrue(place(helper, floor, Direction.UP, "laser_fiber_wire"), "fiber places beside LU port");
        helper.assertFalse(
                connected(helper, second, ElectricWireBlock.propFor(Direction.WEST)),
                "ground-placed fiber does not auto-connect to an adjacent LU port");
        level.setBlockAndUpdate(second, Blocks.AIR.defaultBlockState());
        helper.assertTrue(place(helper, first, Direction.EAST, "laser_fiber_wire"), "fiber places on LU port face");
        helper.assertTrue(
                connected(helper, second, ElectricWireBlock.propFor(Direction.WEST)),
                "clicking an LU output face connects the laser fiber");
        helper.assertTrue(place(helper, first, Direction.NORTH, "laser_fiber_wire"), "fiber places on non-LU face");
        helper.assertFalse(
                connected(helper, sideSlot, ElectricWireBlock.propFor(Direction.SOUTH)),
                "clicking a non-LU face of a laser converter does not connect the laser fiber");
        clear(helper, floor, first, second, sideFloor, sideSlot);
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

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void wirePlacementUsesClickedFaceAndFailedPlacementLeavesNoContext(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos first = at(helper, 2, 1, 2);
        BlockPos second = first.east();
        level.setBlockAndUpdate(first, block("wire_02_copper").defaultBlockState());

        helper.assertTrue(place(helper, first, Direction.EAST, "wire_02_copper"), "wire places against closed peer");
        helper.assertTrue(
                connected(helper, first, ElectricWireBlock.propFor(Direction.EAST))
                        && connected(helper, second, ElectricWireBlock.propFor(Direction.WEST)),
                "WireBlockItem exposes clicked face to open both wire ends");

        // Blocked placement against an occupied target must fail cleanly without leaking click context.
        BlockPos blocker = second.east();
        level.setBlockAndUpdate(blocker, Blocks.STONE.defaultBlockState());
        helper.assertFalse(place(helper, second, Direction.EAST, "pipe_tiny_steel"), "blocked pipe placement fails");
        helper.assertTrue(
                PlacementClickContext.clickedFace(level, blocker) == null,
                "failed placement leaves no stale PlacementClickContext on current thread");
        clear(helper, first, second, blocker);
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

    private static Player mockPlayer(GameTestHelper helper) {
        return TestGameCompat.mockPlayer(helper);
    }

    private static boolean clickWithTool(GameTestHelper helper, BlockPos pos, Direction face, ItemStack tool) {
        Player player = mockPlayer(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        Vec3 hit = Vec3.atCenterOf(pos).add(
                face.getStepX() * 0.5D, face.getStepY() * 0.5D, face.getStepZ() * 0.5D);
        BlockHitResult blockHit = new BlockHitResult(hit, face, pos, false);
        BlockState state = helper.getLevel().getBlockState(pos);
        return TestGameCompat.useItemOn(state, tool, helper.getLevel(), player, InteractionHand.MAIN_HAND, blockHit);
    }

    private static net.minecraft.world.level.block.state.properties.BooleanProperty logisticsProp(Direction side) {
        return PipeConnections.propFor(side);
    }

    /** Places {@code item} the way a player does: the item's own use-on path against {@code clicked}. */
    private static boolean place(GameTestHelper helper, BlockPos clicked, Direction face, String item) {
        Player player = mockPlayer(helper);
        player.setShiftKeyDown(true);
        BlockPos target = clicked.relative(face);
        Vec3 hit = Vec3.atCenterOf(clicked).add(
                face.getStepX() * 0.5D, face.getStepY() * 0.5D, face.getStepZ() * 0.5D);
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(id(item)));
        BlockPlaceContext context = new BlockPlaceContext(
                helper.getLevel(), player, InteractionHand.MAIN_HAND, stack,
                new BlockHitResult(hit, face, clicked, false));
        ((BlockItem) stack.getItem()).useOn(context);
        return helper.getLevel().getBlockState(target).is(BuiltInRegistries.BLOCK.get(id(item)));
    }

    private static boolean connected(GameTestHelper helper, BlockPos pos, net.minecraft.world.level.block.state.properties.BooleanProperty face) {
        BlockState state = helper.getLevel().getBlockState(pos);
        return state.hasProperty(face) && state.getValue(face);
    }

    private static net.minecraft.world.level.block.Block block(String path) {
        return BuiltInRegistries.BLOCK.get(id(path));
    }

    private static ResourceLocation id(String path) {
        return Mc.id("gt6ce", path);
    }

    private static BlockPos at(GameTestHelper helper, int x, int y, int z) {
        return helper.absolutePos(new BlockPos(x, y, z));
    }

    private static void clear(GameTestHelper helper, BlockPos... positions) {
        for (BlockPos pos : positions) {
            var entity = helper.getLevel().getBlockEntity(pos);
            if (entity instanceof net.minecraft.world.Container container) container.clearContent();
            helper.getLevel().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }
}
