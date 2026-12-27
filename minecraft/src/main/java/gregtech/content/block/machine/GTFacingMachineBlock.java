package gregtech.content.block.machine;

import gregtech.bridge.block.GTHorizontalDirectionalBlock;
import gregtech.bridge.block.InteractableBlock;
import gregtech.engine.machine.GTMachineBlock;
import gregtech.engine.machine.MachineSpec;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.MachineRotationType;
import gregtech.engine.tool.ToolInteractionSpec;
import gregtech.engine.tool.ToolInteractionTarget;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Horizontal machine shell (GT6 {@code TileEntityBase09FacingSingle} placement).
 */
public abstract class GTFacingMachineBlock extends GTHorizontalDirectionalBlock
        implements GTMachineBlock, ToolInteractionTarget, InteractableBlock {
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private static final VoxelShape SHAPE = Shapes.block();

    private final MachineSpec spec;

    /** GT6 wrench rotation: click a face to rotate the machine front to that face. */
    @Override
    public InteractionResult useBlock(
            BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return MachineRotationType.handleWrench(
                        state, level, pos, player, hand, hit, FACING, MachineRotationType.HORIZONTAL)
                ? InteractionResult.sidedSuccess(level.isClientSide)
                : InteractionResult.PASS;
    }

    protected GTFacingMachineBlock(MachineSpec spec, Properties properties) {
        super(properties);
        this.spec = spec;
        registerDefaultState(
                defaultBlockState().setValue(FACING, Direction.NORTH).setValue(LIT, false));
    }

    public MachineSpec spec() {
        return spec;
    }

    /** A failing capability listener must not skip drops or native removal. */
    static void finishRemoval(Runnable... steps) {
        Throwable failure = null;
        for (var step : steps) {
            try {
                step.run();
            } catch (RuntimeException | Error cause) {
                if (failure == null) failure = cause;
                else if (failure != cause) failure.addSuppressed(cause);
            }
        }
        if (failure instanceof RuntimeException exception) throw exception;
        if (failure instanceof Error error) throw error;
    }

    public Direction getFrontFacing(BlockState state) {
        return state.getValue(FACING);
    }

    @Override
    public ToolInteractionSpec toolInteraction(BlockState state, ItemStack tool) {
        return GTToolHelper.isMachineWrench(tool)
                ? ToolInteractionSpec.facing(FACING, MachineRotationType.HORIZONTAL)
                : null;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState()
                .setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
        return state.getValue(LIT) ? 13 : 0;
    }

    protected ItemStack createMachineDrop(BlockState state, @Nullable BlockEntity entity) {
        return createMachineDrop(state);
    }
}
