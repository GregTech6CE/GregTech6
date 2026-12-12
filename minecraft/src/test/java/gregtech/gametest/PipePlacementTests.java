package gregtech.gametest;

import gregtech.content.block.energy.AxleBlock;
import gregtech.content.block.energy.ElectricWireBlock;
import gregtech.content.block.energy.LaserFiberBlock;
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
import gregtech.engine.machine.PipeGeometry;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.engine.tool.ToolInteractionSpec.ConnectionKind;
import gregtech.engine.tool.ToolInteractions;
import gregtech.engine.transport.PipeConnections;
import gregtech.engine.transport.PlacementClickContext;
import java.util.Arrays;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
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
        clear(helper, floor, first, second);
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

    private static CompoundTag updateTag(BlockEntity be, HolderLookup.Provider lookup) {
//? if >=1.21.1 {
        /*return be.getUpdateTag(lookup);
*///?} else {
        return be.getUpdateTag();
//?}
    }

    private static void applyUpdateTag(BlockEntity be, CompoundTag tag, HolderLookup.Provider lookup) {
//? if >=1.21.1 {
        /*be.handleUpdateTag(tag, lookup);
*///?} else {
        be.handleUpdateTag(tag);
//?}
    }

    private static Player mockPlayer(GameTestHelper helper) {
//? if >=1.21.1 {
        /*return helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
*///?} else {
        return helper.makeMockPlayer();
//?}
    }

    private static boolean clickWithTool(GameTestHelper helper, BlockPos pos, Direction face, ItemStack tool) {
        Player player = mockPlayer(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        Vec3 hit = Vec3.atCenterOf(pos).add(
                face.getStepX() * 0.5D, face.getStepY() * 0.5D, face.getStepZ() * 0.5D);
        BlockHitResult blockHit = new BlockHitResult(hit, face, pos, false);
        BlockState state = helper.getLevel().getBlockState(pos);
//? if >=1.21.1 {
        /*return state.useItemOn(tool, helper.getLevel(), player, InteractionHand.MAIN_HAND, blockHit).consumesAction();
*///?} else {
        return state.use(helper.getLevel(), player, InteractionHand.MAIN_HAND, blockHit).consumesAction();
//?}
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
//? if >=1.21.1 {
        /*return ResourceLocation.fromNamespaceAndPath("gt6ce", path);
*///?} else {
        return new ResourceLocation("gt6ce", path);
//?}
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
