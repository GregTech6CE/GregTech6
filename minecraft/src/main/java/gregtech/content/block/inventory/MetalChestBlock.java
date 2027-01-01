package gregtech.content.block.inventory;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.block.InteractableBlock;
import gregtech.bridge.block.TooltipBlock;
import gregtech.bridge.stack.BlockEntityData;
import gregtech.content.block.BlockDrops;
import gregtech.content.blockentity.inventory.MetalChestBlockEntity;
import gregtech.content.cover.CoveredHorizontalDirectionalBlock;
import gregtech.engine.GTWaterloggable;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.ToolInteractionSpec;
import gregtech.engine.tool.ToolInteractionTarget;
import gregtech.engine.tool.ToolInteractions;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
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
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** GT6 metal chest (MultiTileEntityChest): 54 slots, material-tinted chest shell. */
public class MetalChestBlock extends CoveredHorizontalDirectionalBlock
        implements EntityBlock, SimpleWaterloggedBlock, ToolInteractionTarget, TooltipBlock, InteractableBlock {

    @Override
    public InteractionResult useBlock(
            BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        // both hands fire use(); handling the off hand double-triggers
        if (hand == InteractionHand.OFF_HAND) return InteractionResult.PASS;
        if (ToolInteractions.use(state, level, pos, player, hand, hit))
            return InteractionResult.sidedSuccess(level.isClientSide);
        if (!(level.getBlockEntity(pos) instanceof MetalChestBlockEntity chest)) return InteractionResult.PASS;
        if (level.getBlockState(pos.above()).isRedstoneConductor(level, pos.above()))
            return InteractionResult.sidedSuccess(level.isClientSide);
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            sp.openMenu(chest);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    // GT6: 1px inset, 14px tall (0.0625..0.9375 / 0..0.875)
    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 14, 15);

    private final GTMaterial material;

    public enum Shell {
        METAL("metalchest"),
        REINFORCED_WOOD("woodchest"),
        LOOT("lootchest");

        private final String texture;

        Shell(String texture) {
            this.texture = texture;
        }

        public String texture() {
            return texture;
        }
    }

    private final Shell shell;

    public MetalChestBlock(GTMaterial material, Properties properties) {
        this(material, Shell.METAL, properties);
    }

    public MetalChestBlock(GTMaterial material, Shell shell, Properties properties) {
        super(properties);
        this.material = material;
        this.shell = shell;
        registerDefaultState(
                defaultBlockState().setValue(FACING, Direction.NORTH).setValue(GTWaterloggable.WATERLOGGED, false));
    }

    @Override
    public ToolInteractionSpec toolInteraction(BlockState state, ItemStack tool) {
        return GTToolHelper.isMachineWrench(tool)
                ? ToolInteractionSpec.facing(FACING, gregtech.engine.tool.MachineRotationType.HORIZONTAL)
                : null;
    }

    public GTMaterial material() {
        return material;
    }

    public Shell shell() {
        return shell;
    }

    @Override
    public int getFlammability(BlockState state, BlockGetter world, BlockPos pos, Direction face) {
        return shell == Shell.REINFORCED_WOOD && !material.has(gregtech.api.material.MaterialProperty.UNBURNABLE)
                ? 100
                : 0;
    }

    @Override
    public int getFireSpreadSpeed(BlockState state, BlockGetter world, BlockPos pos, Direction face) {
        return getFlammability(state, world, pos, face);
    }

    @Override
    public net.minecraft.world.level.block.RenderShape getRenderShape(BlockState state) {
        return net.minecraft.world.level.block.RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    public boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int value) {
        BlockEntity be = level.getBlockEntity(pos);
        return be != null && be.triggerEvent(id, value);
    }

    @Override
    public void tick(
            BlockState state,
            net.minecraft.server.level.ServerLevel level,
            BlockPos pos,
            net.minecraft.util.RandomSource random) {
        if (level.getBlockEntity(pos) instanceof MetalChestBlockEntity chest) chest.recheckOpeners();
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(
            Level level, BlockState state, net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        if (type != gregtech.content.registry.GTBlockEntities.METAL_CHEST.get()) return null;
        if (level.isClientSide) {
            return (world, pos, blockState, be) ->
                    MetalChestBlockEntity.clientTick(world, pos, blockState, (MetalChestBlockEntity) be);
        }
        // Cover ticking does not open the chest or roll loot.
        return (world, pos, blockState, be) -> ((MetalChestBlockEntity) be).tickComponentCovers();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
        builder.add(GTWaterloggable.WATERLOGGED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState base = defaultBlockState()
                .setValue(FACING, ctx.getHorizontalDirection().getOpposite());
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
    protected VoxelShape baseShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MetalChestBlockEntity(pos, state);
    }

    @Override
    protected void baseOnRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof MetalChestBlockEntity chest) {
            var inv = chest.inventory();
            for (int i = 0; i < inv.getSlots(); i++) {
                ItemStack stack = inv.getStackInSlot(i);
                if (!stack.isEmpty())
                    gregtech.util.GTItemDrops.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
                inv.setStackInSlot(i, ItemStack.EMPTY);
            }
        }
        super.baseOnRemove(state, level, pos, newState, isMoving);
    }

    @Override
    protected java.util.List<ItemStack> baseDrops(
            BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder builder) {
        var drops = super.baseDrops(state, builder);
        if (builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof MetalChestBlockEntity chest) {
            BlockDrops.updateSelf(this, drops, stack -> {
                var data = chest.lootItemData();
                if (data.isEmpty()) return;
                data.putString("id", "gt6ce:metal_chest");
                BlockEntityData.update(stack, tag -> tag.merge(data));
            });
        }
        return drops;
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        gregtech.client.StorageBlockTooltips.chest(
                stack, this instanceof LootChestBlock lootChest ? lootChest.lootTable() : null, tooltip);
    }
}
