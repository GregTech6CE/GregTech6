package gregtech.content.block.tool;

import gregtech.bridge.block.InteractableBlock;
import gregtech.bridge.block.TooltipBlock;
import gregtech.bridge.stack.BlockEntityData;
import gregtech.bridge.tool.ToolDamage;
import gregtech.content.block.BlockDrops;
import gregtech.content.block.machine.MachineRemoval;
import gregtech.content.blockentity.tool.DustFunnelBlockEntity;
import gregtech.content.cover.CoveredBlock;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.content.registry.GTBlockEntities;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.engine.tool.ShiftToolTarget;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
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
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** GT6 Dust Funnel: combines dust sizes and sends the selected form downward. */
public class DustFunnelBlock extends CoveredBlock
        implements EntityBlock, TooltipBlock, InteractableBlock, ShiftToolTarget {

    /** GT6 output forms in toggle order: blockDust, dust, dustSmall, dustTiny, dustDiv72. */
    public static final IntegerProperty MODE = IntegerProperty.create("mode", 0, 4);

    public static final String MODE_TAG = "gt.mode";

    // GT6 bounds: full top half plus four corner legs; the spout narrows one pixel per mode.
    private static final VoxelShape[] SHAPES = new VoxelShape[5];

    static {
        for (int mode = 0; mode < SHAPES.length; mode++) {
            int inset = 2 + mode;
            SHAPES[mode] = Shapes.or(
                    Block.box(0, 8, 0, 16, 16, 16),
                    Block.box(inset, 0, inset, 16 - inset, 8, 16 - inset),
                    Block.box(0, 0, 0, 2, 8, 2),
                    Block.box(0, 0, 14, 2, 8, 16),
                    Block.box(14, 0, 0, 16, 8, 2),
                    Block.box(14, 0, 14, 16, 8, 16));
        }
    }

    @Override
    public boolean supportsShiftTool(GTToolType tool) {
        return tool == GTToolType.MONKEY_WRENCH;
    }

    @Override
    public InteractionResult useBlock(
            BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof DustFunnelBlockEntity funnel)) return InteractionResult.PASS;
        ItemStack held = player.getItemInHand(hand);
        boolean adjust = GTToolHelper.isMonkeyWrench(held);
        boolean extract = GTToolHelper.matchesTool(held, GTToolType.PINCERS);
        boolean retrieve = player.isShiftKeyDown() && held.isEmpty();
        boolean insert = !held.isEmpty() && hit.getDirection() == net.minecraft.core.Direction.UP;
        if (!adjust && !extract && !(hand == InteractionHand.MAIN_HAND && (retrieve || insert)))
            return InteractionResult.PASS;
        if (!player.mayBuild() || !level.mayInteract(player, pos)) return InteractionResult.FAIL;
        if (!level.isClientSide) {
            if (adjust) {
                funnel.cycleMode(player.isShiftKeyDown());
                player.displayClientMessage(modeMessage(funnel.mode()), true);
                GTToolHelper.damageForUse(held, 1, player, ToolDamage.slot(hand));
            } else if (extract) {
                ItemStack out = funnel.retrieveFraction();
                if (!out.isEmpty() && !player.addItem(out)) player.drop(out, false);
                GTToolHelper.damageForToolClickReturn(held, 10, player, ToolDamage.slot(hand));
            } else if (retrieve) {
                ItemStack out = funnel.retrieve();
                if (!out.isEmpty() && !player.addItem(out)) player.drop(out, false);
            } else {
                int taken = funnel.insert(held);
                if (taken > 0 && !player.getAbilities().instabuild) held.shrink(taken);
                else if (taken == 0)
                    player.displayClientMessage(Component.translatable("message.gt6ce.dust_funnel.only_dusts"), true);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    public DustFunnelBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(MODE, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(MODE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(MODE, itemMode(context.getItemInHand()));
    }

    @Override
    protected VoxelShape baseShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPES[state.getValue(MODE)];
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return GTBlockEntities.DUST_FUNNEL.get().create(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return MachineDefinition.serverTicker(level, type, GTBlockEntities.DUST_FUNNEL.get());
    }

    @Override
    protected void baseOnRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        MachineRemoval.drop(
                state,
                level,
                pos,
                newState,
                DustFunnelBlockEntity.class,
                () -> super.baseOnRemove(state, level, pos, newState, isMoving));
    }

    // GT6 writeItemNBT2 keeps the selected size in the dropped item so a layout can be rebuilt.
    @Override
    protected List<ItemStack> baseDrops(BlockState state, LootParams.Builder builder) {
        var drops = super.baseDrops(state, builder);
        BlockDrops.updateSelf(
                this,
                drops,
                stack -> packed(stack, state, builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY)));
        return drops;
    }

    @Override
    protected ItemStack onGetCloneItemStack(
            BlockState state, @Nullable HitResult target, BlockGetter level, BlockPos pos, @Nullable Player player) {
        return packed(new ItemStack(this), state, level.getBlockEntity(pos));
    }

    private static ItemStack packed(ItemStack stack, BlockState state, @Nullable BlockEntity entity) {
        int mode = entity instanceof DustFunnelBlockEntity funnel ? funnel.mode() : state.getValue(MODE);
        // Default funnels remain stackable with crafted ones.
        if (mode != 0)
            BlockEntityData.update(stack, GTBlockEntities.DUST_FUNNEL.get(), tag -> tag.putInt(MODE_TAG, mode));
        return stack;
    }

    public static int itemMode(ItemStack stack) {
        CompoundTag data = blockEntityTag(stack);
        return data == null ? 0 : Math.floorMod(data.getInt(MODE_TAG), 5);
    }

    public static Component modeName(int mode) {
        return Component.translatable("jade.gt6ce.dust_funnel.size." + Math.floorMod(mode, 5));
    }

    public static Component modeMessage(int mode) {
        return Component.translatable("message.gt6ce.dust_funnel.mode", modeName(mode));
    }

    @Nullable
    private static CompoundTag blockEntityTag(ItemStack stack) {
        return BlockEntityData.read(stack);
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("gt.tooltip.dust_funnel.1", modeName(itemMode(stack)))
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("gt.lang.nogui.rightclick.interact")
                .append(" (")
                .append(Component.translatable("gt.lang.face.top"))
                .append(")")
                .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("gt.lang.use.pincers.to.take").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("gt.lang.use.monkey.wrench.to.toggle.outputs")
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
