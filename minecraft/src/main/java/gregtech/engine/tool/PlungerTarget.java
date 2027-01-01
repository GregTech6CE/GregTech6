package gregtech.engine.tool;

import gregtech.bridge.tool.ToolDamage;
import gregtech.content.world.GarbageData;
import gregtech.engine.fluid.FluidAmount;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

/** A dedicated plunger action owns the click even if its tanks are empty or locked. */
public interface PlungerTarget {
    default boolean handlesPlunger() {
        return true;
    }

    InteractionResult usePlunger(Player player, InteractionHand hand, BlockHitResult hit);

    /** Fixed-price maintenance: pay once for the actual receipt, never for an empty or locked tank. */
    static boolean recover(Level level, Player player, InteractionHand hand, FluidAmount drained) {
        if (drained.isEmpty()) return false;
        GarbageData.get(level).trash(drained);
        GTToolHelper.damageForToolClickReturn(player.getItemInHand(hand), 100L, player, ToolDamage.slot(hand));
        return true;
    }
}
