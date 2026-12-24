package gregtech.mixin;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** GT6 weakness prevents Enderman teleportation and allows projectile hits. */
@Mixin(EnderMan.class)
public abstract class EndermanEnchantmentMixin extends Monster {
    protected EndermanEnchantmentMixin(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    @Inject(method = "teleport(DDD)Z", at = @At("HEAD"), cancellable = true, require = 1)
    private void gregtech$weaknessPreventsTeleport(
            double x, double y, double z, CallbackInfoReturnable<Boolean> result) {
        if (hasEffect(MobEffects.WEAKNESS)) result.setReturnValue(false);
    }

    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true, require = 1)
    private void gregtech$weaknessAllowsProjectileHits(
            DamageSource source, float damage, CallbackInfoReturnable<Boolean> result) {
        if (source.is(DamageTypeTags.IS_PROJECTILE) && hasEffect(MobEffects.WEAKNESS))
            result.setReturnValue(super.hurt(source, damage));
    }
}
