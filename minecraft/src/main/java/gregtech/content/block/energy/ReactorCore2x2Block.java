package gregtech.content.block.energy;

import gregtech.bridge.block.InteractableBlock;
import gregtech.bridge.block.TooltipBlock;
import gregtech.content.block.machine.MachineRemoval;
import gregtech.content.blockentity.energy.ReactorCore2x2BlockEntity;
import gregtech.content.cover.CoveredHorizontalDirectionalBlock;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.content.nuclear.ReactorPorts;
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
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Four-rod core with a directional hot-fluid outlet. */
public class ReactorCore2x2Block extends CoveredHorizontalDirectionalBlock
        implements EntityBlock, gregtech.engine.tool.ToolInteractionTarget, TooltipBlock, InteractableBlock {

    @Override
    public @NotNull InteractionResult useBlock(
            @NotNull BlockState state,
            @NotNull Level level,
            @NotNull BlockPos pos,
            @NotNull Player player,
            @NotNull InteractionHand hand,
            @NotNull BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof ReactorCore2x2BlockEntity core)
            return gregtech.content.nuclear.ReactorInteraction.use(core, player, hand, hit);
        return InteractionResult.PASS;
    }

    public ReactorCore2x2Block() {
        super(Properties.of()
                .strength(8.0F, 18.0F)
                .noOcclusion()
                .sound(SoundType.METAL)
                .requiresCorrectToolForDrops());
        registerDefaultState(stateDefinition
                .any()
                .setValue(FACING, Direction.NORTH)
                .setValue(ReactorPorts.HOT, Direction.DOWN)
                .setValue(ReactorPorts.COLD, Direction.DOWN));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, ReactorPorts.HOT, ReactorPorts.COLD);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(@NotNull BlockPos pos, @NotNull BlockState state) {
        return GTBlockEntities.REACTOR_CORE_2X2.get().create(pos, state);
    }

    /** GT6 {@code MultiTileEntityReactorCore} is the shared base of the 1x1 and the 2x2 core. */
    @Override
    public void entityInside(
            @NotNull BlockState state,
            @NotNull Level level,
            @NotNull BlockPos pos,
            @NotNull net.minecraft.world.entity.Entity entity) {
        gregtech.content.nuclear.ReactorHazards.contact(level, pos, entity);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, @NotNull BlockState state, @NotNull BlockEntityType<T> type) {
        return MachineDefinition.serverTicker(level, type, GTBlockEntities.REACTOR_CORE_2X2.get());
    }

    @Override
    public void appendTooltip(
            @NotNull ItemStack stack,
            @Nullable BlockGetter level,
            @NotNull List<Component> tooltip,
            @NotNull TooltipFlag flag) {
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
                ReactorCore2x2BlockEntity.class,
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
