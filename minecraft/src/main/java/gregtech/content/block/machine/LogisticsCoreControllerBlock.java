package gregtech.content.block.machine;

import gregtech.bridge.block.InteractableBlock;
import gregtech.bridge.block.TooltipBlock;
import gregtech.content.blockentity.machine.LogisticsCoreControllerBlockEntity;
import gregtech.content.cover.CoveredDirectionalBlock;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.content.registry.GTBlockEntities;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.MachineRotationType;
import gregtech.engine.tool.ToolInteractionSpec;
import gregtech.engine.tool.ToolInteractionTarget;
import gregtech.engine.tool.ToolInteractions;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/** GT6 17997: the outward-facing main block in a 5x5x5 Logistics Core. */
public final class LogisticsCoreControllerBlock extends CoveredDirectionalBlock
        implements gregtech.engine.multiblock.StructurePreviewSource,
                ToolInteractionTarget,
                TooltipBlock,
                InteractableBlock {
    @Override
    public boolean usesEmptyHand() {
        return true;
    }

    @Override
    public InteractionResult useBlock(
            BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof LogisticsCoreControllerBlockEntity core) {
            var coverResult = core.useCovers(player, hand, hit);
            if (coverResult != InteractionResult.PASS) return coverResult;
            if (player.getItemInHand(hand).isEmpty()) {
                if (!level.isClientSide) {
                    var cpu = core.processorCounts();
                    if (cpu == null)
                        player.displayClientMessage(
                                Component.translatable("message.gt6ce.logistics_core.incomplete"), false);
                    else
                        player.displayClientMessage(
                                Component.translatable(
                                        "message.gt6ce.logistics_core.status",
                                        cpu.logic(),
                                        cpu.control(),
                                        cpu.storage(),
                                        cpu.conversion(),
                                        cpu.fixedEnergyPerTick()),
                                false);
                }
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
        }
        return ToolInteractions.use(state, level, pos, player, hand, hit)
                ? InteractionResult.sidedSuccess(level.isClientSide)
                : InteractionResult.PASS;
    }

    public LogisticsCoreControllerBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState()
                .setValue(FACING, context.getNearestLookingDirection().getOpposite());
    }

    @Override
    public ToolInteractionSpec toolInteraction(BlockState state, ItemStack tool) {
        return GTToolHelper.isMachineWrench(tool) ? ToolInteractionSpec.facing(FACING, MachineRotationType.ALL) : null;
    }

    @Override
    public void toolStateChanged(Level level, BlockPos pos, BlockState state) {
        if (level.getBlockEntity(pos) instanceof LogisticsCoreControllerBlockEntity core)
            gregtech.engine.multiblock.tracking.StructureTracking.invalidate(core);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return MachineDefinition.finish(new LogisticsCoreControllerBlockEntity(pos, state));
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return MachineDefinition.serverTicker(level, type, GTBlockEntities.LOGISTICS_CORE.get());
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        gregtech.client.OriginalControllerTooltips.standalone(
                gregtech.content.multiblock.OriginalControllerTooltipData.Family.LOGISTICS_CORE, tooltip);
    }

    @Override
    protected int baseSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return gregtech.content.logistics.LogisticsCoverSignals.at(level, pos, side.getOpposite());
    }

    @Override
    protected int baseDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return baseSignal(state, level, pos, side);
    }

    @Override
    protected void baseOnRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        MachineRemoval.drop(
                state,
                level,
                pos,
                next,
                LogisticsCoreControllerBlockEntity.class,
                () -> super.baseOnRemove(state, level, pos, next, moving));
    }
}
