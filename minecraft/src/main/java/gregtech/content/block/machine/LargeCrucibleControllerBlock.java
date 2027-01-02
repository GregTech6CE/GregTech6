package gregtech.content.block.machine;

import gregtech.bridge.block.InteractableBlock;
import gregtech.bridge.block.TooltipBlock;
import gregtech.content.blockentity.machine.LargeCrucibleControllerBlockEntity;
import gregtech.content.cover.CoveredBlock;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.content.registry.GTBlockEntities;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Large Crucible multiblock controller. 3x3x3 hollow of crucible wall blocks, HU-powered.
 *  27x capacity of single-block crucible. */
public class LargeCrucibleControllerBlock extends CoveredBlock
        implements gregtech.engine.multiblock.StructurePreviewSource, TooltipBlock, InteractableBlock {
    @Override
    protected void baseStepOn(Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.Entity entity) {
        if (!level.isClientSide
                && !entity.isSpectator()
                && entity instanceof net.minecraft.world.entity.LivingEntity
                && level.getBlockEntity(pos) instanceof LargeCrucibleControllerBlockEntity crucible)
            gregtech.util.GTEntityHelper.applyTemperatureDamage(entity, crucible.getTemperature());
        super.baseStepOn(level, pos, state, entity);
    }

    private final gregtech.content.multiblock.LargeCrucibleSpecs.Variant variant;

    /** A formed vessel keeps a solid floor but stops supporting blocks on its open mouth. */
    private static final VoxelShape FORMED_SUPPORT_SHAPE = Shapes.box(0.0D, 0.0D, 0.0D, 1.0D, 15.0D / 16.0D, 1.0D);

    public LargeCrucibleControllerBlock() {
        this(
                gregtech.content.multiblock.LargeCrucibleSpecs.LEGACY,
                Properties.of().strength(5.0F, 10.0F).sound(SoundType.STONE).requiresCorrectToolForDrops());
    }

    public LargeCrucibleControllerBlock(Properties properties) {
        this(gregtech.content.multiblock.LargeCrucibleSpecs.LEGACY, properties);
    }

    public LargeCrucibleControllerBlock(
            gregtech.content.multiblock.LargeCrucibleSpecs.Variant variant, Properties properties) {
        super(properties);
        this.variant = variant;
        registerDefaultState(stateDefinition.any().setValue(MultiblockPortBlock.CRUCIBLE_FORMED, false));
    }

    public gregtech.content.multiblock.LargeCrucibleSpecs.Variant variant() {
        return variant;
    }

    // GT6 MultiTileEntityCrucible disables every valid side, so no wrench rotation exists.
    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(MultiblockPortBlock.CRUCIBLE_FORMED);
    }

    @Override
    public net.minecraft.world.level.block.RenderShape getRenderShape(BlockState state) {
        return state.getValue(MultiblockPortBlock.CRUCIBLE_FORMED)
                ? net.minecraft.world.level.block.RenderShape.INVISIBLE
                : net.minecraft.world.level.block.RenderShape.MODEL;
    }

    /** Vanilla fire asks this shape for the top support, so a formed mouth accepts no flame. */
    @Override
    protected VoxelShape baseSupportShape(BlockState state, BlockGetter level, BlockPos pos) {
        return state.getValue(MultiblockPortBlock.CRUCIBLE_FORMED)
                ? FORMED_SUPPORT_SHAPE
                : super.baseSupportShape(state, level, pos);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(@NotNull BlockPos pos, @NotNull BlockState state) {
        return MachineDefinition.finish(new LargeCrucibleControllerBlockEntity(pos, state));
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, @NotNull BlockState state, @NotNull BlockEntityType<T> type) {
        return MachineDefinition.serverTicker(level, type, GTBlockEntities.LARGE_CRUCIBLE.get());
    }

    @Override
    public void appendTooltip(
            @NotNull ItemStack stack,
            @Nullable BlockGetter level,
            @NotNull List<Component> tooltip,
            @NotNull TooltipFlag flag) {
        gregtech.client.CrucibleTooltips.appendLargeCrucible(variant.crucible(), tooltip);
    }

    @Override
    protected void baseOnRemove(
            net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.Level level,
            net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState next,
            boolean moving) {
        MachineRemoval.drop(
                state,
                level,
                pos,
                next,
                LargeCrucibleControllerBlockEntity.class,
                () -> level.updateNeighbourForOutputSignal(pos, this),
                () -> super.baseOnRemove(state, level, pos, next, moving));
    }

    @Override
    public InteractionResult useBlock(
            BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (gregtech.engine.tool.ToolInteractions.use(state, level, pos, player, hand, hit))
            return InteractionResult.sidedSuccess(level.isClientSide);
        LargeCrucibleControllerBlockEntity crucible =
                level.getBlockEntity(pos) instanceof LargeCrucibleControllerBlockEntity be ? be : null;
        InteractionResult result = InteractionResult.PASS;
        if (crucible != null)
            result = level.isClientSide
                    ? (crucible.canHandleUse(player, hand) ? InteractionResult.SUCCESS : InteractionResult.PASS)
                    : crucible.tryUse(player, hand, hit);
        if (result != InteractionResult.PASS) return result;
        if (state.getValue(MultiblockPortBlock.CRUCIBLE_FORMED) && hit.getDirection() == Direction.UP) {
            if (hand == InteractionHand.MAIN_HAND
                    && player.getItemInHand(hand).isEmpty()
                    && shouldYieldToOffHand(crucible, player)) {
                return InteractionResult.PASS;
            }
            // GT6's crucible consumes an unclaimed click on the open mouth instead of passing it on to
            // the held item, which would otherwise put a block or a fire into the hollow.
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }

    private static boolean shouldYieldToOffHand(@Nullable LargeCrucibleControllerBlockEntity crucible, Player player) {
        if (crucible == null) return false;
        return crucible.canHandleUse(player, InteractionHand.OFF_HAND)
                || gregtech.engine.machine.crucible.CrucibleContainerInteraction.handles(
                        player, player.getOffhandItem());
    }
}
