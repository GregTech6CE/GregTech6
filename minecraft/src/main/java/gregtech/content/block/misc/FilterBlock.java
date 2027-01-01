package gregtech.content.block.misc;

import gregtech.bridge.block.InteractableBlock;
import gregtech.bridge.block.TooltipBlock;
import gregtech.bridge.stack.BlockEntityData;
import gregtech.content.block.BlockDrops;
import gregtech.content.cover.CoveredDirectionalBlock;
import gregtech.content.registry.GTBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

/** GT6 Filter block — pipe-insertable item/fluid filter. */
public class FilterBlock extends CoveredDirectionalBlock
        implements net.minecraft.world.level.block.EntityBlock,
                gregtech.engine.tool.ToolInteractionTarget,
                TooltipBlock,
                InteractableBlock {
    public static final net.minecraft.world.level.block.state.properties.DirectionProperty SECONDARY =
            net.minecraft.world.level.block.state.properties.DirectionProperty.create("secondary");
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty SECONDARY_SET =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("secondary_set");
    private final String filterType;

    public static Direction secondary(BlockState state) {
        return state.getValue(SECONDARY_SET)
                ? state.getValue(SECONDARY)
                : state.getValue(FACING).getOpposite();
    }

    public FilterBlock(String filterType, Properties properties) {
        super(properties);
        this.filterType = filterType;
        registerDefaultState(stateDefinition
                .any()
                .setValue(FACING, Direction.NORTH)
                .setValue(SECONDARY, Direction.SOUTH)
                .setValue(SECONDARY_SET, false));
    }

    public String filterType() {
        return filterType;
    }

    @Override
    public net.minecraft.world.InteractionResult useBlock(
            BlockState state,
            net.minecraft.world.level.Level level,
            BlockPos pos,
            net.minecraft.world.entity.player.Player player,
            net.minecraft.world.InteractionHand hand,
            net.minecraft.world.phys.BlockHitResult hit) {
        if (gregtech.engine.tool.ToolInteractions.use(state, level, pos, player, hand, hit))
            return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
        var tool = player.getItemInHand(hand);
        if (gregtech.engine.tool.GTToolHelper.isScrewdriver(tool)
                || gregtech.engine.tool.GTToolHelper.isSoftHammer(tool)) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof FilterBlockEntity filter) {
                if (gregtech.engine.tool.GTToolHelper.isSoftHammer(tool)) filter.clearFilter();
                else filter.toggleMode();
                gregtech.engine.tool.GTToolHelper.damageForUse(tool, 1, player);
                player.displayClientMessage(
                        net.minecraft.network.chat.Component.translatable(
                                filter.blacklist() ? "gt6ce.filter.blacklist" : "gt6ce.filter.whitelist"),
                        true);
            }
            return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!level.isClientSide
                && player instanceof net.minecraft.server.level.ServerPlayer server
                && level.getBlockEntity(pos) instanceof FilterBlockEntity filter)
            gregtech.bridge.platform.Mc.openMenu(server, filter, buffer -> buffer.writeBoolean(filter.prefixMode()));
        return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendTooltip(
            net.minecraft.world.item.ItemStack stack,
            net.minecraft.world.level.BlockGetter level,
            java.util.List<net.minecraft.network.chat.Component> lines,
            net.minecraft.world.item.TooltipFlag flag) {
        lines.add(net.minecraft.network.chat.Component.translatable("tooltip.gt6ce.filter.routing"));
        lines.add(net.minecraft.network.chat.Component.translatable("tooltip.gt6ce.filter.tools"));
        if (filterType.equals("oredict"))
            lines.add(net.minecraft.network.chat.Component.translatable("tooltip.gt6ce.filter.prefix"));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, SECONDARY, SECONDARY_SET);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var front = context.getNearestLookingDirection();
        return defaultBlockState()
                .setValue(FACING, front)
                .setValue(SECONDARY, front.getOpposite())
                .setValue(SECONDARY_SET, true);
    }

    @Override
    public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return GTBlockEntities.FILTER.get().create(pos, state);
    }

    @Override
    public gregtech.engine.tool.ToolInteractionSpec toolInteraction(
            BlockState state, net.minecraft.world.item.ItemStack tool) {
        var property = gregtech.engine.tool.GTToolHelper.isMonkeyWrench(tool)
                ? SECONDARY
                : gregtech.engine.tool.GTToolHelper.isMachineWrench(tool) ? FACING : null;
        return property == null
                ? null
                : gregtech.engine.tool.ToolInteractionSpec.facing(
                        property, gregtech.engine.tool.MachineRotationType.ALL);
    }

    @Override
    public void toolStateChanged(
            net.minecraft.world.level.Level level,
            BlockPos pos,
            BlockState state,
            gregtech.engine.tool.ToolInteractionSpec operation) {
        if (operation.facing() == SECONDARY && !state.getValue(SECONDARY_SET))
            level.setBlockAndUpdate(pos, state.setValue(SECONDARY_SET, true));
    }

    @Override
    protected java.util.List<net.minecraft.world.item.ItemStack> baseDrops(
            BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder builder) {
        var drops = super.baseDrops(state, builder);
        if (builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof FilterBlockEntity filter)
            BlockDrops.updateSelf(
                    this,
                    drops,
                    stack -> BlockEntityData.update(
                            stack,
                            filter.getType(),
                            tag -> filter.saveItemConfig(tag, builder.getLevel().registryAccess())));
        return drops;
    }
}
