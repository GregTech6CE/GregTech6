package gregtech.content.block.tool;

import net.minecraft.world.entity.player.Player;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
*///?} else {
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
//?}


@EventBusSubscriber(modid = gregtech.engine.mod.GregTechIdentity.MOD_ID)
public final class ScaffoldMovement {
    private ScaffoldMovement() {}

    @SubscribeEvent
//? if >=1.21.1 {
    /*public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
*///?} else {
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Player player = event.player;
//?}
        // Cancel gravity after ladder travel without cancelling upward movement.
        var velocity = player.getDeltaMovement();
        if (velocity.y >= 0 || player.onGround() || player.isShiftKeyDown() || player.getAbilities().flying
                || player.isPassenger() || player.isInWater() || player.isFallFlying()) return;
        var pos = player.blockPosition();
        var state = player.level().getBlockState(pos);
        if (state.getBlock() instanceof ScaffoldBlock scaffold
                && scaffold.isScaffolding(state, player.level(), pos, player)) {
            player.setDeltaMovement(velocity.x, 0, velocity.z);
        }
    }
}
