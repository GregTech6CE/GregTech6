package gregtech.event;

import gregtech.bridge.tool.ToolDamage;
import gregtech.content.item.behavior.ItemBehaviors;
import gregtech.platform.BlockRightClickContext;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Items;

/** Vanilla flint and steel as GT6's {@code TOOL_igniter}; unclaimed clicks keep vanilla fire placement. */
public final class IgnitableBlockHandler {
    private IgnitableBlockHandler() {}

    public static void ignite(BlockRightClickContext event) {
        var level = event.level();
        var player = event.player();
        var held = player.getItemInHand(event.hand());
        if (level.isClientSide
                || !held.is(Items.FLINT_AND_STEEL)
                || !player.mayBuild()
                || !level.mayInteract(player, event.pos())) return;
        var hit = event.hitVec();
        var pos = event.pos();
        long cost = ItemBehaviors.igniteToolClick(
                level,
                pos,
                hit.getDirection(),
                player,
                held,
                player.isShiftKeyDown(),
                (float) (hit.getLocation().x - pos.getX()),
                (float) (hit.getLocation().y - pos.getY()),
                (float) (hit.getLocation().z - pos.getZ()));
        if (cost <= 0) return;
        if (!player.isCreative()) {
            ToolDamage.hurtAndBreak(held, 1, player, event.hand());
        }
        level.playSound(null, pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
        event.cancel(InteractionResult.CONSUME);
    }
}
