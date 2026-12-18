package gregtech.content.block.tool;

import net.minecraft.world.entity.player.Player;

public final class ScaffoldMovement {
    private ScaffoldMovement() {}

    public static void onPlayerTick(Player player) {
        // Cancel gravity after ladder travel without cancelling upward movement.
        var velocity = player.getDeltaMovement();
        if (velocity.y >= 0
                || player.onGround()
                || player.isShiftKeyDown()
                || player.getAbilities().flying
                || player.isPassenger()
                || player.isInWater()
                || player.isFallFlying()) return;
        var pos = player.blockPosition();
        var state = player.level().getBlockState(pos);
        if (state.getBlock() instanceof ScaffoldBlock scaffold
                && scaffold.isScaffolding(state, player.level(), pos, player)) {
            player.setDeltaMovement(velocity.x, 0, velocity.z);
        }
    }
}
