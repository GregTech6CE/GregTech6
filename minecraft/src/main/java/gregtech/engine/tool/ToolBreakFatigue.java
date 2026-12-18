package gregtech.engine.tool;

import gregtech.content.item.GTToolItem;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** GT_API_Proxy.onPlayerDestroyItem and ToolStats.afterBreaking. */
public final class ToolBreakFatigue {
    private ToolBreakFatigue() {}

    public static void onBreak(Player player, ItemStack original) {
        apply(player, original);
        refill(player, original);
    }

    /** GT6 {@code GT_API_Proxy.onPlayerDestroyItem}: a broken tool is replaced from the inventory. */
    public static void refill(Player player, ItemStack broken) {
        if (player.level().isClientSide || player.isCreative() || player.isSpectator() || broken.isEmpty()) return;
        var inventory = player.getInventory();
        int slot = inventory.selected;
        if (!inventory.getItem(slot).isEmpty()) return;
        for (int i = 0; i < 36; i++) {
            if (i == slot) continue;
            ItemStack candidate = inventory.getItem(i);
            if (candidate.isEmpty() || candidate.getItem() != broken.getItem()) continue;
            inventory.setItem(slot, candidate.copy());
            inventory.setItem(i, ItemStack.EMPTY);
            if (player instanceof net.minecraft.server.level.ServerPlayer server)
                server.containerMenu.broadcastChanges();
            return;
        }
    }

    public static void apply(Player player, ItemStack broken) {
        if (player.level().isClientSide
                || player.isCreative()
                || player.isSpectator()
                || !gregtech.GregTechConfig.Rule.TOOL_BREAK_FATIGUE.enabled()) return;
        if (broken.getItem() instanceof GTToolItem) {
            var type = GTToolHelper.getType(broken);
            if (type == GTToolType.FLINT_AND_TINDER
                    || type == GTToolType.MAGNIFYING_GLASS
                    || type == GTToolType.BUILDER_WAND) return;
        } else if (!(broken.getItem() instanceof net.minecraft.world.item.DiggerItem)
                && !(broken.getItem() instanceof net.minecraft.world.item.SwordItem)) return;
        player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 300, 2, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 1200, 2, false, false));
    }
}
