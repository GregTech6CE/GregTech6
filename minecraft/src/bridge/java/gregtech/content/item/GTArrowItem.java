package gregtech.content.item;

import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.core.Position;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Thin {@link ArrowItem} adapter absorbing 1.20.1 / 1.21.1 arrow creation and dispenser projectile
 * signature differences without holding gameplay fields or state.
 */
public abstract class GTArrowItem extends ArrowItem {
    protected GTArrowItem(Properties properties) {
        super(properties);
    }

//? if >=1.21.1 {
    /*@Override
    public AbstractArrow createArrow(
            Level level, ItemStack ammo, LivingEntity shooter, @Nullable ItemStack weapon) {
        return onCreateArrow(level, ammo, shooter, weapon);
    }

    @Override
    public Projectile asProjectile(Level level, Position pos, ItemStack ammo, Direction direction) {
        return onCreateDispenserProjectile(level, pos, ammo, direction);
    }
*///?} else {
    @Override
    public AbstractArrow createArrow(Level level, ItemStack ammo, LivingEntity shooter) {
        return onCreateArrow(level, ammo, shooter, null);
    }
//?}

    /** Creates the arrow projectile fired by a bow or crossbow across 1.20.1 / 1.21.1. */
    protected abstract AbstractArrow onCreateArrow(
            Level level, ItemStack ammo, LivingEntity shooter, @Nullable ItemStack weapon);

    /** Creates the dispenser projectile on 1.21.1 ({@code ProjectileItem#asProjectile}). */
    protected Projectile onCreateDispenserProjectile(
            Level level, Position pos, ItemStack ammo, Direction direction) {
        throw new UnsupportedOperationException(
                "Dispenser projectile creation is not implemented for " + getClass().getName());
    }
}
