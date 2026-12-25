package gregtech.engine.tool;

import gregtech.content.tool.MaterialToolEnchantments;
import gregtech.engine.stack.EnchantmentCompat;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class MaterialEnchantmentStacks {
    private MaterialEnchantmentStacks() {}

    public static int level(ItemStack stack, String name, Level level) {
        var id = ResourceLocation.parse(MaterialToolEnchantments.id(name));
        return EnchantmentCompat.level(stack, id, level);
    }

    /** Hidden legacy registrations exist only so an old stack can be decoded and upgraded. */
    public static void migrateLegacy(ItemStack stack, Level level) {
        EnchantmentCompat.migrateLegacyIds(stack, level, MaterialToolEnchantments::id);
    }
}
