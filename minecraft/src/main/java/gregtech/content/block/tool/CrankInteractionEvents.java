/* Derived from GregTech-6 Team / Gregorius Techneticies; LGPL-3.0-or-later. */
package gregtech.content.block.tool;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

public final class CrankInteractionEvents {
    private CrankInteractionEvents() {}
    // Weak keys avoid retaining disconnected players/worlds. Targets are transient, as in GT6.
    private static final Map<Player, BlockPos> LAST_TARGET = new WeakHashMap<>();

    static void target(Player player, BlockPos pos) {
        if (player.level().isClientSide) return;
        if (player.level().getBlockState(pos).getBlock() instanceof CrankBlock) {
            LAST_TARGET.put(player, pos.immutable());
        } else {
            LAST_TARGET.remove(player);
        }
    }

    public static void blockClick(Player player, BlockPos pos) {
        target(player, pos);
    }

    public static void blockAttack(Player player, BlockPos pos) {
        target(player, pos);
    }

    public static void airUse(Level level, Player player) {
        if (!level.isClientSide) LAST_TARGET.remove(player);
    }

    public static void logout(Player player) {
        LAST_TARGET.remove(player);
    }

    static List<Player> operators(ServerLevel level, BlockPos pos) {
        List<Player> result = new ArrayList<>();
        LAST_TARGET.forEach((player, target) -> {
            if (player.isAlive()
                    && !player.isRemoved()
                    && player.level() == level
                    && pos.equals(target)
                    && (player.isCreative()
                            || player.distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) <= 36))
                result.add(player);
        });
        return result;
    }
}
