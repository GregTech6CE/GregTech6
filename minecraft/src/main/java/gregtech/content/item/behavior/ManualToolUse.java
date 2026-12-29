package gregtech.content.item.behavior;

import gregtech.bridge.platform.LoaderHooks;
import gregtech.bridge.tool.ToolDamage;
import gregtech.content.block.GTGrassBlock;
import gregtech.engine.tool.GTToolHelper;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TripWireBlock;
import net.minecraft.world.level.gameevent.GameEvent;

/** GT6 ToolCompat hoe and Behavior_TripwireCutting block interactions. */
public final class ManualToolUse {
    private ManualToolUse() {}

    public static InteractionResult till(UseOnContext context) {
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var player = context.getPlayer();
        if (context.getClickedFace() == Direction.DOWN || !ManualToolBehaviorAccess.mayEdit(level, player, pos))
            return InteractionResult.PASS;
        var above = pos.above();
        var top = level.getBlockState(above);
        if (!top.getCollisionShape(level, above).isEmpty()) return InteractionResult.PASS;

        var state = level.getBlockState(pos);
        // GT6 accepts non-colliding cover as well as air, and includes its own grass variants.
        boolean gtSoil = state.getBlock() instanceof GTGrassBlock
                || !top.isAir() && (state.is(Blocks.DIRT) || state.is(Blocks.GRASS_BLOCK));
        var result = LoaderHooks.tillState(state, context, gtSoil ? Blocks.FARMLAND.defaultBlockState() : null);
        if (result == null || result == state) return InteractionResult.PASS;
        level.playSound(player, pos, SoundEvents.HOE_TILL, SoundSource.BLOCKS, 1.0F, 1.0F);
        if (!level.isClientSide) {
            HoeItem.changeIntoState(result).accept(context);
            GTToolHelper.damageForUse(context.getItemInHand(), 100, player, ToolDamage.slot(context.getHand()));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    public static InteractionResult cutTripwire(UseOnContext context) {
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var state = level.getBlockState(pos);
        if (!state.is(Blocks.TRIPWIRE) || !ManualToolBehaviorAccess.mayEdit(level, context.getPlayer(), pos))
            return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(context.getPlayer() instanceof ServerPlayer player) || !LoaderHooks.allowBlockBreak(player, pos, state))
            return InteractionResult.FAIL;

        // TripWireBlock.onRemove reads the outgoing state when notifying the hooks.
        var disarmed = state.setValue(TripWireBlock.DISARMED, true);
        level.setBlock(pos, disarmed, Block.UPDATE_INVISIBLE);
        var tool = context.getItemInHand();
        if (!disarmed.onDestroyedByPlayer(level, pos, player, true, disarmed.getFluidState()))
            return InteractionResult.FAIL;
        disarmed.getBlock().destroy(level, pos, disarmed);
        if (!player.isCreative()) disarmed.getBlock().playerDestroy(level, player, pos, disarmed, null, tool);
        level.gameEvent(player, GameEvent.SHEAR, pos);
        level.playSound(null, pos, SoundEvents.SHEEP_SHEAR, SoundSource.BLOCKS, 1.0F, 1.0F);
        GTToolHelper.damageForUse(tool, 100, player, ToolDamage.slot(context.getHand()));
        return InteractionResult.CONSUME;
    }
}
