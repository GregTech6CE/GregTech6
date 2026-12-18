package gregtech.content.food;

import gregtech.content.nuclear.PlayerRadiation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * GT6 {@code GT_API_Proxy.onItemUseFinish}'s food branch, reduced to the one statistic the port keeps:
 * radiation. Eating a food whose item has a radiation value routes it into {@link PlayerRadiation}.
 *
 * <p>GT6 subscribes with {@code EventPriority.LOWEST} to the 1.7.10 {@code PlayerUseItemEvent.Finish};
 * this handler is registered at {@code LOWEST} on the finish-use event so another mod can still
 * replace the item before the radiation is read.
 */
public final class FoodStatEvents {
    private FoodStatEvents() {}

    /** Applies GT6's FoodStat radiation value when a food item finishes ({@code GT_API_Proxy}). */
    public static void onItemUseFinish(LivingEntity entity, ItemStack stack) {
        if (entity.level().isClientSide || !(entity instanceof Player player)) {
            return;
        }
        Integer radiation = GTFoodStats.radiation(stack);
        if (radiation == null || radiation == 0) {
            return;
        }
        // GT6 routes this into the tracker's sixth value (mRadiation); the port's radiation tracker is
        // PlayerRadiation, whose persistent key is the same kind of 7-bit dose.
        PlayerRadiation.change(player, radiation);
    }
}
