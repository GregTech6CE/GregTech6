package gregtech.content.block.energy;

import gregtech.bridge.block.InteractableBlock;
import gregtech.bridge.block.TooltipBlock;
import gregtech.client.WireTooltips;
import gregtech.content.blockentity.energy.ElectricWireBlockEntity;
import gregtech.content.cover.CoveredBlock;
import gregtech.engine.GTWaterloggable;
import gregtech.engine.energy.WireSpec;
import gregtech.engine.machine.PipeGeometry;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.ToolInteractionSpec;
import gregtech.engine.tool.ToolInteractionTarget;
import gregtech.engine.tool.ToolInteractions;
import gregtech.engine.transport.PlacementClickContext;
import gregtech.util.GTEntityHelper;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** GT6 electric wire block with pipe-style 6-way BooleanProperty connections and dynamic thickness. */
public class ElectricWireBlock extends CoveredBlock
        implements EntityBlock,
                SimpleWaterloggedBlock,
                gregtech.engine.energy.WireMaterialLike,
                PipeGeometry.WireConnectorGeometry,
                ToolInteractionTarget,
                TooltipBlock,
                InteractableBlock {
    @Override
    public InteractionResult useBlock(
            BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (ToolInteractions.use(state, level, pos, player, hand, hit)) {
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }

    public static final BooleanProperty UP = BooleanProperty.create("up");
    public static final BooleanProperty DOWN = BooleanProperty.create("down");
    public static final BooleanProperty NORTH = BooleanProperty.create("north");
    public static final BooleanProperty SOUTH = BooleanProperty.create("south");
    public static final BooleanProperty WEST = BooleanProperty.create("west");
    public static final BooleanProperty EAST = BooleanProperty.create("east");
    public static final BooleanProperty[] CONNECTIONS = {DOWN, UP, NORTH, SOUTH, WEST, EAST};

    private static final Map<Direction, BooleanProperty> DIR_TO_PROP = new EnumMap<>(Direction.class);

    static {
        DIR_TO_PROP.put(Direction.DOWN, DOWN);
        DIR_TO_PROP.put(Direction.UP, UP);
        DIR_TO_PROP.put(Direction.NORTH, NORTH);
        DIR_TO_PROP.put(Direction.SOUTH, SOUTH);
        DIR_TO_PROP.put(Direction.WEST, WEST);
        DIR_TO_PROP.put(Direction.EAST, EAST);
    }

    private final WireSpec spec;

    public ElectricWireBlock(WireSpec spec, Properties properties) {
        super(properties, false);
        this.spec = spec;
        BlockState def = defaultBlockState();
        for (BooleanProperty prop : CONNECTIONS) def = def.setValue(prop, false);
        registerDefaultState(def.setValue(GTWaterloggable.WATERLOGGED, false));
    }

    public WireSpec spec() {
        return spec;
    }

    @Override
    public double wireHalfThickness() {
        return spec.halfThickness();
    }

    @Override
    public boolean isConnected(BlockState state, Direction face) {
        return state.getValue(propFor(face));
    }

    public static BooleanProperty propFor(Direction dir) {
        return DIR_TO_PROP.get(dir);
    }

    @Override
    public ToolInteractionSpec toolInteraction(BlockState state, ItemStack tool) {
        return GTToolHelper.isWireCutter(tool)
                ? ToolInteractionSpec.connections(
                        ToolInteractionSpec.ConnectionKind.ELECTRIC, ElectricWireBlock::propFor)
                : null;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CONNECTIONS);
        builder.add(GTWaterloggable.WATERLOGGED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return GTWaterloggable.getStateForPlacement(defaultBlockState(), context);
    }

    /** Lighting must not load neighbouring chunks through the dynamic connection shape. */
    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return spec.halfThickness() < 8.0 && state.getFluidState().isEmpty();
    }

    @Override
    protected VoxelShape baseShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        if (ctx instanceof EntityCollisionContext entityCtx
                && entityCtx.getEntity() instanceof Player player
                && (GTToolHelper.isWireCutter(player.getMainHandItem())
                        || GTToolHelper.isWireCutter(player.getOffhandItem()))) {
            return Shapes.block();
        }
        return shapeFor(state, level, pos);
    }

    @Override
    protected VoxelShape baseCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return shapeFor(state, level, pos);
    }

    /** Core plus the local portion of each wire connection; no shape crosses into another cell. */
    private VoxelShape shapeFor(BlockState state, BlockGetter level, BlockPos pos) {
        double half = spec.halfThickness();
        double min = (8.0 - half) / 16.0;
        double max = (8.0 + half) / 16.0;
        VoxelShape shape = Shapes.box(min, min, min, max, max, max);
        for (Direction dir : Direction.values()) {
            if (!state.getValue(propFor(dir))) continue;
            double n = PipeGeometry.connectedWireHalfOf(level.getBlockState(pos.relative(dir)), dir);
            double[] box = gregtech.engine.machine.PipeGeometry.localArmBox(dir, half, n);
            if (box != null) shape = Shapes.or(shape, gregtech.engine.machine.PipeGeometry.boxShape(box));
        }
        return shape;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ElectricWireBlockEntity(pos, state);
    }

    /** Wires are driven by {@code ElectricNetworks}; no per-wire block entity tick exists. */
    @Nullable
    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(
            Level level, BlockState state, net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        return null;
    }

    @Override
    public void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (!spec().contactDamage()) return;
        if (level.isClientSide || !(entity instanceof LivingEntity living)) return;
        if (living.invulnerableTime > 0) return;
        if (!(level.getBlockEntity(pos) instanceof ElectricWireBlockEntity wire) || !wire.isConducting()) return;
        // GT6 MultiTileEntityWireElectric — a bare wire that carried current hurts whatever touches
        // it with UT.Entities.applyElectricityDamage(entity, mWattageLast), i.e. tierMax(wattage) * 4
        // with the lightning hazard suit, creative mode and the mob immunities exempt.
        GTEntityHelper.applyElectricityDamage(living, wire.lastWattage());
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        if (level.isClientSide || oldState.is(state.getBlock()) || PlacementClickContext.isPlacing(level, pos)) return;
        // Native onPlace may run before this wire's block entity is installed.
        // The BlockItem placement path finishes in setPlacedBy with the clicked face.
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof ElectricWireBlockEntity wire) wire.autoConnectOnPlace(null);
    }

    @Override
    public void setPlacedBy(
            Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        Direction face = PlacementClickContext.clickedFace(level, pos);
        if (level.getBlockEntity(pos) instanceof ElectricWireBlockEntity wire) wire.autoConnectOnPlace(face);
    }

    @Override
    public void appendTooltip(ItemStack stack, BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        WireTooltips.append(spec, tooltip);
    }

    @Override
    public FluidState getFluidState(BlockState state) {
        return GTWaterloggable.getFluidState(state);
    }

    /** Client: refresh dynamic-model neighbor sizes when an adjacent block changes. */
    @Override
    public net.minecraft.world.level.block.state.BlockState updateShape(
            net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.core.Direction dir,
            net.minecraft.world.level.block.state.BlockState neighborState,
            net.minecraft.world.level.LevelAccessor level,
            net.minecraft.core.BlockPos pos,
            net.minecraft.core.BlockPos neighborPos) {
        GTWaterloggable.updateShape(state, level, pos);
        if (level.isClientSide()) {
            net.minecraft.world.level.block.entity.BlockEntity be = level.getBlockEntity(pos);
            if (be != null) be.requestModelDataUpdate();
        }
        return state;
    }
}
