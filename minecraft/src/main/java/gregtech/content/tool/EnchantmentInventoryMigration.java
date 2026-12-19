package gregtech.content.tool;

import gregtech.engine.tool.MaterialEnchantmentStacks;
import net.minecraft.world.entity.player.Player;

public final class EnchantmentInventoryMigration {
    private EnchantmentInventoryMigration() {}

    public static void tick(Player player) {
        if (player.level().isClientSide || player.tickCount % 20 != 0) return;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++)
            MaterialEnchantmentStacks.migrateLegacy(player.getInventory().getItem(i), player.level());
    }
}
