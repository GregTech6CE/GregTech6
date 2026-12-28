package gregtech.content.block.tool;

import gregtech.api.material.*;
import gregtech.bridge.block.TooltipBlock;
import gregtech.content.tool.UtilityToolRules;
import gregtech.engine.GTWaterloggable;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * GT6 {@code MultiTileEntityScaffold}: unsupported ledges fall, while a ledge joined to a
 * vertically supported scaffold in a straight horizontal line remains in place. Design 0 is the
 * two-pixel ledge, 1 the capped frame, 2 the open frame, and 3 the legacy solid block.
 */
public final class ScaffoldBlock extends ShapedToolBlock implements SimpleWaterloggedBlock, TooltipBlock {
    public static final IntegerProperty DESIGN = IntegerProperty.create("design", 0, 3);
    private static final VoxelShape LEDGE = Block.box(0, 14, 0, 16, 16, 16);
    private static final VoxelShape LEDGE_SELECTION = Block.box(0, 10, 0, 16, 16, 16);
    private static final VoxelShape POSTS = Shapes.or(
                    Block.box(0, 0, 0, 2, 16, 2), Block.box(0, 0, 14, 2, 16, 16),
                    Block.box(14, 0, 0, 16, 16, 2), Block.box(14, 0, 14, 16, 16, 16))
            .optimize();
    private static final VoxelShape NORTH_FRAME =
            Shapes.or(POSTS, Block.box(0, 0, 0, 16, 16, 2)).optimize();
    private static final VoxelShape SOUTH_FRAME =
            Shapes.or(POSTS, Block.box(0, 0, 14, 16, 16, 16)).optimize();
    private static final VoxelShape EAST_FRAME =
            Shapes.or(POSTS, Block.box(14, 0, 0, 16, 16, 16)).optimize();
    private static final VoxelShape WEST_FRAME =
            Shapes.or(POSTS, Block.box(0, 0, 0, 2, 16, 16)).optimize();

    private final gregtech.api.material.GTMaterial material;

    public ScaffoldBlock(Properties properties) {
        this(gregtech.content.material.Materials.Steel, properties);
    }

    public ScaffoldBlock(gregtech.api.material.GTMaterial material, Properties properties) {
        // Design 1 collision depends on the walking entity (sneaking/height), so Forge must not
        // cache the no-entity shape during BlockState baking and reuse it for every player.
        super("scaffold", properties.dynamicShape());
        this.material = material;
        registerDefaultState(defaultBlockState().setValue(DESIGN, 1).setValue(GTWaterloggable.WATERLOGGED, false));
    }

    public gregtech.api.material.GTMaterial material() {
        return material;
    }

    /** Original scaffold inherits the facing-wrench row without extra instructions. */
    @Override
    public void appendTooltip(
            ItemStack stack,
            @org.jetbrains.annotations.Nullable BlockGetter level,
            List<net.minecraft.network.chat.Component> tooltip,
            net.minecraft.world.item.TooltipFlag flag) {
        gregtech.client.StorageBlockTooltips.facing(tooltip);
    }

    @Override
    public int tintRgb() {
        return material.getColor();
    }

    @Override
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
        BlockState state = super.getStateForPlacement(context);
        Direction face = context.getClickedFace();
        BlockPos pos = context.getClickedPos();
        int design = designAt(context.getLevel(), pos);
        if (design == 0) {
            Direction aligned = platformFacing(context.getLevel(), pos, face);
            if (aligned != null) {
                state = state.setValue(FACING, aligned);
            } else if (face.getAxis().isHorizontal()
                    && context.getPlayer() != null
                    && context.getPlayer().isShiftKeyDown()) {
                state = state.setValue(FACING, face);
            }
        } else if (face.getAxis().isVertical()) {
            BlockState anchor = context.getLevel().getBlockState(pos.relative(face.getOpposite()));
            if (isScaffold(anchor)) state = state.setValue(FACING, anchor.getValue(FACING));
        } else if (context.getPlayer() != null && context.getPlayer().isShiftKeyDown()) {
            state = state.setValue(FACING, face);
        }
        state = state.setValue(DESIGN, design);
        return GTWaterloggable.getStateForPlacement(state, context);
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return verticalSupport(level, pos) || groundConnection(level, pos);
    }

    private static boolean isScaffold(BlockState state) {
        return state.getBlock() instanceof ScaffoldBlock;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(GTWaterloggable.WATERLOGGED);
        super.createBlockStateDefinition(builder);
        builder.add(DESIGN);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moving) {
        super.onPlace(state, level, pos, oldState, moving);
        if (!level.isClientSide && !oldState.is(this)) level.scheduleTick(pos, this, 1);
    }

    @Override
    public void neighborChanged(
            BlockState state, Level level, BlockPos pos, Block neighbor, BlockPos neighborPos, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighbor, neighborPos, movedByPiston);
        if (!level.isClientSide) level.scheduleTick(pos, this, 1);
    }

    @Override
    public BlockState updateShape(
            BlockState state,
            Direction side,
            BlockState neighbor,
            net.minecraft.world.level.LevelAccessor level,
            BlockPos pos,
            BlockPos neighborPos) {
        GTWaterloggable.updateShape(state, level, pos);
        // Also called by chunk postprocessing for naturally generated scaffolds.
        level.scheduleTick(pos, this, 1);
        return super.updateShape(state, side, neighbor, level, pos, neighborPos);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        super.onRemove(state, level, pos, next, moving);
        if (!level.isClientSide && !isScaffold(next)) recheckSpans(level, pos);
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!state.is(this)) return;
        int design = designAt(level, pos);
        if (design == 0 && !groundConnection(level, pos)) {
            dropResources(state, level, pos);
            level.removeBlock(pos, false);
            return;
        }
        if (state.getValue(DESIGN) == design) return;
        level.setBlock(pos, state.setValue(DESIGN, design), Block.UPDATE_ALL);
        if (design == 0) recheckSpans(level, pos);
    }

    private static int designAt(LevelReader level, BlockPos pos) {
        return UtilityToolRules.scaffoldDesign(
                verticalSupport(level, pos), isScaffold(level.getBlockState(pos.above())));
    }

    private static boolean verticalSupport(LevelReader level, BlockPos pos) {
        var below = pos.mutable();
        BlockState support;
        do {
            below.move(Direction.DOWN);
            support = level.getBlockState(below);
        } while (isScaffold(support));
        return support.isSolidRender(level, below);
    }

    private static boolean groundConnection(LevelReader level, BlockPos pos) {
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (hasGroundSupport(level, pos, direction)) return true;
        }
        return false;
    }

    private static boolean hasGroundSupport(LevelReader level, BlockPos pos, Direction direction) {
        for (int distance = 1; distance < UtilityToolRules.SCAFFOLD_SEARCH; distance++) {
            BlockPos next = pos.relative(direction, distance);
            if (!isScaffold(level.getBlockState(next))) return false;
            if (verticalSupport(level, next)) return true;
        }
        return false;
    }

    private static @org.jetbrains.annotations.Nullable Direction platformFacing(
            LevelReader level, BlockPos pos, Direction clickedFace) {
        Direction clickedNeighbor = clickedFace.getAxis().isHorizontal() ? clickedFace.getOpposite() : null;
        if (clickedNeighbor != null && hasGroundSupport(level, pos, clickedNeighbor)) {
            Direction facing = lateralPlatformFacing(level, pos, clickedNeighbor);
            if (facing != null) return facing;
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (direction == clickedNeighbor || !hasGroundSupport(level, pos, direction)) continue;
            Direction facing = lateralPlatformFacing(level, pos, direction);
            if (facing != null) return facing;
        }
        if (clickedNeighbor != null) {
            Direction facing = lateralPlatformFacing(level, pos, clickedNeighbor);
            if (facing != null) return facing;
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (direction == clickedNeighbor) continue;
            Direction facing = lateralPlatformFacing(level, pos, direction);
            if (facing != null) return facing;
        }
        return null;
    }

    private static @org.jetbrains.annotations.Nullable Direction lateralPlatformFacing(
            LevelReader level, BlockPos pos, Direction direction) {
        BlockState neighbor = level.getBlockState(pos.relative(direction));
        return isScaffold(neighbor) && neighbor.getValue(DESIGN) == 0 ? neighbor.getValue(FACING) : null;
    }

    // A crossing may keep its perpendicular support and never notify the rest of the span.
    private static void recheckSpans(Level level, BlockPos pos) {
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            for (int distance = 1; distance < UtilityToolRules.SCAFFOLD_SEARCH; distance++) {
                BlockPos next = pos.relative(direction, distance);
                BlockState state = level.getBlockState(next);
                if (!isScaffold(state) || verticalSupport(level, next)) break;
                level.scheduleTick(next, state.getBlock(), 1);
            }
        }
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (gregtech.content.cover.CoverPlacement.toolFullSelection(state, context)) return Shapes.block();
        // GT6 selects the whole cube for the three structural designs, even though their
        // entity collision is hollow or passable. Extend the cantilever ledge outline down to
        // the bottom of its underside ribs while keeping collision at the two-pixel deck.
        return state.getValue(DESIGN) == 0 ? LEDGE_SELECTION : Shapes.block();
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        VoxelShape frame = collisionFrame(state.getValue(FACING));
        return switch (state.getValue(DESIGN)) {
            case 0 -> LEDGE;
            case 1 ->
                context instanceof EntityCollisionContext collision
                                && collision.getEntity() != null
                                && (collision.getEntity().isShiftKeyDown()
                                        || collision.getEntity().getY() < pos.getY() + 1)
                        ? frame
                        : Shapes.or(LEDGE, frame).optimize();
            case 2 -> frame;
            default -> Shapes.block();
        };
    }

    private static VoxelShape collisionFrame(Direction facing) {
        // FACING is the open front; the original scaffold's crossbars block the back.
        return switch (facing) {
            case NORTH -> SOUTH_FRAME;
            case SOUTH -> NORTH_FRAME;
            case EAST -> WEST_FRAME;
            case WEST -> EAST_FRAME;
            default -> Shapes.empty();
        };
    }

    @Override
    public boolean isScaffolding(BlockState state, LevelReader level, BlockPos pos, LivingEntity entity) {
        int design = state.getValue(DESIGN);
        return design == 1 || design == 2;
    }

    @Override
    public boolean isLadder(BlockState state, LevelReader level, BlockPos pos, LivingEntity entity) {
        return state.getValue(DESIGN) != 3;
    }

    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        return List.of(new ItemStack(this));
    }

    @Override
    public FluidState getFluidState(BlockState state) {
        return GTWaterloggable.getFluidState(state);
    }
}
