/* Derived from GregTech-6 Team / Gregorius Techneticies; LGPL-3.0-or-later.
 * Original authors and license retained; see NOTICE and source provenance. */
package gregtech.content.item;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;

/** The three 16-bucket air cans replenish breath and return the same empty can. */
public final class AirCanItem extends TechItem {
    public AirCanItem(String name, Properties props) {
        super(name, props);
    }

    private static void giveEmptyCan(Player player) {
        var stack = emptyCan();
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }

    private static ItemStack emptyCan() {
        return new ItemStack(
                BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "empty_food_can")));
    }

    @Override
    public boolean hasCraftingRemainingItem(ItemStack stack) {
        return true;
    }

    @Override
    public ItemStack getCraftingRemainingItem(ItemStack stack) {
        return emptyCan();
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.DRINK;
    }

    @Override
    protected int onGetUseDuration(ItemStack stack, @javax.annotation.Nullable LivingEntity entity) {
        return 16;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (!player.canEat(true)) return InteractionResultHolder.fail(stack);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (!(entity instanceof Player player)) return stack;
        if (!level.isClientSide) {
            player.setAirSupply(player.getAirSupply() + 400);
            player.awardStat(net.minecraft.stats.Stats.ITEM_USED.get(this));
            level.playSound(
                    null,
                    player.getX(),
                    player.getY(),
                    player.getZ(),
                    net.minecraft.sounds.SoundEvents.PLAYER_BURP,
                    net.minecraft.sounds.SoundSource.PLAYERS,
                    .5f,
                    .9f + player.getRandom().nextFloat() * .1f);
        }
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
            if (stack.isEmpty()) return emptyCan();
            if (!level.isClientSide) giveEmptyCan(player);
        }
        return stack;
    }
}
