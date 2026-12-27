package gregtech.content.block.energy;

import gregtech.api.addon.platform.EnergyBlock;
import gregtech.bridge.block.InteractableBlock;
import gregtech.content.cover.CoverConnections;
import gregtech.content.cover.CoveredBlock;
import gregtech.content.data.GregTechTags;
import gregtech.engine.GTWaterloggable;
import gregtech.engine.tool.*;
import gregtech.engine.transport.PlacementClickContext;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

/** Optical cable connections share the cutter interaction and overlay used by other connectors. */
public final class LaserFiberBlock extends CoveredBlock
        implements EntityBlock, ToolInteractionTarget, SimpleWaterloggedBlock, InteractableBlock {
    @Override
    public InteractionResult useBlock(
            BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        return ToolInteractions.use(state, level, pos, player, hand, hit)
                ? InteractionResult.sidedSuccess(level.isClientSide)
                : InteractionResult.PASS;
    }

    public LaserFiberBlock(Properties properties) {
        super(properties.noOcclusion(), false);
        var state = defaultBlockState();
        for (var property : ElectricWireBlock.CONNECTIONS) state = state.setValue(property, false);
        registerDefaultState(state.setValue(GTWaterloggable.WATERLOGGED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(GTWaterloggable.WATERLOGGED);
        builder.add(ElectricWireBlock.CONNECTIONS);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new gregtech.content.blockentity.energy.LaserFiberBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(
            Level level, BlockState state, net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        return !level.isClientSide && type == gregtech.content.registry.GTBlockEntities.LASER_FIBER.get()
                ? (world, pos, current, entity) ->
                        ((gregtech.content.blockentity.energy.LaserFiberBlockEntity) entity).rollTransferWindow()
                : null;
    }

    @Override
    public java.util.List<ItemStack> getDrops(
            BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder builder) {
        return java.util.List.of(new ItemStack(this));
    }

    @Override
    public ToolInteractionSpec toolInteraction(BlockState state, ItemStack tool) {
        return GTToolHelper.isWireCutter(tool)
                ? ToolInteractionSpec.connections(ToolInteractionSpec.ConnectionKind.LASER, ElectricWireBlock::propFor)
                : null;
    }

    private static boolean canConnectEnergyEndpoint(Level level, BlockPos neighbor, Direction faceOfNeighbor) {
        return level.getBlockEntity(neighbor) instanceof EnergyBlock energy
                && (energy.isEnergyAcceptingFrom(GregTechTags.Energy.LU, faceOfNeighbor, true)
                        || energy.isEnergyEmittingTo(GregTechTags.Energy.LU, faceOfNeighbor, true));
    }

    /**
     * GT6 {@code MultiTileEntityWireLaser} ({@code TileEntityBase09Connector#onPlaced}): connect the
     * explicitly clicked fiber or LU endpoint, then adopt adjacent fibers already open toward this cell.
     */
    private void connectOnPlace(Level level, BlockPos pos, BlockState state, @Nullable Direction clickedFace) {
        if (!state.is(this)) return;
        BlockState next = state;
        if (clickedFace != null) {
            Direction toNeighbor = clickedFace.getOpposite();
            BlockPos neighbor = pos.relative(toNeighbor);
            if (level.hasChunkAt(neighbor) && CoverConnections.canConnect(level, pos, toNeighbor)) {
                BlockState other = level.getBlockState(neighbor);
                if (other.getBlock() instanceof LaserFiberBlock) {
                    next = next.setValue(ElectricWireBlock.propFor(toNeighbor), true);
                    BooleanProperty opposite = ElectricWireBlock.propFor(clickedFace);
                    if (!other.getValue(opposite)) {
                        level.setBlockAndUpdate(neighbor, other.setValue(opposite, true));
                    }
                } else if (canConnectEnergyEndpoint(level, neighbor, clickedFace)) {
                    next = next.setValue(ElectricWireBlock.propFor(toNeighbor), true);
                }
            }
        }
        for (Direction side : Direction.values()) {
            BlockPos neighbor = pos.relative(side);
            if (!level.hasChunkAt(neighbor) || !CoverConnections.canConnect(level, pos, side)) continue;
            BlockState other = level.getBlockState(neighbor);
            if (other.getBlock() instanceof LaserFiberBlock
                    && other.getValue(ElectricWireBlock.propFor(side.getOpposite()))) {
                next = next.setValue(ElectricWireBlock.propFor(side), true);
            }
        }
        if (next != state) level.setBlockAndUpdate(pos, next);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (level.isClientSide || old.is(this) || PlacementClickContext.isPlacing(level, pos)) return;
        connectOnPlace(level, pos, state, null);
    }

    @Override
    public void setPlacedBy(
            Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        connectOnPlace(level, pos, level.getBlockState(pos), PlacementClickContext.clickedFace(level, pos));
    }

    @Override
    protected VoxelShape baseShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        if (context instanceof EntityCollisionContext entity
                && entity.getEntity() instanceof Player player
                && GTToolHelper.isWireCutter(player.getMainHandItem())) return Shapes.block();
        var shape = Block.box(6, 6, 6, 10, 10, 10);
        for (var side : Direction.values())
            if (state.getValue(ElectricWireBlock.propFor(side)))
                shape = Shapes.or(
                        shape,
                        Block.box(
                                side == Direction.WEST ? 0 : 6,
                                side == Direction.DOWN ? 0 : 6,
                                side == Direction.NORTH ? 0 : 6,
                                side == Direction.EAST ? 16 : 10,
                                side == Direction.UP ? 16 : 10,
                                side == Direction.SOUTH ? 16 : 10));
        return shape;
    }

    @Override
    protected VoxelShape baseCollisionShape(
            BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return baseShape(state, world, pos, CollisionContext.empty());
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return GTWaterloggable.getStateForPlacement(super.getStateForPlacement(context), context);
    }

    @Override
    public BlockState updateShape(
            BlockState state,
            Direction side,
            BlockState neighbor,
            LevelAccessor level,
            BlockPos pos,
            BlockPos neighborPos) {
        GTWaterloggable.updateShape(state, level, pos);
        return super.updateShape(state, side, neighbor, level, pos, neighborPos);
    }

    @Override
    public FluidState getFluidState(BlockState state) {
        return GTWaterloggable.getFluidState(state);
    }
}
