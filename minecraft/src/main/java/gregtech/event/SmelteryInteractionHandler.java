package gregtech.event;

import gregtech.content.block.machine.HopperBlock;
import gregtech.content.block.machine.QueueHopperBlock;
import gregtech.content.block.machine.VesselInnerFaces;
import gregtech.content.blockentity.machine.CrucibleFaucetBlockEntity;
import gregtech.content.blockentity.machine.MoldBasinBlockEntity;
import gregtech.content.blockentity.machine.MoldBlockEntity;
import gregtech.content.registry.GTSounds;
import gregtech.engine.machine.GTMachineBlock;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.platform.BlockRightClickContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Handles interactions with smeltery components (mold, basin, faucet, crossing).
 */
public final class SmelteryInteractionHandler {
    private SmelteryInteractionHandler() {}

    public static void onRightClickBlock(BlockRightClickContext event) {
        BlockPos pos = event.pos();
        BlockEntity blockEntity = event.level().getBlockEntity(pos);
        if (blockEntity == null) return;
        BlockState state = event.level().getBlockState(pos);

        Player player = event.player();
        ItemStack held = player.getItemInHand(event.hand());
        BlockHitResult hit = event.hitVec();

        // Placing infrastructure must not pick up a casting or trigger a pour instead.
        if (held.getItem() instanceof net.minecraft.world.item.BlockItem
                && (blockEntity instanceof MoldBlockEntity || blockEntity instanceof MoldBasinBlockEntity)) return;

        if (blockEntity instanceof MoldBlockEntity mold) {
            if (event.level().isClientSide()) {
                player.swing(event.hand());
                if (hit.getDirection() == Direction.UP) {
                    event.cancel(InteractionResult.CONSUME);
                }
                return;
            }
            InteractionResult result = handleMoldInteraction(mold, player, event.hand(), held, event.level(), hit);
            if (result != InteractionResult.PASS) {
                event.cancel(result);
            }
        } else if (blockEntity instanceof MoldBasinBlockEntity basin) {
            if (event.level().isClientSide()) {
                player.swing(event.hand());
                if (topOrInnerFace(state, hit)) {
                    event.cancel(InteractionResult.CONSUME);
                }
                return;
            }
            InteractionResult result = handleBasinInteraction(basin, player, event.hand(), held, event.level(), hit);
            if (result != InteractionResult.PASS) {
                event.cancel(result);
            }
        } else if (blockEntity instanceof CrucibleFaucetBlockEntity faucet) {
            if (event.level().isClientSide()) {
                player.swing(event.hand());
                event.cancel(InteractionResult.CONSUME);
                return;
            }
            InteractionResult result = handleFaucetInteraction(faucet, player, event.hand(), held, event.level());
            if (result != InteractionResult.PASS) {
                event.cancel(result);
            }
        }
    }

    public static void onLeftClickBlock(
            Level level, BlockPos pos, Player player, InteractionHand hand, Direction clickedFace) {
        if (level.isClientSide()) return;

        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (blockEntity == null) return;

        ItemStack held = player.getItemInHand(hand);

        if (blockEntity instanceof MoldBlockEntity mold) {
            double hitX = 0.5 + clickedFace.getStepX() * 0.5;
            double hitZ = 0.5 + clickedFace.getStepZ() * 0.5;
            handleMoldToolClick(mold, player, held, clickedFace, hitX, hitZ, level, pos);
        }
    }

    /** Play the wrench sound after the dismantling check accepts the break. */
    public static void onBlockBreak(LevelAccessor level, BlockPos pos, BlockState state, Player player) {
        if (level.isClientSide()) return;
        ItemStack tool = player.getMainHandItem();
        if (!GTToolHelper.isMachineWrench(tool)) return;
        var block = state.getBlock();
        if (!(block instanceof GTMachineBlock)
                && (player.isCreative() || !(block instanceof HopperBlock || block instanceof QueueHopperBlock)))
            return;
        level.playSound(null, pos, GTSounds.WRENCH.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
    }

    private static InteractionResult handleMoldInteraction(
            MoldBlockEntity mold,
            Player player,
            InteractionHand hand,
            ItemStack held,
            Level level,
            BlockHitResult hit) {
        if (held.getItem() instanceof net.minecraft.world.item.BlockItem) return InteractionResult.PASS;
        // Original ordinary activation works with any held item or unrelated GT tool.
        // Only the specific mold tools below take precedence. The held item is never
        // melted: a top click asks the adjacent crucible to pour.
        boolean moldTool = GTToolHelper.matchesTool(held, GTToolType.CHISEL)
                || GTToolHelper.matchesTool(held, GTToolType.SOFT_HAMMER)
                || GTToolHelper.matchesTool(held, GTToolType.MONKEY_WRENCH);
        if (!moldTool) {
            if (hit.getDirection() == Direction.DOWN) return InteractionResult.PASS;
            boolean usingPincers = GTToolHelper.matchesTool(held, GTToolType.PINCERS);
            boolean pickedUp = mold.tryPickupWithPincers(player, usingPincers);
            if (pickedUp) {
                if (usingPincers) {
                    GTToolHelper.damageForUse(held, 1, player);
                }
                player.swing(hand);
                return InteractionResult.CONSUME;
            }
            InteractionResult pourResult = hit.getDirection() == Direction.UP
                    ? mold.tryPour(player, gregtech.engine.tool.ToolInteractions.selectedFace(hit))
                    : InteractionResult.PASS;
            if (pourResult != InteractionResult.PASS) {
                player.swing(hand);
                return pourResult;
            }
            // GT6 consumes top/side activation even when there is nothing to pick up or pour.
            return InteractionResult.CONSUME;
        }
        // Chisel shape selection on top face
        if (GTToolHelper.matchesTool(held, GTToolType.CHISEL)) {
            if (hit.getDirection() == Direction.UP) {
                double hitX = hit.getLocation().x - mold.getBlockPos().getX();
                double hitZ = hit.getLocation().z - mold.getBlockPos().getZ();
                boolean changed = mold.trySelectShape(player, hand, hitX, hitZ);
                if (changed) {
                    level.playSound(null, mold.getBlockPos(), SoundEvents.METAL_BREAK, SoundSource.BLOCKS, 0.5F, 0.5F);
                    GTToolHelper.damageForUse(held, 1, player);
                }
            }
            player.swing(hand);
            return InteractionResult.CONSUME;
        }
        // Soft hammer: reset settings
        if (GTToolHelper.matchesTool(held, GTToolType.SOFT_HAMMER)) {
            mold.resetSettings();
            level.playSound(null, mold.getBlockPos(), SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.1F, 1.0F);
            GTToolHelper.damageForUse(held, 1, player);
            player.swing(hand);
            return InteractionResult.CONSUME;
        }
        // Monkey wrench: toggle auto-input / redstone
        if (GTToolHelper.matchesTool(held, GTToolType.MONKEY_WRENCH)) {
            Direction clickedFace = gregtech.engine.tool.ToolInteractions.selectedFace(hit);
            if (clickedFace == Direction.UP) {
                mold.toggleRedstoneControl();
                player.displayClientMessage(
                        net.minecraft.network.chat.Component.translatable(
                                "message.gt6ce.mold.redstone",
                                net.minecraft.network.chat.Component.translatable(
                                        mold.isUseRedstone() ? "options.on" : "options.off")),
                        true);
            } else if (clickedFace.getAxis().isHorizontal()) {
                mold.toggleAutoInput(clickedFace);
                player.displayClientMessage(
                        net.minecraft.network.chat.Component.translatable(
                                "message.gt6ce.mold.auto_input",
                                net.minecraft.network.chat.Component.translatable(
                                        "jade.gt6ce.direction." + clickedFace.getName()),
                                net.minecraft.network.chat.Component.translatable(
                                        (mold.getAutoPullDirections() & (1 << clickedFace.ordinal())) != 0
                                                ? "options.on"
                                                : "options.off")),
                        true);
            }
            level.playSound(null, mold.getBlockPos(), GTSounds.WRENCH.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
            GTToolHelper.damageForUse(held, 1, player);
            player.swing(hand);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    private static InteractionResult handleBasinInteraction(
            MoldBasinBlockEntity basin,
            Player player,
            InteractionHand hand,
            ItemStack held,
            Level level,
            BlockHitResult hit) {
        if (held.getItem() instanceof net.minecraft.world.item.BlockItem) return InteractionResult.PASS;
        // Original basin activation accepts any held item on top; the monkey wrench
        // keeps its dedicated auto-input toggle instead of picking up or pouring.
        if (topOrInnerFace(basin.getBlockState(), hit) && !GTToolHelper.matchesTool(held, GTToolType.MONKEY_WRENCH)) {
            boolean usingPincers = GTToolHelper.matchesTool(held, GTToolType.PINCERS);
            boolean pickedUp = basin.tryPickupWithPincers(player, usingPincers);
            if (pickedUp) {
                level.playSound(null, basin.getBlockPos(), SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.3F, 1.0F);
                if (usingPincers) {
                    GTToolHelper.damageForUse(held, 1, player);
                }
                player.swing(hand);
                return InteractionResult.CONSUME;
            }
            InteractionResult pourResult = basin.tryPour(player);
            if (pourResult != InteractionResult.PASS) {
                player.swing(hand);
                return pourResult;
            }
            return InteractionResult.PASS;
        }
        // Monkey wrench to toggle auto-pull on top face
        if (GTToolHelper.matchesTool(held, GTToolType.MONKEY_WRENCH)) {
            basin.toggleAutoInput(Direction.UP);
            GTToolHelper.damageForUse(held, 1, player);
            player.swing(hand);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    /** The open mouth and every inner wall face accept the vessel's own interaction. */
    private static boolean topOrInnerFace(BlockState state, BlockHitResult hit) {
        return hit.getDirection() == Direction.UP || VesselInnerFaces.isInnerFace(state, hit);
    }

    private static InteractionResult handleFaucetInteraction(
            CrucibleFaucetBlockEntity faucet, Player player, InteractionHand hand, ItemStack held, Level level) {
        // Wrench rotation is handled by CrucibleFaucetBlock.use() — let it pass through
        if (GTToolHelper.isMachineWrench(held)) {
            return InteractionResult.PASS;
        }
        boolean poured = faucet.pullFromCrucible();
        if (poured) {
            level.playSound(null, faucet.getBlockPos(), SoundEvents.BUCKET_EMPTY_LAVA, SoundSource.BLOCKS, 0.5F, 1.0F);
        }
        player.swing(hand);
        return InteractionResult.CONSUME;
    }

    private static void handleMoldToolClick(
            MoldBlockEntity mold,
            Player player,
            ItemStack held,
            Direction clickedFace,
            double hitX,
            double hitZ,
            Level level,
            BlockPos pos) {
        boolean consumed = false;

        if (GTToolHelper.matchesTool(held, GTToolType.CHISEL) && clickedFace == Direction.UP) {
            consumed = mold.trySelectShape(player, InteractionHand.MAIN_HAND, hitX, hitZ);
            if (consumed) {
                level.playSound(null, pos, SoundEvents.METAL_BREAK, SoundSource.BLOCKS, 0.5F, 0.5F);
            }
        } else if (GTToolHelper.matchesTool(held, GTToolType.SOFT_HAMMER)) {
            mold.resetSettings();
            consumed = true;
            level.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.1F, 1.0F);
        } else if (GTToolHelper.matchesTool(held, GTToolType.MONKEY_WRENCH)) {
            if (clickedFace == Direction.UP) {
                mold.toggleRedstoneControl();
                player.displayClientMessage(
                        net.minecraft.network.chat.Component.translatable(
                                "message.gt6ce.mold.redstone",
                                net.minecraft.network.chat.Component.translatable(
                                        mold.isUseRedstone() ? "options.on" : "options.off")),
                        true);
            } else if (clickedFace.getAxis().isHorizontal()) {
                mold.toggleAutoInput(clickedFace);
                player.displayClientMessage(
                        net.minecraft.network.chat.Component.translatable(
                                "message.gt6ce.mold.auto_input",
                                net.minecraft.network.chat.Component.translatable(
                                        "jade.gt6ce.direction." + clickedFace.getName()),
                                net.minecraft.network.chat.Component.translatable(
                                        (mold.getAutoPullDirections() & (1 << clickedFace.ordinal())) != 0
                                                ? "options.on"
                                                : "options.off")),
                        true);
            }
            level.playSound(null, pos, GTSounds.WRENCH.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
            consumed = true;
        } else if (GTToolHelper.matchesTool(held, GTToolType.PINCERS)) {
            boolean pickedUp = mold.tryPickupWithPincers(player, true);
            if (pickedUp) {
                GTToolHelper.damageForUse(held, 1, player);
            }
            return;
        }

        if (consumed) {
            GTToolHelper.damageForUse(held, 1, player);
        }
    }
}
