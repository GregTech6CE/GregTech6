package gregtech.mixin;

import gregtech.event.GTToolCombatEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LivingEntity.class)
public abstract class WrenchDamageMixin {
    // Forge's attack event cannot change the amount. The hurt event only sees damage left after the cooldown check.
    @ModifyVariable(
            method = "hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraftforge/common/ForgeHooks;onLivingAttack(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/damagesource/DamageSource;F)Z",
                            shift = At.Shift.AFTER,
                            remap = false),
            argsOnly = true,
            ordinal = 0,
            require = 1)
    private float gregtech$applyWrenchDamage(float damage, DamageSource source) {
        return GTToolCombatEvents.wrenchDamage((LivingEntity) (Object) this, source, damage);
    }
}
