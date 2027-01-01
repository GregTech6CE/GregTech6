package gregtech.content.block.energy;

import gregtech.bridge.block.TooltipBlock;
import gregtech.content.block.BlockDrops;
import gregtech.content.blockentity.energy.ZpmModuleBlockEntity;
import gregtech.content.cover.CoveredBlock;
import gregtech.content.energy.ZpmEnergy;
import gregtech.engine.GTWaterloggable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.shapes.*;

public final class ZpmModuleBlock extends CoveredBlock implements EntityBlock, SimpleWaterloggedBlock, TooltipBlock {
    public static final IntegerProperty CHARGE = IntegerProperty.create("charge", 0, 15);
    private static final VoxelShape SHAPE = Shapes.or(Block.box(4, 0, 4, 12, 4, 12), Block.box(5, 4, 5, 11, 12, 11));

    public ZpmModuleBlock(Properties properties) {
        super(properties.noOcclusion().lightLevel(s -> s.getValue(CHARGE)), false);
        registerDefaultState(defaultBlockState().setValue(CHARGE, 0).setValue(GTWaterloggable.WATERLOGGED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(GTWaterloggable.WATERLOGGED);
        b.add(CHARGE);
    }

    @Override
    protected VoxelShape baseShape(BlockState s, BlockGetter w, BlockPos p, CollisionContext c) {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos p, BlockState s) {
        return new ZpmModuleBlockEntity(p, s);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) {
        return l.isClientSide
                ? null
                : (w, p, state, e) -> {
                    if (e instanceof ZpmModuleBlockEntity z) z.updateLight();
                };
    }

    @Override
    protected java.util.List<ItemStack> baseDrops(
            BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder builder) {
        var drops = super.baseDrops(state, builder);
        if (builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof ZpmModuleBlockEntity module)
            BlockDrops.updateSelf(this, drops, stack -> ZpmEnergy.set(stack, module.energy()));
        return drops;
    }

    @Override
    public void appendTooltip(
            ItemStack s, BlockGetter w, java.util.List<net.minecraft.network.chat.Component> lines, TooltipFlag f) {
        lines.add(gregtech.client.TooltipHelper.stat(
                "gt6ce.zpm.charge", net.minecraft.ChatFormatting.GREEN, ZpmEnergy.stored(s), ZpmEnergy.CAPACITY));
        lines.add(net.minecraft.network.chat.Component.translatable("gt6ce.zpm.non_rechargeable")
                .withStyle(net.minecraft.ChatFormatting.GOLD));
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
