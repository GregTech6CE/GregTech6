package gregtech.engine.fluid;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.content.block.machine.CreativeFluidTankBlock;
import gregtech.content.block.tool.FluidAttachmentBlock;
import gregtech.content.cover.CoverAdmission;
import gregtech.content.cover.CoverItems;
import gregtech.content.cover.CoverUtilityBehaviors;
import gregtech.content.cover.PanelCoverHost;
import gregtech.content.item.PortableFluidItemUse;
import gregtech.content.logistics.LogisticsCoverHost;
import gregtech.content.logistics.LogisticsCoverType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Handheld right-click fill behavior for a pre-filled {@code gt6ce:creative_fluid_tank}.
 *
 * <p>When holding a pre-filled creative tank without sneaking, clicking any GT6CE tank, machine,
 * pipe, crucible, or fluid attachment fills the target without consuming the tank. Sneaking or
 * clicking a non-fluid block falls through to standard block placement. Filter covers on the
 * clicked face retain precedence so fluid filters can sample the tank and item filters can reject it.</p>
 */
public final class CreativeFluidTankInteraction {
    private CreativeFluidTankInteraction() {}

    public static InteractionResult useFirst(ItemStack stack, UseOnContext context) {
        if (!CreativeFluidTankData.hasFluid(stack)) return InteractionResult.PASS;
        var player = context.getPlayer();
        if (player == null || player.isShiftKeyDown()) return InteractionResult.PASS;
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var face = context.getClickedFace();
        if (!level.hasChunkAt(pos) || !level.mayInteract(player, pos) || !player.mayUseItemAt(pos, face, stack)) {
            return InteractionResult.PASS;
        }
        if (passesToFilterCover(level, pos, face)) return InteractionResult.PASS;
        var state = level.getBlockState(pos);
        if (state.getBlock() instanceof CreativeFluidTankBlock) return InteractionResult.PASS;
        if (!isFluidFillTarget(level, pos, state)) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;

        var fluid = CreativeFluidTankData.read(stack, level.registryAccess());
        if (fluid.isEmpty()) return InteractionResult.PASS;
        var offered = fluid.withAmount(Integer.MAX_VALUE);

        if (state.getBlock() instanceof FluidAttachmentBlock attachment) {
            var facing = state.getValue(FluidAttachmentBlock.FACING);
            var targetPos = pos.relative(facing);
            var raw = attachment.attachedHandler(level, targetPos, facing.getOpposite());
            if (raw != null) fillHandler(level.getBlockEntity(targetPos), attachment.access(raw), offered);
            return InteractionResult.CONSUME;
        }
        for (var side : Direction.values()) {
            GTFluidHandler handler = BlockCapabilities.fluidHandler(level, pos, side);
            if (handler != null && fillHandler(level.getBlockEntity(pos), handler, offered)) {
                return InteractionResult.CONSUME;
            }
        }
        return InteractionResult.CONSUME;
    }

    /** Prevents accidental block placement when clicking a filter cover face with a filled creative tank. */
    public static boolean blocksPlacementOnCover(ItemStack stack, UseOnContext context) {
        if (!CreativeFluidTankData.hasFluid(stack)) return false;
        var player = context.getPlayer();
        if (player == null || player.isShiftKeyDown()) return false;
        return passesToFilterCover(context.getLevel(), context.getClickedPos(), context.getClickedFace());
    }

    private static boolean isFluidFillTarget(
            Level level, BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        if (state.getBlock() instanceof FluidAttachmentBlock) return true;
        var entity = level.getBlockEntity(pos);
        if (PortableFluidItemUse.isBlockHandled(state, entity)) return true;
        for (var side : Direction.values()) {
            if (BlockCapabilities.fluidHandler(level, pos, side) != null) return true;
        }
        return false;
    }

    /** A bounded series of native transfers fills large tanks without hanging on void sinks. */
    private static boolean fillHandler(BlockEntity target, GTFluidHandler handler, FluidAmount offered) {
        long capacity = FluidStorageInspection.read(target, handler).capacity();
        long remaining = Math.max(Integer.MAX_VALUE, capacity);
        boolean filled = false;
        for (int batch = 0; batch < 64 && remaining > 0; batch++) {
            var portion = offered.withAmount(Math.min(Integer.MAX_VALUE, remaining));
            int accepted = handler.fill(portion, GTFluidHandler.FluidAction.EXECUTE);
            if (accepted <= 0) break;
            remaining -= Math.min(accepted, portion.amount());
            filled = true;
            if (accepted < portion.amount()) break;
        }
        return filled;
    }

    /**
     * An attached filter cover owns the face: fluid filters sample the tank's fluid, and item
     * filters/retrievers explicitly reject filled creative tanks without filling behind them.
     */
    public static boolean passesToFilterCover(Level level, BlockPos pos, Direction face) {
        var entity = level.getBlockEntity(pos);
        if (entity instanceof PanelCoverHost host) {
            var installed = CoverAdmission.activeCover(host, face);
            var id = CoverItems.behavior(installed);
            if (CoverUtilityBehaviors.FILTER_FLUID.equals(id)) return true;
            if (CoverUtilityBehaviors.FILTER_ITEM.equals(id) || CoverUtilityBehaviors.RETRIEVER_ITEM.equals(id)) {
                return true;
            }
        }
        if (entity instanceof LogisticsCoverHost host) {
            var installed = host.logisticsCovers().active(face);
            var type = LogisticsCoverType.of(installed);
            if (type != null && type.filtered()) {
                return type.channel() == LogisticsCoverType.Channel.FLUID
                        || type.channel() == LogisticsCoverType.Channel.ITEM;
            }
        }
        return false;
    }
}
