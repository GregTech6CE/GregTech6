package gregtech.content.block.misc;

import gregtech.content.multiblock.MachineDefinition;
import gregtech.content.registry.GTBlockEntities;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.engine.tool.ScrewdriverUseTarget;
import gregtech.engine.tool.ShiftToolTarget;
import gregtech.engine.tool.ToolInteractions;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public class AutoHammerBlock extends AutoToolBlock implements ScrewdriverUseTarget, ShiftToolTarget {
    public AutoHammerBlock(Properties properties) {
        this(properties, 32, 2);
    }

    public AutoHammerBlock(Properties properties, long input, int quality) {
        super(properties, input, quality);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return GTBlockEntities.AUTO_HAMMER.get().create(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return MachineDefinition.serverTicker(level, type, GTBlockEntities.AUTO_HAMMER.get());
    }

    @Override
    public InteractionResult useScrewdriver(
            BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return useBlock(state, level, pos, player, hand, hit);
    }

    @Override
    public boolean supportsShiftTool(GTToolType tool) {
        return tool == GTToolType.MONKEY_WRENCH;
    }

    @Override
    public InteractionResult useBlock(
            BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof AutoHammerBlockEntity hammer) {
            InteractionResult cover = useCoverInteraction(hammer, player, hand, hit);
            if (cover != InteractionResult.PASS) return cover;
        }
        if (ToolInteractions.use(state, level, pos, player, hand, hit))
            return InteractionResult.sidedSuccess(level.isClientSide);
        ItemStack held = player.getItemInHand(hand);
        if (level.getBlockEntity(pos) instanceof AutoHammerBlockEntity hammer) {
            boolean screwdriver = GTToolHelper.isScrewdriver(held);
            boolean monkeyWrench = !screwdriver && GTToolHelper.isMonkeyWrench(held);
            boolean softHammer = !screwdriver && !monkeyWrench && GTToolHelper.isSoftHammer(held);
            if (screwdriver || monkeyWrench || softHammer) {
                if (player.isSpectator() || !player.mayBuild() || !level.mayInteract(player, pos)) {
                    return InteractionResult.FAIL;
                }
                if (!level.isClientSide) {
                    EquipmentSlot slot =
                            hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
                    if (screwdriver) {
                        hammer.cycleStrikeMode(player.isShiftKeyDown());
                        player.displayClientMessage(hammer.strikeModeMessage(), false);
                    } else if (monkeyWrench) {
                        hammer.cycleReadinessMode(player.isShiftKeyDown());
                        player.displayClientMessage(hammer.readinessModeMessage(), false);
                    } else {
                        hammer.setStopped(!hammer.stopped());
                        player.displayClientMessage(
                                Component.translatable(
                                        "jade.gt6ce.omni.state",
                                        Component.translatable(
                                                "jade.gt6ce.omni." + (hammer.stopped() ? "disabled" : "waiting"))),
                                false);
                    }
                    // Matches AdvancedButtonBlock: 1 point for screwdriver (100), 10 points for monkey wrench / soft
                    // hammer (1000).
                    GTToolHelper.damageForToolClickReturn(held, screwdriver ? 100 : 1000, player, slot);
                    level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.5F, 1.0F);
                }
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
        }
        return super.useBlock(state, level, pos, player, hand, hit);
    }
}
