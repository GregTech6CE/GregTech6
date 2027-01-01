package gregtech.content.block.energy;

import gregtech.bridge.block.InteractableBlock;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.BlockEntityData;
import gregtech.content.block.BlockDrops;
import gregtech.content.blockentity.energy.CreativeEnergyBlockEntity;
import gregtech.content.cover.CoverPlacement;
import gregtech.content.cover.CoveredDirectionalBlock;
import gregtech.content.cover.PanelCoverInteraction;
import gregtech.content.cover.UtilityCoverInteraction;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.content.registry.GTBlockEntities;
import gregtech.engine.energy.CreativeEnergyData;
import gregtech.engine.energy.CreativeEnergyMath;
import gregtech.engine.energy.CreativeEnergySpec;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.engine.tool.MachineRotationType;
import gregtech.engine.tool.ToolInteractionSpec;
import gregtech.engine.tool.ToolInteractionTarget;
import gregtech.engine.tool.ToolInteractions;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Shared block for all 9 GT6CE Creative Infinite Energy Producers. */
public final class CreativeEnergyBlock extends CoveredDirectionalBlock
        implements EntityBlock, ToolInteractionTarget, InteractableBlock {
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");

    private static final Map<Direction, VoxelShape> ENGINE_SHAPES = new EnumMap<>(Direction.class);

    static {
        ENGINE_SHAPES.put(
                Direction.DOWN,
                Shapes.or(
                        Shapes.box(0, 0, 0, 1, 0.125, 1),
                        Shapes.box(0, 0.875, 0, 1, 1, 1),
                        Shapes.box(0.0625, 0.125, 0.0625, 0.9375, 0.875, 0.9375)));
        ENGINE_SHAPES.put(
                Direction.UP,
                Shapes.or(
                        Shapes.box(0, 0.875, 0, 1, 1, 1),
                        Shapes.box(0, 0, 0, 1, 0.125, 1),
                        Shapes.box(0.0625, 0.125, 0.0625, 0.9375, 0.875, 0.9375)));
        ENGINE_SHAPES.put(
                Direction.NORTH,
                Shapes.or(
                        Shapes.box(0, 0, 0.875, 1, 1, 1),
                        Shapes.box(0, 0, 0, 1, 1, 0.125),
                        Shapes.box(0.0625, 0.0625, 0.125, 0.9375, 0.9375, 0.875)));
        ENGINE_SHAPES.put(
                Direction.SOUTH,
                Shapes.or(
                        Shapes.box(0, 0, 0, 1, 1, 0.125),
                        Shapes.box(0, 0, 0.875, 1, 1, 1),
                        Shapes.box(0.0625, 0.0625, 0.125, 0.9375, 0.9375, 0.875)));
        ENGINE_SHAPES.put(
                Direction.WEST,
                Shapes.or(
                        Shapes.box(0, 0, 0, 0.125, 1, 1),
                        Shapes.box(0.875, 0, 0, 1, 1, 1),
                        Shapes.box(0.125, 0.0625, 0.0625, 0.875, 0.9375, 0.9375)));
        ENGINE_SHAPES.put(
                Direction.EAST,
                Shapes.or(
                        Shapes.box(0.875, 0, 0, 1, 1, 1),
                        Shapes.box(0, 0, 0, 0.125, 1, 1),
                        Shapes.box(0.125, 0.0625, 0.0625, 0.875, 0.9375, 0.9375)));
    }

    private final CreativeEnergySpec spec;

    public CreativeEnergyBlock(CreativeEnergySpec spec, Properties properties) {
        super(properties);
        this.spec = spec;
        registerDefaultState(defaultBlockState()
                .setValue(FACING, spec.defaultFacingUp() ? Direction.UP : Direction.NORTH)
                .setValue(ACTIVE, false));
    }

    public static Properties defaultProperties(CreativeEnergySpec spec) {
        Properties props = Properties.of().strength(5.0F, 3600000.0F);
        return spec.is3dEngine() ? props.noOcclusion() : props;
    }

    public CreativeEnergySpec spec() {
        return spec;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, ACTIVE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction facing = spec.defaultFacingUp()
                ? (ctx.isSecondaryUseActive() ? ctx.getNearestLookingDirection().getOpposite() : Direction.UP)
                : ctx.getNearestLookingDirection().getOpposite();
        boolean active = CreativeEnergyData.read(ctx.getItemInHand(), spec).enabled();
        return defaultBlockState().setValue(FACING, facing).setValue(ACTIVE, active);
    }

    @Override
    public void setPlacedBy(
            Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide) {
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_ALL);
        }
    }

    @Override
    protected VoxelShape baseShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return spec.is3dEngine()
                ? ENGINE_SHAPES.getOrDefault(state.getValue(FACING), Shapes.block())
                : super.baseShape(state, level, pos, context);
    }

    @Override
    public ToolInteractionSpec toolInteraction(BlockState state, ItemStack tool) {
        return GTToolHelper.isMachineWrench(tool) ? ToolInteractionSpec.facing(FACING, MachineRotationType.ALL) : null;
    }

    @Override
    public InteractionResult useBlock(
            BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand == InteractionHand.OFF_HAND) return InteractionResult.PASS;
        if (!(level.getBlockEntity(pos) instanceof CreativeEnergyBlockEntity producer)) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);

        var coverHit = CoverPlacement.coverHit(player, hand, hit);
        var panelResult = PanelCoverInteraction.use(producer, player, hand, coverHit, true);
        if (panelResult != InteractionResult.PASS) return panelResult;
        var utilityResult = UtilityCoverInteraction.use(producer, player, hand, coverHit);
        if (utilityResult != InteractionResult.PASS) return utilityResult;

        if (ToolInteractions.use(state, level, pos, player, hand, hit)) {
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        if (!player.isShiftKeyDown() && GTToolHelper.matchesTool(held, GTToolType.MAGNIFYING_GLASS)) {
            if (level.isClientSide) return InteractionResult.SUCCESS;
            sendProducerInfo(producer, player);
            return InteractionResult.CONSUME;
        }

        if (GTToolHelper.blocksGuiFallback(player, hand)) {
            return InteractionResult.PASS;
        }

        if (!level.isClientSide && player instanceof ServerPlayer server) {
            Mc.openMenu(server, producer, buf -> buf.writeBlockPos(pos));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private void sendProducerInfo(CreativeEnergyBlockEntity producer, Player player) {
        boolean on = producer.isEnabled();
        player.sendSystemMessage(Component.translatable(
                        on ? "message.gt6ce.creative_energy.enabled" : "message.gt6ce.creative_energy.disabled")
                .withStyle(on ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        if (spec.dualParam()) {
            player.sendSystemMessage(Component.translatable(
                            "tooltip.gt6ce.creative_energy.output_dual",
                            CreativeEnergyMath.formatWithCommas(producer.rate()),
                            spec.rateUnit(),
                            producer.packets(),
                            spec.packetUnit(),
                            CreativeEnergyMath.formatWithCommas(producer.totalOutput()),
                            spec.totalUnit())
                    .withStyle(ChatFormatting.AQUA));
        } else {
            player.sendSystemMessage(Component.translatable(
                            "tooltip.gt6ce.creative_energy.output_single",
                            CreativeEnergyMath.formatWithCommas(producer.rate()),
                            spec.rateUnit())
                    .withStyle(ChatFormatting.AQUA));
        }
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return GTBlockEntities.CREATIVE_ENERGY.get().create(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return MachineDefinition.serverTicker(level, type, GTBlockEntities.CREATIVE_ENERGY.get());
    }

    @Override
    protected List<ItemStack> baseDrops(BlockState state, LootParams.Builder builder) {
        var drops = super.baseDrops(state, builder);
        if (builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof CreativeEnergyBlockEntity be) {
            var itemData = be.saveItemData();
            if (!itemData.isEmpty()) {
                BlockDrops.updateSelf(
                        this, drops, stack -> BlockEntityData.update(stack, be.getType(), tag -> tag.merge(itemData)));
            }
        }
        return drops;
    }

    @Nullable
    @Override
    protected ItemStack onGetCloneItemStack(
            BlockState state, @Nullable HitResult target, BlockGetter level, BlockPos pos, @Nullable Player player) {
        if (level.getBlockEntity(pos) instanceof CreativeEnergyBlockEntity be) {
            return CreativeEnergyData.createStack(this, spec, be.config());
        }
        return new ItemStack(this);
    }
}
