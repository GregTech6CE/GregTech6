package gregtech.engine.tool;

import gregtech.bridge.stack.EnchantmentCompat;
import gregtech.bridge.stack.StackData;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.tool.MaterialToolEnchantments;
import gregtech.engine.material.FormIdentity;
import gregtech.engine.material.ItemMaterialForms;
import java.util.LinkedHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Material ammunition uses real enchantments, including the original caliber looting multiplier. */
public final class MaterialEnchantmentStacks {
    private static final String AMMO_APPLIED = "gt.ammo_enchantments.v2";

    private MaterialEnchantmentStacks() {}

    /** Only complete native ammunition receives combat stats and material enchantments. */
    public static FormIdentity ammunitionForm(ItemStack stack) {
        var form = ItemMaterialForms.nativeItemForm(stack);
        return form != null && form.prefix().hasEmptyAmmunitionForm() ? form : null;
    }

    public static void applyAmmo(ItemStack stack, Level level) {
        var form = ammunitionForm(stack);
        if (form == null || StackData.getBoolean(stack, AMMO_APPLIED, false)) return;
        int multiplier = form.prefix() == MaterialPrefix.bulletGtLarge
                ? 3
                : form.prefix() == MaterialPrefix.bulletGtMedium ? 2 : 1;
        var levels = new LinkedHashMap<ResourceLocation, Integer>();
        for (var entry : MaterialToolEnchantments.ammunition(form.material()).entrySet()) {
            int value = entry.getValue() * (entry.getKey().equals("looting") ? multiplier : 1);
            levels.merge(ResourceLocation.parse(MaterialToolEnchantments.id(entry.getKey())), value, Math::max);
        }
        EnchantmentCompat.upgradeAll(stack, levels, level.registryAccess());
        StackData.putBoolean(stack, AMMO_APPLIED, true);
    }

    public static int level(ItemStack stack, String name, Level level) {
        var id = ResourceLocation.parse(MaterialToolEnchantments.id(name));
        return EnchantmentCompat.level(stack, id, level);
    }

    public static float damageBonus(ItemStack ammo, Entity target, DamageSource source) {
        return EnchantmentCompat.damageBonus(ammo, target, source);
    }

    /** Only run the ammunition's attacker effects; the native hit already processes the target's armor. */
    public static void postAttack(ItemStack ammo, Entity target, DamageSource source) {
        EnchantmentCompat.postAttack(ammo, target, source);
    }
}
