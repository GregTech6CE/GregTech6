package gregtech.content.block.energy;

import gregtech.bridge.block.GTBlock;
import gregtech.content.block.BlockDrops;
import gregtech.content.blockentity.energy.PlacedReactorRodBlockEntity;
import gregtech.engine.GTWaterloggable;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.shapes.*;

/** Standalone GT6 rod, 4 x 16 x 4 pixels; only a core performs neutron simulation. */
public final class ReactorRodBlock extends GTBlock implements EntityBlock, SimpleWaterloggedBlock, BlockDrops.Dynamic {
    private static final VoxelShape SHAPE = box(6, 0, 6, 10, 16, 10);

    public ReactorRodBlock() {
        super(Properties.of().strength(10, 10).noOcclusion().sound(SoundType.METAL));
        registerDefaultState(defaultBlockState().setValue(GTWaterloggable.WATERLOGGED, false));
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PlacedReactorRodBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity entity, ItemStack stack) {
        super.setPlacedBy(level, pos, state, entity, stack);
        if (level.getBlockEntity(pos) instanceof PlacedReactorRodBlockEntity rod) rod.setRod(stack);
    }

    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        return super.getDrops(state, withBlockDrops(builder, out -> {
            var entity = builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
            out.accept(entity instanceof PlacedReactorRodBlockEntity rod ? rod.rod() : new ItemStack(this));
        }));
    }

    @Override
    protected ItemStack onGetCloneItemStack(
            BlockState state,
            @javax.annotation.Nullable net.minecraft.world.phys.HitResult target,
            BlockGetter level,
            BlockPos pos,
            @javax.annotation.Nullable net.minecraft.world.entity.player.Player player) {
        return level.getBlockEntity(pos) instanceof PlacedReactorRodBlockEntity rod ? rod.rod() : new ItemStack(this);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(GTWaterloggable.WATERLOGGED);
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
