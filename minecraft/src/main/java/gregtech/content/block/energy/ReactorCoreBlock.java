package gregtech.content.block.energy;

import gregtech.bridge.block.InteractableBlock;
import gregtech.bridge.block.TooltipBlock;
import gregtech.content.block.machine.MachineRemoval;
import gregtech.content.blockentity.energy.ReactorCoreBlockEntity;
import gregtech.content.cover.CoveredBlock;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.content.nuclear.ReactorPorts;
import gregtech.content.registry.GTBlockEntities;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** GT6 single-rod reactor core with shared rod/container interaction. */
public class ReactorCoreBlock extends CoveredBlock
        implements EntityBlock, gregtech.engine.tool.ToolInteractionTarget, TooltipBlock, InteractableBlock {

    @Override
    public InteractionResult useBlock(
            BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof ReactorCoreBlockEntity core)
            return gregtech.content.nuclear.ReactorInteraction.use(core, player, hand, hit);
        return InteractionResult.PASS;
    }

    public ReactorCoreBlock(Properties properties) {
        super(properties.noOcclusion());
        registerDefaultState(stateDefinition
                .any()
                .setValue(ReactorPorts.HOT, net.minecraft.core.Direction.DOWN)
                .setValue(ReactorPorts.COLD, net.minecraft.core.Direction.DOWN));
    }

    @Override
    protected void createBlockStateDefinition(
            net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ReactorPorts.HOT, ReactorPorts.COLD);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return GTBlockEntities.REACTOR_CORE.get().create(pos, state);
    }

    /** GT6 {@code MultiTileEntityReactorCore}: touching a running core burns and irradiates. */
    @Override
    public void entityInside(BlockState state, Level level, BlockPos pos, net.minecraft.world.entity.Entity entity) {
        gregtech.content.nuclear.ReactorHazards.contact(level, pos, entity);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return MachineDefinition.serverTicker(level, type, GTBlockEntities.REACTOR_CORE.get());
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("gt.tooltip.reactor.updated"));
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
                ReactorCoreBlockEntity.class,
                () -> level.updateNeighbourForOutputSignal(pos, this),
                () -> super.baseOnRemove(state, level, pos, next, moving));
    }

    @Override
    protected java.util.List<ItemStack> baseDrops(
            BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder builder) {
        var stack = new ItemStack(this);
        // GT6 keeps coolant, heat and rods out of the item; rods drop separately via BlockContents.
        ReactorPorts.saveItemState(stack, state);
        return java.util.List.of(stack);
    }

    @Override
    public gregtech.engine.tool.ToolInteractionSpec toolInteraction(BlockState state, ItemStack tool) {
        return ReactorPorts.tool(tool);
    }
}
