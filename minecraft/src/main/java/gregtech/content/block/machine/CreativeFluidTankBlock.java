package gregtech.content.block.machine;

import gregtech.bridge.block.InteractableBlock;
import gregtech.bridge.fluid.FluidCompat;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.BlockEntityData;
import gregtech.content.block.BlockDrops;
import gregtech.content.blockentity.machine.CreativeFluidTankBlockEntity;
import gregtech.content.cover.CoveredBlock;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTSounds;
import gregtech.engine.fluid.CreativeFluidTankData;
import gregtech.engine.fluid.FluidContainerInteraction;
import gregtech.engine.fluid.FluidUnits;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** GT6CE Creative Infinite Fluid Tank block. */
public final class CreativeFluidTankBlock extends CoveredBlock implements EntityBlock, InteractableBlock {
    public CreativeFluidTankBlock(Properties properties) {
        super(properties);
    }

    public static Properties defaultProperties() {
        return Properties.of().strength(5.0F, 3600000.0F);
    }

    @Override
    public boolean usesEmptyHand() {
        return true;
    }

    @Override
    public InteractionResult useBlock(
            BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof CreativeFluidTankBlockEntity tank)) return InteractionResult.PASS;
        ItemStack held = player.getItemInHand(hand);

        // Wrench / Monkey Wrench: toggle automatic output
        if (!player.isShiftKeyDown() && GTToolHelper.isMachineWrench(held)) {
            if (level.isClientSide) return InteractionResult.SUCCESS;
            tank.toggleAutoOutput();
            player.displayClientMessage(
                    Component.translatable(
                            tank.isAutoOutput()
                                    ? "tooltip.gt6ce.tank.info.auto_output"
                                    : "tooltip.gt6ce.tank.info.no_auto_output"),
                    true);
            level.playSound(null, pos, GTSounds.WRENCH.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
            GTToolHelper.damageForUse(held, 1, player);
            return InteractionResult.CONSUME;
        }

        // Magnifying Glass: show tank details
        if (!player.isShiftKeyDown() && GTToolHelper.matchesTool(held, GTToolType.MAGNIFYING_GLASS)) {
            if (level.isClientSide) return InteractionResult.SUCCESS;
            sendCreativeTankInfo(tank, player);
            return InteractionResult.CONSUME;
        }

        // Unhandled GT tools (or empty off-hand during a main-hand tool click) must not fall back to opening GUI.
        if (GTToolHelper.blocksGuiFallback(player, hand)) {
            return InteractionResult.PASS;
        }

        // Non-container block items (pipes, wires, covers/attachments, regular blocks), creative tanks, and
        // empty ordinary tanks pass through so right-click placement and pipe auto-connection work without sneaking.
        // Portable fluid vessels (cups/jugs/measuring pots) and filled portable tanks still fall into fluid handling.
        if (held.getItem() instanceof BlockItem
                && (CreativeFluidTankData.isCreativeTank(held)
                        || FluidContainerInteraction.isEmptyTankBlockItem(held)
                        || !FluidContainerInteraction.isFluidContainer(held))) {
            return InteractionResult.PASS;
        }

        // Locked tank + held fluid container (excluding another creative tank): fill container from infinite source.
        // Empty tank NEVER accepts right-click container setting; open GUI instead.
        if (!tank.lockedFluid().isEmpty()
                && !CreativeFluidTankData.isCreativeTank(held)
                && FluidContainerInteraction.canInteract(player, hand)) {
            if (level.isClientSide) return InteractionResult.SUCCESS;
            var filled = FluidCompat.tryFillContainer(held, tank, Integer.MAX_VALUE, player, true);
            if (filled.success()) {
                FluidContainerInteraction.applyResult(player, hand, held, filled.result(), false);
            }
            return InteractionResult.CONSUME;
        }

        if (!level.isClientSide && player instanceof ServerPlayer server) {
            Mc.openMenu(server, tank, buf -> buf.writeBlockPos(pos));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static void sendCreativeTankInfo(CreativeFluidTankBlockEntity tank, Player player) {
        boolean autoOutput = tank.isAutoOutput();
        player.sendSystemMessage(Component.translatable(
                        autoOutput ? "tooltip.gt6ce.tank.info.auto_output" : "tooltip.gt6ce.tank.info.no_auto_output")
                .withStyle(autoOutput ? ChatFormatting.GREEN : ChatFormatting.WHITE));
        var fluid = tank.lockedFluid();
        if (fluid.isEmpty()) {
            player.sendSystemMessage(Component.translatable("tooltip.gt6ce.tank.info.capacity")
                    .append(Component.literal(": ∞ " + FluidUnits.unit()))
                    .withStyle(ChatFormatting.AQUA));
        } else {
            player.sendSystemMessage(Component.literal("∞ " + FluidUnits.unit() + " ")
                    .withStyle(ChatFormatting.WHITE)
                    .append(fluid.displayName().copy().withStyle(ChatFormatting.AQUA)));
        }
    }

    @Override
    public void setPlacedBy(
            Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide) {
            if (level.getBlockEntity(pos) instanceof CreativeFluidTankBlockEntity tank) {
                tank.previewClientFluid(stack, level.registryAccess());
            }
            return;
        }
        level.sendBlockUpdated(pos, state, state, 3);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return GTBlockEntities.CREATIVE_FLUID_TANK.get().create(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return MachineDefinition.serverTicker(level, type, GTBlockEntities.CREATIVE_FLUID_TANK.get());
    }

    @Override
    protected List<ItemStack> baseDrops(BlockState state, LootParams.Builder builder) {
        var drops = super.baseDrops(state, builder);
        if (builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof CreativeFluidTankBlockEntity tank)
            BlockDrops.updateSelf(
                    this,
                    drops,
                    stack -> BlockEntityData.update(
                            stack,
                            tank.getType(),
                            tag -> tag.merge(
                                    tank.saveItemData(builder.getLevel().registryAccess()))));
        return drops;
    }

    @Nullable
    @Override
    protected ItemStack onGetCloneItemStack(
            BlockState state, @Nullable HitResult target, BlockGetter level, BlockPos pos, @Nullable Player player) {
        if (level.getBlockEntity(pos) instanceof CreativeFluidTankBlockEntity tank) {
            var lookup = level instanceof Level fullLevel
                    ? fullLevel.registryAccess()
                    : gregtech.bridge.stack.RegistryContext.current();
            return CreativeFluidTankData.createStack(tank.lockedFluid(), lookup);
        }
        return new ItemStack(this);
    }
}
