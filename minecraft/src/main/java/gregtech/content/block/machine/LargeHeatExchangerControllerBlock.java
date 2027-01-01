package gregtech.content.block.machine;

import gregtech.bridge.block.InteractableBlock;
import gregtech.bridge.block.TooltipBlock;
import gregtech.bridge.stack.BlockEntityData;
import gregtech.content.block.BlockDrops;
import gregtech.content.blockentity.machine.LargeHeatExchangerControllerBlockEntity;
import gregtech.content.cover.CoveredDirectionalBlock;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.content.registry.GTBlockEntities;
import gregtech.engine.tool.MachineRotationType;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

public class LargeHeatExchangerControllerBlock extends CoveredDirectionalBlock
        implements gregtech.engine.multiblock.StructurePreviewSource,
                gregtech.engine.tool.ToolInteractionTarget,
                TooltipBlock,
                InteractableBlock {

    public LargeHeatExchangerControllerBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.DOWN));
    }

    @Override
    public net.minecraft.world.InteractionResult useBlock(
            BlockState state,
            Level level,
            BlockPos pos,
            net.minecraft.world.entity.player.Player player,
            net.minecraft.world.InteractionHand hand,
            net.minecraft.world.phys.BlockHitResult hit) {
        if (gregtech.engine.tool.ToolInteractions.use(state, level, pos, player, hand, hit))
            return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
        if (level.getBlockEntity(pos) instanceof LargeHeatExchangerControllerBlockEntity machine) {
            if (level.isClientSide) return gregtech.engine.fluid.FluidContainerInteraction.clientResult(player, hand);
            return gregtech.engine.fluid.FluidContainerInteraction.interact(player, hand, machine);
        }
        return net.minecraft.world.InteractionResult.PASS;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> stateBuilder) {
        stateBuilder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext placementContext) {
        return defaultBlockState();
    }

    @Override
    public gregtech.engine.tool.ToolInteractionSpec toolInteraction(
            BlockState state, net.minecraft.world.item.ItemStack tool) {
        return gregtech.engine.tool.GTToolHelper.isMachineWrench(tool)
                ? gregtech.engine.tool.ToolInteractionSpec.facing(FACING, MachineRotationType.BOTTOM)
                : null;
    }

    @Override
    public BlockState rotate(BlockState state, net.minecraft.world.level.block.Rotation rotation) {
        return state.setValue(FACING, Direction.DOWN);
    }

    @Override
    public BlockState mirror(BlockState state, net.minecraft.world.level.block.Mirror mirror) {
        return state.setValue(FACING, Direction.DOWN);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return MachineDefinition.finish(new LargeHeatExchangerControllerBlockEntity(pos, state));
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return MachineDefinition.serverTicker(level, type, GTBlockEntities.LARGE_HEAT_EXCHANGER.get());
    }

    @Override
    protected java.util.List<net.minecraft.world.item.ItemStack> baseDrops(
            BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder builder) {
        var drops = super.baseDrops(state, builder);
        if (builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY)
                instanceof LargeHeatExchangerControllerBlockEntity machine)
            BlockDrops.updateSelf(
                    this, drops, stack -> BlockEntityData.update(stack, machine.getType(), machine::saveItemConfig));
        return drops;
    }

    @Override
    public void appendTooltip(
            net.minecraft.world.item.ItemStack stack,
            @Nullable net.minecraft.world.level.BlockGetter level,
            java.util.List<net.minecraft.network.chat.Component> tooltip,
            net.minecraft.world.item.TooltipFlag flag) {
        gregtech.client.UtilityControllerTooltips.heat(stack, tooltip);
    }
}
