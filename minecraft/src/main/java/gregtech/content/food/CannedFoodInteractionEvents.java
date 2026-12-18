/* Derived from GregTech-6 Team / Gregorius Techneticies; LGPL-3.0-or-later. */
package gregtech.content.food;

import gregtech.content.item.CannedFoodItem;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Original MultiItem behavior runs before vanilla handles owner right-click as sitting. */
public final class CannedFoodInteractionEvents {
    private CannedFoodInteractionEvents() {}

    public static InteractionResult interact(ItemStack stack, Player player, Entity entity, InteractionHand hand) {
        if (!(stack.getItem() instanceof CannedFoodItem can) || !(entity instanceof LivingEntity target)) return null;
        var outcome = can.interactLivingEntity(stack, player, target, hand);
        return outcome.consumesAction() ? outcome : null;
    }
}
