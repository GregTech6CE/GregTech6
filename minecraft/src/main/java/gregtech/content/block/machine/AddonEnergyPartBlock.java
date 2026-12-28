package gregtech.content.block.machine;

import gregtech.api.addon.machine.LayoutPart;
import gregtech.api.energy.EnergyInput;
import gregtech.content.blockentity.machine.AddonEnergyPartBlockEntity;
import gregtech.content.cover.CoveredHorizontalDirectionalBlock;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * Input faces of this condition part are relative to {@link #FACING}.
 * {@link #SATISFIED} indicates whether the server paid the energy cost this tick.
 */
public class AddonEnergyPartBlock extends CoveredHorizontalDirectionalBlock implements EntityBlock {
    public static final BooleanProperty SATISFIED = BooleanProperty.create("satisfied");

    private final LayoutPart declaration;

    public AddonEnergyPartBlock(Properties properties, LayoutPart declaration) {
        super(properties);
        this.declaration = declaration;
        registerDefaultState(
                stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(SATISFIED, false));
    }

    public EnergyInput input() {
        return declaration.energyInput();
    }

    public long conditionPerTick() {
        return declaration.conditionPerTick();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, SATISFIED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState()
                .setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AddonEnergyPartBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != gregtech.content.registry.GTBlockEntities.ADDON_ENERGY_PART.get())
            return null;
        return (lvl, pos, blockState, be) ->
                AddonEnergyPartBlockEntity.serverTick(lvl, pos, blockState, (AddonEnergyPartBlockEntity) be);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!state.is(next.getBlock())
                && !level.isClientSide
                && level.getBlockEntity(pos)
                        instanceof gregtech.content.blockentity.machine.MultiblockPortBlockEntity part)
            part.logisticsCovers().dropAll();
        super.onRemove(state, level, pos, next, moving);
    }

    @Override
    public java.util.List<net.minecraft.world.item.ItemStack> getDrops(
            BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder context) {
        return java.util.List.of(new net.minecraft.world.item.ItemStack(asItem()));
    }
}
