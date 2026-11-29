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

//? if >=1.21.1 {
/*import gregtech.content.item.GTToolItem;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
*///?} else {
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
//?}

/**
 * GT6 wrench combat rules that lived in {@code GT_Tool_Wrench}:
 * doubled damage against golems and doubled hurt cooldown.
 */
@EventBusSubscriber(modid = gregtech.engine.mod.GregTechIdentity.MOD_ID)
public final class GTToolCombatEvents {
    private GTToolCombatEvents() {}

//? if >=1.21.1 {
/*    @SubscribeEvent
    public static void refreshSavedDamageModifier(ItemAttributeModifierEvent event) {
        ItemStack stack = event.getItemStack();
        if (!GTToolHelper.isTool(stack)) return;

        // Saved stacks can carry the attack value from an older tool definition.
        for (var entry : event.getModifiers()) {
            var modifier = entry.modifier();
            if (!entry.attribute().equals(Attributes.ATTACK_DAMAGE) || entry.slot() != EquipmentSlotGroup.MAINHAND
                    || !modifier.id().equals(GTToolItem.ATTACK_DAMAGE_MODIFIER_ID)) continue;

            if (!GTToolHelper.isUsable(stack)) {
                event.removeModifier(entry.attribute(), modifier.id());
                return;
            }
            float damage = GTToolHelper.getCombatDamage(stack);
            if (modifier.amount() != damage) {
                event.replaceModifier(entry.attribute(),
                        new AttributeModifier(modifier.id(), damage, modifier.operation()), entry.slot());
            }
            return;
        }
    }

    @SubscribeEvent
    public static void wrenchHit(LivingIncomingDamageEvent event) {
        float damage = wrenchDamage(event.getEntity(), event.getSource(), event.getAmount());
        if (damage > event.getAmount()) event.setAmount(damage);
    }

    @SubscribeEvent
    public static void wrenchCooldown(LivingDamageEvent.Pre event) {
        GTToolType type = wrenchType(event.getSource());
        if (type != null && event.getNewDamage() > 0.0F) {
            extendCooldown(event.getEntity(), type);
        }
    }
*///?} else {
    @SubscribeEvent
    public static void wrenchCooldown(LivingHurtEvent event) {
        GTToolType type = wrenchType(event.getSource());
        if (type == null) return;
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide || event.getAmount() <= 0.0F) return;
        extendCooldown(target, type);
    }
//?}

    /** Applies the golem damage bonus before the incoming hit is compared to the last hit. */
    public static float wrenchDamage(LivingEntity target, DamageSource source, float damage) {
        return damage > 0.0F && !target.level().isClientSide && isGolem(target) && wrenchType(source) != null
                ? damage * 2.0F
                : damage;
    }

    private static GTToolType wrenchType(DamageSource source) {
        Entity attacker = source.getEntity();
        if (!source.is(DamageTypes.PLAYER_ATTACK)
                || !(attacker instanceof Player player)
                || source.getDirectEntity() != attacker) {
            return null;
        }
        ItemStack held = player.getMainHandItem();
        return GTToolHelper.isUsable(held) && GTToolHelper.isMachineWrench(held)
                ? GTToolHelper.getType(held) : null;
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
