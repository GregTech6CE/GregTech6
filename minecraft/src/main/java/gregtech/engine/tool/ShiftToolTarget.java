package gregtech.engine.tool;

import gregtech.bridge.platform.Mc;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;

/** Block opt-in for tool actions bypassed by vanilla secondary use. */
public interface ShiftToolTarget {
    boolean supportsShiftTool(GTToolType tool);

    /** A declared adjustment takes priority over switching a pocket tool's mode. */
    static boolean accepts(Block block, ItemStack stack, boolean sneaking) {
        var type = GTToolHelper.getType(stack);
        return (type == GTToolType.SCREWDRIVER && block instanceof ScrewdriverUseTarget
                        || sneaking && block instanceof ShiftToolTarget target && target.supportsShiftTool(type))
                && GTToolHelper.matchesTool(stack, type);
    }

    static InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        var stack = context.getItemInHand();
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var state = level.getBlockState(pos);
        var block = state.getBlock();
        if (!accepts(block, stack, player.isShiftKeyDown())) return InteractionResult.PASS;
        if (!player.mayBuild() || !level.mayInteract(player, pos)) return InteractionResult.FAIL;

        var hit = new BlockHitResult(context.getClickLocation(), context.getClickedFace(), pos, context.isInside());
        if (block instanceof ScrewdriverUseTarget target && GTToolHelper.isScrewdriver(stack))
            return target.useScrewdriver(state, level, pos, player, context.getHand(), hit);
        return Mc.useBlock(state, stack, level, pos, player, context.getHand(), hit);
    }
}
