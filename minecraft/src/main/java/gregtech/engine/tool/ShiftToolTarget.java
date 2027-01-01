package gregtech.engine.tool;

import gregtech.bridge.platform.Mc;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;

/** Block opt-in for tool actions bypassed by vanilla secondary use. */
public interface ShiftToolTarget {
    boolean supportsShiftTool(GTToolType tool);

    static InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        var stack = context.getItemInHand();
        var type = GTToolHelper.getType(stack);
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var state = level.getBlockState(pos);
        var block = state.getBlock();
        boolean screwdriver = type == GTToolType.SCREWDRIVER && block instanceof ScrewdriverUseTarget;
        if (!screwdriver
                && !(player.isShiftKeyDown()
                        && block instanceof ShiftToolTarget target
                        && target.supportsShiftTool(type))) return InteractionResult.PASS;
        if (!GTToolHelper.matchesTool(stack, type)) return InteractionResult.PASS;
        if (!player.mayBuild() || !level.mayInteract(player, pos)) return InteractionResult.FAIL;

        var hit = new BlockHitResult(context.getClickLocation(), context.getClickedFace(), pos, context.isInside());
        if (screwdriver)
            return ((ScrewdriverUseTarget) block).useScrewdriver(state, level, pos, player, context.getHand(), hit);
        return Mc.useBlock(state, stack, level, pos, player, context.getHand(), hit);
    }
}
