package gregtech.content.block.inventory;

import gregtech.api.material.*;
import gregtech.bridge.block.InteractableBlock;
import gregtech.bridge.block.TooltipBlock;
import gregtech.content.blockentity.inventory.SafeBlockEntity;
import gregtech.content.cover.CoveredDirectionalBlock;
import gregtech.engine.GTWaterloggable;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;

/** GT6 15-slot mechanical or key-controlled safe, with front-only GUI access. */
public class SafeBlock extends CoveredDirectionalBlock
        implements EntityBlock,
                SimpleWaterloggedBlock,
                gregtech.engine.tool.ToolInteractionTarget,
                TooltipBlock,
                InteractableBlock {
    @Override
    public InteractionResult useBlock(
            BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        // both hands fire use(); handling the off hand double-triggers
        // (insert+extract in one click, double withdrawals, armor swap-backs)
        if (hand == net.minecraft.world.InteractionHand.OFF_HAND) return InteractionResult.PASS;
        if (!(level.getBlockEntity(pos) instanceof SafeBlockEntity safe)) return InteractionResult.PASS;
        if (gregtech.engine.tool.ToolInteractions.use(state, level, pos, player, hand, hit))
            return InteractionResult.sidedSuccess(level.isClientSide);
        if (player.getItemInHand(hand).getItem() instanceof gregtech.content.item.GTDungeonKeyItem && keyLocked) {
            if (!level.isClientSide) safe.useKey(player.getItemInHand(hand));
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (hit.getDirection() != state.getValue(FACING)) return InteractionResult.PASS;
        if (!level.isClientSide) {
            if (!safe.claimAndOpen(player)) {
                player.displayClientMessage(Component.translatable("message.gt6ce.safe.locked"), true);
            } else {
                player.openMenu(new SimpleMenuProvider(
                        (id, inv, p) -> safe.createMenu(id, inv), Component.translatable(getDescriptionId())));
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    public static final net.minecraft.world.level.block.state.properties.BooleanProperty OPEN =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("open");
    private final boolean keyLocked;
    private final gregtech.api.material.GTMaterial material;

    public SafeBlock(Properties properties) {
        this(gregtech.content.material.Materials.Steel, false, properties);
    }

    public SafeBlock(gregtech.api.material.GTMaterial material, boolean keyLocked, Properties properties) {
        super(properties);
        this.material = material;
        this.keyLocked = keyLocked;
        registerDefaultState(defaultBlockState()
                .setValue(FACING, Direction.NORTH)
                .setValue(GTWaterloggable.WATERLOGGED, false)
                .setValue(OPEN, false));
    }

    public boolean keyLocked() {
        return keyLocked;
    }

    public gregtech.api.material.GTMaterial material() {
        return material;
    }

    @Override
    public gregtech.engine.tool.ToolInteractionSpec toolInteraction(BlockState state, ItemStack tool) {
        return gregtech.engine.tool.GTToolHelper.isMachineWrench(tool)
                ? gregtech.engine.tool.ToolInteractionSpec.facing(FACING, gregtech.engine.tool.MachineRotationType.ALL)
                : null;
    }

    @Override
    public boolean canUseTool(Level level, BlockPos pos, Player player, ItemStack tool) {
        return level.getBlockEntity(pos) instanceof SafeBlockEntity safe && safe.canOpen(player);
    }

    @Override
    public boolean beginToolUse(Level level, BlockPos pos, Player player, ItemStack tool) {
        return level.getBlockEntity(pos) instanceof SafeBlockEntity safe && safe.claimAndOpen(player);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
        builder.add(GTWaterloggable.WATERLOGGED);
        builder.add(OPEN);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        float pitch = ctx.getPlayer() == null ? 0 : ctx.getPlayer().getXRot();
        Direction facing = pitch >= 65
                ? Direction.UP
                : pitch <= -65 ? Direction.DOWN : ctx.getHorizontalDirection().getOpposite();
        BlockState base = defaultBlockState().setValue(FACING, facing);
        return GTWaterloggable.getStateForPlacement(base, ctx);
    }

    @Override
    public FluidState getFluidState(BlockState state) {
        return GTWaterloggable.getFluidState(state);
    }

    @Override
    public BlockState updateShape(
            BlockState state,
            Direction dir,
            BlockState neighborState,
            LevelAccessor level,
            BlockPos pos,
            BlockPos neighborPos) {
        GTWaterloggable.updateShape(state, level, pos);
        return state;
    }

    @Override
    public void setPlacedBy(
            Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (!keyLocked
                && placer instanceof Player player
                && player.isShiftKeyDown()
                && level.getBlockEntity(pos) instanceof SafeBlockEntity safe) {
            safe.claimAndOpen(player);
        }
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SafeBlockEntity(pos, state);
    }

    @Override
    protected void baseOnRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof SafeBlockEntity safe) {
            safe.dropContents();
        }
        super.baseOnRemove(state, level, pos, newState, isMoving);
    }

    @Override
    public float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof SafeBlockEntity safe && !safe.claimAndOpen(player)) return 0;
        return Math.max(super.getDestroyProgress(state, player, level, pos), .0001F);
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        gregtech.client.StorageBlockTooltips.safe(stack, keyLocked, tooltip);
    }
}
