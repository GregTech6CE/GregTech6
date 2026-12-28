package gregtech.content.block.machine;

import gregtech.bridge.block.InteractableBlock;
import gregtech.bridge.block.TooltipBlock;
import gregtech.content.blockentity.machine.BoilerTankBlockEntity;
import gregtech.content.cover.CoveredBlock;
import gregtech.content.registry.GTBlockEntities;
import gregtech.engine.machine.BoilerSpec;
import gregtech.engine.tool.MachineRotationType;
import java.util.List;
import javax.annotation.Nullable;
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
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * GT6 single-block Steam Boiler Tank. Symmetric full cube (top/bottom/side
 * material-tinted textures); HU in from any face, steam out the top.
 * The front face shows a pressure gauge; rotate with a wrench.
 */
public class BoilerTankBlock extends CoveredBlock
        implements EntityBlock,
                gregtech.engine.tool.ToolInteractionTarget,
                gregtech.engine.machine.PipeGeometry.FluidConnectorGeometry,
                TooltipBlock,
                InteractableBlock {

    /** Original boilers retain a full-width attachment surface; they do not use the engine's tiny outlets. */
    @Override
    public double fluidConnectorHalf(BlockState state, Direction face) {
        return gregtech.engine.machine.PipeGeometry.virtual(8);
    }

    @Override
    public gregtech.engine.tool.ToolInteractionSpec toolInteraction(BlockState state, ItemStack tool) {
        return gregtech.engine.tool.GTToolHelper.isMachineWrench(tool)
                ? gregtech.engine.tool.ToolInteractionSpec.facing(FACING, MachineRotationType.HORIZONTAL)
                : null;
    }
    /** Source boiler collision bounds are inset two pixels so touching entities enter its heat surface. */
    @Override
    protected net.minecraft.world.phys.shapes.VoxelShape baseCollisionShape(
            BlockState state,
            BlockGetter level,
            BlockPos pos,
            net.minecraft.world.phys.shapes.CollisionContext context) {
        return Block.box(2, 2, 2, 14, 14, 14);
    }

    @Override
    public void entityInside(BlockState state, Level level, BlockPos pos, net.minecraft.world.entity.Entity entity) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof BoilerTankBlockEntity boiler)
            gregtech.util.GTEntityHelper.applyHeatDamage(entity, boiler.contactDamage());
    }

    @Override
    protected void baseStepOn(Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.Entity entity) {
        entityInside(state, level, pos, entity);
        super.baseStepOn(level, pos, state, entity);
    }

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    private final BoilerSpec spec;

    public BoilerTankBlock(BoilerSpec spec, Properties properties) {
        super(properties);
        this.spec = spec;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    public InteractionResult useBlock(
            BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide && hand == InteractionHand.MAIN_HAND) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof BoilerTankBlockEntity boiler) {
                return boiler.onBlockActivated(state, player, hand, hit);
            }
        }
        return level.isClientSide ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState()
                .setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    public BoilerSpec spec() {
        return spec;
    }

    // GT6 MultiTileEntityBoilerTank.removedByPlayer: pressure > 4/31, survival only.
    @Override
    protected void onPlayerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide
                && !player.isCreative()
                && level.getBlockEntity(pos) instanceof BoilerTankBlockEntity boiler
                && boiler.barometerValue() > 4) boiler.explode();
    }

    @Override
    public List<ItemStack> getDrops(
            BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder context) {
        var entity = context.getOptionalParameter(
                net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY);
        if (entity instanceof BoilerTankBlockEntity boiler && boiler.barometerValue() > 4) return List.of();
        return List.of(new ItemStack(this));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BoilerTankBlockEntity(pos, state);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != GTBlockEntities.STEAM_BOILER.get()) return null;
        return (BlockEntityTicker<T>) (BlockEntityTicker<BoilerTankBlockEntity>) BoilerTankBlockEntity::serverTick;
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        var data = gregtech.bridge.stack.BlockEntityData.read(stack);
        int efficiency = data != null && data.contains("gt.efficiency") ? data.getShort("gt.efficiency") : 10000;
        gregtech.client.FunctionalBlockTooltips.appendBoiler(spec, efficiency, getExplosionResistance(), tooltip);
    }
}
