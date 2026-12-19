package gregtech.event;

import gregtech.content.item.behavior.AxeColumnHarvest;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

public final class AxeColumnEvents {
    private AxeColumnEvents() {}

    public static float speed(Player player, BlockState state, BlockPos pos, float currentSpeed) {
        return AxeColumnHarvest.speed(player, player.getMainHandItem(), state, pos, currentSpeed);
    }
}
