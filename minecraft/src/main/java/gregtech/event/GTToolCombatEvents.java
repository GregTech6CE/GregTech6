package gregtech.event;

import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * GT6 wrench combat rules that lived in {@code GT_Tool_Wrench}:
 * doubled damage against golems and doubled hurt cooldown.
 */
public final class GTToolCombatEvents {
    private GTToolCombatEvents() {}

    /** Applies the golem damage bonus before the incoming hit is compared to the last hit. */
    public static float wrenchDamage(LivingEntity target, DamageSource source, float damage) {
        return damage > 0.0F && !target.level().isClientSide && isGolem(target) && wrenchType(source) != null
                ? damage * 2.0F
                : damage;
    }

    public static void applyWrenchCooldown(
            LivingEntity target, DamageSource source, float damage, boolean requireServer) {
        GTToolType type = wrenchType(source);
        if (type == null || damage <= 0.0F) return;
        if (requireServer && target.level().isClientSide) return;
        extendCooldown(target, type);
    }

    private static GTToolType wrenchType(DamageSource source) {
        Entity attacker = source.getEntity();
        if (!source.is(DamageTypes.PLAYER_ATTACK)
                || !(attacker instanceof Player player)
                || source.getDirectEntity() != attacker) {
            return null;
        }
        ItemStack held = player.getMainHandItem();
        return GTToolHelper.isUsable(held) && GTToolHelper.isMachineWrench(held) ? GTToolHelper.getType(held) : null;
    }

    private static void extendCooldown(LivingEntity target, GTToolType type) {
        target.invulnerableTime = Math.max(1, target.invulnerableTime * type.hurtResistanceMultiplier());
    }

    /** GT6 {@code GT_Tool_Wrench.getNormalDamageAgainstEntity}. */
    private static boolean isGolem(Entity entity) {
        if (entity instanceof IronGolem) return true;
        String name = entity.getClass().getSimpleName();
        return name.contains("Golem") || name.equals("EntityTowerGuardian") || name.equals("TowerGuardian");
    }
}
